/*
 * Copyright 2026 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package controllers

import com.google.inject.Inject
import connectors.{GetDraftNotificationError, GetFileUploadSummaryError, NovaImportsBackendConnector}
import controllers.actions.Actions
import controllers.submission.CheckNotificationDetailsController
import controllers.utils.IsDraftIdDefined
import models.DraftNotification.SectionId
import models.requests.DataRequest
import models.{AgentSelectedClient, BusinessOrPrivateIndividual, DraftId, NormalMode, NotificationSummary, NovaUserType, PurchaserBusinessOrIndividual, PurchaserOrOnBehalf, SectionStatus, UserAnswers, UserContext}
import pages.NotificationTaskListPage
import pages.sections.initialquestions.{AgentClientVehicleBusinessUsePage, BusinessOrPrivatePage, NotifyingAsPurchaserPage, PurchaserBusinessOrIndividualPage, VehicleBusinessUsePage, VehicleFromEuPage}
import pages.sections.submission.CheckNotificationDetailsPage
import play.api.Logging
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import repositories.SessionRepository
import services.{NotificationSummaryService, UserDataService}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.NotificationTaskListView

import scala.concurrent.{ExecutionContext, Future}

class NotificationTaskListController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  connector: NovaImportsBackendConnector,
  notificationSummaryService: NotificationSummaryService,
  userDataService: UserDataService,
  sessionRepository: SessionRepository,
  view: NotificationTaskListView
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import NotificationTaskListController.*

  def onPageLoad(draftId: DraftId, draftLoaded: Boolean): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

      def render(userName: Option[String], vrn: Option[String], answers: UserAnswers, client: Option[AgentSelectedClient] = None): Future[Result] = {
        val sections    = userDataService.determineAndUpdateStatus(answers, request.userContext)
        val sectionLink = determineSectionLink(draftId, sections, answers, request.userContext)

        for {
          vehiclesUploadUrl <- vehiclesUploadOverride(draftId, request.userContext)
          flagged           <- Future.fromTry(
                       answers
                         .set(NotificationTaskListPage, true)
                         .flatMap(_.remove(CheckNotificationDetailsPage))
                         .flatMap(CheckNotificationDetailsController.removeImportAndSupplierEditMode)
                     )
          _ <- sessionRepository.set(flagged)
        } yield Ok(
          view(
            draftId,
            userName,
            vrn,
            client,
            sections,
            showAddYourAddress(request.userContext, flagged),
            showAboutThePurchaser(request.userContext, flagged),
            vehiclesUploadUrl.fold(sectionLink)(url => sectionLink.updated(SectionId.Vehicles, url)),
            allSectionsCompleted(sections, request.userContext, flagged)
          )
        )
      }

      val loadDraftOrSkip: Future[Either[GetDraftNotificationError, UserAnswers]] =
        if (draftLoaded) Future.successful(Right(request.userAnswers))
        else userDataService.retrieveAndStoreDraftNotification(draftId, request.userAnswers, request.userContext)

      loadDraftOrSkip.flatMap {
        case Left(error) =>
          logger.warn(s"Failed to retrieve draft notification for draftId ${draftId.value}: $error")
          Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))

        case Right(updatedAnswers) =>
          notificationSummaryService.getSummaryAndStoreDeregisteredStatus(updatedAnswers, request.userContext.selectedClient.map(_.vrn)).flatMap {
            case Right((org: NotificationSummary.IndividualOrOrganisation, savedAnswers)) =>
              render(org.traderName, org.vrn, savedAnswers)

            case Right((agent: NotificationSummary.AgentWithoutClient, savedAnswers)) =>
              render(agent.agentName, None, savedAnswers)

            case Right((agent: NotificationSummary.AgentWithClient, savedAnswers)) if request.userContext.isAgentWithClient =>
              val clientName = agent.clientTraderName.orElse(request.userContext.selectedClient.flatMap(_.name))
              render(agent.agentName, None, savedAnswers, Some(AgentSelectedClient(agent.clientVrn, clientName)))

            case Right((other, _)) =>
              logger.warn(s"Unexpected notification summary shape for the notification task list: $other")
              Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))

            case Left(error) =>
              logger.warn(s"Failed to fetch notification summary for the notification task list: $error")
              Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
          }
      }
    }

  private def vehiclesUploadOverride(draftId: DraftId, userContext: UserContext)(implicit
    hc: HeaderCarrier
  ): Future[Option[String]] =
    if (userContext.isVatRegisteredOrganisation || userContext.isAgent)
      connector.getFileUploadSummary(draftId).map {
        case Right(summary) if summary.kind == "SPREADSHEET" => Some(vehicledetails.routes.VehicleSpreadsheetUploadController.onPageLoad(draftId).url)
        case Right(_)                                        => None
        case Left(GetFileUploadSummaryError.NotFound)        => None
        case Left(error)                                     =>
          logger.warn(s"Could not check for an existing vehicle spreadsheet upload for draftId ${draftId.value}: $error")
          None
      }
    else Future.successful(None)
}

object NotificationTaskListController {

  def guardPredicate(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) && (request.userContext.userType match {
      case NovaUserType.VatRegisteredOrganisation if request.userContext.isDeregisteredOrganisation =>
        request.userAnswers.get(VehicleFromEuPage).contains(true)
      case NovaUserType.VatRegisteredOrganisation =>
        request.userAnswers.get(VehicleBusinessUsePage).isDefined
      case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation =>
        request.userAnswers.get(VehicleFromEuPage).contains(true) && purchaserQuestionsComplete(request.userAnswers)
      case NovaUserType.Agent if request.userContext.isAgentWithoutClient =>
        request.userAnswers.get(VehicleFromEuPage).isDefined && purchaserQuestionsComplete(request.userAnswers)
      case NovaUserType.Agent =>
        request.userAnswers.get(VehicleFromEuPage).isDefined && request.userAnswers.get(AgentClientVehicleBusinessUsePage).isDefined
    })

  private def purchaserQuestionsComplete(answers: UserAnswers): Boolean =
    answers.get(BusinessOrPrivatePage).isDefined &&
      answers.get(NotifyingAsPurchaserPage).exists {
        case PurchaserOrOnBehalf.Purchaser           => true
        case PurchaserOrOnBehalf.OnBehalfOfPurchaser => answers.get(PurchaserBusinessOrIndividualPage).isDefined
      }

  def showAddYourAddress(userContext: UserContext, answers: UserAnswers): Boolean =
    userContext.userType match {
      case NovaUserType.VatRegisteredOrganisation                           => answers.get(VehicleBusinessUsePage).contains(false)
      case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation => true
      case NovaUserType.Agent                                               => false
    }

  def showAboutThePurchaser(userContext: UserContext, answers: UserAnswers): Boolean =
    userContext.userType match {
      case NovaUserType.Agent                                               => !userContext.isAgentWithClient
      case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation =>
        answers.get(NotifyingAsPurchaserPage).contains(PurchaserOrOnBehalf.OnBehalfOfPurchaser)
      case NovaUserType.VatRegisteredOrganisation => false
    }

  def allSectionsCompleted(sections: Map[String, SectionStatus], userContext: UserContext, answers: UserAnswers): Boolean = {
    val addressSection    = if (showAddYourAddress(userContext, answers)) Seq(SectionId.NotifierAddress) else Nil
    val purchaserSections = if (showAboutThePurchaser(userContext, answers)) Seq(SectionId.PurchaserDetails, SectionId.PurchaserAddress) else Nil

    (Seq(SectionId.NotifierDetails, SectionId.Vehicles) ++ addressSection ++ purchaserSections)
      .forall(sections.get(_).contains(SectionStatus.Completed))
  }

  def determineSectionLink(
    draftId: DraftId,
    sections: Map[String, SectionStatus],
    userAnswers: UserAnswers,
    userContext: UserContext
  ): Map[String, String] =
    sections.flatMap {
      case (section @ SectionId.NotifierDetails, status) =>
        if (status == SectionStatus.Completed) Map(section -> notifierdetails.routes.YourDetailsCheckYourAnswersController.onPageLoad(draftId).url)
        else Map(section                                   -> notifierDetailsStartLink(draftId, userContext, userAnswers))

      case (section @ SectionId.NotifierAddress, status) =>
        if (status == SectionStatus.Completed) Map(section -> notifieraddress.routes.YourAddressCheckYourAnswersController.onPageLoad(draftId).url)
        else Map(section -> notifieraddress.routes.IsYourAddressInTheUkController.onPageLoad(draftId, NormalMode).url)

      case (section @ SectionId.PurchaserDetails, status) =>
        if (status == SectionStatus.Completed)
          Map(section -> purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController.onPageLoad(draftId).url)
        else if (userAnswers.get(PurchaserBusinessOrIndividualPage).contains(PurchaserBusinessOrIndividual.NonVatRegisteredBusiness))
          Map(section    -> purchaserdetails.routes.PurchaserBusinessNameController.onPageLoad(draftId, NormalMode).url)
        else Map(section -> purchaserdetails.routes.PurchaserNameController.onPageLoad(draftId, NormalMode).url)

      case (section @ SectionId.PurchaserAddress, status) =>
        if (status == SectionStatus.Completed)
          Map(section    -> purchaseraddress.routes.PurchaserAddressCheckYourAnswersController.onPageLoad(draftId).url)
        else Map(section -> purchaseraddress.routes.IsPurchaserAddressInTheUkController.onPageLoad(draftId, NormalMode).url)

      case (section @ SectionId.Vehicles, _) => Map(section -> vehiclesStartLink(draftId, userContext, userAnswers))

      case _ => Map.empty[String, String]
    }

  private def vehiclesStartLink(draftId: DraftId, userContext: UserContext, answers: UserAnswers): String =
    if (answers.get(VehicleFromEuPage).contains(false) && (userContext.isVatRegisteredOrganisation || userContext.isAgent))
      vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(draftId, NormalMode).url
    else
      vehicledetails.routes.AddVehicleDetailsController.onPageLoad(draftId).url

  private def notifierDetailsStartLink(draftId: DraftId, userContext: UserContext, answers: UserAnswers): String =
    userContext.userType match {
      case NovaUserType.VatRegisteredOrganisation if userContext.isDeregisteredOrganisation =>
        notifierdetails.routes.AddYourNameController.onPageLoad(draftId, NormalMode).url
      case NovaUserType.VatRegisteredOrganisation => notifierdetails.routes.AboutYourDetailsController.onPageLoad(draftId).url
      case NovaUserType.Agent                     =>
        if (userContext.isVatAgentWithoutClient)
          notifierdetails.routes.PhoneNumberController.onPageLoad(draftId, NormalMode).url
        else if (userContext.isAgentWithClient)
          if (!userContext.isAgentWithClientNoEnrolments && answers.get(AgentClientVehicleBusinessUsePage).contains(false))
            notifierdetails.routes.AddYourNameController.onPageLoad(draftId, NormalMode).url
          else
            notifierdetails.routes.PhoneNumberController.onPageLoad(draftId, NormalMode).url
        else if (answers.get(BusinessOrPrivatePage).contains(BusinessOrPrivateIndividual.PrivateIndividual))
          notifierdetails.routes.AddYourNameController.onPageLoad(draftId, NormalMode).url
        else
          notifierdetails.routes.PhoneNumberController.onPageLoad(draftId, NormalMode).url
      case _ =>
        if (answers.get(BusinessOrPrivatePage).contains(BusinessOrPrivateIndividual.PrivateIndividual))
          notifierdetails.routes.AddYourNameController.onPageLoad(draftId, NormalMode).url
        else
          notifierdetails.routes.BusinessNameController.onPageLoad(draftId, NormalMode).url
    }
}

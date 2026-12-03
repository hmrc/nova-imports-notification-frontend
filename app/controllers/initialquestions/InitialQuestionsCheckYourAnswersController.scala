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

package controllers.initialquestions

import javax.inject.Inject
import connectors.NovaImportsBackendConnector
import controllers.BaseController
import controllers.actions.*
import controllers.routes
import models.draftsections.InitialQuestions
import models.requests.DataRequest
import models.responses.CreateDraftResponse
import models.{DraftId, NovaUserType, PurchaserOrOnBehalf, UserAnswers, UserContext}
import pages.*
import pages.sections.initialquestions.{AgentClientVehicleBusinessUsePage, BusinessOrPrivatePage, NotifyingAsPurchaserPage, PurchaserBusinessOrIndividualPage, VehicleBusinessUsePage, VehicleFromEuPage}
import pages.sections.introduction.{AgentActingOnBehalfOfClientPage, AmendSubmittedNotificationPage, IntroductionAcknowledgePage, NotDeregisteredPage}
import play.api.libs.json.{Format, JsObject, Json}
import play.api.Logging
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.InitialQuestionsCheckYourAnswersView
import play.api.mvc.Results.*

import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Success, Try}

class InitialQuestionsCheckYourAnswersController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  backendConnector: NovaImportsBackendConnector,
  sessionRepository: SessionRepository,
  view: InitialQuestionsCheckYourAnswersView
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import InitialQuestionsCheckYourAnswersController.*

  def onPageLoad: Action[AnyContent] = actions.authAndGetDataWithUserTypeGuard(guardPredicate) { implicit request =>
    Ok(view(request.userContext, request.userAnswers))
  }

  def onSubmit: Action[AnyContent] = actions.authAndGetDataWithUserTypeGuard(guardPredicate).async { implicit request =>
    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

    request.userAnswers.get(DraftIdPage) match {
      case Some(existingDraftId) =>
        // Back here from a notification already created: the changed answers go into that draft's record
        sessionRepository.getDraft(request.userId, existingDraftId).flatMap {
          case Some(draftRecord) =>
            Future
              .fromTry(withInitialAnswers(draftRecord, request.userAnswers))
              .flatMap(updateIntroductionSection(request, existingDraftId, _, backendConnector, sessionRepository))
          case None =>
            logger.warn(s"No session record for draftId ${existingDraftId.value} when changing initial questions")
            Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
        }

      case None =>
        val ctx       = UserContext.from(request.affinityGroup, request.enrolments, request.userAnswers)
        val clientVrn = if (ctx.isAgentWithClient) request.userAnswers.get(AgentSelectedClientPage).map(_.vrn) else None

        backendConnector.createDraft(clientVrn).flatMap {
          case Left(_)                                        => Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
          case Right(CreateDraftResponse(draftId, versionId)) =>
            for {
              answersWithDraft   <- sessionRepository.startDraft(request.userId, request.userAnswers, request.userAnswers, DraftId(draftId))
              answersWithVersion <- sessionRepository.setPage(answersWithDraft, DraftVersionIdPage, versionId)
              result             <- updateIntroductionSection(request, DraftId(draftId), answersWithVersion, backendConnector, sessionRepository)
            } yield result
        }
    }
  }
}

object InitialQuestionsCheckYourAnswersController {

  private val logger = play.api.Logger(classOf[InitialQuestionsCheckYourAnswersController])

  def nextPage(draftId: DraftId): play.api.mvc.Call =
    routes.NotificationTaskListController.onPageLoad(draftId)

  // Pre-draft answers are kept on the user's own record; copied with set/remove so each page's cleanup runs
  def withInitialAnswers(draftRecord: UserAnswers, userRecord: UserAnswers): Try[UserAnswers] = {
    def copy[A](page: QuestionPage[A])(answers: UserAnswers)(implicit format: Format[A]): Try[UserAnswers] =
      userRecord.get(page).fold(answers.remove(page))(answers.set(page, _))

    Success(draftRecord)
      .flatMap(copy(IntroductionAcknowledgePage))
      .flatMap(copy(AmendSubmittedNotificationPage))
      .flatMap(copy(AgentActingOnBehalfOfClientPage))
      .flatMap(copy(NotDeregisteredPage))
      .flatMap(copy(VehicleFromEuPage))
      .flatMap(copy(VehicleBusinessUsePage))
      .flatMap(copy(AgentClientVehicleBusinessUsePage))
      .flatMap(copy(BusinessOrPrivatePage))
      .flatMap(copy(NotifyingAsPurchaserPage))
      .flatMap(copy(PurchaserBusinessOrIndividualPage))
  }

  def guardPredicate(request: DataRequest[?]): Boolean =
    request.userContext.userType match {
      case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation =>
        standardUserAnswersComplete(request.userAnswers)
      case NovaUserType.Agent if request.userContext.isAgentWithoutClient =>
        agentWithoutClientAnswersComplete(request.userAnswers)
      case NovaUserType.VatRegisteredOrganisation =>
        vatRegisteredOrgAnswersComplete(request.userAnswers)
      case NovaUserType.Agent =>
        agentWithClientAnswersComplete(request.userAnswers)
    }

  private def standardUserAnswersComplete(answers: UserAnswers): Boolean =
    answers.get(VehicleFromEuPage).contains(true) &&
      answers.get(BusinessOrPrivatePage).isDefined &&
      answers.get(NotifyingAsPurchaserPage).exists {
        case PurchaserOrOnBehalf.Purchaser           => true
        case PurchaserOrOnBehalf.OnBehalfOfPurchaser => answers.get(PurchaserBusinessOrIndividualPage).isDefined
      }

  private def vatRegisteredOrgAnswersComplete(answers: UserAnswers): Boolean =
    answers.get(VehicleFromEuPage).isDefined &&
      answers.get(VehicleBusinessUsePage).isDefined

  private def agentWithoutClientAnswersComplete(answers: UserAnswers): Boolean =
    answers.get(VehicleFromEuPage).isDefined &&
      answers.get(BusinessOrPrivatePage).isDefined &&
      answers.get(NotifyingAsPurchaserPage).exists {
        case PurchaserOrOnBehalf.Purchaser           => true
        case PurchaserOrOnBehalf.OnBehalfOfPurchaser => answers.get(PurchaserBusinessOrIndividualPage).isDefined
      }

  private def agentWithClientAnswersComplete(answers: UserAnswers): Boolean =
    answers.get(VehicleFromEuPage).isDefined &&
      answers.get(AgentClientVehicleBusinessUsePage).isDefined

  def buildSectionData(userContext: UserContext, answers: UserAnswers): Option[InitialQuestions] =
    answers.get(VehicleFromEuPage).map { vehicleFromEuToNi =>
      userContext.userType match {
        case NovaUserType.VatRegisteredOrganisation =>
          InitialQuestions(
            bringingVehicleNI = vehicleFromEuToNi,
            isForBusinessUse = answers.get(VehicleBusinessUsePage),
            areYouBusinessPrivate = None,
            notifyingAsPurchaser = None,
            purchaserBusinessPrivate = None,
            agentClientVehicleBusinessUse = None,
            bringingVehicleBusiness = answers.get(VehicleBusinessUsePage),
            bringingVehicleBusinessNeeded = answers.get(VehicleBusinessUsePage).isDefined,
            purchaserBusinessPrivateNeeded = false,
            registered = true,
            currentlyRegistered = true
          )

        case NovaUserType.Agent if userContext.isAgentWithClient =>
          InitialQuestions(
            bringingVehicleNI = vehicleFromEuToNi,
            isForBusinessUse = None,
            areYouBusinessPrivate = None,
            notifyingAsPurchaser = None,
            purchaserBusinessPrivate = None,
            agentClientVehicleBusinessUse = answers.get(AgentClientVehicleBusinessUsePage),
            bringingVehicleBusiness = answers.get(AgentClientVehicleBusinessUsePage),
            bringingVehicleBusinessNeeded = answers.get(AgentClientVehicleBusinessUsePage).isDefined,
            purchaserBusinessPrivateNeeded = false,
            currentlyRegistered = true
          )

        case _ if userContext.isDeregisteredUser =>
          InitialQuestions(
            bringingVehicleNI = vehicleFromEuToNi,
            isForBusinessUse = None,
            areYouBusinessPrivate = answers.get(BusinessOrPrivatePage),
            notifyingAsPurchaser = answers.get(NotifyingAsPurchaserPage),
            purchaserBusinessPrivate = answers.get(PurchaserBusinessOrIndividualPage),
            agentClientVehicleBusinessUse = None,
            bringingVehicleBusiness = None,
            purchaserBusinessPrivateNeeded = false,
            deregistered = true,
            registered = true
          )

        case _ =>
          InitialQuestions(
            bringingVehicleNI = vehicleFromEuToNi,
            isForBusinessUse = None,
            areYouBusinessPrivate = answers.get(BusinessOrPrivatePage),
            notifyingAsPurchaser = answers.get(NotifyingAsPurchaserPage),
            purchaserBusinessPrivate = answers.get(PurchaserBusinessOrIndividualPage),
            agentClientVehicleBusinessUse = None,
            bringingVehicleBusiness = None
          )
      }
    }

  private def updateIntroductionSection(
    request: DataRequest[AnyContent],
    draftId: DraftId,
    answers: UserAnswers,
    backendConnector: NovaImportsBackendConnector,
    sessionRepository: SessionRepository
  )(implicit hc: HeaderCarrier, ec: ExecutionContext): Future[Result] = {
    val versionId = answers.get(DraftVersionIdPage).getOrElse(0L)
    val body      = Json.obj(
      "acknowledged"                -> answers.get(IntroductionAcknowledgePage).getOrElse(false),
      "amendSubmittedNotification"  -> answers.get(AmendSubmittedNotificationPage).getOrElse(false),
      "agentActingOnBehalfOfClient" -> answers.get(AgentActingOnBehalfOfClientPage).getOrElse(false),
      "notDeregistered"             -> answers.get(NotDeregisteredPage).getOrElse(true),
      "versionId"                   -> versionId
    )
    backendConnector.updateDraftSection(draftId, "introduction", body).flatMap {
      case Left(error) =>
        logger.warn(s"Failed to update 'introduction' section for draftId ${draftId.value}: $error")
        Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
      case Right(newVersionId) =>
        sessionRepository.setPage(answers, DraftVersionIdPage, newVersionId).flatMap { answersWithNewVersion =>
          buildSectionDataAndUpdate(request, draftId, answersWithNewVersion, backendConnector, sessionRepository)
        }
    }
  }

  private def buildSectionDataAndUpdate(
    request: DataRequest[AnyContent],
    draftId: DraftId,
    updatedAnswers: UserAnswers,
    backendConnector: NovaImportsBackendConnector,
    sessionRepository: SessionRepository
  )(implicit hc: HeaderCarrier, ec: ExecutionContext): Future[Result] = {
    buildSectionData(request.userContext, updatedAnswers) match {
      case None =>
        logger.warn("Failed to submit 'initial-questions' — draftId or section data missing from UserAnswers")
        Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
      case Some(sectionData) =>
        val versionId       = updatedAnswers.get(DraftVersionIdPage).getOrElse(0L)
        val sectionJsonBody = Json.toJson(sectionData).as[JsObject] + ("versionId" -> Json.toJson(versionId))
        backendConnector.updateDraftSection(draftId, "initial-questions", sectionJsonBody).flatMap {
          case Right(newVersionId) =>
            sessionRepository.setPage(updatedAnswers, DraftVersionIdPage, newVersionId).map(_ => Redirect(nextPage(draftId)))
          case Left(error) =>
            logger.warn(s"Failed to update 'initial-questions' section for draftId ${draftId.value}: $error")
            Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
        }
    }
  }
}

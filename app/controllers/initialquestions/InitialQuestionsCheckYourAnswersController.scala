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
import models.{DraftId, NovaUserType, PurchaserOrOnBehalf, UserAnswers, UserContext}
import pages.*
import pages.sections.initialquestions.{AgentClientVehicleBusinessUsePage, BusinessOrPrivatePage, NotifyingAsPurchaserPage, PurchaserBusinessOrIndividualPage, VehicleBusinessUsePage, VehicleFromEuPage}
import play.api.libs.json.{JsObject, Json}
import play.api.Logging
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.InitialQuestionsCheckYourAnswersView
import play.api.mvc.Results.*

import scala.concurrent.{ExecutionContext, Future}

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

  def onPageLoad(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
    Ok(view(draftId, request.userContext, request.userAnswers))
  }

  def onSubmit(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

      buildSectionDataAndUpdate(request, draftId, request.userAnswers, backendConnector, sessionRepository)
    }
}

object InitialQuestionsCheckYourAnswersController {

  private val logger = play.api.Logger(classOf[InitialQuestionsCheckYourAnswersController])

  def nextPage(draftId: DraftId): play.api.mvc.Call =
    routes.NotificationTaskListController.onPageLoad(draftId)

  def guardPredicate(request: DataRequest[?]): Boolean =
    request.userContext.userType match {
      case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation =>
        standardUserAnswersComplete(request.userAnswers)
      case NovaUserType.Agent if request.userContext.isAgentWithoutClient =>
        agentWithoutClientAnswersComplete(request.userAnswers)
      case NovaUserType.VatRegisteredOrganisation if request.userContext.isDeregisteredOrganisation =>
        request.userAnswers.get(VehicleFromEuPage).contains(true)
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
        case NovaUserType.VatRegisteredOrganisation if !userContext.isDeregisteredOrganisation =>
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

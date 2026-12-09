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

package controllers.introduction

import com.google.inject.Inject
import connectors.NovaImportsBackendConnector
import controllers.BaseController
import controllers.actions.*
import controllers.initialquestions
import controllers.utils.{ClientContext, IntroductionSection}
import controllers.routes.{JourneyRecoveryController, LandingPageController}
import models.*
import models.requests.OptionalDataRequest
import models.responses.CreateDraftResponse
import pages.{AgentSelectedClientPage, DraftVersionIdPage}
import pages.sections.introduction.{AmendSubmittedNotificationPage, IntroductionAcknowledgePage}
import play.api.Logging
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents, Request, Result}
import repositories.SessionRepository
import services.NotificationSummaryService
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.{BeforeYouContinueOrganisationView, BeforeYouContinueView}

import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Success, Try}

class BeforeYouContinueController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  individualView: BeforeYouContinueView,
  organisationView: BeforeYouContinueOrganisationView,
  backendConnector: NovaImportsBackendConnector,
  notificationSummaryService: NotificationSummaryService,
  sessionRepository: SessionRepository,
  actions: Actions
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  def onPageLoad(client: Option[ClientRef]): Action[AnyContent] = actions.authAndGetOptionalUserData().async { implicit request =>
    withClient(client)(ctx => Future.successful(render(ctx, isAmendment = false, routes.BeforeYouContinueController.onSubmit(client))))
  }

  def onPageLoadAmend(client: Option[ClientRef]): Action[AnyContent] = actions.authAndGetOptionalUserData().async { implicit request =>
    withClient(client)(ctx => Future.successful(render(ctx, isAmendment = true, routes.BeforeYouContinueController.onSubmitAmend(client))))
  }

  def onSubmit(client: Option[ClientRef]): Action[AnyContent] = actions.authAndGetOptionalUserData().async { implicit request =>
    withClient(client)(startNotification(_, isAmendment = false))
  }

  def onSubmitAmend(client: Option[ClientRef]): Action[AnyContent] = actions.authAndGetOptionalUserData().async { implicit request =>
    withClient(client)(startNotification(_, isAmendment = true))
  }

  def onPageLoadInDraft(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftData(draftId) { implicit request =>
    val isAmendment = request.userAnswers.get(AmendSubmittedNotificationPage).getOrElse(false)
    val backLink    = LandingPageController.onPageLoadForDraft(draftId).url
    render(request.userContext, isAmendment, routes.BeforeYouContinueController.onSubmitInDraft(draftId), Some(backLink))
  }

  def onSubmitInDraft(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftData(draftId) { _ =>
    Redirect(initialquestions.routes.VehicleFromEuController.onPageLoad(draftId, NormalMode))
  }

  private def render(ctx: UserContext, isAmendment: Boolean, submit: Call, backLinkUrl: Option[String] = None)(implicit
    request: Request[?]
  ): Result = {
    val showIndividualContent =
      ctx.userType == NovaUserType.PrivateIndividual || ctx.userType == NovaUserType.NonVatOrganisation || ctx.isAgentWithoutClient
    if showIndividualContent then Ok(individualView(isAmendment, submit, backLinkUrl)) else Ok(organisationView(isAmendment, submit, backLinkUrl))
  }

  private def withClient(client: Option[ClientRef])(
    block: UserContext => Future[Result]
  )(implicit request: OptionalDataRequest[AnyContent]): Future[Result] =
    ClientContext.resolve(request, client) match {
      case Some((_, ctx)) => block(ctx)
      case None           => Future.successful(Redirect(LandingPageController.onPageLoad()))
    }

  private def startNotification(ctx: UserContext, isAmendment: Boolean)(implicit request: OptionalDataRequest[AnyContent]): Future[Result] = {
    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)
    val clientVrn                  = ctx.selectedClient.map(_.vrn)

    backendConnector.createDraft(clientVrn).flatMap {
      case Left(error) =>
        logger.warn(s"Failed to create a draft notification: $error")
        Future.successful(Redirect(JourneyRecoveryController.onPageLoad()))
      case Right(CreateDraftResponse(id, versionId)) =>
        val draftId = DraftId(id)
        for {
          answers     <- Future.fromTry(BeforeYouContinueController.draftAnswers(request.userId, ctx.selectedClient, isAmendment, versionId))
          draftRecord <- sessionRepository.startDraft(request.userId, answers, draftId)
          withStatus  <- storeDeregisteredStatus(draftRecord, clientVrn)
          saved       <- IntroductionSection.save(draftId, withStatus, backendConnector, sessionRepository)
        } yield saved match {
          case Right(_) =>
            Redirect(initialquestions.routes.VehicleFromEuController.onPageLoad(draftId, NormalMode))
          case Left(error) =>
            logger.warn(s"Failed to save the 'introduction' section for draftId ${draftId.value}: $error")
            Redirect(JourneyRecoveryController.onPageLoad())
        }
    }
  }

  private def storeDeregisteredStatus(draftRecord: UserAnswers, clientVrn: Option[String])(implicit hc: HeaderCarrier): Future[UserAnswers] =
    notificationSummaryService.getSummaryAndStoreDeregisteredStatus(draftRecord, clientVrn).map {
      case Right((_, saved)) => saved
      case Left(error)       =>
        logger.warn(s"Could not fetch the notification summary for a new draft: $error")
        draftRecord
    }
}

object BeforeYouContinueController {

  def draftAnswers(userId: String, client: Option[AgentSelectedClient], isAmendment: Boolean, versionId: Long): Try[UserAnswers] =
    for {
      a1 <- UserAnswers(userId).set(IntroductionAcknowledgePage, true)
      a2 <- a1.set(AmendSubmittedNotificationPage, isAmendment)
      a3 <- a2.set(DraftVersionIdPage, versionId)
      a4 <- client.fold(Success(a3): Try[UserAnswers])(a3.set(AgentSelectedClientPage, _))
    } yield a4
}

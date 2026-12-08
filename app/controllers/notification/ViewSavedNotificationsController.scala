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

package controllers.notification

import com.google.inject.Inject
import config.FrontendAppConfig
import connectors.NovaImportsBackendConnector
import controllers.BaseController
import controllers.actions.*
import controllers.utils.{ClientContext, PurchaserName}
import models.requests.OptionalDataRequest
import models.{AgentSelectedClient, ClientRef, DraftId, DraftNotification, NormalMode, UserAnswers, UserContext}
import pages.{AgentClientsPage, AgentSelectedClientPage}
import play.api.Logging
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import repositories.SessionRepository
import services.UserDataService
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import viewmodels.PageOf
import views.html.ViewSavedNotificationsView

import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal
import scala.util.{Success, Try}

class ViewSavedNotificationsController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  view: ViewSavedNotificationsView,
  actions: Actions,
  connector: NovaImportsBackendConnector,
  sessionRepository: SessionRepository,
  userDataService: UserDataService,
  appConfig: FrontendAppConfig
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  def onPageLoad(page: Int, client: Option[ClientRef]): Action[AnyContent] =
    actions.authAndGetOptionalUserData().async { implicit request =>
      ClientContext.resolve(request, client) match {
        case Some((_, ctx)) => listDrafts(page, client, ctx)
        case None           => Future.successful(Redirect(controllers.routes.LandingPageController.onPageLoad()))
      }
    }

  private def listDrafts(
    page: Int,
    client: Option[ClientRef],
    ctx: UserContext
  )(implicit request: OptionalDataRequest[AnyContent]): Future[Result] = {
    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

    val clientVrn   = ctx.selectedClient.map(_.vrn)
    val currentPage = math.max(1, page)
    val pageSize    = appConfig.savedNotificationsPageSize

    connector
      .getDraftNotifications(clientVrn, currentPage, pageSize)
      .flatMap {
        case Right(notifications) if notifications.totalCount == 0 =>
          Future.successful(Redirect(controllers.routes.UnauthorisedController.onPageLoad()))
        case Right(notifications) =>
          PurchaserName.fetchTraderOrClientSummary(connector, ctx, clientVrn).map { summary =>
            val notificationsWithNames =
              notifications.copy(drafts =
                notifications.drafts.map(draft => draft.copy(purchaserName = PurchaserName.toDisplay(draft.purchaserName, ctx, summary)))
              )
            val results = PageOf(notificationsWithNames.drafts, currentPage, pageSize, notifications.totalCount)
            if (results.items.isEmpty && currentPage > results.totalPages)
              Redirect(routes.ViewSavedNotificationsController.onPageLoad(results.totalPages, client))
            else
              Ok(view(results, client))
          }
        case Left(error) =>
          logger.warn(s"failed to fetch draft notifications: $error")
          Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
      }
      .recover { case NonFatal(e) =>
        logger.warn("failed to fetch draft notifications", e)
        Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())
      }
  }

  def onContinue(draftId: String): Action[AnyContent] =
    actions.authAndGetOptionalUserData().async { implicit request =>
      implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

      val userRecord = request.userAnswers.getOrElse(UserAnswers(request.userId))
      val id         = DraftId(draftId)

      connector
        .getDraftNotification(id)
        .flatMap {
          case Right(draft) =>
            for {
              draftAnswers <-
                Future.fromTry(ViewSavedNotificationsController.withDraftClient(UserAnswers(request.userId), userRecord, draft.clientVrn))
              draftRecord <- sessionRepository.startDraft(request.userId, draftAnswers, id)
              draftCtx = UserContext.from(request.affinityGroup, request.enrolments, draftRecord)
              _ <- userDataService.storeDraftNotification(draft, draftRecord, draftCtx)
            } yield ViewSavedNotificationsController.resumeAt(draft, id)
          case Left(error) =>
            logger.warn(s"failed to load saved notification $draftId: $error")
            Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
        }
        .recover { case NonFatal(e) =>
          logger.warn(s"failed to load saved notification $draftId", e)
          Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())
        }
    }

}

object ViewSavedNotificationsController {

  def resumeAt(draft: DraftNotification, draftId: DraftId): Result = {
    import play.api.mvc.Results.Redirect
    if (draft.sections.get(DraftNotification.SectionId.InitialQuestions).flatMap(_.data).isDefined)
      Redirect(controllers.routes.NotificationTaskListController.onPageLoad(draftId, draftLoaded = true))
    else
      Redirect(controllers.initialquestions.routes.VehicleFromEuController.onPageLoad(draftId, NormalMode))
  }

  def withDraftClient(draftAnswers: UserAnswers, userRecord: UserAnswers, draftClientVrn: Option[String]): Try[UserAnswers] =
    draftClientVrn match {
      case Some(vrn) =>
        val known = userRecord.get(AgentClientsPage).flatMap(_.values.find(_.vrn == vrn))
        draftAnswers.set(AgentSelectedClientPage, known.getOrElse(AgentSelectedClient(vrn)))
      case None => Success(draftAnswers)
    }

}

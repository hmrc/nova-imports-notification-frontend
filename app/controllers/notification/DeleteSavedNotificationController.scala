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

import connectors.{GetDraftNotificationError, NovaImportsBackendConnector}
import controllers.BaseController
import controllers.actions.*
import controllers.utils.{ClientContext, PurchaserName}
import forms.DeleteSavedNotificationFormProvider
import models.requests.OptionalDataRequest
import models.{ClientRef, DraftId, UserContext}
import play.api.Logging
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import play.twirl.api.Html
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.DeleteSavedNotificationView

import java.time.LocalDate
import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

class DeleteSavedNotificationController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  connector: NovaImportsBackendConnector,
  sessionRepository: SessionRepository,
  actions: Actions,
  formProvider: DeleteSavedNotificationFormProvider,
  view: DeleteSavedNotificationView
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  val form: Form[Boolean] = formProvider()

  def onPageLoad(draftId: String, client: Option[ClientRef]): Action[AnyContent] =
    actions.authAndGetOptionalUserData().async { implicit request =>
      withClient(client)(ctx => renderPage(draftId, client, ctx, form, Ok(_)))
    }

  def onSubmit(draftId: String, client: Option[ClientRef]): Action[AnyContent] =
    actions.authAndGetOptionalUserData().async { implicit request =>
      withClient(client) { ctx =>
        form
          .bindFromRequest()
          .fold(
            formWithErrors => renderPage(draftId, client, ctx, formWithErrors, BadRequest(_)),
            {
              case true  => deleteAndRedirect(draftId, client, ctx)
              case false => Future.successful(Redirect(routes.ViewSavedNotificationsController.onPageLoad(client = client)))
            }
          )
      }
    }

  private def withClient(client: Option[ClientRef])(block: UserContext => Future[Result])(implicit
    request: OptionalDataRequest[AnyContent]
  ): Future[Result] =
    ClientContext.resolve(request, client) match {
      case Some((_, ctx)) => block(ctx)
      case None           => Future.successful(Redirect(controllers.routes.LandingPageController.onPageLoad()))
    }

  private def deleteAndRedirect(draftId: String, client: Option[ClientRef], ctx: UserContext)(implicit
    request: OptionalDataRequest[AnyContent]
  ): Future[Result] = {
    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)
    val clientVrn                  = ctx.selectedClient.map(_.vrn)

    connector
      .deleteDraftNotification(DraftId(draftId), clientVrn)
      .flatMap {
        case Right(_) =>
          for {
            _      <- sessionRepository.clearDraft(request.userId, DraftId(draftId))
            drafts <- connector.getDraftNotifications(clientVrn = clientVrn, page = 1, pageSize = 1)
          } yield drafts match {
            case Right(notifications) if notifications.totalCount > 0 => Redirect(routes.ViewSavedNotificationsController.onPageLoad(client = client))
            case Right(_)                                             => Redirect(controllers.routes.LandingPageController.onPageLoad(client))
            case Left(error)                                          =>
              logger.warn(s"failed to fetch draft notifications after deleting $draftId: $error")
              Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())
          }
        case Left(error) =>
          logger.warn(s"failed to delete saved notification $draftId: $error")
          Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
      }
      .recover { case NonFatal(e) =>
        logger.warn(s"failed to delete saved notification $draftId", e)
        Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())
      }
  }

  private def renderPage(draftId: String, client: Option[ClientRef], ctx: UserContext, form: Form[Boolean], status: Html => Result)(implicit
    request: OptionalDataRequest[AnyContent]
  ): Future[Result] = {
    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)
    val clientVrn                  = ctx.selectedClient.map(_.vrn)

    connector
      .getDraftNotification(DraftId(draftId))
      .flatMap {
        case Right(draft) =>
          PurchaserName.fetchTraderOrClientSummary(connector, ctx, clientVrn).map { summary =>
            val purchaserName = PurchaserName.toDisplay(PurchaserName.purchaserOrNotifierName(draft, ctx), ctx, summary)
            status(view(form, draftId, purchaserName, LocalDate.parse(draft.createdDate), client))
          }
        case Left(error @ (GetDraftNotificationError.Forbidden | GetDraftNotificationError.NotFound)) =>
          logger.warn(s"no access to saved notification $draftId for delete: $error")
          Future.successful(Redirect(controllers.routes.UnauthorisedController.onPageLoad()))
        case Left(error) =>
          logger.warn(s"failed to load saved notification $draftId for delete: $error")
          Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
      }
      .recover { case NonFatal(e) =>
        logger.warn(s"failed to load saved notification $draftId for delete", e)
        Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())
      }
  }

}

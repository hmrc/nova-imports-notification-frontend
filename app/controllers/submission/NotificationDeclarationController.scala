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

package controllers.submission

import config.FrontendAppConfig
import connectors.{NovaImportsBackendConnector, SubmitDraftNotificationError}
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import controllers.{BaseController, NotificationTaskListController, routes}
import forms.NotificationDeclarationFormProvider
import models.DraftId
import models.requests.DataRequest
import pages.DraftIdPage
import pages.sections.submission.NotificationSubmittedPage
import play.api.Logging
import play.api.data.Form
import play.api.i18n.Messages
import play.api.mvc.*
import repositories.SessionRepository
import services.UserDataService
import views.html.{NotificationDeclarationView, PageNotFoundView}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

class NotificationDeclarationController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  backendConnector: NovaImportsBackendConnector,
  appConfig: FrontendAppConfig,
  actions: Actions,
  userDataService: UserDataService,
  formProvider: NotificationDeclarationFormProvider,
  sessionRepository: SessionRepository,
  view: NotificationDeclarationView,
  pageNotFoundView: PageNotFoundView
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import NotificationDeclarationController.*

  val form: Form[Boolean] = formProvider()

  def onPageLoad(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate()) { implicit request =>
      redirectIfAlreadySubmittedOrIncomplete(draftId).getOrElse {
        Ok(view(draftId, form.withDefault(None)))
      }
    }

  def onSubmit(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate()).async { implicit request =>
      redirectIfAlreadySubmittedOrIncomplete(draftId) match {
        case Some(redirectResult) => Future.successful(redirectResult)
        case None                 =>
          form
            .bindFromRequest()
            .fold(
              formWithErrors => Future.successful(BadRequest(view(draftId, formWithErrors))),
              {
                case true =>
                  request.userAnswers.get(DraftIdPage) match {
                    case Some(draftId) =>
                      val languageCode = messagesApi.preferred(request).lang.code
                      backendConnector
                        .submitDraftNotification(draftId, languageCode, None)
                        .recover { case NonFatal(e) => Left(SubmitDraftNotificationError.UpstreamError(INTERNAL_SERVER_ERROR, e.getMessage)) }
                        .flatMap {
                          case Right(_) =>
                            for {
                              updatedAnswers <- Future.fromTry(request.userAnswers.set(NotificationSubmittedPage, true))
                              _              <- sessionRepository.set(updatedAnswers)
                            } yield Redirect(controllers.routes.LandingPageController.onPageLoad()) // TODO: Update with NS3.0 when built
                          case Left(error) =>
                            handleSubmitFailure(draftId, error)
                        }
                    case None =>
                      logger.warn(s"Failed to find draft id for submit notification ")
                      // Show ERR3.0 View
                      Future.successful(Ok(pageNotFoundView(appConfig.technicalSupportUrl)))
                  }
                case false =>
                  // should not be reached as in this case error should always be displayed
                  Future.successful(Redirect(controllers.submission.routes.NotificationDeclarationController.onPageLoad(draftId)))
              }
            )
      }
    }

  private def handleSubmitFailure(draftId: DraftId, error: SubmitDraftNotificationError)(implicit rh: RequestHeader, messages: Messages) = {
    logger.warn(s"Failed to submit draft notification ${draftId.value}: $error")
    error match {
      case SubmitDraftNotificationError.Forbidden =>
        // Redirect to ERR1.0 page (You do not have permission)
        Future.successful(Redirect(routes.UnauthorisedController.onPageLoad()))
      case SubmitDraftNotificationError.NotFound =>
        // Show ERR3.0 View (Page Not Found)
        Future.successful(Ok(pageNotFoundView(appConfig.technicalSupportUrl)))
      case _ =>
        Future.successful(Redirect(controllers.submission.routes.ProblemSubmittingNotificationController.onPageLoad(draftId)))
    }
  }

  private def redirectIfAlreadySubmittedOrIncomplete(draftId: DraftId)(implicit request: DataRequest[?]): Option[Result] = {
    if (allSectionCompleted(userDataService, request)) {
      if (request.userAnswers.get(NotificationSubmittedPage).contains(true)) {
        // If the submission is already in progress then redirect to NS3
        // TODO: Update with NS3.0 when built
        Some(Redirect(controllers.routes.LandingPageController.onPageLoad()))
      } else {
        None
      }
    } else {
      // If there are missing sections redirect back to task list
      Some(Redirect(controllers.routes.NotificationTaskListController.onPageLoad(draftId)))
    }
  }

}

object NotificationDeclarationController {

  def guardPredicate()(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers)

  def allSectionCompleted(userDataService: UserDataService, request: DataRequest[?]): Boolean = {
    NotificationTaskListController.allSectionsCompleted(
      userDataService.determineAndUpdateStatus(request.userAnswers, request.userContext),
      request.userContext,
      request.userAnswers
    )
  }

}

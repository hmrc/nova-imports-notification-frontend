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
import controllers.BaseController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import models.DraftId
import models.requests.DataRequest
import play.api.mvc.*
import services.UserDataService
import views.html.ProblemSubmittingNotificationView

import javax.inject.Inject

class ProblemSubmittingNotificationController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  appConfig: FrontendAppConfig,
  actions: Actions,
  userDataService: UserDataService,
  view: ProblemSubmittingNotificationView
) extends BaseController {

  import ProblemSubmittingNotificationController.*

  def onPageLoad(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(userDataService)) { implicit request =>
      Ok(view(draftId, appConfig.vatOnlineServicesTechnicalSupportUrl))
    }
}

object ProblemSubmittingNotificationController {

  def guardPredicate(userDataService: UserDataService)(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      NotificationDeclarationController.allSectionCompleted(userDataService, request)
}

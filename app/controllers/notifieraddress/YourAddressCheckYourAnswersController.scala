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

package controllers.notifieraddress

import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import controllers.{BaseController, notifieraddress, routes}
import models.{DraftId, NormalMode}
import models.requests.DataRequest
import pages.sections.notifieraddress.AddressPage
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import views.html.YourAddressCheckYourAnswersView

import javax.inject.Inject
import scala.concurrent.Future

class YourAddressCheckYourAnswersController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  view: YourAddressCheckYourAnswersView
) extends BaseController {

  import YourAddressCheckYourAnswersController.*

  def onPageLoad(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
    Ok(view(draftId, request.userAnswers))
  }

  def onChangeAddress(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      Future.successful(Redirect(notifieraddress.routes.IsYourAddressInTheUkController.onPageLoad(draftId, NormalMode)))
    }

  def onSubmit(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { _ =>
    Redirect(routes.NotificationTaskListController.onPageLoad(draftId))
  }
}

object YourAddressCheckYourAnswersController {

  def guardPredicate(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) && !request.userContext.isAgent && request.userAnswers.get(AddressPage).isDefined
}

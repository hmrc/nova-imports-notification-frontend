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

package controllers.purchaseraddress

import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import controllers.{BaseController, purchaseraddress, routes}
import models.requests.DataRequest
import models.{DraftId, NormalMode, PurchaserOrOnBehalf}
import pages.sections.initialquestions.NotifyingAsPurchaserPage
import pages.sections.purchaseraddress.PurchaserAddressPage
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import views.html.PurchaserAddressCheckYourAnswersView

import javax.inject.Inject
import scala.concurrent.Future

class PurchaserAddressCheckYourAnswersController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  view: PurchaserAddressCheckYourAnswersView
) extends BaseController {

  import PurchaserAddressCheckYourAnswersController.*

  def onPageLoad(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
    Ok(view(draftId, request.userAnswers))
  }

  def onChangeAddress(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      Future.successful(Redirect(purchaseraddress.routes.IsPurchaserAddressInTheUkController.onPageLoad(draftId, NormalMode)))
    }

  def onSubmit(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { _ =>
    Redirect(routes.NotificationTaskListController.onPageLoad(draftId))
  }
}

object PurchaserAddressCheckYourAnswersController {

  def guardPredicate(request: DataRequest[?]): Boolean = {
    request.userContext match {
      case ctx if ctx.isAgent =>
        IsDraftIdDefined(request.userAnswers) &&
        request.userAnswers.get(PurchaserAddressPage).isDefined
      case _ =>
        IsDraftIdDefined(request.userAnswers) &&
        request.userAnswers.get(PurchaserAddressPage).isDefined &&
        request.userAnswers.get(NotifyingAsPurchaserPage).contains(PurchaserOrOnBehalf.OnBehalfOfPurchaser)
    }
  }

}

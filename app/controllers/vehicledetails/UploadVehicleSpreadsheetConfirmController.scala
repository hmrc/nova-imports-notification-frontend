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

package controllers.vehicledetails

import controllers.BaseController
import models.DraftId
import controllers.actions.Actions
import controllers.utils.IsDraftIdDefined
import controllers.vehicledetails.UploadVehicleSpreadsheetConfirmController.guardPredicate
import forms.UploadVehicleSpreadsheetConfirmFormProvider
import models.requests.DataRequest
import pages.sections.initialquestions.VehicleFromEuPage
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import views.html.UploadVehicleSpreadsheetConfirmView

import javax.inject.Inject

class UploadVehicleSpreadsheetConfirmController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  formProvider: UploadVehicleSpreadsheetConfirmFormProvider,
  view: UploadVehicleSpreadsheetConfirmView
) extends BaseController {

  val form: Form[Boolean] = formProvider()

  def onPageLoad(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
      Ok(view(draftId, form))
    }

  def onSubmit(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
      form
        .bindFromRequest()
        .fold(
          formWithErrors => BadRequest(view(draftId, formWithErrors)),
          {
            case true  => Redirect(routes.UploadVehicleSpreadsheetController.onPageLoad(draftId, restart = true))
            case false =>
              if (request.userAnswers.get(VehicleFromEuPage).contains(true)) Redirect(routes.AddVehicleDetailsController.onPageLoad(draftId))
              else Redirect(controllers.routes.LandingPageController.onPageLoadForDraft(draftId)) // TODO: navigate to AVD-IE6.0 when built
          }
        )
    }
}

object UploadVehicleSpreadsheetConfirmController {

  def guardPredicate(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).isDefined &&
      (request.userContext.isVatRegisteredOrganisation || request.userContext.isAgentWithClient)
}

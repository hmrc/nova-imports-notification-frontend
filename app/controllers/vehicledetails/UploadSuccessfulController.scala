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
import controllers.actions.Actions
import models.{DraftId, SectionStatus}
import models.requests.DataRequest
import pages.VehiclesSectionStatusPage
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import views.html.UploadSuccessfulView

import javax.inject.Inject

class UploadSuccessfulController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  view: UploadSuccessfulView
) extends BaseController {

  import UploadSuccessfulController.*

  def onPageLoad(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
    Ok(view(controllers.routes.NotificationTaskListController.onPageLoad(draftId)))
  }
}

object UploadSuccessfulController {

  def guardPredicate(request: DataRequest[?]): Boolean =
    VehicleSpreadsheetUploadController.guardPredicate(request) &&
      request.userAnswers.get(VehiclesSectionStatusPage).contains(SectionStatus.Completed)
}

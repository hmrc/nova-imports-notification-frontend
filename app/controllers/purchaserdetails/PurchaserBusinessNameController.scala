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

package controllers.purchaserdetails

import controllers.BaseController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import forms.PurchaserBusinessNameFormProvider
import javax.inject.Inject
import models.{DraftId, Mode, NovaUserType, PurchaserBusinessOrIndividual, PurchaserOrOnBehalf}
import models.requests.DataRequest
import navigation.Navigator
import pages.sections.initialquestions.{NotifyingAsPurchaserPage, PurchaserBusinessOrIndividualPage}
import pages.sections.purchaserdetails.PurchaserBusinessNamePage
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import views.html.PurchaserBusinessNameView

import scala.concurrent.{ExecutionContext, Future}

class PurchaserBusinessNameController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: PurchaserBusinessNameFormProvider,
  view: PurchaserBusinessNameView
)(implicit ec: ExecutionContext)
    extends BaseController {

  val form: Form[String] = formProvider()

  private val guardPredicate: DataRequest[?] => Boolean = request =>
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(NotifyingAsPurchaserPage).contains(PurchaserOrOnBehalf.OnBehalfOfPurchaser) &&
      request.userAnswers.get(PurchaserBusinessOrIndividualPage).contains(PurchaserBusinessOrIndividual.NonVatRegisteredBusiness)

  def onPageLoad(draftId: DraftId, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
      Ok(view(draftId, form.withDefault(request.userAnswers.get(PurchaserBusinessNamePage)), mode))
    }

  def onSubmit(draftId: DraftId, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      form
        .bindFromRequest()
        .fold(
          formWithErrors => Future.successful(BadRequest(view(draftId, formWithErrors, mode))),
          value =>
            for {
              updatedAnswers <- Future.fromTry(request.userAnswers.set(PurchaserBusinessNamePage, value))
              _              <- sessionRepository.set(updatedAnswers)
            } yield Redirect(
              navigator.nextPage(PurchaserBusinessNamePage, mode, updatedAnswers, NovaUserType.from(request.affinityGroup, request.enrolments))
            )
        )
    }
}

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

package controllers.initialquestions

import models.DraftId

import controllers.BaseController
import controllers.actions.*
import forms.PurchaserBusinessOrIndividualFormProvider
import javax.inject.Inject
import models.{Mode, NovaUserType, PurchaserBusinessOrIndividual, PurchaserOrOnBehalf, UserAnswers}
import navigation.Navigator
import pages.sections.initialquestions.{NotifyingAsPurchaserPage, PurchaserBusinessOrIndividualPage}
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import views.html.PurchaserBusinessOrIndividualView

import scala.concurrent.{ExecutionContext, Future}

class PurchaserBusinessOrIndividualController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: PurchaserBusinessOrIndividualFormProvider,
  view: PurchaserBusinessOrIndividualView
)(implicit ec: ExecutionContext)
    extends BaseController {

  val form: Form[PurchaserBusinessOrIndividual] = formProvider()

  private val guardPredicate: UserAnswers => Boolean =
    _.get(NotifyingAsPurchaserPage).contains(PurchaserOrOnBehalf.OnBehalfOfPurchaser)

  def onPageLoad(draftId: DraftId, mode: Mode): Action[AnyContent] = actions.authAndGetDraftDataWithGuard(draftId, guardPredicate) { implicit request =>
    Ok(view(draftId, form.withDefault(request.userAnswers.get(PurchaserBusinessOrIndividualPage)), mode))
  }

  def onSubmit(draftId: DraftId, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithGuard(draftId, guardPredicate).async { implicit request =>

      form
        .bindFromRequest()
        .fold(
          formWithErrors => Future.successful(BadRequest(view(draftId, formWithErrors, mode))),
          value =>
            for {
              updatedAnswers <- Future.fromTry(request.userAnswers.set(PurchaserBusinessOrIndividualPage, value))
              _              <- sessionRepository.set(updatedAnswers)
            } yield Redirect(
              navigator
                .nextPage(PurchaserBusinessOrIndividualPage, mode, updatedAnswers, NovaUserType.from(request.affinityGroup, request.enrolments))
            )
        )
    }
}

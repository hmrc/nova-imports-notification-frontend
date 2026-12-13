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

import controllers.actions.*
import controllers.BaseController
import forms.BusinessPrivateFormProvider
import models.requests.DataRequest
import javax.inject.Inject
import models.{Mode, NovaUserType, UserAnswers}
import navigation.Navigator
import pages.sections.initialquestions.{BusinessOrPrivatePage, VehicleFromEuPage}
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import views.html.BusinessPrivateView

import scala.concurrent.{ExecutionContext, Future}

class BusinessPrivateController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: BusinessPrivateFormProvider,
  view: BusinessPrivateView
)(implicit ec: ExecutionContext)
    extends BaseController {

  import BusinessPrivateController.*

  val form: Form[models.BusinessOrPrivateIndividual] = formProvider()

  def onPageLoad(draftId: DraftId, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
      Ok(view(draftId, form.withDefault(request.userAnswers.get(BusinessOrPrivatePage)), mode))
    }

  def onSubmit(draftId: DraftId, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      form
        .bindFromRequest()
        .fold(
          formWithErrors => Future.successful(BadRequest(view(draftId, formWithErrors, mode))),
          value =>
            for {
              updatedAnswers <- Future.fromTry(request.userAnswers.set(BusinessOrPrivatePage, value))
              _              <- sessionRepository.set(updatedAnswers)
            } yield Redirect(
              navigator.nextPage(BusinessOrPrivatePage, mode, updatedAnswers, NovaUserType.from(request.affinityGroup, request.enrolments))
            )
        )
    }
}

object BusinessPrivateController {

  def guardPredicate(request: DataRequest[?]): Boolean =
    request.userContext.userType match {
      case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation =>
        standardUserAnswersComplete(request.userAnswers)
      case NovaUserType.Agent if request.userContext.isAgentWithoutClient =>
        agentWithoutClientAnswersComplete(request.userAnswers)
      case _ => false
    }

  private def standardUserAnswersComplete(answers: UserAnswers): Boolean =
    answers.get(VehicleFromEuPage).contains(true)

  private def agentWithoutClientAnswersComplete(answers: UserAnswers): Boolean =
    answers.get(VehicleFromEuPage).isDefined
}

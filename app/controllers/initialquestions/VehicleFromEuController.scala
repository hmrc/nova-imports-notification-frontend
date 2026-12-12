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

import config.FrontendAppConfig
import controllers.BaseController
import controllers.actions.*
import forms.VehicleFromEuFormProvider
import javax.inject.Inject
import models.requests.DataRequest
import models.{Mode, NovaUserType}
import navigation.Navigator
import pages.sections.initialquestions.VehicleFromEuPage
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import views.html.VehicleFromEuView

import scala.concurrent.{ExecutionContext, Future}

class VehicleFromEuController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: VehicleFromEuFormProvider,
  appConfig: FrontendAppConfig,
  view: VehicleFromEuView
)(implicit ec: ExecutionContext)
    extends BaseController {

  val form = formProvider()

  // Paragraphs 1 and 2 are only shown to private individuals, non-VAT organisations (user types 1 and 2) and deregistered organisations.
  private def showAdditionalGuidance(request: DataRequest[?]): Boolean =
    NovaUserType.from(request.affinityGroup, request.enrolments) match {
      case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation => true
      case _                                                                => request.userContext.isDeregisteredOrganisation
    }

  def onPageLoad(draftId: DraftId, mode: Mode): Action[AnyContent] = actions.authAndGetDraftData(draftId) { implicit request =>
    Ok(
      view(
        draftId,
        form.withDefault(request.userAnswers.get(VehicleFromEuPage)),
        mode,
        appConfig.importingVehiclesIntoTheUKUrl,
        appConfig.euCountriesUrl,
        showAdditionalGuidance(request)
      )
    )
  }

  def onSubmit(draftId: DraftId, mode: Mode): Action[AnyContent] = actions.authAndGetDraftData(draftId).async { implicit request =>

    form
      .bindFromRequest()
      .fold(
        formWithErrors =>
          Future.successful(
            BadRequest(
              view(draftId, formWithErrors, mode, appConfig.importingVehiclesIntoTheUKUrl, appConfig.euCountriesUrl, showAdditionalGuidance(request))
            )
          ),
        value =>
          for {
            updatedAnswers <- Future.fromTry(request.userAnswers.set(VehicleFromEuPage, value))
            _              <- sessionRepository.set(updatedAnswers)
          } yield Redirect(navigator.nextPage(VehicleFromEuPage, mode, updatedAnswers, NovaUserType.from(request.affinityGroup, request.enrolments)))
      )
  }
}

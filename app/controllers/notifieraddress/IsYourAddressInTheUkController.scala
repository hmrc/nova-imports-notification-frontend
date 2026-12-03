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

import controllers.BaseController
import controllers.actions.*
import controllers.routes
import controllers.utils.IsDraftIdDefined
import forms.IsYourAddressInTheUkFormProvider
import models.requests.DataRequest
import models.{AddressJourney, DraftId, Mode}
import pages.NotificationTaskListPage
import pages.sections.initialquestions.VehicleBusinessUsePage
import pages.sections.notifieraddress.IsYourAddressInTheUkPage
import play.api.Logging
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.AddressLookupService
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.IsYourAddressInTheUkView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class IsYourAddressInTheUkController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  actions: Actions,
  formProvider: IsYourAddressInTheUkFormProvider,
  view: IsYourAddressInTheUkView,
  addressLookupService: AddressLookupService
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  val form: Form[Boolean] = formProvider()

  private val guardPredicate: DataRequest[?] => Boolean = request => {
    val answers = request.userAnswers
    request.userContext match {
      case ctx if ctx.isAgent                     => false
      case ctx if ctx.isVatRegisteredOrganisation =>
        answers.get(NotificationTaskListPage).isDefined &&
        answers.get(VehicleBusinessUsePage).contains(false)
      case _ => IsDraftIdDefined(answers)
    }
  }

  def onPageLoad(draftId: DraftId, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
      Ok(view(draftId, form.withDefault(request.userAnswers.get(IsYourAddressInTheUkPage)), mode))
    }

  def onSubmit(draftId: DraftId, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

      form
        .bindFromRequest()
        .fold(
          formWithErrors => Future.successful(BadRequest(view(draftId, formWithErrors, mode))),
          ukMode =>
            for {
              updatedAnswers <- Future.fromTry(request.userAnswers.set(IsYourAddressInTheUkPage, ukMode))
              _              <- sessionRepository.set(updatedAnswers)
              initResult     <- addressLookupService.initJourney(draftId, AddressJourney.Notifier, ukMode)
            } yield initResult match {
              case Right(journeyUrl) =>
                Redirect(journeyUrl)
              case Left(error) =>
                logger.warn(s"Failed to init ALF journey (ukMode=$ukMode): $error")
                Redirect(routes.JourneyRecoveryController.onPageLoad())
            }
        )
    }
}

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

import controllers.{BaseController, routes, vehicledetails}
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import controllers.vehicledetails.AddVehicleByImportEntryController.*
import forms.AdditionalVehicleFormProvider
import models.{DraftId, ImportNumber, NormalMode, UserAnswers, VehicleVinSummary}
import models.requests.DataRequest
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{ImportEntryDatePage, ImportEntryNumberPage, VehicleIdentificationNumberPage}
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import play.twirl.api.Html
import services.{ImportService, VehicleService}
import viewmodels.{PageOf, Pager, VehicleDetailsInset, VehicleVinSummaries}
import views.html.AddVehicleByImportEntryView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class AddVehicleByImportEntryController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  view: AddVehicleByImportEntryView,
  importService: ImportService,
  vehicleService: VehicleService,
  formProvider: AdditionalVehicleFormProvider
)(implicit ec: ExecutionContext)
    extends BaseController {

  val form: Form[Boolean] = formProvider()

  def onPageLoad(draftId: DraftId, importNumber: ImportNumber, page: Int): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(importService, importNumber)) { implicit request =>
      val vehicles = Pager.page(vehicleSummaries(draftId, request.userAnswers, importNumber), page)

      if (vehicles.total > 0 && vehicles.items.isEmpty)
        Redirect(vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(draftId, importNumber, vehicles.totalPages))
      else
        renderPage(draftId, importNumber, form, vehicles, Ok(_))
    }

  def onSubmit(draftId: DraftId, importNumber: ImportNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(importService, importNumber)).async { implicit request =>
      if (vehicleService.limitReached(request.userAnswers)) {
        Future.successful(Redirect(vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(draftId, NormalMode)))
      } else {
        val rows = vehicleSummaries(draftId, request.userAnswers, importNumber)

        if (rows.isEmpty) addVehicleAndContinue(draftId, importNumber)
        else
          form
            .bindFromRequest()
            .fold(
              formWithErrors => Future.successful(renderPage(draftId, importNumber, formWithErrors, Pager.page(rows, 1), BadRequest(_))),
              {
                case true  => addVehicleAndContinue(draftId, importNumber)
                case false => Future.successful(Redirect(vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(draftId, NormalMode)))
              }
            )
      }
    }

  private def addVehicleAndContinue(draftId: DraftId, importNumber: ImportNumber)(implicit request: DataRequest[?]): Future[Result] =
    vehicleService.addForImport(request.userAnswers, importNumber).map { vehicleNumber =>
      Redirect(vehicledetails.routes.DateOfFirstRegistrationKnownController.onPageLoad(draftId, importNumber, vehicleNumber, NormalMode))
    }

  private def renderPage(
    draftId: DraftId,
    importNumber: ImportNumber,
    form: Form[Boolean],
    vehicles: PageOf[VehicleVinSummary],
    status: Html => Result
  )(implicit request: DataRequest[?]): Result =
    request.userAnswers
      .get(ImportEntryNumberPage(importNumber))
      .fold(Redirect(routes.JourneyRecoveryController.onPageLoad()))(importEntryNumber =>
        status(view(draftId, importEntryNumber, importNumber, form, vehicles, vehicleService.limitReached(request.userAnswers)))
      )

  private def vehicleSummaries(draftId: DraftId, answers: UserAnswers, importNumber: ImportNumber)(implicit
    request: DataRequest[?]
  ): List[VehicleVinSummary] =
    VehicleVinSummaries(
      draftId,
      answers,
      vehicleService.inOrder(answers).collect {
        case (vehicleNumber, _) if vehicleService.belongsToImport(answers, vehicleNumber, importNumber) => vehicleNumber
      }
    ).toList
}

object AddVehicleByImportEntryController {

  def guardPredicate(importService: ImportService, importNumber: ImportNumber)(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(false) &&
      request.userAnswers.get(ImportEntryDatePage(importNumber)).isDefined &&
      request.userAnswers.get(ImportEntryNumberPage(importNumber)).isDefined &&
      (request.userContext.isVatRegisteredOrganisation || request.userContext.isAgent) &&
      importService.numberHasValues(request.userAnswers, importNumber)

  // vehicles that have been given a VIN, used by ERR5.0 to pick an import to review
  def vehicleRows(vehicleService: VehicleService, answers: UserAnswers, importNumber: ImportNumber): List[VehicleVinSummary] =
    vehicleService
      .inOrder(answers)
      .toList
      .collect { case (vehicleNumber, _) if vehicleService.belongsToImport(answers, vehicleNumber, importNumber) => vehicleNumber }
      .flatMap { vehicleNumber =>
        for {
          details <- VehicleDetailsInset.details(answers, vehicleNumber)
          vin     <- answers.get(VehicleIdentificationNumberPage(vehicleNumber))
        } yield VehicleVinSummary(vehicleNumber, Some(vin), details.mkString(" "))
      }
}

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

import config.FrontendAppConfig
import controllers.BaseController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import controllers.vehicledetails.VehiclesBoughtFromSupplierController.*
import forms.AdditionalVehicleFormProvider
import models.requests.DataRequest
import models.{DraftId, NormalMode, SupplierNumber, UserAnswers, VehicleVinSummary}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.VehicleIdentificationNumberPage
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import play.twirl.api.Html
import services.{SupplierService, VehicleService}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import viewmodels.{Pager, VehicleDetailsInset, VehicleVinSummaries}
import views.html.VehiclesBoughtFromSupplierView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class VehiclesBoughtFromSupplierController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  view: VehiclesBoughtFromSupplierView,
  supplierService: SupplierService,
  vehicleService: VehicleService,
  appConfig: FrontendAppConfig,
  formProvider: AdditionalVehicleFormProvider
)(implicit ec: ExecutionContext)
    extends BaseController {

  val form: Form[Boolean] = formProvider()

  def onPageLoad(draftId: DraftId, supplierNumber: SupplierNumber, page: Int): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, supplierNumber)).async { implicit request =>
      val vehicles = Pager.page(vehicleSummaries(draftId, supplierNumber), page)

      if (vehicles.total > 0 && vehicles.items.isEmpty)
        Future.successful(Redirect(routes.VehiclesBoughtFromSupplierController.onPageLoad(draftId, supplierNumber, vehicles.totalPages)))
      else
        renderPage(draftId, supplierNumber, form, page).map(Ok(_))
    }

  def onSubmit(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] = {
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, supplierNumber)).async { implicit request =>

      if (vehicleService.limitReached(request.userAnswers)) {
        Future.successful(Redirect(routes.AddVehicleDetailsController.onPageLoad(draftId)))
      } else if (vehicleSummaries(draftId, supplierNumber).isEmpty) {
        // AVD2 Add Vehicle pressed
        vehicleService.addForSupplier(request.userAnswers, supplierNumber).flatMap { vehicleNumber =>
          Future.successful(Redirect(routes.VehicleDatesController.onPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode)))
        }
      } else {
        form
          .bindFromRequest()
          .fold(
            formWithErrors => renderPage(draftId, supplierNumber, formWithErrors, 1).map(BadRequest(_)),
            addAnotherVehicleAns =>
              if (addAnotherVehicleAns) {
                // AVD12 Yes answered
                vehicleService.addForSupplier(request.userAnswers, supplierNumber).map { vehicleNumber =>
                  Redirect(routes.VehicleDatesController.onPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode))
                }
              } else {
                // AVD12 No answered
                Future.successful(Redirect(routes.AddVehicleDetailsController.onPageLoad(draftId)))
              }
          )
      }
    }
  }

  private def getVehicleNumbersForSupplier(supplierNumber: SupplierNumber)(implicit request: DataRequest[?]) = {
    // only gets vehicles from this supplier
    vehicleService.inOrder(request.userAnswers).collect {
      case (vehicleNumber, _) if vehicleService.belongsToSupplier(request.userAnswers, vehicleNumber, supplierNumber) => vehicleNumber
    }
  }

  private def vehicleSummaries(draftId: DraftId, supplierNumber: SupplierNumber)(implicit request: DataRequest[?]) =
    VehicleVinSummaries(draftId, request.userAnswers, getVehicleNumbersForSupplier(supplierNumber))

  private def renderPage(draftId: DraftId, supplierNumber: SupplierNumber, formWithErrors: Form[Boolean], page: Int)(implicit
    request: DataRequest[?]
  ): Future[Html] = {
    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

    supplierService.supplierName(request.userAnswers, request.userContext, supplierNumber).map { name =>
      view(
        draftId,
        formWithErrors,
        Pager.page(vehicleSummaries(draftId, supplierNumber), page),
        pageNumber => routes.VehiclesBoughtFromSupplierController.onPageLoad(draftId, supplierNumber, pageNumber).url,
        name,
        supplierNumber,
        appConfig.personalTransportUnitUrl,
        vehicleService.limitReached(request.userAnswers)
      )
    }
  }

}

object VehiclesBoughtFromSupplierController {

  // The supplier number in the URL must be one of the suppliers the user has in session
  def guardPredicate(supplierService: SupplierService, supplierNumber: SupplierNumber)(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(true) &&
      supplierService.numberHasValues(request.userAnswers, supplierNumber)

  // vehicles that have been given a VIN, used by ERR5.0 to pick a supplier to review
  def vehicleRows(vehicleService: VehicleService, answers: UserAnswers, supplierNumber: SupplierNumber): List[VehicleVinSummary] =
    vehicleService
      .inOrder(answers)
      .toList
      .collect { case (vehicleNumber, _) if vehicleService.belongsToSupplier(answers, vehicleNumber, supplierNumber) => vehicleNumber }
      .flatMap { vehicleNumber =>
        for {
          details <- VehicleDetailsInset.details(answers, vehicleNumber)
          vin     <- answers.get(VehicleIdentificationNumberPage(vehicleNumber))
        } yield VehicleVinSummary(vehicleNumber, Some(vin), details.mkString(" "))
      }
}

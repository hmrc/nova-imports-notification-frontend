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

package navigation

import controllers.vehicledetails.routes
import models.{AddVehicleType, CheckMode, DraftId, ImportNumber, NormalMode, SupplierNumber, UserAnswers, VehicleDates, VehicleNumber}
import pages.sections.vehicledetails.*
import play.api.mvc.Call

object ConfirmVehicleDetailsJourney {

  def supplierFirstUnanswered(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber): Option[Call] = {
    val dates = answers.get(VehicleDatesPage(supplierNumber, vehicleNumber)).getOrElse(Set.empty)

    val firstRegistration = dates.contains(VehicleDates.FirstRegistration)
    val madeAvailable     = dates.contains(VehicleDates.MadeAvailable)
    val invoiceDate       = dates.contains(VehicleDates.PurchaseInvoiceDate)

    val questions: Seq[(Boolean, Boolean, Call)] = Seq(
      (
        true,
        dates.nonEmpty && !dates.contains(VehicleDates.NoDates),
        routes.VehicleDatesController.onPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        firstRegistration,
        answers.get(DateOfFirstRegistrationPage(vehicleNumber)).isDefined,
        routes.DateOfFirstRegistrationController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        firstRegistration,
        answers.get(CountryOfFirstRegistrationPage(vehicleNumber)).isDefined,
        routes.CountryOfFirstRegistrationController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        madeAvailable,
        answers.get(DateOfAvailabilityPage(supplierNumber, vehicleNumber)).isDefined,
        routes.DateOfAvailabilityController.onPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        invoiceDate,
        answers.get(PurchaseInvoiceDatePage(supplierNumber, vehicleNumber)).isDefined,
        routes.PurchaseInvoiceDateController.onPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        invoiceDate,
        answers.get(PurchaseInvoiceNumberPage(supplierNumber, vehicleNumber)).isDefined,
        routes.PurchaseInvoiceNumberController.onPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        !invoiceDate,
        answers.get(NoPurchaseInvoiceReasonPage(supplierNumber, vehicleNumber)).isDefined,
        routes.NoPurchaseInvoiceReasonController.onPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        true,
        answers.get(TotalAmountPaidPage(vehicleNumber)).isDefined,
        routes.TotalAmountPaidController.onPageLoadSupplier(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        true,
        answers.get(PaymentCurrencyPage(vehicleNumber)).isDefined,
        routes.PaymentCurrencyController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      ),
      (
        true,
        answers.get(AddVehicleTypePage(vehicleNumber)).isDefined,
        routes.AddVehicleTypeController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode)
      )
    )

    questions.collectFirst { case (required, answered, call) if required && !answered => call }
  }

  def importFirstUnanswered(draftId: DraftId, answers: UserAnswers, importNumber: ImportNumber, vehicleNumber: VehicleNumber): Option[Call] = {
    val dateOfFirstRegistrationKnown = answers.get(DateOfFirstRegistrationKnownPage(vehicleNumber))

    val questions: Seq[(Boolean, Boolean, Call)] = Seq(
      (
        true,
        dateOfFirstRegistrationKnown.isDefined,
        routes.DateOfFirstRegistrationKnownController.onPageLoad(draftId, importNumber, vehicleNumber, CheckMode)
      ),
      (
        dateOfFirstRegistrationKnown.contains(true),
        answers.get(DateOfFirstRegistrationPage(vehicleNumber)).isDefined,
        routes.DateOfFirstRegistrationController.importOnPageLoad(draftId, importNumber, vehicleNumber, CheckMode)
      ),
      (
        dateOfFirstRegistrationKnown.contains(true),
        answers.get(CountryOfFirstRegistrationPage(vehicleNumber)).isDefined,
        routes.CountryOfFirstRegistrationController.importOnPageLoad(draftId, importNumber, vehicleNumber, CheckMode)
      ),
      (
        true,
        answers.get(AddVehicleTypePage(vehicleNumber)).isDefined,
        routes.AddVehicleTypeController.importOnPageLoad(draftId, importNumber, vehicleNumber, CheckMode)
      )
    )

    questions.collectFirst { case (required, answered, call) if required && !answered => call }
  }

  def checkModeRoute(draftId: DraftId, answers: UserAnswers, vehicleNumber: VehicleNumber): Call =
    (answers.vehicleSupplierNumber(vehicleNumber), answers.vehicleImportNumber(vehicleNumber)) match {
      case (Some(supplierNumber), _) =>
        supplierFirstUnanswered(draftId, answers, supplierNumber, vehicleNumber)
          .getOrElse(routes.ConfirmVehicleDetailsController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber))
      case (None, Some(importNumber)) =>
        importFirstUnanswered(draftId, answers, importNumber, vehicleNumber)
          .getOrElse(routes.ConfirmVehicleDetailsController.importOnPageLoad(draftId, importNumber, vehicleNumber))
      case _ =>
        controllers.routes.JourneyRecoveryController.onPageLoad()
    }

  def confirmedRoute(draftId: DraftId, answers: UserAnswers, vehicleNumber: VehicleNumber): Call =
    (
      answers.get(AddVehicleTypePage(vehicleNumber)),
      answers.vehicleSupplierNumber(vehicleNumber),
      answers.vehicleImportNumber(vehicleNumber)
    ) match {
      case (Some(AddVehicleType.Car), Some(supplierNumber), _) =>
        routes.AddVehicleDetailsCarController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.Car), None, Some(importNumber)) =>
        routes.AddVehicleDetailsCarController.importOnPageLoad(draftId, importNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.Lcv), Some(supplierNumber), _) =>
        routes.AddVehicleDetailsLightCommercialController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.Lcv), None, Some(importNumber)) =>
        routes.AddVehicleDetailsLightCommercialController.importOnPageLoad(draftId, importNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.Hcv), Some(supplierNumber), _) =>
        routes.AddVehicleDetailsHeavyCommercialController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.Hcv), None, Some(importNumber)) =>
        routes.AddVehicleDetailsHeavyCommercialController.importOnPageLoad(draftId, importNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.AgriculturalTractor), Some(supplierNumber), _) =>
        routes.AddVehicleDetailsAgriculturalTractorController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.AgriculturalTractor), None, Some(importNumber)) =>
        routes.AddVehicleDetailsAgriculturalTractorController.importOnPageLoad(draftId, importNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.Motorcycle), Some(supplierNumber), _) =>
        routes.AddVehicleDetailsMotorcycleController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.Motorcycle), None, Some(importNumber)) =>
        routes.AddVehicleDetailsMotorcycleController.importOnPageLoad(draftId, importNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.MotorCaravan), Some(supplierNumber), _) =>
        routes.AddVehicleDetailsMotorCaravanController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.MotorCaravan), None, Some(importNumber)) =>
        routes.AddVehicleDetailsMotorCaravanController.importOnPageLoad(draftId, importNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.ContractorsPlant), Some(supplierNumber), _) =>
        routes.AddVehicleDetailsContractorsPlantController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, NormalMode)
      case (Some(AddVehicleType.ContractorsPlant), None, Some(importNumber)) =>
        routes.AddVehicleDetailsContractorsPlantController.importOnPageLoad(draftId, importNumber, vehicleNumber, NormalMode)
      case _ => controllers.routes.JourneyRecoveryController.onPageLoad()
    }
}

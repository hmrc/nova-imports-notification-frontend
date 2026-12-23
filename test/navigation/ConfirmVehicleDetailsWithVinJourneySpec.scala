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

import base.SpecBase
import controllers.vehicledetails
import models.{AddVehicleDetailsCar, AddVehicleType, CheckMode, ImportNumber, NumberOfVehicles, OneMultiVehicle, SupplierNumber, UserAnswers, VehicleDates, VehicleNumber}
import pages.sections.vehicledetails.*
import play.api.libs.json.Json
import queries.AllVehiclesQuery

import java.time.LocalDate

class ConfirmVehicleDetailsWithVinJourneySpec extends SpecBase {

  private val supplierNumber = SupplierNumber(1)
  private val importNumber   = ImportNumber(1)
  private val vehicleNumber  = VehicleNumber(1)

  private val supplierVehicle: UserAnswers = emptyUserAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
  private val importVehicle: UserAnswers   = emptyUserAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))

  private val supplierEditMode = supplierVehicle.unsafeSet(ConfirmVehicleDetailsWithVinPage(vehicleNumber), true)
  private val importEditMode   = importVehicle.unsafeSet(ConfirmVehicleDetailsWithVinPage(vehicleNumber), true)

  private val carDetails = AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "Body type")

  private val supplierEditModeWithAllVehicleDetails: UserAnswers = supplierEditMode
    .unsafeSet(VehicleDatesPage(supplierNumber, vehicleNumber), Set(VehicleDates.PurchaseInvoiceDate))
    .unsafeSet(PurchaseInvoiceDatePage(supplierNumber, vehicleNumber), LocalDate.of(2026, 3, 20))
    .unsafeSet(PurchaseInvoiceNumberPage(supplierNumber, vehicleNumber), "INV-001")
    .unsafeSet(TotalAmountPaidPage(vehicleNumber), "45000")
    .unsafeSet(PaymentCurrencyPage(vehicleNumber), "BGN")
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)
    .unsafeSet(AddVehicleDetailsCarPage(vehicleNumber), carDetails)

  private val importEditModeWithAllVehicleDetails: UserAnswers = importEditMode
    .unsafeSet(DateOfFirstRegistrationKnownPage(vehicleNumber), false)
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)
    .unsafeSet(AddVehicleDetailsCarPage(vehicleNumber), carDetails)

  private val supplierConfirmWithVin =
    vehicledetails.routes.ConfirmVehicleDetailsWithVinController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, changed = true)
  private val importConfirmWithVin =
    vehicledetails.routes.ConfirmVehicleDetailsWithVinController.importOnPageLoad(testDraftId, importNumber, vehicleNumber, changed = true)

  "editModeRoute" - {

    "must go from VehicleDatesPage AVD3.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditModeWithAllVehicleDetails,
        VehicleDatesPage(supplierNumber, vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from VehicleDatesPage AVD3.0 to AVD5.1 when the date of first registration has not been answered for a supplier vehicle" in {
      val answers = supplierEditModeWithAllVehicleDetails
        .unsafeSet(VehicleDatesPage(supplierNumber, vehicleNumber), Set(VehicleDates.PurchaseInvoiceDate, VehicleDates.FirstRegistration))

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, VehicleDatesPage(supplierNumber, vehicleNumber)) mustBe
        Some(vehicledetails.routes.DateOfFirstRegistrationController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, CheckMode))
    }

    "must not go to C-AVD4.0 from VehicleDatesPage AVD3.0 when no dates is selected for a supplier vehicle" in {
      val answers = supplierEditModeWithAllVehicleDetails.unsafeSet(VehicleDatesPage(supplierNumber, vehicleNumber), Set(VehicleDates.NoDates))

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, VehicleDatesPage(supplierNumber, vehicleNumber)) mustBe None
    }

    "must go from PurchaseInvoiceDatePage AVD4.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditModeWithAllVehicleDetails,
        PurchaseInvoiceDatePage(supplierNumber, vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from PurchaseInvoiceNumberPage AVD4.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditModeWithAllVehicleDetails,
        PurchaseInvoiceNumberPage(supplierNumber, vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from DateOfAvailabilityPage AVD5.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditModeWithAllVehicleDetails,
        DateOfAvailabilityPage(supplierNumber, vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from DateOfFirstRegistrationPage AVD5.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditModeWithAllVehicleDetails,
        DateOfFirstRegistrationPage(vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from DateOfFirstRegistrationPage AVD5.1 to AVD5.2 when the country of first registration has not been answered for a supplier vehicle" in {
      val answers = supplierEditModeWithAllVehicleDetails
        .unsafeSet(VehicleDatesPage(supplierNumber, vehicleNumber), Set(VehicleDates.PurchaseInvoiceDate, VehicleDates.FirstRegistration))
        .unsafeSet(DateOfFirstRegistrationPage(vehicleNumber), LocalDate.of(2026, 3, 1))

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, DateOfFirstRegistrationPage(vehicleNumber)) mustBe
        Some(vehicledetails.routes.CountryOfFirstRegistrationController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, CheckMode))
    }

    "must go from DateOfFirstRegistrationPage AVD5.1 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        importEditModeWithAllVehicleDetails,
        DateOfFirstRegistrationPage(vehicleNumber)
      ) mustBe
        Some(importConfirmWithVin)
    }

    "must go from CountryOfFirstRegistrationPage AVD5.2 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditModeWithAllVehicleDetails,
        CountryOfFirstRegistrationPage(vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from CountryOfFirstRegistrationPage AVD5.2 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        importEditModeWithAllVehicleDetails,
        CountryOfFirstRegistrationPage(vehicleNumber)
      ) mustBe
        Some(importConfirmWithVin)
    }

    "must go from NoPurchaseInvoiceReasonPage AVD6.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditModeWithAllVehicleDetails,
        NoPurchaseInvoiceReasonPage(supplierNumber, vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from TotalAmountPaidPage AVD7.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditModeWithAllVehicleDetails, TotalAmountPaidPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from TotalAmountPaidPage AVD7.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, TotalAmountPaidPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from PaymentCurrencyPage AVD7.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditModeWithAllVehicleDetails, PaymentCurrencyPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from PaymentCurrencyPage AVD7.1 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, PaymentCurrencyPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from AddVehicleTypePage AVD8.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditModeWithAllVehicleDetails, AddVehicleTypePage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from AddVehicleTypePage AVD8.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditModeWithAllVehicleDetails, AddVehicleTypePage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from AddVehicleTypePage AVD8.0 to AVD8.2 when light commercial is selected and its details have not been answered for a supplier vehicle" in {
      val answers = supplierEditModeWithAllVehicleDetails.unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Lcv)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, AddVehicleTypePage(vehicleNumber)) mustBe
        Some(
          vehicledetails.routes.AddVehicleDetailsLightCommercialController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, CheckMode)
        )
    }

    "must go from AddVehicleTypePage AVD8.0 to AVD8.2 when light commercial is selected and its details have not been answered for an import vehicle" in {
      val answers = importEditModeWithAllVehicleDetails.unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Lcv)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, AddVehicleTypePage(vehicleNumber)) mustBe
        Some(vehicledetails.routes.AddVehicleDetailsLightCommercialController.importOnPageLoad(testDraftId, importNumber, vehicleNumber, CheckMode))
    }

    "must go from AddVehicleDetailsCarPage AVD8.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, AddVehicleDetailsCarPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from AddVehicleDetailsCarPage AVD8.1 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, AddVehicleDetailsCarPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        importEditModeWithAllVehicleDetails,
        DateOfFirstRegistrationKnownPage(vehicleNumber)
      ) mustBe
        Some(importConfirmWithVin)
    }

    "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to AVD5.1 when Yes is selected for an import vehicle" in {
      val answers = importEditModeWithAllVehicleDetails.unsafeSet(DateOfFirstRegistrationKnownPage(vehicleNumber), true)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, DateOfFirstRegistrationKnownPage(vehicleNumber)) mustBe
        Some(vehicledetails.routes.DateOfFirstRegistrationController.importOnPageLoad(testDraftId, importNumber, vehicleNumber, CheckMode))
    }

    "must go from NotificationReferencePage AVD9.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, NotificationReferencePage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from NotificationReferencePage AVD9.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, NotificationReferencePage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from NumberOfVehiclesPage AVD10.0 to AMV1.0 when more than one vehicle is selected for a supplier vehicle" in {
      val answers = supplierEditMode.unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.More, Some(5)))

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, NumberOfVehiclesPage(vehicleNumber)) mustBe
        Some(vehicledetails.routes.VehicleIdentificationNumbersController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber))
    }

    "must go from NumberOfVehiclesPage AVD10.0 to AMV1.0 when more than one vehicle is selected for an import vehicle" in {
      val answers = importEditMode.unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.More, Some(5)))

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, NumberOfVehiclesPage(vehicleNumber)) mustBe
        Some(vehicledetails.routes.VehicleIdentificationNumbersController.importOnPageLoad(testDraftId, importNumber, vehicleNumber))
    }

    "must go from NumberOfVehiclesPage AVD10.0 to AVD10.2 when one vehicle is selected and AVD10.2 has not been answered for a supplier vehicle" in {
      val answers = supplierEditMode.unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.One, None))

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, NumberOfVehiclesPage(vehicleNumber)) mustBe
        Some(vehicledetails.routes.VehicleRegistrationNumberKnownController.onPageLoad(testDraftId, supplierNumber, vehicleNumber, CheckMode))
    }

    "must go from NumberOfVehiclesPage AVD10.0 to C-AVD4.0 when one vehicle is selected and AVD10.2 has been answered for a supplier vehicle" in {
      val answers = supplierEditMode
        .unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.One, None))
        .unsafeSet(VehicleRegistrationNumberKnownPage(vehicleNumber), false)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, NumberOfVehiclesPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from NumberOfVehiclesPage AVD10.0 to C-AVD4.0 when one vehicle is selected for an import vehicle" in {
      val answers = importEditMode.unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.One, None))

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, NumberOfVehiclesPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from VehicleIdentificationNumberPage AVD10.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, VehicleIdentificationNumberPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from VehicleIdentificationNumberPage AVD10.1 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, VehicleIdentificationNumberPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from VehicleRegistrationNumberKnownPage AVD10.2 to C-AVD4.0 when No is selected for a supplier vehicle" in {
      val answers = supplierEditMode.unsafeSet(VehicleRegistrationNumberKnownPage(vehicleNumber), false)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, VehicleRegistrationNumberKnownPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must not go to C-AVD4.0 from VehicleRegistrationNumberKnownPage AVD10.2 when Yes is selected for a supplier vehicle" in {
      val answers = supplierEditMode.unsafeSet(VehicleRegistrationNumberKnownPage(vehicleNumber), true)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, VehicleRegistrationNumberKnownPage(vehicleNumber)) mustBe None
    }

    "must go from VehicleRegistrationNumberPage AVD10.2a to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, VehicleRegistrationNumberPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from DateOfArrivalPage AVD10.3 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, DateOfArrivalPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from DateOfArrivalPage AVD10.3 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, DateOfArrivalPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from CommodityCodePage AVD10.4 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, CommodityCodePage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from MileagePage AVD10.5 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, MileagePage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from MileagePage AVD10.5 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, MileagePage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from LeftOrRightHandDrivePage AVD10.6 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, LeftOrRightHandDrivePage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from LeftOrRightHandDrivePage AVD10.6 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, LeftOrRightHandDrivePage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from TotalValueOfOptionsPage AVD10.7 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, TotalValueOfOptionsPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from CouldNotClaimVatPage AVD10.8 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, CouldNotClaimVatPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from VatMarginSchemePage AVD10.9 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, VatMarginSchemePage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from VatReliefPage AVD11.0 to C-AVD4.0 when No is selected for a supplier vehicle" in {
      val answers = supplierEditMode.unsafeSet(VatReliefPage(vehicleNumber), false)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, VatReliefPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from VatReliefPage AVD11.0 to C-AVD4.0 when No is selected for an import vehicle" in {
      val answers = importEditMode.unsafeSet(VatReliefPage(vehicleNumber), false)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, VatReliefPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must not go to C-AVD4.0 from VatReliefPage AVD11.0 when Yes is selected for a supplier vehicle" in {
      val answers = supplierEditMode.unsafeSet(VatReliefPage(vehicleNumber), true)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, VatReliefPage(vehicleNumber)) mustBe None
    }

    "must go from VatReliefReasonPage AVD11.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, VatReliefReasonPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from VatReliefReasonPage AVD11.1 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, VatReliefReasonPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must not go to C-AVD4.0 from MileagePage AVD10.5 for vehicle 1 when edit mode is on for vehicle 2 only" in {
      val answers = supplierVehicle.unsafeSet(ConfirmVehicleDetailsWithVinPage(VehicleNumber(2)), true)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, MileagePage(vehicleNumber)) mustBe None
    }

    "must not go to C-AVD4.0 from MileagePage AVD10.5 when the vehicle has no supplier or import" in {
      val answers = emptyUserAnswers.unsafeSet(ConfirmVehicleDetailsWithVinPage(vehicleNumber), true)

      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, answers, MileagePage(vehicleNumber)) mustBe None
    }
  }
}

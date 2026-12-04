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
import models.{ImportNumber, SupplierNumber, UserAnswers, VehicleNumber}
import pages.sections.vehicledetails.*
import play.api.libs.json.Json
import queries.AllVehiclesQuery

class ConfirmVehicleDetailsWithVinJourneySpec extends SpecBase {

  private val supplierNumber = SupplierNumber(1)
  private val importNumber   = ImportNumber(1)
  private val vehicleNumber  = VehicleNumber(1)

  private val supplierVehicle: UserAnswers = emptyUserAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
  private val importVehicle: UserAnswers   = emptyUserAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))

  private val supplierEditMode = supplierVehicle.unsafeSet(ConfirmVehicleDetailsWithVinPage(vehicleNumber), true)
  private val importEditMode   = importVehicle.unsafeSet(ConfirmVehicleDetailsWithVinPage(vehicleNumber), true)

  private val supplierConfirmWithVin =
    vehicledetails.routes.ConfirmVehicleDetailsWithVinController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber)
  private val importConfirmWithVin =
    vehicledetails.routes.ConfirmVehicleDetailsWithVinController.importOnPageLoad(testDraftId, importNumber, vehicleNumber)

  "editModeRoute" - {

    "must go from VehicleDatesPage AVD3.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, VehicleDatesPage(supplierNumber, vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from PurchaseInvoiceDatePage AVD4.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, PurchaseInvoiceDatePage(supplierNumber, vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from PurchaseInvoiceNumberPage AVD4.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditMode,
        PurchaseInvoiceNumberPage(supplierNumber, vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from DateOfAvailabilityPage AVD5.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, DateOfAvailabilityPage(supplierNumber, vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from DateOfFirstRegistrationPage AVD5.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, DateOfFirstRegistrationPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from DateOfFirstRegistrationPage AVD5.1 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, DateOfFirstRegistrationPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from CountryOfFirstRegistrationPage AVD5.2 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, CountryOfFirstRegistrationPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from CountryOfFirstRegistrationPage AVD5.2 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, CountryOfFirstRegistrationPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from NoPurchaseInvoiceReasonPage AVD6.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(
        testDraftId,
        supplierEditMode,
        NoPurchaseInvoiceReasonPage(supplierNumber, vehicleNumber)
      ) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from TotalAmountPaidPage AVD7.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, TotalAmountPaidPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from TotalAmountPaidPage AVD7.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, TotalAmountPaidPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from PaymentCurrencyPage AVD7.1 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, PaymentCurrencyPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from PaymentCurrencyPage AVD7.1 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, PaymentCurrencyPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from AddVehicleTypePage AVD8.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, AddVehicleTypePage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from AddVehicleTypePage AVD8.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, AddVehicleTypePage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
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
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, DateOfFirstRegistrationKnownPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from NotificationReferencePage AVD9.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, NotificationReferencePage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from NotificationReferencePage AVD9.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, NotificationReferencePage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
    }

    "must go from NumberOfVehiclesPage AVD10.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, NumberOfVehiclesPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from NumberOfVehiclesPage AVD10.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, NumberOfVehiclesPage(vehicleNumber)) mustBe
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

    "must go from VehicleRegistrationNumberKnownPage AVD10.2 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, VehicleRegistrationNumberKnownPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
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

    "must go from VatReliefPage AVD11.0 to C-AVD4.0 for a supplier vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, supplierEditMode, VatReliefPage(vehicleNumber)) mustBe
        Some(supplierConfirmWithVin)
    }

    "must go from VatReliefPage AVD11.0 to C-AVD4.0 for an import vehicle" in {
      ConfirmVehicleDetailsWithVinJourney.editModeRoute(testDraftId, importEditMode, VatReliefPage(vehicleNumber)) mustBe
        Some(importConfirmWithVin)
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

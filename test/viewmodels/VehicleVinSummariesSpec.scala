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

package viewmodels

import base.SpecBase
import controllers.vehicledetails.routes
import models.*
import pages.sections.vehicledetails.*
import play.api.i18n.Messages
import play.api.libs.json.Json
import play.api.test.Helpers.stubMessages
import queries.AllVehiclesQuery

class VehicleVinSummariesSpec extends SpecBase {

  implicit val msgs: Messages = stubMessages()

  private val v        = VehicleNumber(1)
  private val supplier = SupplierNumber(1)
  private val car      = AddVehicleDetailsCar("Ford", "Focus", "1.0 EcoBoost", "Titanium", "Hatchback")

  private val supplierVehicle: UserAnswers =
    emptyUserAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))

  private val importVehicle: UserAnswers =
    emptyUserAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))

  "VehicleVinSummaries" - {

    "must list a vehicle with a VIN with its description and no continue link" in {
      val answers = supplierVehicle
        .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Car)
        .unsafeSet(AddVehicleDetailsCarPage(v), car)
        .unsafeSet(VehicleIdentificationNumberPage(v), "1ABCD2E03FG456789")

      VehicleVinSummaries(testDraftId, answers, Seq(v)) mustEqual
        Seq(VehicleVinSummary(v, Some("1ABCD2E03FG456789"), "Ford Focus 1.0 EcoBoost Titanium Hatchback"))
    }

    "must still list a vehicle with a VIN when its details are missing, described by its type" in {
      val answers = supplierVehicle
        .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Motorcycle)
        .unsafeSet(VehicleIdentificationNumberPage(v), "1ABCD2E03FG456789")

      VehicleVinSummaries(testDraftId, answers, Seq(v)) mustEqual
        Seq(VehicleVinSummary(v, Some("1ABCD2E03FG456789"), msgs("addVehicleType.radio.motorcycle")))
    }

    "must continue a supplier vehicle with details but no VIN from C-AVD2.0" in {
      val answers = supplierVehicle
        .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Car)
        .unsafeSet(AddVehicleDetailsCarPage(v), car)

      VehicleVinSummaries(testDraftId, answers, Seq(v)) mustEqual Seq(
        VehicleVinSummary(
          v,
          None,
          "Ford Focus 1.0 EcoBoost Titanium Hatchback",
          Some(routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, supplier, v))
        )
      )
    }

    "must continue an import vehicle with details but no VIN from C-AVD2.0" in {
      val answers = importVehicle
        .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Car)
        .unsafeSet(AddVehicleDetailsCarPage(v), car)

      VehicleVinSummaries(testDraftId, answers, Seq(v)).map(_.continueTo) mustEqual
        Seq(Some(routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), v)))
    }

    "must describe a vehicle with only its type by the type and continue it from C-AVD1.0" in {
      val answers = importVehicle
        .unsafeSet(DateOfFirstRegistrationKnownPage(v), false)
        .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Car)

      VehicleVinSummaries(testDraftId, answers, Seq(v)) mustEqual Seq(
        VehicleVinSummary(
          v,
          None,
          msgs("addVehicleType.radio.car"),
          Some(routes.ConfirmVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), v))
        )
      )
    }

    "must continue a vehicle without a type from its first unanswered question" in {
      val answers = supplierVehicle.unsafeSet(VehicleDatesPage(supplier, v), Set[VehicleDates](VehicleDates.FirstRegistration))

      VehicleVinSummaries(testDraftId, answers, Seq(v)) mustEqual Seq(
        VehicleVinSummary(
          v,
          None,
          "",
          Some(routes.DateOfFirstRegistrationController.supplierOnPageLoad(testDraftId, supplier, v, CheckMode))
        )
      )
    }
  }

}

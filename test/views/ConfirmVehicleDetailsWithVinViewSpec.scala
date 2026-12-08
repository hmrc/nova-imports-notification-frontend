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

package views

import base.SpecBase
import models.*
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import pages.sections.vehicledetails.{AddVehicleDetailsCarPage, AddVehicleTypePage, MileagePage, NumberOfVehiclesPage}
import play.api.Application
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import viewmodels.checkAnswers.{ConfirmAdditionalVehicleDetailsHelper, ConfirmVehicleDetailsHelper, ConfirmVehicleTypeDetailsHelper}
import views.html.ConfirmVehicleDetailsWithVinView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

class ConfirmVehicleDetailsWithVinViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val supplierNumber = SupplierNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  val vin    = "1ABCD2E03FG456789"
  val submit = controllers.vehicledetails.routes.ConfirmVehicleDetailsWithVinController.supplierOnSubmit(testDraftId, supplierNumber, vehicleNumber)

  val answers: UserAnswers = emptyUserAnswers
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)
    .unsafeSet(AddVehicleDetailsCarPage(vehicleNumber), AddVehicleDetailsCar("Make", "Model", "2.0", "GTi", "Hatchback"))
    .unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.One, None))
    .unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.MILES, "25000"))

  val vehicleDetails =
    ConfirmVehicleDetailsHelper.supplierSummaryList(testDraftId, answers, supplierNumber, vehicleNumber, Seq.empty, Seq.empty)
  val vehicleTypeDetails =
    ConfirmVehicleTypeDetailsHelper.supplierSummaryList(testDraftId, answers, supplierNumber, vehicleNumber)
  val additionalVehicleDetails =
    ConfirmAdditionalVehicleDetailsHelper.supplierSummaryList(testDraftId, answers, supplierNumber, vehicleNumber, Seq.empty)

  val view: ConfirmVehicleDetailsWithVinView = app.injector.instanceOf[ConfirmVehicleDetailsWithVinView]

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  "ConfirmVehicleDetailsWithVinView" - {

    "must render the correct page title" in {
      val html: String = view(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit)(request, msgs).toString

      html must include(msgs("confirmVehicleDetailsWithVin.title"))
    }

    "must render the caption" in {
      val html: String = view(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit)(request, msgs).toString

      html must include(msgs("confirmVehicleDetailsWithVin.caption"))
      html must include("govuk-caption-l")
    }

    "must render the heading with the VIN" in {
      val html: String = view(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit)(request, msgs).toString

      html must include(msgs("confirmVehicleDetailsWithVin.heading", vin))
    }

    "must render the Vehicle details, Vehicle type details and Additional vehicle details headings" in {
      val html: String = view(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit)(request, msgs).toString

      html must include(s"""<h2 class="govuk-heading-m">${msgs("confirmVehicleDetailsWithVin.vehicleDetails.heading")}</h2>""")
      html must include(s"""<h2 class="govuk-heading-m">${msgs("confirmVehicleDetailsWithVin.vehicleTypeDetails.heading")}</h2>""")
      html must include(s"""<h2 class="govuk-heading-m">${msgs("confirmVehicleDetailsWithVin.additionalVehicleDetails.heading")}</h2>""")
    }

    "must render the vehicle type, body type and mileage answers" in {
      val html: String = view(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit)(request, msgs).toString

      html must include(msgs("addVehicleType.radio.car"))
      html must include("Hatchback")
      html must include("25000")
    }

    "must render the confirm details button" in {
      val html: String = view(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit)(request, msgs).toString

      html must include(msgs("site.confirmDetails"))
    }

    "must post to C-AVD4.0 onSubmit for supplier 1 vehicle 1" in {
      val html: String = view(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit)(request, msgs).toString

      html must include(s"""action="${submit.url}"""")
    }

    "must render the same content via the render method" in {
      val html: String = view.render(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit, request, msgs).toString

      html must include(msgs("confirmVehicleDetailsWithVin.heading", vin))
    }

    "must render the same content via the f method" in {
      val html: String = view.f(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submit)(request, msgs).toString

      html must include(msgs("confirmVehicleDetailsWithVin.heading", vin))
    }

    "must return itself via the ref method" in {
      view.ref mustBe view
    }
  }
}

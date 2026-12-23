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
import controllers.vehicledetails
import models.{AddVehicleDetailsHeavyCommercial, AddVehicleType, ImportNumber, SupplierNumber, UserAnswers, VehicleNumber}
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import pages.DraftIdPage
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{AddVehicleDetailsHeavyCommercialPage, AddVehicleTypePage}
import play.api.Application
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import viewmodels.VehicleDetailsInset
import views.html.UploadSpreadsheetErrorRejectedView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

class UploadSpreadsheetErrorRejectedViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: UploadSpreadsheetErrorRejectedView = app.injector.instanceOf[UploadSpreadsheetErrorRejectedView]

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  private val answersWithVehicleDetails: UserAnswers =
    emptyUserAnswers
      .unsafeSet(DraftIdPage, testDraftId)
      .unsafeSet(VehicleFromEuPage, true)
      .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Hcv)
      .unsafeSet(AddVehicleDetailsHeavyCommercialPage(vehicleNumber), AddVehicleDetailsHeavyCommercial("Make", "Model", "HcvType", "CabType"))

  lazy val spreadsheetODShtml: String =
    view(testDraftId, true, vehicledetails.routes.UploadVehicleSpreadsheetController.onPageLoad(testDraftId, restart = true), None).toString
  lazy val vinCSVhtml: String = view(
    testDraftId,
    false,
    vehicledetails.routes.UploadVinNumbersController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, restart = true),
    VehicleDetailsInset(answersWithVehicleDetails, vehicleNumber)(msgs)
  ).toString

  "UploadSpreadsheetErrorRejectedView" - {

    "must render the caption" in {
      spreadsheetODShtml must include(msgs("uploadSpreadsheetErrorRejected.caption"))
    }

    "must render the heading as a page heading" in {
      spreadsheetODShtml must include(s"""<h1 class="govuk-heading-l">${msgs("uploadSpreadsheetErrorRejected.heading")}</h1>""")
    }

    "must set the page title" in {
      spreadsheetODShtml must include(s"<title>${msgs("uploadSpreadsheetErrorRejected.title")} - Notification of Vehicle Arrivals - GOV.UK")
    }

    "must render the paragraph" in {
      spreadsheetODShtml must include(msgs("uploadSpreadsheetErrorRejected.paragraph.ods"))
      vinCSVhtml         must include(msgs("uploadSpreadsheetErrorRejected.paragraph.csv"))
    }

    "must render the button as a link back to UVS1.0 when coming from spreadsheet ods upload" in {
      spreadsheetODShtml must include(msgs("uploadSpreadsheetErrorRejected.buttonLabel"))
      spreadsheetODShtml must include(
        s"""href="${vehicledetails.routes.UploadVehicleSpreadsheetController.onPageLoad(testDraftId, restart = true).url}""""
      )
    }

    "must render the button as a link back to AMV2.0 when coming from vin csv upload" in {
      vinCSVhtml must include(msgs("uploadSpreadsheetErrorRejected.buttonLabel"))
      vinCSVhtml must include(s"""href="${vehicledetails.routes.UploadVinNumbersController
          .supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, restart = true)
          .url}"""")
    }

    "must render the link back to the notification task list" in {
      spreadsheetODShtml must include(msgs("uploadSpreadsheetErrorRejected.link"))
      spreadsheetODShtml must include(s"""href="${controllers.routes.NotificationTaskListController.onPageLoad(testDraftId).url}"""")
    }

    "must not render an inset when coming from spreadsheet ods upload" in {
      spreadsheetODShtml must not include ".govuk-inset-text"
    }

    "must render the vehicle details inset when coming from vin csv upload" in {
      vinCSVhtml must include("govuk-inset-text")
      vinCSVhtml must include("Vehicle details: <strong>Make Model</strong>")
    }
  }
}

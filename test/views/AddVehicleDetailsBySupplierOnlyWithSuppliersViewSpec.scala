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
import forms.AddVehicleDetailsWithSuppliersYesNoFormProvider
import models.{SupplierNumber, SupplierSummary}
import org.jsoup.Jsoup
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import play.api.Application
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import viewmodels.PageOf
import views.html.AddVehicleDetailsBySupplierOnlyWithSuppliersView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt
import scala.jdk.CollectionConverters.*

class AddVehicleDetailsBySupplierOnlyWithSuppliersViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: AddVehicleDetailsBySupplierOnlyWithSuppliersView = app.injector.instanceOf[AddVehicleDetailsBySupplierOnlyWithSuppliersView]

  val form = new AddVehicleDetailsWithSuppliersYesNoFormProvider()()

  val pageUrl = (page: Int) => s"/vehicles-brought-from-eu?page=$page"

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  val supplier = SupplierSummary(SupplierNumber(2), Some("Company 1 Ltd"), None, Seq("1 Street", "AB1 2CD"), 1)

  private def render(suppliers: PageOf[SupplierSummary], boundForm: play.api.data.Form[?] = form, vehicleLimitReached: Boolean = false): String =
    view(testDraftId, boundForm, suppliers, pageUrl, vehicleLimitReached).toString

  private def cellsOfRow(html: String, row: Int): Seq[String] =
    Jsoup.parse(html).select("tbody tr").get(row).select("td").eachText.asScala.toSeq

  "AddVehicleDetailsBySupplierOnlyWithSuppliersView" - {

    "must put page 2 of 3 in the title when there are 30 suppliers" in {
      val html = render(PageOf(Seq(supplier), 2, 10, 30))

      Jsoup.parse(html).title mustEqual "Vehicles brought from the EU (page 2 of 3) - " + msgs("service.name") + " - " + msgs("site.govuk")
    }

    "must render the first four cells in the row for supplier 2" in {
      val html = render(PageOf(Seq(supplier), 1, 10, 1))

      cellsOfRow(html, 0).take(4) mustEqual Seq("Company 1 Ltd", "Not provided", "1 Street AB1 2CD", "1")
    }

    "must link the supplier name to AVD-S9.0, Vehicles to AVD12.0 and Delete to DSV1.0 for supplier 2" in {
      val row = Jsoup.parse(render(PageOf(Seq(supplier), 1, 10, 1))).select("tbody tr").first

      row.select("td").first.select("a").attr("href") mustEqual
        controllers.supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(2)).url

      val actions = row.select("td").last.select("a")
      actions.get(0).attr("href") mustEqual controllers.vehicledetails.routes.VehiclesBoughtFromSupplierController
        .onPageLoad(testDraftId, SupplierNumber(2))
        .url
      actions.get(0).text mustEqual "Vehicles for Company 1 Ltd, VAT registration number Not provided"
      actions.get(1).attr("href") mustEqual controllers.vehicledetails.routes.DeleteSupplierController.onPageLoad(testDraftId, SupplierNumber(2)).url
      actions.get(1).text mustEqual "Delete Company 1 Ltd, VAT registration number Not provided"
    }

    "must render the yes or no question" in {
      val doc = Jsoup.parse(render(PageOf(Seq(supplier), 1, 10, 1)))

      doc.select("legend.govuk-fieldset__legend--l h2.govuk-heading-m").text mustEqual "Do you need to add another vehicle?"
      doc.select(".govuk-radios__label").eachText.asScala.toSeq mustEqual Seq("Yes", "No")
    }

    "must post the form back to this page" in {
      Jsoup.parse(render(PageOf(Seq(supplier), 1, 10, 1))).select("form").attr("action") mustEqual
        controllers.vehicledetails.routes.AddVehicleDetailsController.onSubmit(testDraftId).url
    }

    "must render the error summary when the form has errors" in {
      val html = render(PageOf(Seq(supplier), 1, 10, 1), form.bind(Map.empty[String, String]))

      html must include("govuk-error-summary")
      html must include(msgs("addVehicleDetailsWithSuppliers.error.yesno.required"))
    }

    "must render the 100 vehicle limit inset text and Continue instead of the question when there are 100 vehicles" in {
      val doc = Jsoup.parse(render(PageOf(Seq(supplier), 1, 10, 1), vehicleLimitReached = true))

      doc.select(".govuk-inset-text").text mustEqual msgs("addVehicleDetailsWithSuppliers.inset.limit")
      doc.select(".govuk-radios").isEmpty mustEqual true
      doc.select("form button").text mustEqual "Continue"
    }

    "must not render the 100 limit inset text when there are fewer than 100 vehicles" in {
      Jsoup.parse(render(PageOf(Seq(supplier), 1, 10, 1))).select(".govuk-inset-text").isEmpty mustEqual true
    }
  }
}

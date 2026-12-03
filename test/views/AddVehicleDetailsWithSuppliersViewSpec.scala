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
import forms.AddVehicleDetailsWithSuppliersFormProvider
import models.{SupplierNumber, SupplierSummary}
import org.jsoup.Jsoup
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import play.api.Application
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import viewmodels.PageOf
import views.html.AddVehicleDetailsWithSuppliersView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt
import scala.jdk.CollectionConverters.*

class AddVehicleDetailsWithSuppliersViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: AddVehicleDetailsWithSuppliersView = app.injector.instanceOf[AddVehicleDetailsWithSuppliersView]

  val form = new AddVehicleDetailsWithSuppliersFormProvider()()

  val pageUrl = (page: Int) => s"/vehicles-brought-from-eu?page=$page"

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  val completeSupplier = SupplierSummary(SupplierNumber(2), Some("Company 1 Ltd"), Some("DE123456789"), Seq("1 Street", "Town", "AB1 2CD"), 3)
  val emptySupplier    = SupplierSummary(SupplierNumber(3), None, None, Seq.empty, 0)

  private def render(suppliers: PageOf[SupplierSummary], boundForm: play.api.data.Form[?] = form, vehicleLimitReached: Boolean = false): String =
    view(testDraftId, boundForm, suppliers, pageUrl, vehicleLimitReached).toString

  private def cellsOfRow(html: String, row: Int): Seq[String] =
    Jsoup.parse(html).select("tbody tr").get(row).select("td").eachText.asScala.toSeq

  "AddVehicleDetailsWithSuppliersView" - {

    "must put page 2 of 3 in the title when there are 30 suppliers" in {
      val html = render(PageOf(Seq(completeSupplier), 2, 10, 30))

      Jsoup.parse(html).title mustEqual "Vehicles brought from the EU (page 2 of 3) - " + msgs("service.name") + " - " + msgs("site.govuk")
    }

    "must leave the page number out of the title when there is one page" in {
      val html = render(PageOf(Seq(completeSupplier), 1, 10, 1))

      Jsoup.parse(html).title mustEqual "Vehicles brought from the EU - " + msgs("service.name") + " - " + msgs("site.govuk")
    }

    "must render the five column headings" in {
      val html = render(PageOf(Seq(completeSupplier), 1, 10, 1))

      Jsoup.parse(html).select("thead th").eachText.asScala.toSeq mustEqual
        Seq("Supplier name", "VAT registration number", "Supplier address", "Number of vehicles", "Actions")
    }

    "must render the first four cells in the row for a supplier with every field" in {
      val html = render(PageOf(Seq(completeSupplier), 1, 10, 1))

      cellsOfRow(html, 0).take(4) mustEqual Seq("Company 1 Ltd", "DE123456789", "1 Street Town AB1 2CD", "3")
    }

    "must render Not provided for a supplier with no name, VAT number or address" in {
      val html = render(PageOf(Seq(emptySupplier), 1, 10, 1))

      cellsOfRow(html, 0).take(4) mustEqual Seq("Not provided", "Not provided", "Not provided", "0")
    }

    "must escape markup in the supplier name and address" in {
      val html = render(PageOf(Seq(completeSupplier.copy(name = Some("<script>1</script>"), addressLines = Seq("<script>2</script>"))), 1, 10, 1))

      html must not include "<script>"
      html must include("&lt;script&gt;1")
      html must include("&lt;script&gt;2")
    }

    "must link the supplier name to AVD-S9.0, Vehicles to AVD12.0 and Delete to DSV1.0 for supplier 2" in {
      val row = Jsoup.parse(render(PageOf(Seq(completeSupplier), 1, 10, 1))).select("tbody tr").first

      row.select("td").first.select("a").attr("href") mustEqual
        controllers.supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(2)).url

      val actions = row.select("td").last.select("a")
      actions.get(0).attr("href") mustEqual controllers.vehicledetails.routes.VehiclesBoughtFromSupplierController
        .onPageLoad(testDraftId, SupplierNumber(2))
        .url
      actions.get(0).text mustEqual "Vehicles for Company 1 Ltd, VAT registration number DE123456789"
      actions.get(1).attr("href") mustEqual controllers.vehicledetails.routes.DeleteSupplierController.onPageLoad(testDraftId, SupplierNumber(2)).url
      actions.get(1).text mustEqual "Delete Company 1 Ltd, VAT registration number DE123456789"
    }

    "must render Not provided in the Vehicles and Delete hidden text for a supplier with no name or VAT number" in {
      val actions = Jsoup.parse(render(PageOf(Seq(emptySupplier), 1, 10, 1))).select("tbody tr td").last.select("a")

      actions.get(0).text mustEqual "Vehicles for Not provided, VAT registration number Not provided"
      actions.get(1).text mustEqual "Delete Not provided, VAT registration number Not provided"
    }

    "must render page 2 in the pagination when there are 11 suppliers" in {
      val pagination = Jsoup.parse(render(PageOf(Seq(completeSupplier), 1, 10, 11))).select(".govuk-pagination")

      pagination.select("a[aria-label=Page 2]").attr("href") mustEqual pageUrl(2)
    }

    "must render the three radio options with an or divider" in {
      val doc = Jsoup.parse(render(PageOf(Seq(completeSupplier), 1, 10, 1)))

      doc.select("legend.govuk-fieldset__legend--l h2.govuk-heading-m").text mustEqual "How do you want to add vehicle details?"
      doc.select(".govuk-radios__label").eachText.asScala.toSeq mustEqual
        Seq("Add by supplier", "Upload a vehicle spreadsheet", "No more vehicles to add")
      doc.select(".govuk-radios__divider").text mustEqual "or"
    }

    "must post the form back to this page" in {
      Jsoup.parse(render(PageOf(Seq(completeSupplier), 1, 10, 1))).select("form").attr("action") mustEqual
        controllers.vehicledetails.routes.AddVehicleDetailsController.onSubmit(testDraftId).url
    }

    "must render the error summary when the form has errors" in {
      val html = render(PageOf(Seq(completeSupplier), 1, 10, 1), form.bind(Map.empty[String, String]))

      html must include("govuk-error-summary")
      html must include(msgs("addVehicleDetailsWithSuppliers.error.required"))
    }

    "must render the 100 vehicle limit inset text and Continue instead of the question when there are 100 vehicles" in {
      val doc = Jsoup.parse(render(PageOf(Seq(completeSupplier), 1, 10, 1), vehicleLimitReached = true))

      doc.select(".govuk-inset-text").text mustEqual msgs("addVehicleDetailsWithSuppliers.inset.limit")
      doc.select(".govuk-radios").isEmpty mustEqual true
      doc.select("form button").text mustEqual "Continue"
    }

    "must not render the 100 limit inset text when there are fewer than 100 vehicles" in {
      Jsoup.parse(render(PageOf(Seq(completeSupplier), 1, 10, 1))).select(".govuk-inset-text").isEmpty mustEqual true
    }
  }
}

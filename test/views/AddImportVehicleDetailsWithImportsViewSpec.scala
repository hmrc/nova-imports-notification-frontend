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
import forms.AddImportVehicleDetailsWithImportsFormProvider
import models.{ImportNumber, ImportSummary, NormalMode}
import org.jsoup.Jsoup
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import play.api.Application
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import viewmodels.PageOf
import views.html.AddImportVehicleDetailsWithImportsView

import java.time.LocalDate
import scala.concurrent.Await
import scala.concurrent.duration.DurationInt
import scala.jdk.CollectionConverters.*

class AddImportVehicleDetailsWithImportsViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: AddImportVehicleDetailsWithImportsView = app.injector.instanceOf[AddImportVehicleDetailsWithImportsView]

  val form = new AddImportVehicleDetailsWithImportsFormProvider()()

  val pageUrl = (page: Int) => s"/vehicles-brought-from-outside-uk-or-eu?page=$page"

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  val importTwo = ImportSummary(ImportNumber(2), "26GB1234567890ABCD", LocalDate.of(2026, 3, 20), 3)

  private def render(imports: PageOf[ImportSummary], boundForm: play.api.data.Form[?] = form, vehicleLimitReached: Boolean = false): String =
    view(testDraftId, boundForm, imports, pageUrl, vehicleLimitReached, NormalMode).toString

  "AddImportVehicleDetailsWithImportsView" - {

    "must put page 2 of 3 in the title when there are 30 imports" in {
      val html = render(PageOf(Seq(importTwo), 2, 10, 30))

      Jsoup.parse(html).title mustEqual
        "Vehicles brought from outside both the UK and the EU (page 2 of 3) - " + msgs("service.name") + " - " + msgs("site.govuk")
    }

    "must leave the page number out of the title when there is one page" in {
      val html = render(PageOf(Seq(importTwo), 1, 10, 1))

      Jsoup.parse(html).title mustEqual "Vehicles brought from outside both the UK and the EU - " + msgs("service.name") + " - " + msgs("site.govuk")
    }

    "must render the caption, heading, paragraphs, bullets and list heading" in {
      val doc = Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1)))

      doc.select(".govuk-caption-l").text mustEqual "Add vehicle details"
      doc.select("h1").text mustEqual "Vehicles brought from outside both the UK and the EU"
      doc.select("main p.govuk-body").eachText.asScala.toSeq.take(3) mustEqual Seq(
        "You must provide details of all vehicles imported from outside:",
        "You can add details of up to 100 vehicles in one submission.",
        "Showing 1 to 1 of 1 records"
      )
      doc.select("ul.govuk-list--bullet li").eachText.asScala.toSeq mustEqual
        Seq("the UK into Great Britain", "an EU country into Northern Ireland")
      doc.select("h2.govuk-heading-m").first.text mustEqual "List of import entry details added"
    }

    "must emphasise the showing numbers with strong rather than b" in {
      val showing = Jsoup.parse(render(PageOf(Seq(importTwo), 2, 10, 30))).select("main p.govuk-body").get(2)
      showing.select("strong").eachText() mustEqual java.util.List.of("11", "20", "30")
      showing.select("b").size mustEqual 0
    }

    "must render the showing text for page 2 of 30 records" in {
      Jsoup.parse(render(PageOf(Seq(importTwo), 2, 10, 30))).select("main p.govuk-body").get(2).text mustEqual "Showing 11 to 20 of 30 records"
    }

    "must render the four column headings" in {
      Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1))).select("thead th").eachText.asScala.toSeq mustEqual
        Seq("Import entry number", "Import entry date", "Number of vehicles", "Actions")
    }

    "must render the import entry number, date and number of vehicles for an import" in {
      Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1))).select("tbody tr").first.select("td").eachText.asScala.toSeq.take(3) mustEqual
        Seq("26GB1234567890ABCD", "20/03/2026", "3")
    }

    "must link the import entry number to AVD-IE2.1, Vehicles to AVD-IE5.0 and Delete to DIV1.0 for import 2" in {
      val row = Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1))).select("tbody tr").first

      row.select("td").first.select("a").attr("href") mustEqual
        controllers.vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(testDraftId, ImportNumber(2)).url

      val actions = row.select("td").last.select("a")
      actions.get(0).attr("href") mustEqual
        controllers.vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, ImportNumber(2)).url
      actions.get(0).text mustEqual "Vehicles for import entry 26GB1234567890ABCD"
      actions.get(1).attr("href") mustEqual
        controllers.vehicledetails.routes.DeleteImportController.onPageLoad(testDraftId, ImportNumber(2)).url
      actions.get(1).text mustEqual "Delete import entry 26GB1234567890ABCD"
    }

    "must escape markup in the import entry number" in {
      val html = render(PageOf(Seq(importTwo.copy(importEntryNumber = "<script>1</script>")), 1, 10, 1))

      html must not include "<script>"
      html must include("&lt;script&gt;1")
    }

    "must render page 2 in the pagination when there are 11 imports" in {
      Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 11))).select(".govuk-pagination a[aria-label=Page 2]").attr("href") mustEqual pageUrl(2)
    }

    "must render the three radio options with an or divider" in {
      val doc = Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1)))

      doc.select("legend.govuk-fieldset__legend--l h2.govuk-heading-m").text mustEqual "How do you want to add vehicle details?"
      doc.select(".govuk-radios__label").eachText.asScala.toSeq mustEqual
        Seq("Add by import entry number", "Upload a vehicle spreadsheet", "No more vehicles to add")
      doc.select(".govuk-radios__divider").text mustEqual "or"
    }

    "must render the error summary when nothing is selected" in {
      val doc = Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1), form.bind(Map.empty[String, String])))

      doc.select(".govuk-error-summary__list a").text mustEqual "Select how you want to add vehicle details"
    }

    "must post the form back to this page" in {
      Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1))).select("form").attr("action") mustEqual
        controllers.vehicledetails.routes.AddImportVehicleDetailsController.onSubmit(testDraftId, NormalMode).url
    }

    "must render the 100 vehicle limit inset text and Continue instead of the question when there are 100 vehicles" in {
      val doc = Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1), vehicleLimitReached = true))

      doc.select(".govuk-inset-text").text mustEqual
        "You have added the maximum of 100 vehicles in one submission. To add another vehicle, you must submit these notifications and then return to the home page to start a new one."
      doc.select(".govuk-radios").isEmpty mustEqual true
      doc.select("form button").text mustEqual "Continue"
    }

    "must not render the 100 limit inset text when there are fewer than 100 vehicles" in {
      Jsoup.parse(render(PageOf(Seq(importTwo), 1, 10, 1))).select(".govuk-inset-text").isEmpty mustEqual true
    }
  }
}

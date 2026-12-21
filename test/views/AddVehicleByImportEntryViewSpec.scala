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
import controllers.vehicledetails.routes
import forms.AdditionalVehicleFormProvider
import models.{ImportNumber, VehicleNumber, VehicleVinSummary}
import org.jsoup.Jsoup
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import play.api.Application
import play.api.data.Form
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import viewmodels.{PageOf, Pager}
import views.html.AddVehicleByImportEntryView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt
import scala.jdk.CollectionConverters.*

class AddVehicleByImportEntryViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: AddVehicleByImportEntryView = app.injector.instanceOf[AddVehicleByImportEntryView]

  val importEntryNumber: String = "12GB3456ACD789EF21"

  val form: Form[Boolean] = new AdditionalVehicleFormProvider()()

  val noVehicles: PageOf[VehicleVinSummary] = Pager.page(Nil, 1)

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  val vehicleRows: List[VehicleVinSummary] =
    List.tabulate(12)(i => VehicleVinSummary(VehicleNumber(i + 1), Some(s"VIN${i + 1}"), "Ford Focus 1.0 EcoBoost Titanium Hatchback"))

  private def renderList(
    vehicles: PageOf[VehicleVinSummary] = Pager.page(vehicleRows, 1),
    formToRender: Form[Boolean] = form,
    vehicleLimitReached: Boolean = false
  ): String =
    view(testDraftId, importEntryNumber, ImportNumber(1), formToRender, vehicles, vehicleLimitReached).toString

  private def render(vehicleLimitReached: Boolean = false): String =
    view(testDraftId, importEntryNumber, ImportNumber(1), form, noVehicles, vehicleLimitReached).toString

  "AddVehicleByImportEntryView" - {

    "must set the page title" in {
      Jsoup.parse(render()).title mustEqual "Vehicles brought as part of this import entry number - Notification of Vehicle Arrivals - GOV.UK"
    }

    "must render the Add vehicle details caption" in {
      render() must include(msgs("addVehicleByImportEntry.caption"))
    }

    "must render import entry 12GB3456ACD789EF21 in the heading" in {
      render() must include("""<h1 class="govuk-heading-l">Vehicles brought as part of import entry 12GB3456ACD789EF21</h1>""")
    }

    "must render both paragraphs" in {
      val html = render()

      html must include(msgs("addVehicleByImportEntry.paragraph.1"))
      html must include(msgs("addVehicleByImportEntry.paragraph.2"))
    }

    "must render both bullets in the list" in {
      val html = render()

      html must include("""<ul class="govuk-list govuk-list--bullet">""")
      html must include(msgs("addVehicleByImportEntry.list.1"))
      html must include(msgs("addVehicleByImportEntry.list.2"))
    }

    "must render the Add vehicle button as a submit button" in {
      val html = render().replaceAll("\\s+", " ")

      html must include("""<button type="submit" class="govuk-button"""")
      html must include(msgs("addVehicleByImportEntry.addVehicle"))
    }

    "must post to AVD-IE3.0 onSubmit for import 1" in {
      render() must include(s"""action="${routes.AddVehicleByImportEntryController.onSubmit(testDraftId, ImportNumber(1)).url}"""")
    }

    "must keep everything in the two-thirds column" in {
      val columns = Jsoup.parse(render()).select("main .govuk-grid-row > div")

      columns.eachAttr("class").asScala.toList mustEqual List("govuk-grid-column-two-thirds")
      columns.select("h1").size mustBe 1
      columns.select("form button.govuk-button").text mustEqual msgs("addVehicleByImportEntry.addVehicle")
    }

    "must not render a vehicle table or the add another vehicle question" in {
      val html = render()

      html must not include "<table"
      html must not include """name="value""""
    }

    "must render the same content via the render method" in {
      val html: String = view.render(testDraftId, importEntryNumber, ImportNumber(1), form, noVehicles, false, request, msgs).toString

      html must include(msgs("addVehicleByImportEntry.heading", importEntryNumber))
    }

    "must render the same content via the f method" in {
      val html: String = view.f(testDraftId, importEntryNumber, ImportNumber(1), form, noVehicles, false)(request, msgs).toString

      html must include(msgs("addVehicleByImportEntry.heading", importEntryNumber))
    }

    "with vehicles" - {

      "must set the page title without a page number when there is one page" in {
        Jsoup.parse(renderList(Pager.page(vehicleRows.take(10), 1))).title mustEqual
          "Vehicles brought as part of this import entry number - Notification of Vehicle Arrivals - GOV.UK"
      }

      "must put the page number in the title when there is more than one page" in {
        Jsoup.parse(renderList(Pager.page(vehicleRows, 2))).title mustEqual
          "Vehicles brought as part of this import entry number (page 2 of 2) - Notification of Vehicle Arrivals - GOV.UK"
      }

      "must prefix the title with Error when nothing is selected" in {
        Jsoup.parse(renderList(Pager.page(vehicleRows.take(10), 1), form.bind(Map.empty[String, String]))).title mustEqual
          "Error: Vehicles brought as part of this import entry number - Notification of Vehicle Arrivals - GOV.UK"
      }

      "must render the caption, one heading with the import entry number, and both paragraphs" in {
        val html = renderList()

        html must include(s"""<span class="govuk-caption-l">${msgs("addVehicleByImportEntry.caption")}</span>""")
        html must include("""<h1 class="govuk-heading-l govuk-!-margin-bottom-3">Vehicles brought as part of import entry 12GB3456ACD789EF21</h1>""")
        "<h1".r.findAllMatchIn(html).size mustBe 1
        html must include(msgs("addVehicleByImportEntry.paragraph.1"))
        html must include(msgs("addVehicleByImportEntry.paragraph.2"))
      }

      "must render both bullets in the list" in {
        val html = renderList()

        html must include("<li>date it was first registered for road use</li>")
        html must include("<li>country it was first registered in</li>")
      }

      "must put the list heading and the record count in the first two-thirds column with the intro" in {
        val twoThirds = Jsoup.parse(renderList()).select("main .govuk-grid-row > .govuk-grid-column-two-thirds")

        twoThirds.size mustBe 2
        twoThirds.first.select("> h2.govuk-heading-m").text mustEqual "List of vehicles added"
        twoThirds.first.select("> p.govuk-body").last.text mustEqual "Showing 1 to 10 of 12 records"
        twoThirds.first.select("> p.govuk-body b").eachText.asScala.toList mustEqual List("1", "10", "12")
      }

      "must put the table and pagination in a full-width column, and the radios and Continue button in a two-thirds column" in {
        val columns = Jsoup.parse(renderList()).select("main .govuk-grid-row > div")

        columns.eachAttr("class").asScala.toList mustEqual List(
          "govuk-grid-column-two-thirds",
          "govuk-grid-column-full",
          "govuk-grid-column-two-thirds"
        )

        val full = columns.get(1)
        full.child(0).tagName mustEqual "table"
        full.select("nav.govuk-pagination").size mustBe 1

        val lastTwoThirds = columns.last
        lastTwoThirds.select("form input[name=value]").size mustBe 2
        lastTwoThirds.select("form button.govuk-button").text mustEqual msgs("site.continue")
      }

      "must render a table with the VIN, description and actions headings and a row per vehicle on the page" in {
        val html = renderList().replaceAll("\\s+", " ")

        html must include("""<table class="govuk-table govuk-table--small-text-until-tablet">""")
        html must include("""<th scope="col" class="govuk-table__header" >Vehicle identification number</th>""")
        html must include("""<th scope="col" class="govuk-table__header" >Description</th>""")
        html must include("""<th scope="col" class="govuk-table__header" >Actions</th>""")
        html must include("""<td class="govuk-table__cell" >VIN1</td>""")
        html must include("""<td class="govuk-table__cell" >Ford Focus 1.0 EcoBoost Titanium Hatchback</td>""")
        html must include("""<td class="govuk-table__cell" >VIN10</td>""")
        html must not include """<td class="govuk-table__cell" >VIN11</td>"""
      }

      "must render Edit and Delete links for each vehicle with hidden text naming the VIN" in {
        val html = renderList().replaceAll("\\s+", " ")

        val editLink   = routes.ConfirmVehicleDetailsWithVinController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1)).url
        val deleteLink = routes.DeleteVehicleController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1)).url

        html must include(s"""<a class="govuk-link" href="$editLink">Edit <span class="govuk-visually-hidden"> vehicle VIN1</span></a>""")
        html must include("""<span class="table-link-separator" aria-hidden="true"> | </span>""")
        html must include(s"""<a class="govuk-link" href="$deleteLink">Delete <span class="govuk-visually-hidden"> vehicle VIN1</span></a>""")
      }

      "must show a vehicle with no VIN as incomplete with Continue and Delete links" in {
        val continueTo = routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
        val incomplete = VehicleVinSummary(VehicleNumber(1), None, "Ford Focus", Some(continueTo))
        val html       = renderList(Pager.page(List(incomplete), 1)).replaceAll("\\s+", " ")

        val deleteLink = routes.DeleteVehicleController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1)).url

        html must include("""<td class="govuk-table__cell" ><strong class="govuk-tag govuk-tag--blue">Incomplete</strong></td>""")
        html must include(
          s"""<a class="govuk-link" href="${continueTo.url}">Continue <span class="govuk-visually-hidden"> vehicle Ford Focus</span></a>"""
        )
        html must include(s"""<a class="govuk-link" href="$deleteLink">Delete <span class="govuk-visually-hidden"> vehicle Ford Focus</span></a>""")
        html must not include routes.ConfirmVehicleDetailsWithVinController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1)).url
      }

      "must link to the other pages when there are more than ten vehicles" in {
        val html = renderList().replaceAll("\\s+", " ")

        val pageTwoLink = routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, ImportNumber(1), 2).url

        html must include("""<nav class="govuk-pagination"""")
        html must include(s"""<a class="govuk-link govuk-pagination__link" href="$pageTwoLink" aria-label="Page 2" > 2 </a>""")
        html must include(s"""<a class="govuk-link govuk-pagination__link" href="$pageTwoLink" rel="next">""")
      }

      "must not render pagination when there are ten vehicles or fewer" in {
        renderList(Pager.page(vehicleRows.take(10), 1)) must not include "govuk-pagination"
      }

      "must ask whether to add another vehicle in a legend wrapping a medium heading with yes and no radios" in {
        val html = renderList().replaceAll("\\s+", " ")

        html must include(
          """<legend class="govuk-fieldset__legend"> <h2 class="govuk-heading-m">Do you need to add another vehicle?</h2> </legend>"""
        )
        html must include("""name="value" type="radio" value="true"""")
        html must include("""name="value" type="radio" value="false"""")
      }

      "must post the answer back to this page with a Continue button instead of the Add vehicle button" in {
        val html = renderList().replaceAll("\\s+", " ")

        html must include(s"""action="${routes.AddVehicleByImportEntryController.onSubmit(testDraftId, ImportNumber(1)).url}"""")
        html must include(s"""<button type="submit" class="govuk-button" data-module="govuk-button"> ${msgs("site.continue")} </button>""")
        html must not include s"> ${msgs("addVehicleByImportEntry.addVehicle")} </button>"
      }

      "must turn autocomplete off on the form" in {
        Jsoup.parse(renderList()).select("main form").attr("autocomplete") mustEqual "off"
      }

      "must show the error summary and the inline error when nothing is selected" in {
        val html = renderList(formToRender = form.bind(Map.empty[String, String])).replaceAll("\\s+", " ")

        html must include("""<a href="#value">Select yes if you need to add another vehicle</a>""")
        html must include(
          """<p id="value-error" class="govuk-error-message" > <span class="govuk-visually-hidden">Error:</span> Select yes if you need to add another vehicle </p>"""
        )
      }
    }

    "must return itself via the ref method" in {
      view.ref mustBe view
    }

    "with the vehicle limit reached and no vehicles for this import" - {

      "must render the limit inset and no Add vehicle button" in {
        val html = render(vehicleLimitReached = true).replaceAll("\\s+", " ")

        html must include(msgs("addVehicleByImportEntry.inset.limit"))
        html must include(msgs("addVehicleByImportEntry.inset.limit2"))
        html must not include
          s"""<button type="submit" class="govuk-button" data-module="govuk-button"> ${msgs("addVehicleByImportEntry.addVehicle")} </button>"""
      }

      "must render a Continue button that posts back to this page" in {
        val html = render(vehicleLimitReached = true).replaceAll("\\s+", " ")

        html must include(s"""action="${routes.AddVehicleByImportEntryController.onSubmit(testDraftId, ImportNumber(1)).url}"""")
        html must include(s"""<button type="submit" class="govuk-button" data-module="govuk-button"> ${msgs("site.continue")} </button>""")
      }
    }

    "with the vehicle limit reached and existing vehicles for this import" - {

      "must still render the vehicle table" in {
        val html = renderList(vehicleLimitReached = true)

        html must include("<table")
      }

      "must render the limit inset and no radio buttons" in {
        val html = renderList(vehicleLimitReached = true).replaceAll("\\s+", " ")

        html must include(msgs("addVehicleByImportEntry.inset.limit"))
        html must include(msgs("addVehicleByImportEntry.inset.limit2"))
        html must not include msgs("addVehicleByImportEntry.heading.3")
        html must not include """name="value""""
      }

      "must render a Continue button that posts back to this page" in {
        val html = renderList(vehicleLimitReached = true).replaceAll("\\s+", " ")

        html must include(s"""action="${routes.AddVehicleByImportEntryController.onSubmit(testDraftId, ImportNumber(1)).url}"""")
        html must include(s"""<button type="submit" class="govuk-button" data-module="govuk-button"> ${msgs("site.continue")} </button>""")
      }
    }
  }
}

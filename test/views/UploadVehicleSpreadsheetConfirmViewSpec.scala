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
import forms.UploadVehicleSpreadsheetConfirmFormProvider
import org.jsoup.Jsoup
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import play.api.Application
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import views.html.UploadVehicleSpreadsheetConfirmView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

class UploadVehicleSpreadsheetConfirmViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: UploadVehicleSpreadsheetConfirmView = app.injector.instanceOf[UploadVehicleSpreadsheetConfirmView]

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  val form = new UploadVehicleSpreadsheetConfirmFormProvider()()

  private lazy val html: String = view(testDraftId, form)(request, msgs).toString

  "UploadVehicleSpreadsheetConfirmView" - {

    "must render the page title" in {
      Jsoup.parse(html).title must startWith(msgs("uploadVehicleSpreadsheetConfirm.title"))
    }

    "must render the heading as the page heading" in {
      Jsoup.parse(html).select("h1.govuk-heading-l").text mustEqual msgs("uploadVehicleSpreadsheetConfirm.heading")
    }

    "must render the heading as a visually hidden fieldset legend" in {
      val legend = Jsoup.parse(html).select("legend")

      legend.text mustEqual msgs("uploadVehicleSpreadsheetConfirm.heading")
      legend.hasClass("govuk-visually-hidden") mustBe true
    }

    "must render the 'Add vehicle details' caption" in {
      Jsoup.parse(html).select("span.govuk-caption-l").text mustEqual msgs("uploadVehicleSpreadsheetConfirm.caption")
    }

    "must render the paragraph as body copy rather than a hint" in {
      val doc = Jsoup.parse(html)

      doc.select("p.govuk-body").eachText must contain(msgs("uploadVehicleSpreadsheetConfirm.paragraph"))
      doc.select(".govuk-hint").size mustBe 0
    }

    "must use the paragraph copy from the ticket" in {
      msgs("uploadVehicleSpreadsheetConfirm.paragraph") mustEqual "This will replace all the vehicle details you’ve added to your notifications."
    }

    "must render the Yes and No radio options" in {
      val labels = Jsoup.parse(html).select(".govuk-radios__label")

      labels.eachText must contain theSameElementsInOrderAs Seq(msgs("site.yes"), msgs("site.no"))
    }

    "must render the Continue button" in {
      Jsoup.parse(html).select("button.govuk-button").text mustEqual msgs("site.continue")
    }

    "must render the error summary and field error when nothing is selected" in {
      val errorHtml = view(testDraftId, form.bind(Map("value" -> "")))(request, msgs).toString
      val doc       = Jsoup.parse(errorHtml)

      doc.select(".govuk-error-summary").text must include(msgs("uploadVehicleSpreadsheetConfirm.error.required"))
      doc.select(".govuk-error-message").text must include(msgs("uploadVehicleSpreadsheetConfirm.error.required"))
    }

    "must post to the UploadVehicleSpreadsheetConfirm submit URL" in {
      Jsoup.parse(html).select("form").attr("action") mustEqual controllers.vehicledetails.routes.UploadVehicleSpreadsheetConfirmController
        .onSubmit(testDraftId)
        .url
    }

    "must render the same content via the render method" in {
      view.render(testDraftId, form, request, msgs).toString must include(msgs("uploadVehicleSpreadsheetConfirm.heading"))
    }

    "must render the same content via the f method" in {
      view.f(testDraftId, form)(request, msgs).toString must include(msgs("uploadVehicleSpreadsheetConfirm.heading"))
    }

    "must return itself via the ref method" in {
      view.ref mustBe view
    }
  }
}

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
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.scalatest.BeforeAndAfterAll
import play.api.Application
import play.api.i18n.{Lang, Messages, MessagesApi}
import play.api.test.FakeRequest
import views.html.ProblemSubmittingNotificationView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

class ProblemSubmittingNotificationViewSpec extends SpecBase with BeforeAndAfterAll {

  private val app: Application = applicationBuilder(userAnswers = None).build()
  private val view             = app.injector.instanceOf[ProblemSubmittingNotificationView]
  private val messagesApi      = app.injector.instanceOf[MessagesApi]
  private val supportUrl       = "https://www.gov.uk/find-hmrc-contacts/technical-support-with-vat-online-services"

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  private def render(lang: String): Document = {
    val msgs: Messages = messagesApi.preferred(Seq(Lang(lang)))
    Jsoup.parse(view(testDraftId, supportUrl)(FakeRequest(), msgs).body)
  }

  private val english = render("en")
  private val welsh   = render("cy")

  private def paragraphs(doc: Document) = doc.select("main p.govuk-body")

  "ProblemSubmittingNotificationView" - {

    "in English" - {

      "must render the page title" in {
        english.title mustEqual "There is a problem submitting the notification - Notification of Vehicle Arrivals - GOV.UK"
      }

      "must render one heading" in {
        english.select("h1").size mustEqual 1
        english.select("h1.govuk-heading-l").text mustEqual "There is a problem submitting the notification"
      }

      "must render the paragraphs" in {
        paragraphs(english).get(0).text mustEqual
          "The notification has not been submitted. Return to the declaration and try to submit the notification again."
        paragraphs(english).get(1).text mustEqual
          "If you still cannot submit the notification, contact HMRC technical support (opens in new tab)."
      }

      "must link to HMRC technical support in a new tab" in {
        val link = paragraphs(english).get(1).select("a")
        link.text mustEqual "contact HMRC technical support (opens in new tab)"
        link.attr("href") mustEqual supportUrl
        link.attr("target") mustEqual "_blank"
        link.attr("rel") mustEqual "noreferrer noopener"
      }

      "must link Return to declaration to NS2.0" in {
        val link = english.select("main a:contains(Return to declaration)")
        link.size mustEqual 1
        link.attr("href") mustEqual controllers.submission.routes.NotificationDeclarationController.onPageLoad(testDraftId).url
        link.hasAttr("target") mustBe false
      }

      "must render a back link" in {
        english.select(".govuk-back-link").size mustEqual 1
      }
    }

    "in Welsh" - {

      "must render the page title" in {
        welsh.title must startWith("Mae problem wrth gyflwyno’r hysbysiad - ")
      }

      "must render the heading" in {
        welsh.select("h1").text mustEqual "Mae problem wrth gyflwyno’r hysbysiad"
      }

      "must render the paragraphs" in {
        paragraphs(welsh).get(0).text mustEqual
          "Nid yw’r hysbysiad wedi’i gyflwyno. Ewch yn ôl i’r datganiad a rhowch gynnig arall ar gyflwyno’r hysbysiad."
        paragraphs(welsh).get(1).text mustEqual
          "Os nad ydych yn gallu cyflwyno’r hysbysiad o hyd, cysylltwch â chymorth technegol CThEF (yn agor tab newydd)."
      }

      "must render the Return to declaration link" in {
        welsh.select("main a:contains(Yn ôl i’r datganiad)").attr("href") mustEqual
          controllers.submission.routes.NotificationDeclarationController.onPageLoad(testDraftId).url
      }
    }
  }
}

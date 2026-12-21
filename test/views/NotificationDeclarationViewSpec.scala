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
import forms.NotificationDeclarationFormProvider
import org.jsoup.Jsoup
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import play.api.Application
import play.api.data.Form
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import views.html.NotificationDeclarationView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

class NotificationDeclarationViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: NotificationDeclarationView = app.injector.instanceOf[NotificationDeclarationView]

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  val form: Form[Boolean] = new NotificationDeclarationFormProvider()()

  private def render(form: Form[Boolean] = form): String =
    view(testDraftId, form)(request, msgs).toString

  "NotificationDeclarationView" - {

    "must render the NS2.0 page title" in {
      Jsoup.parse(render()).title mustEqual msgs("declaration.title") + " - " + msgs("service.name") + " - " + msgs("site.govuk")
    }

    "must render the heading and paragraph" in {
      val document = Jsoup.parse(render())

      document.select("h1").text mustEqual msgs("declaration.heading")
      document.select("p.govuk-body").first.text mustEqual msgs("declaration.paragraph.1")
    }

    "must render the warning" in {
      val document = Jsoup.parse(render())

      document.select(".govuk-warning-text__icon").text() mustEqual "!"
      document.select(".govuk-warning-text__text").text must include(msgs("declaration.warning"))
    }

    "must render checkbox with confirmation message" in {
      val document = Jsoup.parse(render())

      document.select(".govuk-checkboxes__input").attr("type") mustEqual "checkbox"
      document.select(".govuk-checkboxes__label").text() mustEqual msgs("declaration.paragraph.2")
    }

    "must render the confirm and submit button" in {
      render() must include(msgs("declaration.confirmAndSubmit"))
    }

    "must show an error summary linking to the input when nothing is entered" in {
      val document = Jsoup.parse(render(form.bind(Map("value[0]" -> ""))))

      document.select(".govuk-error-summary").text must include(msgs("declaration.error.required"))
      document.select(".govuk-error-summary a").attr("href") mustEqual "#value[0]"
    }
  }
}

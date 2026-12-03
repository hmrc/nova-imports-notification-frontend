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
import models.{ContactNumbers, NameDetails, UserAnswers, UserContext}
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import pages.sections.notifierdetails.{EmailAddressPage, NameDetailsPage, PhoneNumberPage}
import play.api.Application
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import uk.gov.hmrc.auth.core.{AffinityGroup, Enrolments}
import views.html.YourDetailsCheckYourAnswersView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

class YourDetailsCheckYourAnswersViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val answers: UserAnswers = emptyUserAnswers
    .set(NameDetailsPage, NameDetails("Mr", "John", "Smith"))
    .success
    .value
    .set(PhoneNumberPage, ContactNumbers(Some("01632 960 001"), None))
    .success
    .value
    .set(EmailAddressPage, "name@example.com")
    .success
    .value
  val userContext: UserContext = UserContext.from(AffinityGroup.Individual, Enrolments(Set.empty), answers)

  val view: YourDetailsCheckYourAnswersView = app.injector.instanceOf[YourDetailsCheckYourAnswersView]

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  "YourDetailsCheckYourAnswersView" - {

    "must render the correct heading" in {
      val html: String = view(testDraftId, userContext, answers)(request, msgs).toString

      html must include(msgs("yourDetailsCheckYourAnswers.heading"))
    }

    "must render the correct page title" in {
      val html: String = view(testDraftId, userContext, answers)(request, msgs).toString

      html must include(msgs("yourDetailsCheckYourAnswers.title"))
      html must include("<title>Check your answers - your details - Notification of Vehicle Arrivals - GOV.UK</title>")
    }

    "must render the caption" in {
      val html: String = view(testDraftId, userContext, answers)(request, msgs).toString

      html must include(msgs("yourDetailsCheckYourAnswers.caption"))
      html must include("govuk-caption-l")
    }

    "must render the same content via the render method" in {
      val html: String = view.render(testDraftId, userContext, answers, request, msgs).toString

      html must include(msgs("yourDetailsCheckYourAnswers.heading"))
    }

    "must render the same content via the f method" in {
      val html: String = view.f(testDraftId, userContext, answers)(request, msgs).toString

      html must include(msgs("yourDetailsCheckYourAnswers.heading"))
    }

    "must return itself via the ref method" in {
      view.ref mustBe view
    }
  }

}

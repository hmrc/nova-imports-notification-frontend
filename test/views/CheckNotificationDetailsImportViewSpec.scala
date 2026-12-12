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
import models.{ImportNumber, ImportSummary, NameDetails, UserAnswers}
import org.jsoup.Jsoup
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import pages.sections.notifierdetails.EmailAddressPage
import pages.sections.purchaserdetails.PurchaserNamePage
import play.api.Application
import play.api.i18n.Messages
import play.api.mvc.Request
import play.api.test.FakeRequest
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryList
import viewmodels.PageOf
import viewmodels.checkAnswers.{EmailAddressSummary, PurchaserNameSummary}
import viewmodels.govuk.summarylist.*
import views.html.CheckNotificationDetailsImportView

import java.time.LocalDate
import scala.concurrent.Await
import scala.concurrent.duration.DurationInt
import scala.jdk.CollectionConverters.*

class CheckNotificationDetailsImportViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: CheckNotificationDetailsImportView = app.injector.instanceOf[CheckNotificationDetailsImportView]

  val pageUrl = (page: Int) => s"/check-notification-details?page=$page"

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  val answers: UserAnswers = emptyUserAnswers
    .unsafeSet(EmailAddressPage, "test@example.com")
    .unsafeSet(PurchaserNamePage, NameDetails("Mr", "PurchaserFirstName", "PurchaserLastName"))

  val aboutYou: SummaryList          = SummaryListViewModel(rows = EmailAddressSummary.row(testDraftId, answers).toSeq)
  val aboutThePurchaser: SummaryList = SummaryListViewModel(rows = PurchaserNameSummary.row(testDraftId, answers).toSeq)

  val completeImport = ImportSummary(ImportNumber(2), Some("12GB3456ACD789EF21"), Some(LocalDate.of(2026, 4, 10)), 3)
  val emptyImport    = ImportSummary(ImportNumber(3), None, None, 0)

  private def render(imports: PageOf[ImportSummary], purchaser: Option[SummaryList] = None): String =
    view(testDraftId, aboutYou, purchaser, imports, pageUrl).toString

  private def cellsOfRow(html: String, row: Int): Seq[String] =
    Jsoup.parse(html).select("tbody tr").get(row).select("td").eachText.asScala.toSeq

  "CheckNotificationDetailsImportView" - {

    "must put page 2 of 3 in the title when there are 30 import entries" in {
      val html = render(PageOf(Seq(completeImport), 2, 10, 30))

      Jsoup.parse(html).title mustEqual "Check the notification details (page 2 of 3) - " + msgs("service.name") + " - " + msgs("site.govuk")
    }

    "must leave the page number out of the title when there is one page" in {
      val html = render(PageOf(Seq(completeImport), 1, 10, 1))

      Jsoup.parse(html).title mustEqual "Check the notification details - " + msgs("service.name") + " - " + msgs("site.govuk")
    }

    "must render About the purchaser and its answers when there is a purchaser section" in {
      val html = render(PageOf(Seq(completeImport), 1, 10, 1), Some(aboutThePurchaser))

      html must include(s"""<h2 class="govuk-heading-m">${msgs("checkNotificationDetails.aboutThePurchaser.heading")}</h2>""")
      html must include("PurchaserFirstName")
    }

    "must not render About the purchaser when there is no purchaser section" in {
      val html = render(PageOf(Seq(completeImport), 1, 10, 1))

      html must not include msgs("checkNotificationDetails.aboutThePurchaser.heading")
    }

    "must render the three column headings" in {
      val html = render(PageOf(Seq(completeImport), 1, 10, 1))

      Jsoup.parse(html).select("thead th").eachText.asScala.toSeq mustEqual
        Seq("Import entry number", "Import entry date", "Number of vehicles")
    }

    "must render the cells in the row for an import with every field, with the date as 10/04/2026" in {
      val html = render(PageOf(Seq(completeImport), 1, 10, 1))

      cellsOfRow(html, 0) mustEqual Seq("12GB3456ACD789EF21", "10/04/2026", "3")
    }

    "must render Not provided for an import with no import entry number or date" in {
      val html = render(PageOf(Seq(emptyImport), 1, 10, 1))

      cellsOfRow(html, 0) mustEqual Seq("Not provided", "Not provided", "0")
    }

    "must link the import entry number to AVD-IE2.1 for import 2" in {
      val row = Jsoup.parse(render(PageOf(Seq(completeImport), 1, 10, 1))).select("tbody tr").first

      row.select("td").first.select("a").attr("href") mustEqual
        controllers.vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(testDraftId, ImportNumber(2)).url
    }

    "must render page 2 in the pagination when there are 11 import entries" in {
      val pagination = Jsoup.parse(render(PageOf(Seq(completeImport), 1, 10, 11))).select(".govuk-pagination")

      pagination.select("a[aria-label=Page 2]").attr("href") mustEqual pageUrl(2)
    }

    // TODO: update route to AVD-IE6.0 when built
    "must link Review import entries and vehicles to the landing page" in {
      val link = Jsoup.parse(render(PageOf(Seq(completeImport), 1, 10, 1))).select(s"a:contains(${msgs("checkNotificationDetails.reviewImports")})")

      link.attr("href") mustEqual controllers.routes.LandingPageController.onPageLoadForDraft(testDraftId).url
    }

    "must post to NS1.0 onSubmit" in {
      Jsoup.parse(render(PageOf(Seq(completeImport), 1, 10, 1))).select("form").attr("action") mustEqual
        controllers.submission.routes.CheckNotificationDetailsController.onSubmit(testDraftId).url
    }

    "must render the same content via the render method" in {
      val html: String = view.render(testDraftId, aboutYou, None, PageOf(Seq(completeImport), 1, 10, 1), pageUrl, request, msgs).toString

      html must include(msgs("checkNotificationDetails.heading"))
    }

    "must render the same content via the f method" in {
      val html: String = view.f(testDraftId, aboutYou, None, PageOf(Seq(completeImport), 1, 10, 1), pageUrl)(request, msgs).toString

      html must include(msgs("checkNotificationDetails.heading"))
    }

    "must return itself via the ref method" in {
      view.ref mustBe view
    }
  }
}

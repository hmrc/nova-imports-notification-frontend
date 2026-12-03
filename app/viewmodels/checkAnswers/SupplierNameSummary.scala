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

package viewmodels.checkAnswers

import controllers.supplierdetails.routes
import models.BusinessOrPrivateIndividual.Business
import models.PurchaserBusinessOrIndividual.NonVatRegisteredBusiness
import models.{CheckMode, DraftId, NameDetails, NormalMode, SupplierNumber, TraderInformation, UserAnswers}
import pages.QuestionPage
import pages.sections.initialquestions.{BusinessOrPrivatePage, PurchaserBusinessOrIndividualPage}
import pages.sections.notifierdetails.NameDetailsPage
import pages.sections.purchaserdetails.PurchaserNamePage
import pages.sections.supplierdetails.{SupplierBusinessOrIndividualPage, SupplierNamePage}
import play.api.i18n.Messages
import play.twirl.api.HtmlFormat
import uk.gov.hmrc.govukfrontend.views.viewmodels.content.HtmlContent
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryListRow
import viewmodels.govuk.summarylist.*
import viewmodels.implicits.*

object SupplierNameSummary {

  def rowFromPersonalDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber, traderDetails: Option[TraderInformation])(
    implicit messages: Messages
  ): Option[SummaryListRow] = {
    if (answers.get(BusinessOrPrivatePage).contains(Business)) {
      None
    } else {
      val nameValue = extractNameDetailsValue(answers, NameDetailsPage, traderDetails)
      row(nameValue, routes.UsePersonalDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode).url)
    }
  }

  def rowFromPurchaserDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber, traderDetails: Option[TraderInformation])(
    implicit messages: Messages
  ): Option[SummaryListRow] = {
    if (answers.get(PurchaserBusinessOrIndividualPage).contains(NonVatRegisteredBusiness)) {
      None
    } else {
      val nameValue = extractNameDetailsValue(answers, PurchaserNamePage, traderDetails)
      row(nameValue, routes.UsePurchaserDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode).url)
    }
  }

  def rowFromSupplierDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber)(implicit
    messages: Messages
  ): Option[SummaryListRow] = {
    if (answers.get(SupplierBusinessOrIndividualPage(supplierNumber)).contains(Business)) {
      None
    } else {
      val nameValue = extractNameDetailsValue(answers, SupplierNamePage(supplierNumber), None)
      row(nameValue, routes.SupplierNameController.onPageLoad(draftId, supplierNumber, CheckMode).url)
    }
  }

  // the client is always an organisation, so only the business name row is shown
  def rowFromClientDetails(): Option[SummaryListRow] = None

  private def row(name: String, redirectUrl: String)(implicit
    messages: Messages
  ): Option[SummaryListRow] = {
    Some(
      SummaryListRowViewModel(
        key = "supplierName.checkYourAnswersLabel",
        value = ValueViewModel(HtmlContent(name)),
        actions = Seq(
          ActionItemViewModel("site.change", redirectUrl)
            .withVisuallyHiddenText(messages("supplierName.change.hidden"))
        )
      )
    )
  }

  private def extractNameDetailsValue(answers: UserAnswers, nameDetailsPage: QuestionPage[NameDetails], traderDetails: Option[TraderInformation])(
    implicit messages: Messages
  ) = {
    if (traderDetails.isDefined) {
      traderDetails.flatMap(_.name).map(HtmlFormat.escape(_).body).getOrElse("")
    } else {
      answers.get(nameDetailsPage) match {
        case Some(name) =>
          Seq(name.title, name.firstName, name.lastName)
            .map(part => HtmlFormat.escape(part).body)
            .mkString("<br>")
        case None =>
          HtmlFormat.escape(messages("supplierDetailsCheckYourAnswers.notProvided")).body
      }
    }
  }

}

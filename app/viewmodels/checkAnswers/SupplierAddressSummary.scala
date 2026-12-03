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
import models.{Address, DraftId, NormalMode, SupplierNumber, TraderInformation, UserAnswers}
import pages.QuestionPage
import pages.sections.notifieraddress.AddressPage
import pages.sections.purchaseraddress.PurchaserAddressPage
import pages.sections.supplieraddress.SupplierAddressPage
import play.api.i18n.Messages
import play.twirl.api.HtmlFormat
import uk.gov.hmrc.govukfrontend.views.viewmodels.content.HtmlContent
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryListRow
import viewmodels.govuk.summarylist.*
import viewmodels.implicits.*

object SupplierAddressSummary {

  def rowFromPersonalDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber, traderDetails: Option[TraderInformation])(
    implicit messages: Messages
  ): Option[SummaryListRow] = {

    row(answers, AddressPage, routes.UsePersonalDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode).url, traderDetails)
  }

  def rowFromPurchaserDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber, traderDetails: Option[TraderInformation])(
    implicit messages: Messages
  ): Option[SummaryListRow] = {
    row(
      answers,
      PurchaserAddressPage,
      routes.UsePurchaserDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode).url,
      traderDetails
    )
  }

  def rowFromSupplierDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber)(implicit
    messages: Messages
  ): Option[SummaryListRow] = {
    row(
      answers,
      SupplierAddressPage(supplierNumber),
      routes.SupplierDetailsCheckYourAnswersController.onChangeAddress(draftId, supplierNumber).url,
      None
    )
  }

  def rowFromClientDetails(draftId: DraftId, supplierNumber: SupplierNumber, clientDetails: Option[TraderInformation])(implicit
    messages: Messages
  ): Option[SummaryListRow] = {
    val lines = clientDetails.map(_.addressLines).getOrElse(Seq.empty)
    val value =
      if (lines.isEmpty) HtmlFormat.escape(messages("supplierDetailsCheckYourAnswers.notProvided")).body
      else lines.map(line => HtmlFormat.escape(line).body).mkString("<br>")

    Some(
      SummaryListRowViewModel(
        key = "supplierAddressCheckYourAnswers.checkYourAnswersLabel",
        value = ValueViewModel(HtmlContent(value)),
        actions = Seq(
          ActionItemViewModel("site.change", routes.UseClientDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode).url)
            .withVisuallyHiddenText(messages("supplierAddressCheckYourAnswers.change.hidden"))
        )
      )
    )
  }

  private def row(answers: UserAnswers, addressPage: QuestionPage[Address], redirectUrl: String, traderDetails: Option[TraderInformation])(implicit
    messages: Messages
  ): Option[SummaryListRow] = {

    val value = if (traderDetails.isDefined) {
      traderDetails match {
        case Some(traderInfo) =>
          Seq(traderInfo.addressLine1, traderInfo.addressLine2, traderInfo.addressLine3, traderInfo.addressLine4, traderInfo.postcode)
            .map(_.getOrElse(""))
            .filter(_.nonEmpty)
            .map(line => HtmlFormat.escape(line).body)
            .mkString("<br>")
        case None =>
          Seq(messages("supplierDetailsCheckYourAnswers.notProvided"))
            .map(part => HtmlFormat.escape(part).body)
            .mkString("<br>")
      }
    } else {
      answers.get(addressPage) match {
        case Some(address) =>
          val countryLine = if (address.country.code == "GB") None else address.country.name

          (address.lines ++ address.postcode.toSeq ++ countryLine)
            .filter(_.nonEmpty)
            .map(line => HtmlFormat.escape(line).body)
            .mkString("<br>")
        case None =>
          Seq(messages("supplierDetailsCheckYourAnswers.notProvided"))
            .map(part => HtmlFormat.escape(part).body)
            .mkString("<br>")
      }
    }

    Some(
      SummaryListRowViewModel(
        key = "supplierAddressCheckYourAnswers.checkYourAnswersLabel",
        value = ValueViewModel(HtmlContent(value)),
        actions = Seq(
          ActionItemViewModel("site.change", redirectUrl)
            .withVisuallyHiddenText(messages("supplierAddressCheckYourAnswers.change.hidden"))
        )
      )
    )
  }
}

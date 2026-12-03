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
import models.{CheckMode, DraftId, NormalMode, SupplierNumber, UserAnswers}
import pages.QuestionPage
import pages.sections.initialquestions.{BusinessOrPrivatePage, PurchaserBusinessOrIndividualPage}
import pages.sections.notifierdetails.BusinessNamePage
import pages.sections.purchaserdetails.PurchaserBusinessNamePage
import pages.sections.supplierdetails.{SupplierBusinessNamePage, SupplierBusinessOrIndividualPage}
import play.api.i18n.Messages
import uk.gov.hmrc.govukfrontend.views.Aliases.Text
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryListRow
import viewmodels.govuk.summarylist.*
import viewmodels.implicits.*

object SupplierBusinessNameSummary {

  def rowFromPersonalDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber)(implicit
    messages: Messages
  ): Option[SummaryListRow] = {
    if (answers.get(BusinessOrPrivatePage).contains(Business)) {
      val nameValue = extractNameDetailsValue(answers, BusinessNamePage)
      Some(row(nameValue, routes.UsePersonalDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode).url))
    } else {
      None
    }
  }

  def rowFromPurchaserDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber)(implicit
    messages: Messages
  ): Option[SummaryListRow] = {
    if (answers.get(PurchaserBusinessOrIndividualPage).contains(NonVatRegisteredBusiness)) {
      val nameValue = extractNameDetailsValue(answers, PurchaserBusinessNamePage)
      Some(row(nameValue, routes.UsePurchaserDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode).url))
    } else {
      None
    }
  }

  def rowFromSupplierDetails(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber)(implicit
    messages: Messages
  ): Option[SummaryListRow] = {
    if (answers.get(SupplierBusinessOrIndividualPage(supplierNumber)).contains(Business)) {
      val nameValue = extractNameDetailsValue(answers, SupplierBusinessNamePage(supplierNumber))
      Some(row(nameValue, routes.SupplierBusinessNameController.onPageLoad(draftId, supplierNumber, CheckMode).url))
    } else {
      None
    }
  }

  def rowFromClientDetails(draftId: DraftId, clientName: Option[String], supplierNumber: SupplierNumber)(implicit
    messages: Messages
  ): Option[SummaryListRow] = {
    val nameValue = clientName.getOrElse(messages("supplierDetailsCheckYourAnswers.notProvided"))
    Some(row(nameValue, routes.UseClientDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode).url))
  }

  private def row(supplierBusinessName: String, redirectUrl: String)(implicit messages: Messages): SummaryListRow = {
    SummaryListRowViewModel(
      key = "supplierBusinessName.checkYourAnswersLabel",
      value = ValueViewModel(Text(supplierBusinessName)),
      actions = Seq(
        ActionItemViewModel("site.change", redirectUrl)
          .withVisuallyHiddenText(messages("supplierBusinessName.change.hidden"))
      )
    )
  }

  private def extractNameDetailsValue(answers: UserAnswers, businessNameDetailsPage: QuestionPage[String])(implicit messages: Messages) = {
    answers.get(businessNameDetailsPage) match {
      case Some(name) =>
        name
      case None =>
        messages("supplierDetailsCheckYourAnswers.notProvided")
    }
  }

}

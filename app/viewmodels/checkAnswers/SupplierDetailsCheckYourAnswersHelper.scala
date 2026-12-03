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

import models.{DraftId, SupplierNumber, TraderInformation, UserAnswers, UserContext}
import pages.QuestionPage
import pages.sections.supplierdetails.{UseClientDetailsAsSupplierPage, UsePersonalDetailsAsSupplierPage, UsePurchaserDetailsAsSupplierPage}
import play.api.i18n.Messages
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryList
import viewmodels.govuk.summarylist.*

object SupplierDetailsCheckYourAnswersHelper {

  def buildSummaryList(
    draftId: DraftId,
    userContext: UserContext,
    answers: UserAnswers,
    supplierNumber: SupplierNumber,
    traderDetails: Option[TraderInformation]
  )(implicit
    messages: Messages
  ): SummaryList =
    SummaryListViewModel(rows = buildRows(draftId, userContext, answers, supplierNumber, traderDetails))

  private def buildRows(
    draftId: DraftId,
    userContext: UserContext,
    answers: UserAnswers,
    supplierNumber: SupplierNumber,
    traderDetails: Option[TraderInformation]
  )(implicit messages: Messages) = {

    if (isUsingClientDetails(answers, supplierNumber)) {
      Seq(
        SupplierBusinessNameSummary
          .rowFromClientDetails(draftId, traderDetails.flatMap(_.name).orElse(userContext.selectedClient.flatMap(_.name)), supplierNumber),
        SupplierNameSummary.rowFromClientDetails(),
        SupplierAddressSummary.rowFromClientDetails(draftId, supplierNumber, traderDetails)
      ).flatten
    } else if (isUsingPersonalDetails(answers, supplierNumber)) {
      Seq(
        SupplierBusinessNameSummary.rowFromPersonalDetails(draftId, answers, supplierNumber),
        SupplierNameSummary.rowFromPersonalDetails(draftId, answers, supplierNumber, traderDetails),
        SupplierAddressSummary.rowFromPersonalDetails(draftId, answers, supplierNumber, traderDetails)
      ).flatten
    } else if (isUsingPurchaserDetails(answers, supplierNumber)) {
      Seq(
        SupplierBusinessNameSummary.rowFromPurchaserDetails(draftId, answers, supplierNumber),
        SupplierNameSummary.rowFromPurchaserDetails(draftId, answers, supplierNumber, traderDetails),
        SupplierAddressSummary.rowFromPurchaserDetails(draftId, answers, supplierNumber, traderDetails)
      ).flatten
    } else {
      Seq(
        SupplierBusinessOrIndividualSummary.row(draftId, answers, supplierNumber),
        SupplierBusinessNameSummary.rowFromSupplierDetails(draftId, answers, supplierNumber),
        SupplierNameSummary.rowFromSupplierDetails(draftId, answers, supplierNumber),
        SupplierAddressSummary.rowFromSupplierDetails(draftId, answers, supplierNumber),
        SupplierVatRegisteredSummary.row(draftId, answers, supplierNumber),
        SupplierVatRegistrationNumberSummary.row(draftId, answers, supplierNumber)
      ).flatten
    }

  }

  private def isAnswerTrue(answers: UserAnswers, page: QuestionPage[Boolean]): Boolean = answers.get(page).contains(true)

  private def isUsingPersonalDetails(answers: UserAnswers, supplierNumber: SupplierNumber): Boolean = {
    isAnswerTrue(answers, UsePersonalDetailsAsSupplierPage(supplierNumber))
  }
  private def isUsingPurchaserDetails(answers: UserAnswers, supplierNumber: SupplierNumber): Boolean = {
    isAnswerTrue(answers, UsePurchaserDetailsAsSupplierPage(supplierNumber))
  }
  private def isUsingClientDetails(answers: UserAnswers, supplierNumber: SupplierNumber): Boolean = {
    isAnswerTrue(answers, UseClientDetailsAsSupplierPage(supplierNumber))
  }

}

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

import base.SpecBase
import controllers.supplierdetails.routes
import models.{CheckMode, SupplierNumber, UserAnswers, VatNumberDetails}
import pages.sections.supplierdetails.SupplierVatRegistrationNumberPage
import play.api.Application
import play.api.i18n.Messages

class SupplierVatRegistrationNumberSummarySpec extends SpecBase {

  val app: Application        = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val msgs: Messages = messages(app)

  "SupplierVatRegistrationNumberSummary" - {

    "must return a summary with the vat details parts stacked on separate lines and a single change link" in {
      val userAnswers =
        UserAnswers(userAnswersId).set(SupplierVatRegistrationNumberPage(SupplierNumber(1)), VatNumberDetails("FR", "12312312311")).success.value

      val result = SupplierVatRegistrationNumberSummary.row(testDraftId, userAnswers, SupplierNumber(1)).value
      val value  = result.value.content.asHtml.toString

      result.key.content.asHtml.toString must include(msgs("supplierVatRegistrationDetails.checkYourAnswersLabel"))
      value                              must (include("France") and include("12312312311") and include("<br>"))
      result.actions.value.items.head.href mustBe routes.SupplierVatRegistrationDetailsController
        .onPageLoad(testDraftId, SupplierNumber(1), CheckMode)
        .url
    }

    "must return None when the answer is not present" in {

      val userAnswers = UserAnswers(userAnswersId)

      SupplierVatRegistrationNumberSummary.row(testDraftId, userAnswers, SupplierNumber(1)) mustBe None
    }
  }
}

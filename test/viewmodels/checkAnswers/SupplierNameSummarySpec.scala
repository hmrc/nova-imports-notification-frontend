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
import models.BusinessOrPrivateIndividual.{Business, PrivateIndividual}
import models.PurchaserBusinessOrIndividual.NonVatRegisteredBusiness
import models.{CheckMode, NameDetails, NormalMode, SupplierNumber, TraderInformation, UserAnswers}
import pages.sections.initialquestions.{BusinessOrPrivatePage, PurchaserBusinessOrIndividualPage}
import pages.sections.notifierdetails.{BusinessNamePage, NameDetailsPage}
import pages.sections.purchaserdetails.{PurchaserBusinessNamePage, PurchaserNamePage}
import pages.sections.supplierdetails.{SupplierBusinessOrIndividualPage, SupplierNamePage}
import play.api.Application
import play.api.i18n.Messages

class SupplierNameSummarySpec extends SpecBase {

  val app: Application        = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val msgs: Messages = messages(app)

  "SupplierNameSummary" - {

    "must return nothing when using client details, as the client is always a business" in {
      SupplierNameSummary.rowFromClientDetails() mustBe None
    }

    "must return a summary with the name parts stacked on separate lines and a single change link when using Private Individuals personal name details" in {
      val userAnswers = UserAnswers(userAnswersId)
        .unsafeSet(NameDetailsPage, NameDetails("Mr", "John", "Smith"))

      val result = SupplierNameSummary.rowFromPersonalDetails(testDraftId, userAnswers, SupplierNumber(1), None).value
      val value  = result.value.content.asHtml.toString

      result.key.content.asHtml.toString must include(msgs("supplierName.checkYourAnswersLabel"))
      value                              must (include("Mr") and include("John") and include("Smith") and include("<br>"))
      result.actions.value.items.head.href mustBe routes.UsePersonalDetailsAsSupplierController
        .onPageLoad(testDraftId, SupplierNumber(1), NormalMode)
        .url
    }

    "must nothing when using own details as a business" in {
      val userAnswers = UserAnswers(userAnswersId)
        .unsafeSet(BusinessNamePage, "Bis")
        .unsafeSet(BusinessOrPrivatePage, Business)

      val result = SupplierNameSummary.rowFromPersonalDetails(testDraftId, userAnswers, SupplierNumber(3), None)
      result mustBe None
    }

    "must return a summary with the name parts stacked on separate lines and a single change link when using Private Individuals purchaser name details" in {
      val userAnswers = UserAnswers(userAnswersId)
        .unsafeSet(PurchaserNamePage, NameDetails("Mr", "Adam", "Smith"))

      val result = SupplierNameSummary.rowFromPurchaserDetails(testDraftId, userAnswers, SupplierNumber(2), None).value
      val value  = result.value.content.asHtml.toString

      result.key.content.asHtml.toString must include(msgs("supplierName.checkYourAnswersLabel"))
      value                              must (include("Mr") and include("Adam") and include("Smith") and include("<br>"))
      result.actions.value.items.head.href mustBe routes.UsePurchaserDetailsAsSupplierController
        .onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
        .url
    }

    "must nothing when using purchasers details when the purchaser is a business" in {
      val userAnswers = UserAnswers(userAnswersId)
        .unsafeSet(PurchaserBusinessNamePage, "Bis")
        .unsafeSet(PurchaserBusinessOrIndividualPage, NonVatRegisteredBusiness)

      val result = SupplierNameSummary.rowFromPurchaserDetails(testDraftId, userAnswers, SupplierNumber(3), None)
      result mustBe None
    }

    "must return a summary with the name parts stacked on separate lines and a single change link using supplier name details" in {
      val userAnswers = UserAnswers(userAnswersId)
        .unsafeSet(SupplierNamePage(SupplierNumber(3)), NameDetails("Mr", "Tom", "Smith"))
        .unsafeSet(SupplierBusinessOrIndividualPage(SupplierNumber(3)), PrivateIndividual)

      val result = SupplierNameSummary.rowFromSupplierDetails(testDraftId, userAnswers, SupplierNumber(3)).value
      val value  = result.value.content.asHtml.toString

      result.key.content.asHtml.toString must include(msgs("supplierName.checkYourAnswersLabel"))
      value                              must (include("Mr") and include("Tom") and include("Smith") and include("<br>"))
      result.actions.value.items.head.href mustBe routes.SupplierNameController.onPageLoad(testDraftId, SupplierNumber(3), CheckMode).url
    }

    "must return nothing when supplier is a Business" in {
      val userAnswers =
        UserAnswers(userAnswersId)
          .unsafeSet(SupplierNamePage(SupplierNumber(3)), NameDetails("Mr", "Tom", "Smith"))
          .unsafeSet(SupplierBusinessOrIndividualPage(SupplierNumber(3)), Business)

      val result = SupplierNameSummary.rowFromSupplierDetails(testDraftId, userAnswers, SupplierNumber(3))
      result mustBe None
    }

    "must return Not Provided when the answer is not present when using personal name details" in {
      val result = SupplierNameSummary.rowFromPersonalDetails(testDraftId, UserAnswers(userAnswersId), SupplierNumber(1), None).value
      val value  = result.value.content.asHtml.toString
      result.key.content.asHtml.toString must include(msgs("supplierName.checkYourAnswersLabel"))
      value                              must include(msgs("supplierDetailsCheckYourAnswers.notProvided"))
    }

    "must return Not Provided when the answer is not present when using purchaser name details" in {
      val result = SupplierNameSummary.rowFromPurchaserDetails(testDraftId, UserAnswers(userAnswersId), SupplierNumber(2), None).value
      val value  = result.value.content.asHtml.toString
      result.key.content.asHtml.toString must include(msgs("supplierName.checkYourAnswersLabel"))
      value                              must include(msgs("supplierDetailsCheckYourAnswers.notProvided"))
    }

    "must return Not Provided when the answer is not present when using supplier name details" in {
      val userAnswers =
        UserAnswers(userAnswersId).unsafeSet(SupplierBusinessOrIndividualPage(SupplierNumber(3)), PrivateIndividual)
      val result = SupplierNameSummary.rowFromSupplierDetails(testDraftId, userAnswers, SupplierNumber(3)).value
      val value  = result.value.content.asHtml.toString
      result.key.content.asHtml.toString must include(msgs("supplierName.checkYourAnswersLabel"))
      value                              must include(msgs("supplierDetailsCheckYourAnswers.notProvided"))
    }

    "must display trader information name if provided" in {
      val userAnswers = UserAnswers(userAnswersId)
        .unsafeSet(NameDetailsPage, NameDetails("Mr", "John", "Smith"))
      val traderInfo = TraderInformation(
        traderName = Some("Trader Name"),
        tradingName = None,
        addressLine1 = Some("55 Low Street"),
        addressLine2 = Some("Derby"),
        addressLine3 = None,
        addressLine4 = None,
        postcode = Some("DE21 9GC")
      )

      val result = SupplierNameSummary.rowFromPersonalDetails(testDraftId, userAnswers, SupplierNumber(1), Some(traderInfo)).value
      val value  = result.value.content.asHtml.toString

      result.key.content.asHtml.toString must include(msgs("supplierName.checkYourAnswersLabel"))
      value                              must include("Trader Name")
      result.actions.value.items.head.href mustBe routes.UsePersonalDetailsAsSupplierController
        .onPageLoad(testDraftId, SupplierNumber(1), NormalMode)
        .url
    }

    "must escape special characters in the trader information name" in {
      val traderInfo = TraderInformation(
        traderName = Some("Smith & <Sons>"),
        tradingName = None,
        addressLine1 = Some("55 Low Street"),
        addressLine2 = Some("Derby"),
        addressLine3 = None,
        addressLine4 = None,
        postcode = Some("DE21 9GC")
      )

      val result = SupplierNameSummary.rowFromPersonalDetails(testDraftId, UserAnswers(userAnswersId), SupplierNumber(1), Some(traderInfo)).value

      result.value.content.asHtml.toString mustBe "Smith &amp; &lt;Sons&gt;"
    }

  }
}

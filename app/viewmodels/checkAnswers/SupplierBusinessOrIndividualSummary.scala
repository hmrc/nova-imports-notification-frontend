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
import models.{BusinessOrPrivateIndividual, CheckMode, DraftId, SupplierNumber, UserAnswers}
import pages.sections.supplierdetails.SupplierBusinessOrIndividualPage
import play.api.i18n.Messages
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryListRow
import viewmodels.govuk.summarylist.*
import viewmodels.implicits.*

object SupplierBusinessOrIndividualSummary {

  def row(draftId: DraftId, answers: UserAnswers, supplierNumber: SupplierNumber)(implicit messages: Messages): Option[SummaryListRow] =
    answers.get(SupplierBusinessOrIndividualPage(supplierNumber)).map { answer =>

      val value = answer match {
        case BusinessOrPrivateIndividual.Business          => "supplierBusinessOrIndividual.radio.business"
        case BusinessOrPrivateIndividual.PrivateIndividual => "supplierBusinessOrIndividual.radio.privateIndividual"
      }

      SummaryListRowViewModel(
        key = "supplierBusinessOrIndividual.checkYourAnswersLabel",
        value = ValueViewModel(value),
        actions = Seq(
          ActionItemViewModel("site.change", routes.SupplierBusinessOrIndividualController.onPageLoad(draftId, supplierNumber, CheckMode).url)
            .withVisuallyHiddenText(messages("supplierBusinessOrIndividual.change.hidden"))
        )
      )
    }
}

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

import controllers.initialquestions.routes
import models.{CheckMode, DraftId, PurchaserBusinessOrIndividual, UserAnswers}
import pages.sections.initialquestions.PurchaserBusinessOrIndividualPage
import play.api.i18n.Messages
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryListRow
import viewmodels.govuk.summarylist.*
import viewmodels.implicits.*

object PurchaserBusinessOrIndividualSummary {

  def row(draftId: DraftId, answers: UserAnswers)(implicit messages: Messages): Option[SummaryListRow] =
    answers.get(PurchaserBusinessOrIndividualPage).map { answer =>

      val value = answer match {
        case PurchaserBusinessOrIndividual.NonVatRegisteredBusiness          => messages("purchaserBusinessOrIndividual.radio.business")
        case PurchaserBusinessOrIndividual.NonVatRegisteredPrivateIndividual =>
          messages("purchaserBusinessOrIndividual.radio.privateIndividual")
      }

      SummaryListRowViewModel(
        key = "purchaserBusinessOrIndividual.checkYourAnswersLabel",
        value = ValueViewModel(value),
        actions = Seq(
          ActionItemViewModel("site.change", routes.PurchaserBusinessOrIndividualController.onPageLoad(draftId, CheckMode).url)
            .withVisuallyHiddenText(messages("purchaserBusinessOrIndividual.change.hidden"))
        )
      )
    }
}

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

import models.{DraftId, NovaUserType, PurchaserOrOnBehalf, UserAnswers, UserContext}
import pages.sections.initialquestions.NotifyingAsPurchaserPage
import play.api.i18n.Messages
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryList
import viewmodels.govuk.summarylist.*

object InitialQuestionsCheckYourAnswersHelper {

  def buildSummaryList(draftId: DraftId, userContext: UserContext, answers: UserAnswers)(implicit messages: Messages): SummaryList =
    SummaryListViewModel(rows = buildRows(draftId, userContext, answers))

  private def buildRows(draftId: DraftId, userContext: UserContext, answers: UserAnswers)(implicit messages: Messages) =
    userContext.userType match {
      case NovaUserType.VatRegisteredOrganisation =>
        Seq(
          VehicleFromEuSummary.row(draftId, answers),
          VehicleBusinessUseSummary.row(draftId, answers)
        ).flatten

      case NovaUserType.Agent if userContext.isAgentWithClient =>
        Seq(
          VehicleFromEuSummary.row(draftId, answers),
          AgentVehicleBusinessUseSummary.row(draftId, answers)
        ).flatten

      case _ =>
        val conditionalRow = answers.get(NotifyingAsPurchaserPage) match {
          case Some(PurchaserOrOnBehalf.OnBehalfOfPurchaser) => PurchaserBusinessOrIndividualSummary.row(draftId, answers)
          case _                                             => None
        }
        Seq(
          VehicleFromEuSummary.row(draftId, answers),
          BusinessPrivateSummary.row(draftId, answers),
          PurchaseOrOnBehalfSummary.row(draftId, answers),
          conditionalRow
        ).flatten
    }
}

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

package models

import pages.sections.initialquestions.VehicleBusinessUsePage
import pages.AgentSelectedClientPage
import pages.sections.introduction.NotDeregisteredPage
import uk.gov.hmrc.auth.core.{AffinityGroup, Enrolments}

final case class UserContext(
  userType: NovaUserType,
  selectedClient: Option[AgentSelectedClient],
  notDeregistered: Boolean,
  isAgentWithClientNoEnrolments: Boolean,
  agentHasVatAgentEnrolment: Boolean,
  isForBusinessUse: Boolean,
  onDeregisteredJourney: Boolean = false
) {
  def isAgent: Boolean                     = userType == NovaUserType.Agent
  def isAgentWithClient: Boolean           = isAgent && selectedClient.isDefined
  def isAgentWithoutClient: Boolean        = isAgent && selectedClient.isEmpty
  def isVatRegisteredOrganisation: Boolean = userType == NovaUserType.VatRegisteredOrganisation
  def isVatAgentWithoutClient: Boolean     = isAgentWithoutClient && agentHasVatAgentEnrolment
  def isNonVatAgentWithoutClient: Boolean  = isAgentWithoutClient && !agentHasVatAgentEnrolment

  def isDeregisteredUser: Boolean = !notDeregistered

  def isDeregisteredOrganisation: Boolean = isVatRegisteredOrganisation && onDeregisteredJourney

  def usesTraderDetails: Boolean = isVatRegisteredOrganisation && isForBusinessUse
}

object UserContext {

  def from(affinityGroup: AffinityGroup, enrolments: Enrolments, userAnswers: UserAnswers): UserContext =
    forClient(affinityGroup, enrolments, userAnswers, userAnswers.get(AgentSelectedClientPage))

  def forClient(
    affinityGroup: AffinityGroup,
    enrolments: Enrolments,
    userAnswers: UserAnswers,
    selectedClient: Option[AgentSelectedClient]
  ): UserContext =
    UserContext(
      userType = NovaUserType.from(affinityGroup, enrolments),
      selectedClient = selectedClient,
      notDeregistered = userAnswers.get(NotDeregisteredPage).getOrElse(true),
      isAgentWithClientNoEnrolments =
        affinityGroup == AffinityGroup.Agent && selectedClient.isDefined && !enrolments.enrolments.exists(_.isActivated),
      agentHasVatAgentEnrolment = affinityGroup == AffinityGroup.Agent && enrolments.getEnrolment("HMCE-VAT-AGNT").exists(_.isActivated),
      isForBusinessUse = userAnswers.get(VehicleBusinessUsePage).getOrElse(false),
      onDeregisteredJourney = onDeregisteredJourney(userAnswers)
    )

  // drafts started before deregistration have a business use answer and stay on the VAT-registered journey
  def onDeregisteredJourney(userAnswers: UserAnswers): Boolean =
    userAnswers.get(NotDeregisteredPage).contains(false) && userAnswers.get(VehicleBusinessUsePage).isEmpty

  val agentMustHaveClient: UserContext => Boolean =
    ctx => !ctx.isAgent || ctx.selectedClient.isDefined
}

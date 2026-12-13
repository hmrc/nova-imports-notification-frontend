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

package controllers.actions

import com.google.inject.Inject
import models.{DraftId, UserAnswers, UserContext}
import javax.inject.Named
import models.requests.{DataRequest, OptionalDataRequest}
import play.api.mvc.{ActionBuilder, AnyContent, DefaultActionBuilder}

class Actions @Inject() (
  actionBuilder: DefaultActionBuilder,
  @Named("standard") identify: IdentifierAction,
  @Named("vatTrader") identifyVatTrader: IdentifierAction,
  @Named("novaAgent") identifyNovaAgent: IdentifierAction,
  getUserData: UserRecordRetrievalAction,
  getDraftData: DraftDataRetrieval,
  requireData: DataRequiredAction,
  guard: GuardAction
) {
  def authAndGetOptionalUserData(): ActionBuilder[OptionalDataRequest, AnyContent] =
    actionBuilder
      .andThen(identify)
      .andThen(getUserData)

  def novaAgentAuthAndGetOptionalUserData(): ActionBuilder[OptionalDataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyNovaAgent)
      .andThen(getUserData)

  def novaAgentAuthAndGetUserData(): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyNovaAgent)
      .andThen(getUserData)
      .andThen(requireData)

  def authAndGetDraftData(draftId: DraftId): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identify)
      .andThen(getDraftData(draftId))
      .andThen(requireData)

  def authAndGetDraftDataWithUserTypeGuard(draftId: DraftId, predicate: DataRequest[?] => Boolean): ActionBuilder[DataRequest, AnyContent] =
    authAndGetDraftData(draftId).andThen(guard.forUserTypeAndAnswers(predicate))

  def authAndGetDraftDataWithGuard(draftId: DraftId, predicate: UserAnswers => Boolean): ActionBuilder[DataRequest, AnyContent] =
    authAndGetDraftData(draftId).andThen(guard(predicate))

  def vatTraderAuthAndGetDraftDataWithGuard(draftId: DraftId, predicate: UserAnswers => Boolean): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyVatTrader)
      .andThen(getDraftData(draftId))
      .andThen(requireData)
      .andThen(guard(predicate))

  def novaAgentAuthAndGetDraftDataRequiringClientWithGuard(
    draftId: DraftId,
    predicate: UserAnswers => Boolean
  ): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyNovaAgent)
      .andThen(getDraftData(draftId))
      .andThen(requireData)
      .andThen(guard.forUserContext(UserContext.agentMustHaveClient))
      .andThen(guard(predicate))

  def vatTraderAuthAndGetDraftDataWithUserTypeGuard(draftId: DraftId, predicate: DataRequest[?] => Boolean): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyVatTrader)
      .andThen(getDraftData(draftId))
      .andThen(requireData)
      .andThen(guard.forUserTypeAndAnswers(predicate))

}

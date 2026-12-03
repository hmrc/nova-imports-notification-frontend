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
import play.api.mvc.{ActionBuilder, AnyContent, Call, DefaultActionBuilder}

class Actions @Inject() (
  actionBuilder: DefaultActionBuilder,
  @Named("standard") identify: IdentifierAction,
  @Named("vatTrader") identifyVatTrader: IdentifierAction,
  @Named("novaAgent") identifyNovaAgent: IdentifierAction,
  @Named("ogd") identifyOgd: IdentifierAction,
  getUserData: UserRecordRetrievalAction,
  getDraftData: DraftDataRetrieval,
  requireData: DataRequiredAction,
  guard: GuardAction
) {
  def authAndGetOptionalData(): ActionBuilder[OptionalDataRequest, AnyContent] =
    actionBuilder
      .andThen(identify)
      .andThen(getUserData)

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

  def vatTraderAuthAndGetDraftDataWithUserTypeGuard(draftId: DraftId, predicate: DataRequest[?] => Boolean): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyVatTrader)
      .andThen(getDraftData(draftId))
      .andThen(requireData)
      .andThen(guard.forUserTypeAndAnswers(predicate))

  def authAndGetData(): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identify)
      .andThen(getUserData)
      .andThen(requireData)

  def vatTraderAuthAndGetData(): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyVatTrader)
      .andThen(getUserData)
      .andThen(requireData)

  def ogdAuthAndGetData(): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyOgd)
      .andThen(getUserData)
      .andThen(requireData)

  def novaAgentAuthAndGetOptionalData(): ActionBuilder[OptionalDataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyNovaAgent)
      .andThen(getUserData)

  def novaAgentAuthAndGetData(): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyNovaAgent)
      .andThen(getUserData)
      .andThen(requireData)

  def novaAgentAuthAndGetDataRequiringClient(): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyNovaAgent)
      .andThen(getUserData)
      .andThen(requireData)
      .andThen(guard.forUserContext(UserContext.agentMustHaveClient))

  def novaAgentAuthAndGetDataRequiringClient(onClientMissing: Call): ActionBuilder[DataRequest, AnyContent] =
    actionBuilder
      .andThen(identifyNovaAgent)
      .andThen(getUserData)
      .andThen(requireData)
      .andThen(guard.forUserContext(UserContext.agentMustHaveClient, onClientMissing))

  def authAndGetDataWithGuard(predicate: UserAnswers => Boolean): ActionBuilder[DataRequest, AnyContent] =
    authAndGetData().andThen(guard(predicate))

  def authAndGetDataWithUserTypeGuard(predicate: DataRequest[?] => Boolean): ActionBuilder[DataRequest, AnyContent] =
    authAndGetData().andThen(guard.forUserTypeAndAnswers(predicate))

  def vatTraderAuthAndGetDataWithUserTypeGuard(predicate: DataRequest[?] => Boolean): ActionBuilder[DataRequest, AnyContent] =
    vatTraderAuthAndGetData().andThen(guard.forUserTypeAndAnswers(predicate))

  def vatTraderAuthAndGetDataWithGuard(predicate: UserAnswers => Boolean): ActionBuilder[DataRequest, AnyContent] =
    vatTraderAuthAndGetData().andThen(guard(predicate))

  def ogdAuthAndGetDataWithGuard(predicate: UserAnswers => Boolean): ActionBuilder[DataRequest, AnyContent] =
    ogdAuthAndGetData().andThen(guard(predicate))

  def authAndGetDataWithUserContextGuard(predicate: UserContext => Boolean): ActionBuilder[DataRequest, AnyContent] =
    authAndGetData().andThen(guard.forUserContext(predicate))

  def authAndGetDataRequiringClient(): ActionBuilder[DataRequest, AnyContent] =
    authAndGetDataWithUserContextGuard(UserContext.agentMustHaveClient)

  def novaAgentAuthAndGetDataRequiringClientWithGuard(predicate: UserAnswers => Boolean): ActionBuilder[DataRequest, AnyContent] =
    novaAgentAuthAndGetDataRequiringClient().andThen(guard(predicate))
}

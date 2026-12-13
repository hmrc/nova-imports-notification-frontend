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

package base

import controllers.actions.*
import models.{AgentSelectedClient, ClientRef, DraftId, UserAnswers}
import pages.AgentClientsPage
import play.api.libs.json.Writes
import queries.Settable
import org.scalatest.concurrent.{IntegrationPatience, ScalaFutures}
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatest.{OptionValues, TryValues}
import play.api.Application
import play.api.i18n.{Messages, MessagesApi}
import com.google.inject.name.Names
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.test.FakeRequest

trait SpecBase extends AnyFreeSpec with Matchers with TryValues with OptionValues with ScalaFutures with IntegrationPatience {

  val userAnswersId: String = "id"

  // Draft ids are digits, as in the /notification/:draftId URLs
  val testDraftId: DraftId = DraftId("12345")

  def emptyUserAnswers: UserAnswers = UserAnswers(userAnswersId)

  val testClientRef: ClientRef = ClientRef("0b6d6f8e-3c1a-4f6e-9a2b-5d7c8e9f1a2b")

  // A user record on which the agent has selected this client, as testClientRef
  def userRecordWithClient(client: AgentSelectedClient, answers: UserAnswers = emptyUserAnswers): UserAnswers =
    answers.set(AgentClientsPage, Map(testClientRef.value -> client)).get

  extension (answers: UserAnswers)
    def unsafeSet[A](page: Settable[A], value: A)(using Writes[A]): UserAnswers =
      answers.set(page, value).success.value

  def messages(app: Application): Messages = app.injector.instanceOf[MessagesApi].preferred(FakeRequest())

  def govukLink(href: String, text: String): String =
    s"""<a class="govuk-link" href="$href">$text</a>"""

  protected def applicationBuilder(userAnswers: Option[UserAnswers] = None): GuiceApplicationBuilder =
    baseApplicationBuilder(userAnswers)
      .overrides(bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction])

  protected def applicationBuilderWithAgentAsNovaAgent(userAnswers: Option[UserAnswers] = None): GuiceApplicationBuilder =
    baseApplicationBuilder(userAnswers)
      .overrides(bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeAgentIdentifierAction])

  protected def applicationBuilderWithVatTrader(userAnswers: Option[UserAnswers] = None): GuiceApplicationBuilder =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeVatTraderIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeVatTraderIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeVatTraderIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeAgentIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[UserRecordRetrievalAction].toInstance(new FakeUserRecordRetrievalAction(userAnswers)),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers))
      )

  private def baseApplicationBuilder(userAnswers: Option[UserAnswers]): GuiceApplicationBuilder =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[UserRecordRetrievalAction].toInstance(new FakeUserRecordRetrievalAction(userAnswers)),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers))
      )
}

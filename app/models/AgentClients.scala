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

import pages.AgentClientsPage

import scala.util.Try

// The user record's ClientRef -> client mapping. A client keeps the same ref for the whole session,
// so two tabs on the same client share a ref and selecting the client again reuses it.
object AgentClients {

  def find(userRecord: UserAnswers, clientRef: ClientRef): Option[AgentSelectedClient] =
    userRecord.get(AgentClientsPage).flatMap(_.get(clientRef.value))

  // The ref for this client, adding it (or refreshing its name) when needed
  def refFor(userRecord: UserAnswers, client: AgentSelectedClient): Try[(UserAnswers, ClientRef)] = {
    val clients  = userRecord.get(AgentClientsPage).getOrElse(Map.empty)
    val existing = clients.collectFirst { case (ref, known) if known.vrn == client.vrn => (ref, known) }
    existing match {
      case Some((ref, known)) if client.name.isEmpty || known.name == client.name =>
        scala.util.Success((userRecord, ClientRef(ref)))
      case Some((ref, _)) =>
        userRecord.set(AgentClientsPage, clients.updated(ref, client)).map((_, ClientRef(ref)))
      case None =>
        val ref = ClientRef.generate()
        userRecord.set(AgentClientsPage, clients.updated(ref.value, client)).map((_, ref))
    }
  }
}

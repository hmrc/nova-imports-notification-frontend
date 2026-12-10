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

import play.api.mvc.QueryStringBindable

import java.util.UUID

final case class ClientRef(value: String)

object ClientRef {

  def generate(): ClientRef = ClientRef(UUID.randomUUID().toString)

  private val validClientRef = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$".r

  implicit val queryBindable: QueryStringBindable[ClientRef] = new QueryStringBindable[ClientRef] {

    override def bind(key: String, params: Map[String, Seq[String]]): Option[Either[String, ClientRef]] =
      params.get(key).flatMap(_.headOption).map { value =>
        if (validClientRef.matches(value)) Right(ClientRef(value)) else Left(s"Invalid client reference for $key")
      }

    override def unbind(key: String, clientRef: ClientRef): String =
      QueryStringBindable.bindableString.unbind(key, clientRef.value)
  }
}

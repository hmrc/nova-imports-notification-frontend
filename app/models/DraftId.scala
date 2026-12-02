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

import play.api.libs.json.{Format, JsString, Reads, Writes}
import play.api.mvc.PathBindable

final case class DraftId(value: String)

object DraftId {
  implicit val format: Format[DraftId] =
    Format(Reads.StringReads.map(DraftId(_)), Writes(id => JsString(id.value)))

  private val validDraftId = "^[0-9]{1,19}$".r

  implicit val pathBindable: PathBindable[DraftId] = new PathBindable[DraftId] {

    override def bind(key: String, value: String): Either[String, DraftId] =
      if (validDraftId.matches(value)) Right(DraftId(value)) else Left(s"Invalid draft id for $key")

    override def unbind(key: String, draftId: DraftId): String = draftId.value
  }
}

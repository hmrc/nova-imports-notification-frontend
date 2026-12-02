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

import org.scalatest.EitherValues
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import play.api.mvc.PathBindable

class DraftIdSpec extends AnyFreeSpec with Matchers with EitherValues {

  private val binder = implicitly[PathBindable[DraftId]]

  "DraftId path binding" - {

    "must bind a numeric draft id" in {
      binder.bind("draftId", "1913073099").value mustEqual DraftId("1913073099")
    }

    "must not bind anything other than digits" in {
      Seq("", "abc", "123abc", "12 34", "-1", "../123", "1" * 20).foreach { value =>
        binder.bind("draftId", value).isLeft mustBe true
      }
    }

    "must unbind to the draft id" in {
      binder.unbind("draftId", DraftId("12345")) mustEqual "12345"
    }
  }
}

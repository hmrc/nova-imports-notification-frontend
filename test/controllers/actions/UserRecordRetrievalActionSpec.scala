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

import base.SpecBase
import models.UserAnswers
import models.requests.{IdentifierRequest, OptionalDataRequest}
import org.mockito.Mockito.*
import org.scalatestplus.mockito.MockitoSugar
import play.api.test.FakeRequest
import repositories.SessionRepository
import uk.gov.hmrc.auth.core.{AffinityGroup, Enrolments}

import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.Future

class UserRecordRetrievalActionSpec extends SpecBase with MockitoSugar {

  class UserRecordHarness(sessionRepository: SessionRepository) extends UserRecordRetrievalActionImpl(sessionRepository) {
    def callTransform[A](request: IdentifierRequest[A]): Future[OptionalDataRequest[A]] = transform(request)
  }

  "User Record Retrieval Action" - {

    "must load only the user's own record" in {

      val sessionRepository = mock[SessionRepository]
      when(sessionRepository.get("id")) thenReturn Future(Some(UserAnswers("id")))
      val action = new UserRecordHarness(sessionRepository)

      val result = action.callTransform(IdentifierRequest(FakeRequest(), "id", AffinityGroup.Agent, Enrolments(Set.empty))).futureValue

      result.userAnswers.map(_.id) mustBe Some("id")
    }

    "must set userAnswers to 'None' when the user has no record" in {

      val sessionRepository = mock[SessionRepository]
      when(sessionRepository.get("id")) thenReturn Future(None)
      val action = new UserRecordHarness(sessionRepository)

      val result = action.callTransform(IdentifierRequest(FakeRequest(), "id", AffinityGroup.Agent, Enrolments(Set.empty))).futureValue

      result.userAnswers must not be defined
    }
  }
}

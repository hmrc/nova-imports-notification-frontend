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
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.*
import org.scalatestplus.mockito.MockitoSugar
import play.api.test.FakeRequest
import repositories.SessionRepository
import uk.gov.hmrc.auth.core.{AffinityGroup, Enrolments}

import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.Future

class DataRetrievalActionSpec extends SpecBase with MockitoSugar {

  class Harness(sessionRepository: SessionRepository) extends DataRetrievalActionImpl(sessionRepository) {
    def callTransform[A](request: IdentifierRequest[A]): Future[OptionalDataRequest[A]] = transform(request)
  }

  "Data Retrieval Action (current draft, or the user's record before a draft)" - {

    "when there is no data in the cache" - {

      "must set userAnswers to 'None' in the request" in {

        val sessionRepository = mock[SessionRepository]
        when(sessionRepository.getCurrent("id")) thenReturn Future(None)
        val action = new Harness(sessionRepository)

        val result = action.callTransform(IdentifierRequest(FakeRequest(), "id", AffinityGroup.Individual, Enrolments(Set.empty))).futureValue

        result.userAnswers must not be defined
      }
    }

    "when there is data in the cache" - {

      "must build a userAnswers object and add it to the request" in {

        val sessionRepository = mock[SessionRepository]
        when(sessionRepository.getCurrent("id")) thenReturn Future(Some(UserAnswers("id")))
        val action = new Harness(sessionRepository)

        val result = action.callTransform(new IdentifierRequest(FakeRequest(), "id", AffinityGroup.Individual, Enrolments(Set.empty))).futureValue

        result.userAnswers mustBe defined
      }
    }

    "when the session lookup fails" - {

      "must return a failed future with the exception" in {

        val sessionRepository = mock[SessionRepository]
        when(sessionRepository.getCurrent("id")) thenReturn Future.failed(new RuntimeException("mongo error"))
        val action = new Harness(sessionRepository)

        val result = action.callTransform(IdentifierRequest(FakeRequest(), "id", AffinityGroup.Individual, Enrolments(Set.empty)))

        result.failed.futureValue mustBe a[RuntimeException]
      }
    }
  }

  class UserRecordHarness(sessionRepository: SessionRepository) extends UserRecordRetrievalActionImpl(sessionRepository) {
    def callTransform[A](request: IdentifierRequest[A]): Future[OptionalDataRequest[A]] = transform(request)
  }

  "User Record Retrieval Action" - {

    "must load only the user's own record, never the current draft's" in {

      val sessionRepository = mock[SessionRepository]
      when(sessionRepository.get("id")) thenReturn Future(Some(UserAnswers("id")))
      val action = new UserRecordHarness(sessionRepository)

      val result = action.callTransform(IdentifierRequest(FakeRequest(), "id", AffinityGroup.Agent, Enrolments(Set.empty))).futureValue

      result.userAnswers.map(_.id) mustBe Some("id")
      verify(sessionRepository, never()).getCurrent(any())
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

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
import models.requests.{IdentifierRequest, OptionalDataRequest}
import models.{DraftId, UserAnswers}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.*
import org.scalatestplus.mockito.MockitoSugar
import play.api.mvc.{Result, Results}
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import uk.gov.hmrc.auth.core.{AffinityGroup, Enrolments}

import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.Future

class DraftDataRetrievalSpec extends SpecBase with MockitoSugar {

  private val draftId = DraftId("12345")

  // Left: the result the action returned instead of loading. Right: the request it passed on.
  private def refine(sessionRepository: SessionRepository): Either[Result, OptionalDataRequest[?]] = {
    val request                                  = IdentifierRequest(FakeRequest(), "user-1", AffinityGroup.Agent, Enrolments(Set.empty))
    var passedOn: Option[OptionalDataRequest[?]] = None

    val result = new DraftDataRetrievalImpl(sessionRepository)
      .apply(draftId)
      .invokeBlock(request, (r: OptionalDataRequest[?]) => { passedOn = Some(r); Future.successful(Results.Ok) })
      .futureValue

    passedOn.toRight(result)
  }

  "DraftDataRetrieval" - {

    "must load the record of the draft named in the URL and make it the user's current draft" in {
      val sessionRepository = mock[SessionRepository]
      val draftRecord       = UserAnswers(UserAnswers.draftRecordId("user-1", draftId))
      when(sessionRepository.getDraft("user-1", draftId)) thenReturn Future.successful(Some(draftRecord))
      when(sessionRepository.makeCurrent("user-1", draftId)) thenReturn Future.successful(true)

      refine(sessionRepository).map(_.userAnswers) mustBe Right(Some(draftRecord))
      verify(sessionRepository).makeCurrent("user-1", draftId)
    }

    "must send the user to rebuild the draft through continue saved notification when there is no record for it" in {
      val sessionRepository = mock[SessionRepository]
      when(sessionRepository.getDraft("user-1", draftId)) thenReturn Future.successful(None)

      val result = refine(sessionRepository).left.toOption.value

      result.header.status mustEqual SEE_OTHER
      result.header.headers(LOCATION) mustEqual controllers.notification.routes.ViewSavedNotificationsController.onContinue("12345").url
      verify(sessionRepository, never()).makeCurrent(any(), any())
    }
  }
}

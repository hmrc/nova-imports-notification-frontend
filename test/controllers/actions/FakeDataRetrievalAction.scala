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

import models.UserAnswers
import models.requests.{IdentifierRequest, OptionalDataRequest}

import scala.concurrent.{ExecutionContext, Future}

class FakeDataRetrievalAction(dataToReturn: Option[UserAnswers]) extends DataRetrievalAction {

  override protected def transform[A](request: IdentifierRequest[A]): Future[OptionalDataRequest[A]] =
    Future(OptionalDataRequest(request.request, request.userId, request.affinityGroup, request.enrolments, dataToReturn))

  override protected implicit val executionContext: ExecutionContext =
    scala.concurrent.ExecutionContext.Implicits.global
}

// In tests the user's own record and the current draft's record are the same supplied answers
class FakeUserRecordRetrievalAction(dataToReturn: Option[UserAnswers]) extends UserRecordRetrievalAction {

  override protected def transform[A](request: IdentifierRequest[A]): Future[OptionalDataRequest[A]] =
    Future(OptionalDataRequest(request.request, request.userId, request.affinityGroup, request.enrolments, dataToReturn))

  override protected implicit val executionContext: ExecutionContext =
    scala.concurrent.ExecutionContext.Implicits.global
}

// In tests the draft named in the URL is always the supplied answers
class FakeDraftDataRetrieval(dataToReturn: Option[UserAnswers]) extends DraftDataRetrieval {

  override def apply(draftId: models.DraftId): play.api.mvc.ActionRefiner[IdentifierRequest, OptionalDataRequest] =
    new play.api.mvc.ActionRefiner[IdentifierRequest, OptionalDataRequest] {
      override protected def executionContext: ExecutionContext = scala.concurrent.ExecutionContext.Implicits.global

      override protected def refine[A](request: IdentifierRequest[A]): Future[Either[play.api.mvc.Result, OptionalDataRequest[A]]] =
        Future.successful(Right(OptionalDataRequest(request.request, request.userId, request.affinityGroup, request.enrolments, dataToReturn)))
    }
}

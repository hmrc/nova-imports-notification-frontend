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

import com.google.inject.ImplementedBy
import models.DraftId
import models.requests.{IdentifierRequest, OptionalDataRequest}
import play.api.mvc.Results.Redirect
import play.api.mvc.{ActionRefiner, Result}
import repositories.SessionRepository

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

// Loads the record of the draft named in the URL, so each tab works on its own draft whatever the
// user has opened elsewhere. Records are keyed by the signed-in user, so a user can only ever load
// their own. With no record (expired, or a link opened in a new session) the draft is rebuilt
// through "continue saved notification", where the backend checks ownership and the client again.
@ImplementedBy(classOf[DraftDataRetrievalImpl])
trait DraftDataRetrieval {
  def apply(draftId: DraftId): ActionRefiner[IdentifierRequest, OptionalDataRequest]
}

@Singleton
class DraftDataRetrievalImpl @Inject() (sessionRepository: SessionRepository)(implicit ec: ExecutionContext) extends DraftDataRetrieval {

  override def apply(draftId: DraftId): ActionRefiner[IdentifierRequest, OptionalDataRequest] =
    new ActionRefiner[IdentifierRequest, OptionalDataRequest] {

      override protected def executionContext: ExecutionContext = ec

      override protected def refine[A](request: IdentifierRequest[A]): Future[Either[Result, OptionalDataRequest[A]]] =
        sessionRepository.getDraft(request.userId, draftId).flatMap {
          case Some(draftRecord) =>
            // TODO - will be removed in last PR
            sessionRepository.makeCurrent(request.userId, draftId).map { _ =>
              Right(OptionalDataRequest(request.request, request.userId, request.affinityGroup, request.enrolments, Some(draftRecord)))
            }
          case None =>
            Future.successful(Left(Redirect(controllers.notification.routes.ViewSavedNotificationsController.onContinue(draftId.value))))
        }
    }
}

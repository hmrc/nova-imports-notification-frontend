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

package controllers.utils

import controllers.routes.LandingPageController
import models.requests.OptionalDataRequest
import models.{AgentClients, AgentSelectedClient, ClientRef, UserAnswers, UserContext}
import play.api.mvc.Call
import repositories.SessionRepository

import scala.concurrent.{ExecutionContext, Future}

object ClientContext {

  def resolve(request: OptionalDataRequest[?], client: Option[ClientRef]): Option[(UserAnswers, UserContext)] = {
    val userRecord = request.userAnswers.getOrElse(UserAnswers(request.userId))
    val selected   = client.map(AgentClients.find(userRecord, _))
    selected match {
      case Some(None) => None
      case _          => Some((userRecord, UserContext.forClient(request.affinityGroup, request.enrolments, userRecord, selected.flatten)))
    }
  }

  def landingPage(sessionRepository: SessionRepository, userId: String, client: Option[AgentSelectedClient])(implicit
    ec: ExecutionContext
  ): Future[Call] =
    client match {
      case None           => Future.successful(LandingPageController.onPageLoad())
      case Some(selected) =>
        for {
          userRecord     <- sessionRepository.get(userId).map(_.getOrElse(UserAnswers(userId)))
          (updated, ref) <- Future.fromTry(AgentClients.refFor(userRecord, selected))
          _              <- if (updated eq userRecord) Future.successful(true) else sessionRepository.set(updated)
        } yield LandingPageController.onPageLoad(Some(ref))
    }
}

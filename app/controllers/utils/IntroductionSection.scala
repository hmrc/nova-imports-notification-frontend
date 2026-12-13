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

import connectors.{NovaImportsBackendConnector, UpdateSectionError}
import models.{DraftId, UserAnswers}
import pages.DraftVersionIdPage
import pages.sections.introduction.{AgentActingOnBehalfOfClientPage, AmendSubmittedNotificationPage, IntroductionAcknowledgePage, NotDeregisteredPage}
import play.api.libs.json.{JsObject, Json}
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier

import scala.concurrent.{ExecutionContext, Future}

object IntroductionSection {

  def body(answers: UserAnswers): JsObject =
    Json.obj(
      "acknowledged"                -> answers.get(IntroductionAcknowledgePage).getOrElse(false),
      "amendSubmittedNotification"  -> answers.get(AmendSubmittedNotificationPage).getOrElse(false),
      "agentActingOnBehalfOfClient" -> answers.get(AgentActingOnBehalfOfClientPage).getOrElse(false),
      "notDeregistered"             -> answers.get(NotDeregisteredPage).getOrElse(true),
      "versionId"                   -> answers.get(DraftVersionIdPage).getOrElse(0L)
    )

  def save(draftId: DraftId, answers: UserAnswers, connector: NovaImportsBackendConnector, sessionRepository: SessionRepository)(implicit
    hc: HeaderCarrier,
    ec: ExecutionContext
  ): Future[Either[UpdateSectionError, UserAnswers]] =
    connector.updateDraftSection(draftId, "introduction", body(answers)).flatMap {
      case Right(newVersionId) => sessionRepository.setPage(answers, DraftVersionIdPage, newVersionId).map(Right(_))
      case Left(error)         => Future.successful(Left(error))
    }
}

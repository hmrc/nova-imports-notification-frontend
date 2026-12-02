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

package repositories

import config.FrontendAppConfig
import models.{DraftId, UserAnswers}
import pages.DraftIdPage
import org.mongodb.scala.bson.conversions.Bson
import play.api.libs.json.Writes
import queries.Settable
import org.mongodb.scala.model.*
import play.api.libs.json.Format
import uk.gov.hmrc.mongo.MongoComponent
import uk.gov.hmrc.mongo.play.json.PlayMongoRepository
import uk.gov.hmrc.mongo.play.json.formats.MongoJavatimeFormats
import uk.gov.hmrc.mdc.Mdc

import java.time.{Clock, Instant}
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class SessionRepository @Inject() (
  mongoComponent: MongoComponent,
  appConfig: FrontendAppConfig,
  clock: Clock
)(implicit ec: ExecutionContext)
    extends PlayMongoRepository[UserAnswers](
      collectionName = "user-answers",
      mongoComponent = mongoComponent,
      domainFormat = UserAnswers.format,
      indexes = Seq(
        IndexModel(
          Indexes.ascending("lastUpdated"),
          IndexOptions()
            .name("lastUpdatedIdx")
            .expireAfter(appConfig.cacheTtl, TimeUnit.SECONDS)
        )
      )
    ) {

  implicit val instantFormat: Format[Instant] = MongoJavatimeFormats.instantFormat

  private def byId(id: String): Bson = Filters.equal("_id", id)

  def keepAlive(id: String): Future[Boolean] =
    Mdc.preservingMdc {
      collection
        .updateOne(
          filter = byId(id),
          update = Updates.set("lastUpdated", Instant.now(clock))
        )
        .toFuture()
        .map(_ => true)
    }

  def get(id: String): Future[Option[UserAnswers]] =
    Mdc.preservingMdc {
      keepAlive(id).flatMap { _ =>
        collection
          .find(byId(id))
          .headOption()
      }
    }

  def set(answers: UserAnswers): Future[Boolean] =
    Mdc.preservingMdc {
      val updatedAnswers = answers copy (lastUpdated = Instant.now(clock))
      collection
        .replaceOne(
          filter = byId(updatedAnswers.id),
          replacement = updatedAnswers,
          options = ReplaceOptions().upsert(true)
        )
        .toFuture()
        .map(_ => true)
    }

  def setPage[A](answers: UserAnswers, page: Settable[A], value: A)(implicit writes: Writes[A]): Future[UserAnswers] =
    for {
      _      <- Future.fromTry(answers.set(page, value)).flatMap(set)
      result <- get(answers.id)
    } yield result.getOrElse(answers)

  // TODO - will be removed in last PR
  def getCurrent(userId: String): Future[Option[UserAnswers]] =
    get(userId).flatMap {
      case Some(userRecord) =>
        userRecord.get(DraftIdPage) match {
          case None          => Future.successful(Some(userRecord))
          case Some(draftId) =>
            get(UserAnswers.draftRecordId(userId, draftId)).flatMap {
              case Some(draftRecord) => Future.successful(Some(draftRecord))
              case None              => startDraft(userId, userRecord, userRecord, draftId).map(Some(_))
            }
        }
      case None => Future.successful(None)
    }

  def startDraft(userId: String, userAnswers: UserAnswers, draftAnswers: UserAnswers, draftId: DraftId): Future[UserAnswers] =
    for {
      userRecord  <- Future.fromTry(userAnswers.copy(id = userId).set(DraftIdPage, draftId))
      draftRecord <- Future.fromTry(draftAnswers.copy(id = UserAnswers.draftRecordId(userId, draftId)).set(DraftIdPage, draftId))
      _           <- set(draftRecord)
      _           <- set(userRecord)
    } yield draftRecord

  def getDraft(userId: String, draftId: DraftId): Future[Option[UserAnswers]] =
    get(UserAnswers.draftRecordId(userId, draftId))

  // TODO - will be removed in last PR
  def makeCurrent(userId: String, draftId: DraftId): Future[Boolean] =
    get(userId).flatMap {
      case Some(userRecord) if userRecord.get(DraftIdPage).contains(draftId) => Future.successful(true)
      case existing                                                          =>
        Future.fromTry(existing.getOrElse(UserAnswers(userId)).set(DraftIdPage, draftId)).flatMap(set)
    }

  def clearDraft(userId: String, draftId: DraftId): Future[Boolean] =
    clear(UserAnswers.draftRecordId(userId, draftId))

  def clearAll(userId: String): Future[Boolean] =
    Mdc.preservingMdc {
      collection
        .deleteMany(
          Filters.or(
            byId(userId),
            Filters.regex("_id", "^" + Pattern.quote(userId + UserAnswers.draftRecordSeparator))
          )
        )
        .toFuture()
        .map(_ => true)
    }

  def clear(id: String): Future[Boolean] =
    Mdc.preservingMdc {
      collection
        .deleteOne(byId(id))
        .toFuture()
        .map(_ => true)
    }
}

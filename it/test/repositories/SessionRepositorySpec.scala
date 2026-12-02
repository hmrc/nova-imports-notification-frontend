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
import org.mockito.Mockito.when
import org.mongodb.scala.model.Filters
import org.scalactic.source.Position
import org.scalatest.OptionValues
import org.scalatest.concurrent.{IntegrationPatience, ScalaFutures}
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatestplus.mockito.MockitoSugar
import org.slf4j.MDC
import uk.gov.hmrc.mdc.MdcExecutionContext
import play.api.libs.json.Json
import uk.gov.hmrc.mongo.test.DefaultPlayMongoRepositorySupport

import java.time.{Clock, Instant, ZoneId}
import java.time.temporal.ChronoUnit
import scala.concurrent.{ExecutionContext, Future}

class SessionRepositorySpec
    extends AnyFreeSpec
    with Matchers
    with DefaultPlayMongoRepositorySupport[UserAnswers]
    with ScalaFutures
    with IntegrationPatience
    with OptionValues
    with MockitoSugar {

  private val instant          = Instant.now.truncatedTo(ChronoUnit.MILLIS)
  private val stubClock: Clock = Clock.fixed(instant, ZoneId.systemDefault)

  private val userAnswers = UserAnswers("id", Json.obj("foo" -> "bar"), Instant.ofEpochSecond(1))

  private val mockAppConfig = mock[FrontendAppConfig]
  when(mockAppConfig.cacheTtl) thenReturn 1L

  implicit val productionLikeTestMdcExecutionContext: ExecutionContext = MdcExecutionContext()

  protected override val repository: SessionRepository = new SessionRepository(
    mongoComponent = mongoComponent,
    appConfig = mockAppConfig,
    clock = stubClock
  )

  ".set" - {

    "must set the last updated time on the supplied user answers to `now`, and save them" in {

      val expectedResult = userAnswers copy (lastUpdated = instant)

      repository.set(userAnswers).futureValue
      val updatedRecord = find(Filters.equal("_id", userAnswers.id)).futureValue.headOption.value

      updatedRecord mustEqual expectedResult
    }

    mustPreserveMdc(repository.set(userAnswers))
  }

  ".get" - {

    "when there is a record for this id" - {

      "must update the lastUpdated time and get the record" in {

        insert(userAnswers).futureValue

        val result         = repository.get(userAnswers.id).futureValue
        val expectedResult = userAnswers copy (lastUpdated = instant)

        result.value mustEqual expectedResult
      }
    }

    "when there is no record for this id" - {

      "must return None" in {

        repository.get("id that does not exist").futureValue must not be defined
      }
    }

    mustPreserveMdc(repository.get(userAnswers.id))
  }

  ".clear" - {

    "must remove a record" in {

      insert(userAnswers).futureValue

      repository.clear(userAnswers.id).futureValue

      repository.get(userAnswers.id).futureValue must not be defined
    }

    "must return true when there is no record to remove" in {
      val result = repository.clear("id that does not exist").futureValue

      result mustEqual true
    }

    mustPreserveMdc(repository.clear(userAnswers.id))
  }

  ".keepAlive" - {

    "when there is a record for this id" - {

      "must update its lastUpdated to `now` and return true" in {

        insert(userAnswers).futureValue

        repository.keepAlive(userAnswers.id).futureValue

        val expectedUpdatedAnswers = userAnswers copy (lastUpdated = instant)

        val updatedAnswers = find(Filters.equal("_id", userAnswers.id)).futureValue.headOption.value
        updatedAnswers mustEqual expectedUpdatedAnswers
      }
    }

    "when there is no record for this id" - {

      "must return true" in {

        repository.keepAlive("id that does not exist").futureValue mustEqual true
      }
    }

    mustPreserveMdc(repository.keepAlive(userAnswers.id))
  }

  ".startDraft" - {

    "must save the draft's own record and point the user's record at it" in {

      val userRecord   = UserAnswers("user-1", Json.obj("selected" -> "client A"))
      val draftAnswers = UserAnswers("user-1", Json.obj("answer" -> "draft 1"))

      val returned = repository.startDraft("user-1", userRecord, draftAnswers, DraftId("111")).futureValue

      returned.id mustEqual "user-1::draft::111"
      returned.get(DraftIdPage).value mustEqual DraftId("111")
      (returned.data \ "answer").as[String] mustEqual "draft 1"

      val savedUser = repository.get("user-1").futureValue.value
      savedUser.get(DraftIdPage).value mustEqual DraftId("111")
      (savedUser.data \ "selected").as[String] mustEqual "client A"
      (savedUser.data \ "answer").toOption mustBe None
    }
  }

  ".getCurrent" - {

    "must return the user's own record when they are not on a draft" in {

      repository.set(UserAnswers("user-1", Json.obj("answer" -> "pre-draft"))).futureValue

      val current = repository.getCurrent("user-1").futureValue.value

      current.id mustEqual "user-1"
    }

    "must return the record of the draft the user is on" in {

      repository.startDraft("user-1", UserAnswers("user-1"), UserAnswers("user-1", Json.obj("answer" -> "draft 1")), DraftId("111")).futureValue

      val current = repository.getCurrent("user-1").futureValue.value

      current.id mustEqual "user-1::draft::111"
      (current.data \ "answer").as[String] mustEqual "draft 1"
    }

    "must keep two drafts' answers apart" in {

      repository.startDraft("user-1", UserAnswers("user-1"), UserAnswers("user-1", Json.obj("answer" -> "draft 1")), DraftId("111")).futureValue
      repository.startDraft("user-1", UserAnswers("user-1"), UserAnswers("user-1", Json.obj("answer" -> "draft 2")), DraftId("222")).futureValue

      (repository.getCurrent("user-1").futureValue.value.data \ "answer").as[String] mustEqual "draft 2"
      (repository.get("user-1::draft::111").futureValue.value.data \ "answer").as[String] mustEqual "draft 1"
    }

    "must move a session saved before drafts had their own records into the draft's record" in {

      val legacy = UserAnswers("user-1", Json.obj("answer" -> "legacy")).set(DraftIdPage, DraftId("111")).get
      repository.set(legacy).futureValue

      val current = repository.getCurrent("user-1").futureValue.value

      current.id mustEqual "user-1::draft::111"
      (current.data \ "answer").as[String] mustEqual "legacy"
      repository.get("user-1::draft::111").futureValue mustBe defined
    }

    "must return None when the user has no record" in {

      repository.getCurrent("nobody").futureValue mustBe None
    }
  }

  ".makeCurrent" - {

    "must point the user's record at the draft, keeping the rest of the record" in {

      repository.startDraft("user-1", UserAnswers("user-1", Json.obj("selected" -> "client A")), UserAnswers("user-1"), DraftId("111")).futureValue
      repository.startDraft("user-1", UserAnswers("user-1", Json.obj("selected" -> "client A")), UserAnswers("user-1"), DraftId("222")).futureValue

      repository.makeCurrent("user-1", DraftId("111")).futureValue

      val userRecord = repository.get("user-1").futureValue.value
      userRecord.get(DraftIdPage).value mustEqual DraftId("111")
      (userRecord.data \ "selected").as[String] mustEqual "client A"
      repository.getCurrent("user-1").futureValue.value.id mustEqual "user-1::draft::111"
    }
  }

  ".getDraft" - {

    "must return only that draft's record" in {

      repository.startDraft("user-1", UserAnswers("user-1"), UserAnswers("user-1", Json.obj("answer" -> "draft 1")), DraftId("111")).futureValue

      (repository.getDraft("user-1", DraftId("111")).futureValue.value.data \ "answer").as[String] mustEqual "draft 1"
      repository.getDraft("user-1", DraftId("222")).futureValue mustBe None
      repository.getDraft("user-2", DraftId("111")).futureValue mustBe None
    }
  }

  ".clearAll" - {

    "must remove the user's record and all their draft records, and no one else's" in {

      repository.startDraft("user-1", UserAnswers("user-1"), UserAnswers("user-1"), DraftId("111")).futureValue
      repository.startDraft("user-1", UserAnswers("user-1"), UserAnswers("user-1"), DraftId("222")).futureValue
      repository.startDraft("user-10", UserAnswers("user-10"), UserAnswers("user-10"), DraftId("333")).futureValue

      repository.clearAll("user-1").futureValue

      repository.get("user-1").futureValue mustBe None
      repository.get("user-1::draft::111").futureValue mustBe None
      repository.get("user-1::draft::222").futureValue mustBe None
      repository.get("user-10").futureValue mustBe defined
      repository.get("user-10::draft::333").futureValue mustBe defined
    }
  }

  private def mustPreserveMdc[A](f: => Future[A])(implicit pos: Position): Unit =
    "must preserve MDC" in {

      MDC.put("test", "foo")

      (f.map { _ =>
        Option(MDC.get("test"))
      }.futureValue) mustEqual Some("foo")
    }
}

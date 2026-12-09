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

package controllers.introduction

import base.SpecBase
import com.google.inject.name.Names
import connectors.NovaImportsBackendConnector
import controllers.actions.*
import controllers.{initialquestions, introduction}
import connectors.{CreateDraftError, UpdateSectionError}
import models.{AgentSelectedClient, DraftId, NotificationSummary, PurchaserOrOnBehalf, UserAnswers}
import models.responses.CreateDraftResponse
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{atLeastOnce, never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{AgentSelectedClientPage, DraftVersionIdPage}
import pages.sections.initialquestions.{NotifyingAsPurchaserPage, VehicleFromEuPage}
import pages.sections.introduction.{AmendSubmittedNotificationPage, IntroductionAcknowledgePage}
import play.api.Application
import play.api.libs.json.JsObject
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.AnyContentAsEmpty
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import services.NotificationSummaryService
import uk.gov.hmrc.http.HeaderCarrier

import scala.concurrent.Future

class BeforeYouContinueControllerSpec extends SpecBase with MockitoSugar {

  private lazy val beforeYouContinueRoute      = introduction.routes.BeforeYouContinueController.onPageLoad().url
  private lazy val beforeYouContinueAmendRoute = introduction.routes.BeforeYouContinueController.onPageLoadAmend().url
  private lazy val onSubmitRoute               = introduction.routes.BeforeYouContinueController.onSubmit().url
  private lazy val onSubmitAmendRoute          = introduction.routes.BeforeYouContinueController.onSubmitAmend().url
  private lazy val vehicleFromEuTarget         = initialquestions.routes.VehicleFromEuController.onPageLoad(testDraftId, models.NormalMode).url

  private val spreadsheetSection = "Notifying for multiple vehicles"

  private val sampleClient = AgentSelectedClient(vrn = "GB123456789", name = Some("Acme Ltd"))

  // The user's record, on which the agent has selected sampleClient as testClientRef
  private val userAnswersWithClient = userRecordWithClient(sampleClient)

  private lazy val clientRoute = introduction.routes.BeforeYouContinueController.onPageLoad(Some(testClientRef)).url

  private def mockSessionRepository: SessionRepository = {
    val sessionRepo = mock[SessionRepository]

    when(sessionRepo.setPage(any(), any(), any())(any()))
      .thenReturn(Future.successful(emptyUserAnswers))

    sessionRepo
  }

  private def applicationWith(
    identifierAction: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers] = Some(emptyUserAnswers)
  ): Application =
    applicationWith(identifierAction, userAnswers, mock[NovaImportsBackendConnector], mockSessionRepository)

  private def applicationWith(
    identifierAction: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers],
    connector: NovaImportsBackendConnector,
    sessionRepo: SessionRepository
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[UserRecordRetrievalAction].toInstance(new FakeUserRecordRetrievalAction(userAnswers)),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers)),
        bind[NovaImportsBackendConnector].toInstance(connector),
        bind[SessionRepository].toInstance(sessionRepo),
        bind[NotificationSummaryService].toInstance(summaryService)
      )
      .build()

  private val summaryService: NotificationSummaryService = {
    val service = mock[NotificationSummaryService]
    when(service.getSummaryAndStoreDeregisteredStatus(any[UserAnswers], any[Option[String]])(using any[HeaderCarrier]))
      .thenAnswer(inv =>
        Future.successful(Right((NotificationSummary.IndividualOrOrganisation(None, None, false, false), inv.getArgument[UserAnswers](0))))
      )
    service
  }

  private def creatingConnector(
    result: Either[CreateDraftError, CreateDraftResponse] = Right(CreateDraftResponse("12345", 0L))
  ): NovaImportsBackendConnector = {
    val connector = mock[NovaImportsBackendConnector]
    when(connector.createDraft(any[Option[String]])(using any[HeaderCarrier])).thenReturn(Future.successful(result))
    when(connector.updateDraftSection(any[DraftId], any[String], any[JsObject])(using any[HeaderCarrier])).thenReturn(Future.successful(Right(1L)))
    connector
  }

  private def savedIntroduction(connector: NovaImportsBackendConnector): JsObject = {
    val captor = ArgumentCaptor.forClass(classOf[JsObject])
    verify(connector).updateDraftSection(eqTo(DraftId("12345")), eqTo("introduction"), captor.capture())(using any[HeaderCarrier])
    captor.getValue
  }

  private def startingRepository: SessionRepository = {
    val repo = mock[SessionRepository]
    when(repo.startDraft(any[String], any[UserAnswers], any[DraftId]))
      .thenAnswer(inv => Future.successful(inv.getArgument[UserAnswers](1)))
    when(repo.setPage(any[UserAnswers], any(), any())(any()))
      .thenAnswer(inv => Future.successful(inv.getArgument[UserAnswers](0)))
    repo
  }

  private def startedDraft(repo: SessionRepository): UserAnswers = {
    val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
    verify(repo).startDraft(any[String], captor.capture(), eqTo(DraftId("12345")))
    captor.getValue
  }

  private val staleIndividualAnswers =
    emptyUserAnswers
      .set(VehicleFromEuPage, true)
      .success
      .value
      .set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
      .success
      .value
      .set(AmendSubmittedNotificationPage, true)
      .success
      .value

  private val staleAgentAnswersWithClient =
    userAnswersWithClient
      .set(VehicleFromEuPage, true)
      .success
      .value
      .set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
      .success
      .value
      .set(AmendSubmittedNotificationPage, true)
      .success
      .value

  "BeforeYouContinueController" - {

    "onPageLoad" - {

      "for a Private Individual renders BY1.0 without the multiple-vehicles section" in {
        given application: Application = applicationWith(classOf[FakeIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, beforeYouContinueRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Before you continue")
          body must include(onSubmitRoute)
          body must not include spreadsheetSection
        }
      }

      "for an Organisation with a VAT enrolment renders BY2.0 with the multiple-vehicles section" in {
        given application: Application = applicationWith(classOf[FakeVatTraderIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, beforeYouContinueRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(spreadsheetSection)
          body must include("Find the spreadsheet (opens in new tab)")
          body must include(onSubmitRoute)
        }
      }

      "for an Organisation without a VAT enrolment renders BY1.0" in {
        given application: Application = applicationWith(classOf[FakeOrganisationIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, beforeYouContinueRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Before you continue")
          body must not include spreadsheetSection
        }
      }

      "for an Agent with a selected client renders BY2.0" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], Some(userAnswersWithClient))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(spreadsheetSection)
        }
      }

      "for an Agent without a selected client renders BY1.0" in {
        given application: Application = applicationWith(classOf[FakeAgentIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, beforeYouContinueRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Before you continue")
          body must not include spreadsheetSection
        }
      }

      "renders the individual view when there is no existing session" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], None)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, beforeYouContinueRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Before you continue")
          body must not include spreadsheetSection
        }
      }
    }

    "onPageLoadAmend" - {

      "renders a form posting to onSubmitAmend, not onSubmit" in {
        given application: Application = applicationWith(classOf[FakeIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, beforeYouContinueAmendRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(s"""action="$onSubmitAmendRoute"""")
        }
      }

      "for an Organisation with a VAT enrolment also renders a form posting to onSubmitAmend" in {
        given application: Application = applicationWith(classOf[FakeVatTraderIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, beforeYouContinueAmendRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(s"""action="$onSubmitAmendRoute"""")
        }
      }
    }

    "onPageLoad outside a draft" - {

      "must keep the Back link going back in the browser history, to the landing page" in {
        given application: Application = applicationWith(classOf[FakeIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, beforeYouContinueRoute)

          val backLink = org.jsoup.Jsoup.parse(contentAsString(route(application, request).value)).select("a.govuk-back-link")

          backLink.attr("data-module") mustEqual "hmrc-back-link"
        }
      }
    }

    "onPageLoad with a client reference" - {

      "must post to onSubmit with the same client reference" in {
        given application: Application = applicationWith(classOf[FakeAgentIdentifierAction], Some(userAnswersWithClient))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientRoute)

          contentAsString(route(application, request).value) must include(
            introduction.routes.BeforeYouContinueController.onSubmit(Some(testClientRef)).url
          )
        }
      }

      "must redirect to the landing page for a client reference this session does not know" in {
        given application: Application = applicationWith(classOf[FakeAgentIdentifierAction], Some(emptyUserAnswers))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientRoute)

          redirectLocation(route(application, request).value).value mustEqual controllers.routes.LandingPageController.onPageLoad().url
        }
      }
    }

    "onSubmit" - {

      "must create the draft, start its record with only the introduction answers, and go to the first question" in {
        val connector = creatingConnector()
        val repo      = startingRepository

        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(staleIndividualAnswers), connector, repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicleFromEuTarget
          verify(connector).createDraft(eqTo(None))(using any[HeaderCarrier])

          val draft = startedDraft(repo)
          draft.get(IntroductionAcknowledgePage) mustEqual Some(true)
          draft.get(AmendSubmittedNotificationPage) mustEqual Some(false)
          draft.get(DraftVersionIdPage) mustEqual Some(0L)
          draft.get(AgentSelectedClientPage) mustEqual None
          draft.get(VehicleFromEuPage) mustEqual None
          draft.get(NotifyingAsPurchaserPage) mustEqual None
        }
      }

      "must create the draft for the client in the URL" in {
        val connector = creatingConnector()
        val repo      = startingRepository

        given application: Application = applicationWith(classOf[FakeAgentIdentifierAction], Some(staleAgentAnswersWithClient), connector, repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(POST, introduction.routes.BeforeYouContinueController.onSubmit(Some(testClientRef)).url)

          redirectLocation(route(application, request).value).value mustEqual vehicleFromEuTarget
          verify(connector).createDraft(eqTo(Some(sampleClient.vrn)))(using any[HeaderCarrier])
          startedDraft(repo).get(AgentSelectedClientPage) mustEqual Some(sampleClient)
          verify(summaryService, atLeastOnce()).getSummaryAndStoreDeregisteredStatus(any[UserAnswers], eqTo(Some(sampleClient.vrn)))(using
            any[HeaderCarrier]
          )
        }
      }

      "must create the draft without a client when the URL has none, whichever clients the agent has selected" in {
        val connector = creatingConnector()
        val repo      = startingRepository

        given application: Application = applicationWith(classOf[FakeAgentIdentifierAction], Some(userAnswersWithClient), connector, repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitRoute)

          redirectLocation(route(application, request).value).value mustEqual vehicleFromEuTarget
          verify(connector).createDraft(eqTo(None))(using any[HeaderCarrier])
          startedDraft(repo).get(AgentSelectedClientPage) mustEqual None
        }
      }

      "must redirect to the landing page without creating a draft for a client reference this session does not know" in {
        val connector = creatingConnector()
        val repo      = startingRepository

        given application: Application = applicationWith(classOf[FakeAgentIdentifierAction], Some(emptyUserAnswers), connector, repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(POST, introduction.routes.BeforeYouContinueController.onSubmit(Some(testClientRef)).url)

          redirectLocation(route(application, request).value).value mustEqual controllers.routes.LandingPageController.onPageLoad().url
          verify(connector, never()).createDraft(any[Option[String]])(using any[HeaderCarrier])
        }
      }

      "must redirect to Journey Recovery without starting a record when the draft can't be created" in {
        val repo = startingRepository

        given application: Application =
          applicationWith(
            classOf[FakeIdentifierAction],
            Some(emptyUserAnswers),
            creatingConnector(Left(CreateDraftError.UpstreamError(500, "boom"))),
            repo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitRoute)

          redirectLocation(route(application, request).value).value mustEqual controllers.routes.JourneyRecoveryController.onPageLoad().url
          verify(repo, never()).startDraft(any[String], any[UserAnswers], any[DraftId])
        }
      }

      "must create the draft when there is no existing session" in {
        val repo = startingRepository

        given application: Application = applicationWith(classOf[FakeIdentifierAction], None, creatingConnector(), repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitRoute)

          redirectLocation(route(application, request).value).value mustEqual vehicleFromEuTarget
          startedDraft(repo).get(IntroductionAcknowledgePage) mustEqual Some(true)
        }
      }
    }

    "onSubmit saving the introduction section" - {

      "must save the introduction section, with the deregistered status, before going to the first question" in {
        val connector = creatingConnector()

        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(emptyUserAnswers), connector, startingRepository)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitRoute)

          redirectLocation(route(application, request).value).value mustEqual vehicleFromEuTarget
          val body = savedIntroduction(connector)
          (body \ "acknowledged").as[Boolean] mustEqual true
          (body \ "amendSubmittedNotification").as[Boolean] mustEqual false
          (body \ "notDeregistered").as[Boolean] mustEqual true
        }
      }

      "must keep the version the backend returns" in {
        val repo = startingRepository

        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(emptyUserAnswers), creatingConnector(), repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitRoute)

          route(application, request).value.futureValue
          verify(repo).setPage(any[UserAnswers], eqTo(DraftVersionIdPage), eqTo(1L))(any())
        }
      }

      "must redirect to Journey Recovery when the introduction section can't be saved" in {
        val connector = creatingConnector()
        when(connector.updateDraftSection(any[DraftId], any[String], any[JsObject])(using any[HeaderCarrier]))
          .thenReturn(Future.successful(Left(UpdateSectionError.UpstreamError(500, "boom"))))

        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(emptyUserAnswers), connector, startingRepository)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitRoute)

          redirectLocation(route(application, request).value).value mustEqual controllers.routes.JourneyRecoveryController.onPageLoad().url
        }
      }
    }

    "onSubmitAmend" - {

      "must create the draft with the amendment flag set" in {
        val repo = startingRepository

        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(emptyUserAnswers), creatingConnector(), repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitAmendRoute)

          redirectLocation(route(application, request).value).value mustEqual vehicleFromEuTarget
          startedDraft(repo).get(AmendSubmittedNotificationPage) mustEqual Some(true)
        }
      }

      "must save the amendment flag to the draft's introduction section straight away" in {
        val connector = creatingConnector()

        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(emptyUserAnswers), connector, startingRepository)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(POST, onSubmitAmendRoute)

          redirectLocation(route(application, request).value).value mustEqual vehicleFromEuTarget
          val body = savedIntroduction(connector)
          (body \ "acknowledged").as[Boolean] mustEqual true
          (body \ "amendSubmittedNotification").as[Boolean] mustEqual true
          (body \ "versionId").as[Long] mustEqual 0L
        }
      }

      "must create the draft for the client in the URL alongside the amendment flag" in {
        val connector = creatingConnector()
        val repo      = startingRepository

        given application: Application = applicationWith(classOf[FakeAgentIdentifierAction], Some(userAnswersWithClient), connector, repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(POST, introduction.routes.BeforeYouContinueController.onSubmitAmend(Some(testClientRef)).url)

          redirectLocation(route(application, request).value).value mustEqual vehicleFromEuTarget
          val draft = startedDraft(repo)
          draft.get(AmendSubmittedNotificationPage) mustEqual Some(true)
          draft.get(AgentSelectedClientPage) mustEqual Some(sampleClient)
        }
      }
    }

    "inside the draft" - {

      "must render the page posting to onSubmitInDraft, for an amendment when the draft is one" in {
        val draftRecord                = emptyUserAnswers.set(AmendSubmittedNotificationPage, true).success.value
        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(draftRecord))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, introduction.routes.BeforeYouContinueController.onPageLoadInDraft(testDraftId).url)

          val result = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) must include(s"""action="${introduction.routes.BeforeYouContinueController.onSubmitInDraft(testDraftId).url}"""")
        }
      }

      "must link Back to the draft's landing page, not back in the browser history to IQ1.0" in {
        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(emptyUserAnswers))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, introduction.routes.BeforeYouContinueController.onPageLoadInDraft(testDraftId).url)

          val backLink = org.jsoup.Jsoup.parse(contentAsString(route(application, request).value)).select("a.govuk-back-link")

          backLink.attr("href") mustEqual controllers.routes.LandingPageController.onPageLoadForDraft(testDraftId).url
        }
      }

      "must link Back to the draft's landing page for an Organisation with a VAT enrolment too" in {
        given application: Application = applicationWith(classOf[FakeVatTraderIdentifierAction], Some(emptyUserAnswers))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, introduction.routes.BeforeYouContinueController.onPageLoadInDraft(testDraftId).url)

          val backLink = org.jsoup.Jsoup.parse(contentAsString(route(application, request).value)).select("a.govuk-back-link")

          backLink.attr("href") mustEqual controllers.routes.LandingPageController.onPageLoadForDraft(testDraftId).url
        }
      }

      "must continue to the first question without creating another draft" in {
        val connector = creatingConnector()
        val repo      = startingRepository

        given application: Application = applicationWith(classOf[FakeIdentifierAction], Some(emptyUserAnswers), connector, repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(POST, introduction.routes.BeforeYouContinueController.onSubmitInDraft(testDraftId).url)

          redirectLocation(route(application, request).value).value mustEqual vehicleFromEuTarget
          verify(connector, never()).createDraft(any[Option[String]])(using any[HeaderCarrier])
          verify(repo, never()).startDraft(any[String], any[UserAnswers], any[DraftId])
        }
      }
    }
  }
}

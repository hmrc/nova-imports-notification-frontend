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

package controllers.notification

import base.SpecBase
import com.google.inject.name.Names
import connectors.{GetDraftNotificationError, GetDraftNotificationsError, GetNotificationSummaryError, NovaImportsBackendConnector}
import controllers.actions.*
import controllers.routes
import models.{AgentSelectedClient, ClientRef, DraftId, DraftNotification, DraftNotificationSection, DraftNotificationSummary, DraftNotifications, NormalMode, NotificationSummary, UserAnswers, UserContext}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, times, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{AgentSelectedClientPage, DraftIdPage}
import pages.sections.initialquestions.VehicleFromEuPage
import play.api.Application
import play.api.libs.json.Json
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.AnyContentAsEmpty
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import services.UserDataService
import uk.gov.hmrc.http.HeaderCarrier

import java.time.LocalDate
import scala.concurrent.Future

class ViewSavedNotificationsControllerSpec extends SpecBase with MockitoSugar {

  private def savedNotificationsRoute(page: Int = 1, client: Option[ClientRef] = None): String =
    controllers.notification.routes.ViewSavedNotificationsController.onPageLoad(page, client).url

  private def draft(n: Int) = DraftNotificationSummary(s"$n", Some(s"Purchaser $n"), Some("withinEu"), Some(n), LocalDate.of(2026, 3, 1))

  private def notificationsOf(drafts: Seq[DraftNotificationSummary], total: Int, page: Int = 1) = DraftNotifications(drafts, total, page, 10)

  private def continueRoute(draftId: String): String =
    controllers.notification.routes.ViewSavedNotificationsController.onContinue(draftId).url

  private val clientAnswers = userRecordWithClient(AgentSelectedClient(vrn = "700011916", name = Some("Client Co")))

  private def connectorReturning(
    result: Either[GetDraftNotificationsError, DraftNotifications],
    summary: Either[GetNotificationSummaryError, NotificationSummary] = Left(GetNotificationSummaryError.UpstreamError(502, "boom"))
  ): NovaImportsBackendConnector = {
    val connector = mock[NovaImportsBackendConnector]
    when(connector.getDraftNotifications(any[Option[String]], any[Int], any[Int])(using any[HeaderCarrier]))
      .thenReturn(Future.successful(result))
    when(connector.getNotificationSummary(any[Option[String]])(using any[HeaderCarrier]))
      .thenReturn(Future.successful(summary))
    connector
  }

  private def application(connector: NovaImportsBackendConnector): Application =
    applicationBuilder(userAnswers = Some(emptyUserAnswers))
      .overrides(bind[NovaImportsBackendConnector].toInstance(connector))
      .configure("saved-notifications.page-size" -> 10)
      .build()

  private def agentWithClientApplication(
    connector: NovaImportsBackendConnector,
    overrides: GuiceApplicationBuilder => GuiceApplicationBuilder = identity,
    answers: UserAnswers = clientAnswers
  ): Application =
    overrides(
      new GuiceApplicationBuilder()
        .overrides(
          bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeAgentIdentifierAction],
          bind[UserRecordRetrievalAction].toInstance(new FakeUserRecordRetrievalAction(Some(answers))),
          bind[NovaImportsBackendConnector].toInstance(connector)
        )
    ).build()

  private val savedDraft = DraftNotification(
    "12345",
    "2026-09-26",
    None,
    Map(DraftNotification.SectionId.InitialQuestions -> DraftNotificationSection(Some(Json.obj("bringingVehicleNI" -> true)))),
    versionId = Some(7L),
    clientVrn = Some("700011916")
  )

  private def continueApplication(
    stored: Future[UserAnswers],
    sessionRepository: SessionRepository,
    draft: DraftNotification = savedDraft
  ): Application = {
    val userDataService = mock[UserDataService]
    when(userDataService.storeDraftNotification(any[DraftNotification], any[UserAnswers], any[UserContext])(using any[HeaderCarrier]))
      .thenReturn(stored)
    when(sessionRepository.set(any[UserAnswers])).thenReturn(Future.successful(true))
    when(sessionRepository.startDraft(any[String], any[UserAnswers], any[DraftId]))
      .thenAnswer(inv => Future.successful(inv.getArgument[UserAnswers](1).copy(id = "draft-record")))

    val connector = mock[NovaImportsBackendConnector]
    when(connector.getDraftNotification(any[DraftId])(using any[HeaderCarrier])).thenReturn(Future.successful(Right(draft)))

    agentWithClientApplication(
      connector,
      _.overrides(bind[SessionRepository].toInstance(sessionRepository), bind[UserDataService].toInstance(userDataService)),
      clientAnswers.set(VehicleFromEuPage, true).success.value
    )
  }

  "ViewSavedNotificationsController" - {

    "onPageLoad" - {

      "must be served from /saved-notifications" in {
        given app: Application = application(connectorReturning(Right(notificationsOf(Nil, 0))))

        running(app) {
          savedNotificationsRoute() mustEqual "/nova-imports/saved-notifications"
          savedNotificationsRoute(2) mustEqual "/nova-imports/saved-notifications?page=2"
        }
      }

      "must return OK with Showing 1 to 10 of 30 for page 1 of 30 drafts" in {
        val connector          = connectorReturning(Right(notificationsOf((1 to 10).map(draft), 30)))
        given app: Application = application(connector)

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute())

          val result = route(app, request).value
          val html   = contentAsString(result)

          status(result) mustEqual OK
          html must include("Showing <b>1</b> to <b>10</b> of <b>30</b> records")
          html must include("Purchaser 1")
          html must include(savedNotificationsRoute(2))
          verify(connector).getDraftNotifications(eqTo(None), eqTo(1), eqTo(10))(using any[HeaderCarrier])
        }
      }

      "must call getDraftNotifications with the VRN of the client in the URL" in {
        val connector          = connectorReturning(Right(notificationsOf(Seq(draft(1)), 1)))
        given app: Application = agentWithClientApplication(connector)

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute(client = Some(testClientRef)))

          status(route(app, request).value) mustEqual OK
          verify(connector).getDraftNotifications(eqTo(Some("700011916")), eqTo(1), eqTo(10))(using any[HeaderCarrier])
        }
      }

      "must list the agent's own drafts when the URL has no client, whichever clients they have selected" in {
        val connector          = connectorReturning(Right(notificationsOf(Seq(draft(1)), 1)))
        given app: Application = agentWithClientApplication(connector)

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute())

          status(route(app, request).value) mustEqual OK
          verify(connector).getDraftNotifications(eqTo(None), eqTo(1), eqTo(10))(using any[HeaderCarrier])
        }
      }

      "must keep the client in the pagination and home links" in {
        val connector          = connectorReturning(Right(notificationsOf((1 to 10).map(draft), 30)))
        given app: Application = agentWithClientApplication(connector)

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute(client = Some(testClientRef)))

          val html = contentAsString(route(app, request).value)

          html must include(savedNotificationsRoute(2, Some(testClientRef)).replace("&", "&amp;"))
          html must include(routes.LandingPageController.onPageLoad(Some(testClientRef)).url)
        }
      }

      "must redirect to the landing page for a client reference this session does not know" in {
        val connector          = connectorReturning(Right(notificationsOf(Seq(draft(1)), 1)))
        given app: Application = application(connector)

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute(client = Some(testClientRef)))

          redirectLocation(route(app, request).value).value mustEqual routes.LandingPageController.onPageLoad().url
          verify(connector, never()).getDraftNotifications(any[Option[String]], any[Int], any[Int])(using any[HeaderCarrier])
        }
      }

      "must render the client name instead of the purchaser name for an agent with a client" in {
        val summary            = NotificationSummary.AgentWithClient(None, Some("Client Trader Ltd"), "700011916", true, false)
        given app: Application = agentWithClientApplication(connectorReturning(Right(notificationsOf(Seq(draft(1)), 1)), Right(summary)))

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute(client = Some(testClientRef)))

          val html = contentAsString(route(app, request).value)

          html must include("Client Trader Ltd")
          html must not include "Purchaser 1"
        }
      }

      "must render the trader name for a VAT org draft with no purchaser name" in {
        val nameless           = draft(1).copy(purchaserName = None)
        val summary            = NotificationSummary.IndividualOrOrganisation(Some("Test Company 43 Ltd"), Some("740000003"), true, false)
        val connector          = connectorReturning(Right(notificationsOf(Seq(nameless), 1)), Right(summary))
        given app: Application = applicationBuilderWithVatTrader(Some(emptyUserAnswers))
          .overrides(bind[NovaImportsBackendConnector].toInstance(connector))
          .build()

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute())

          contentAsString(route(app, request).value) must include("Test Company 43 Ltd")
        }
      }

      "must redirect to Unauthorised when there are no drafts" in {
        given app: Application = application(connectorReturning(Right(notificationsOf(Nil, 0))))

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute())

          val result = route(app, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to the last page, page 3, when page 9 is requested and there are only 30 drafts" in {
        given app: Application = application(connectorReturning(Right(notificationsOf(Nil, 30, page = 9))))

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute(9))

          val result = route(app, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual savedNotificationsRoute(3)
        }
      }

      "must redirect to JourneyRecovery when getDraftNotifications fails" in {
        given app: Application = application(connectorReturning(Left(GetDraftNotificationsError.UpstreamError(502, "boom"))))

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute())

          val result = route(app, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "must redirect to JourneyRecovery when getDraftNotifications throws" in {
        val connector = mock[NovaImportsBackendConnector]
        when(connector.getDraftNotifications(any[Option[String]], any[Int], any[Int])(using any[HeaderCarrier]))
          .thenReturn(Future.failed(new java.net.ConnectException("Connection refused")))
        given app: Application = application(connector)

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, savedNotificationsRoute())

          val result = route(app, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }
    }

    "onContinue" - {

      "must start draft 12345 on its client, named as when selected, and redirect to the NTL" in {
        val sessionRepository  = mock[SessionRepository]
        given app: Application = continueApplication(Future.successful(clientAnswers), sessionRepository)

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, continueRoute("12345"))

          val result = route(app, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(DraftId("12345"), draftLoaded = true).url

          val draftAnswers = ArgumentCaptor.forClass(classOf[UserAnswers])
          verify(sessionRepository).startDraft(any[String], draftAnswers.capture(), eqTo(DraftId("12345")))
          draftAnswers.getValue.data.keys mustEqual Set(AgentSelectedClientPage.toString)
          draftAnswers.getValue.get(AgentSelectedClientPage).value mustEqual AgentSelectedClient("700011916", Some("Client Co"))
          verify(sessionRepository, never()).set(any[UserAnswers])
        }
      }

      "must go to the draft's first initial question when the initial questions were never saved" in {
        val introductionOnly   = Map(DraftNotification.SectionId.Introduction -> DraftNotificationSection(Some(Json.obj("acknowledged" -> true))))
        given app: Application =
          continueApplication(Future.successful(clientAnswers), mock[SessionRepository], savedDraft.copy(sections = introductionOnly))

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, continueRoute("12345"))

          val result = route(app, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            controllers.initialquestions.routes.VehicleFromEuController.onPageLoad(DraftId("12345"), NormalMode).url
        }
      }

      "must open a draft created for another client as that client" in {
        val sessionRepository  = mock[SessionRepository]
        given app: Application =
          continueApplication(Future.successful(clientAnswers), sessionRepository, savedDraft.copy(clientVrn = Some("111111111")))

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, continueRoute("12345"))

          status(route(app, request).value) mustEqual SEE_OTHER

          val draftAnswers = ArgumentCaptor.forClass(classOf[UserAnswers])
          verify(sessionRepository).startDraft(any[String], draftAnswers.capture(), eqTo(DraftId("12345")))
          draftAnswers.getValue.get(AgentSelectedClientPage).value mustEqual AgentSelectedClient("111111111")
        }
      }

      "must open a draft created without a client without one, even when a client is selected" in {
        val sessionRepository  = mock[SessionRepository]
        given app: Application = continueApplication(Future.successful(clientAnswers), sessionRepository, savedDraft.copy(clientVrn = None))

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, continueRoute("12345"))

          status(route(app, request).value) mustEqual SEE_OTHER

          val draftAnswers = ArgumentCaptor.forClass(classOf[UserAnswers])
          verify(sessionRepository).startDraft(any[String], draftAnswers.capture(), eqTo(DraftId("12345")))
          draftAnswers.getValue.get(AgentSelectedClientPage) mustBe None
        }
      }

      "must redirect to JourneyRecovery without touching the session when the backend refuses the draft" in {
        val sessionRepository = mock[SessionRepository]
        val connector         = mock[NovaImportsBackendConnector]
        when(connector.getDraftNotification(any[DraftId])(using any[HeaderCarrier]))
          .thenReturn(Future.successful(Left(GetDraftNotificationError.Forbidden)))
        given app: Application = agentWithClientApplication(connector, _.overrides(bind[SessionRepository].toInstance(sessionRepository)))

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, continueRoute("12345"))

          redirectLocation(route(app, request).value).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
          verify(sessionRepository, never()).startDraft(any[String], any[UserAnswers], any[DraftId])
        }
      }

      "must fetch the draft only once" in {
        val sessionRepository  = mock[SessionRepository]
        given app: Application = continueApplication(Future.successful(clientAnswers), sessionRepository)

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, continueRoute("12345"))

          status(route(app, request).value) mustEqual SEE_OTHER
          verify(app.injector.instanceOf[NovaImportsBackendConnector], times(1)).getDraftNotification(eqTo(DraftId("12345")))(using
            any[HeaderCarrier]
          )
        }
      }

      "must redirect to JourneyRecovery when the draft can't be stored in the session" in {
        given app: Application = continueApplication(Future.failed(new RuntimeException("mongo error")), mock[SessionRepository])

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, continueRoute("12345"))

          redirectLocation(route(app, request).value).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "must redirect to JourneyRecovery when the draft load throws" in {
        val sessionRepository = mock[SessionRepository]
        when(sessionRepository.set(any[UserAnswers])).thenReturn(Future.successful(true))
        when(sessionRepository.startDraft(any[String], any[UserAnswers], any[DraftId]))
          .thenAnswer(inv => Future.successful(inv.getArgument[UserAnswers](1)))
        val userDataService = mock[UserDataService]
        when(userDataService.storeDraftNotification(any[DraftNotification], any[UserAnswers], any[UserContext])(using any[HeaderCarrier]))
          .thenReturn(Future.failed(new java.net.ConnectException("Connection refused")))
        val connector = mock[NovaImportsBackendConnector]
        when(connector.getDraftNotification(any[DraftId])(using any[HeaderCarrier])).thenReturn(Future.successful(Right(savedDraft)))
        given app: Application = agentWithClientApplication(
          connector,
          _.overrides(bind[SessionRepository].toInstance(sessionRepository), bind[UserDataService].toInstance(userDataService))
        )

        running(app) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, continueRoute("12345"))

          val result = route(app, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }
    }
  }
}

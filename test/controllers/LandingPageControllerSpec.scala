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

package controllers

import base.SpecBase
import com.google.inject.name.Names
import connectors.{GetNotificationSummaryError, NovaImportsBackendConnector}
import controllers.actions.*
import models.{AgentSelectedClient, ClientRef, NotificationSummary, UserAnswers}
import org.jsoup.Jsoup
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{AgentClientsPage, AgentSelectedClientPage}
import pages.sections.introduction.NotDeregisteredPage
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.AnyContentAsEmpty
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier

import scala.concurrent.Future
import scala.jdk.CollectionConverters.*

class LandingPageControllerSpec extends SpecBase with MockitoSugar {

  private lazy val landingPageRoute   = routes.LandingPageController.onPageLoad().url
  private lazy val clientLandingRoute = routes.LandingPageController.onPageLoad(Some(testClientRef)).url
  private lazy val startUrl           = routes.StartController.start().url

  private val testTrader = "Tester Trader"

  private val emptySummary =
    NotificationSummary.IndividualOrOrganisation(
      traderName = Some(testTrader),
      vrn = Some("000000000"),
      hasDraftNotifications = false,
      isDeregistered = false
    )

  private val summaryWithDrafts =
    NotificationSummary.IndividualOrOrganisation(
      traderName = Some(testTrader),
      vrn = Some("000000000"),
      hasDraftNotifications = true,
      isDeregistered = false
    )

  private val summaryNoName =
    NotificationSummary.IndividualOrOrganisation(
      traderName = None,
      vrn = Some("000000000"),
      hasDraftNotifications = false,
      isDeregistered = false
    )

  private val deregisteredSummary =
    NotificationSummary.IndividualOrOrganisation(
      traderName = Some(testTrader),
      vrn = Some("000000000"),
      hasDraftNotifications = false,
      isDeregistered = true
    )

  private val agentSummaryWithoutDrafts =
    NotificationSummary.AgentWithoutClient(
      agentName = Some("ABC Consultancy"),
      hasDraftNotifications = false
    )

  private val agentSummaryNoName =
    NotificationSummary.AgentWithoutClient(
      agentName = None,
      hasDraftNotifications = false
    )

  private val agentSummaryWithDrafts =
    NotificationSummary.AgentWithoutClient(
      agentName = Some("ABC Consultancy"),
      hasDraftNotifications = true
    )

  private val agentSummaryWithClient =
    NotificationSummary.AgentWithClient(
      agentName = Some("ABC Consultancy"),
      clientTraderName = Some("Client Co"),
      clientVrn = "700011916",
      clientHasDraftNotifications = true,
      clientIsDeregistered = false
    )

  private val agentSummaryWithClientNoDrafts =
    agentSummaryWithClient.copy(clientHasDraftNotifications = false)

  private val agentSummaryWithClientNoTraderName =
    agentSummaryWithClient.copy(clientTraderName = None)

  private val userAnswersWithClient = userRecordWithClient(AgentSelectedClient(vrn = "700011916", name = Some("Client Co")))

  private def applicationWith(
    identifierAction: Class[? <: IdentifierAction],
    connector: NovaImportsBackendConnector = stubConnector(emptySummary),
    userAnswers: Option[UserAnswers] = None,
    repo: SessionRepository = sessionRepository
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[IdentifierAction].to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[UserRecordRetrievalAction].toInstance(new FakeUserRecordRetrievalAction(userAnswers)),
        bind[NovaImportsBackendConnector].toInstance(connector),
        bind[SessionRepository].toInstance(repo)
      )
      .build()

  private def sessionRepository: SessionRepository = {
    val repo = mock[SessionRepository]
    when(repo.setPage(any(), any(), any())(any())).thenReturn(Future.successful(emptyUserAnswers))
    when(repo.set(any())).thenReturn(Future.successful(true))
    repo
  }

  private def stubConnector(summary: NotificationSummary): NovaImportsBackendConnector = {
    val m = mock[NovaImportsBackendConnector]
    when(m.getNotificationSummary(any[Option[String]])(using any[HeaderCarrier])) thenReturn Future.successful(Right(summary))
    m
  }

  private def failingSummaryConnector: NovaImportsBackendConnector = {
    val m = mock[NovaImportsBackendConnector]
    when(m.getNotificationSummary(any[Option[String]])(using any[HeaderCarrier]))
      .thenReturn(Future.successful(Left(GetNotificationSummaryError.UpstreamError(500, "boom"))))
    m
  }

  private def mockSessionRepository: SessionRepository = {
    val sessionRepo = mock[SessionRepository]
    when(sessionRepo.setPage(any(), any(), any())(any())).thenReturn(Future.successful(emptyUserAnswers))
    sessionRepo
  }

  private def applicationWithRepo(
    identifierAction: Class[? <: IdentifierAction],
    connector: NovaImportsBackendConnector,
    sessionRepo: SessionRepository
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[IdentifierAction].to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[UserRecordRetrievalAction].toInstance(new FakeUserRecordRetrievalAction(None)),
        bind[NovaImportsBackendConnector].toInstance(connector),
        bind[SessionRepository].toInstance(sessionRepo)
      )
      .build()

  "LandingPageController" - {

    "onPageLoad" - {

      "for a Private Individual with no drafts renders LP1.0 with the empty saved-notification message and trader name caption" in {
        given application: Application = applicationWith(classOf[FakeIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Notification of Vehicle Arrivals (NOVA)")
          body must include("""<span class="govuk-caption-l">Tester Trader</span>""")
          body must include("Create a new notification")
          body must include("Update a submitted notification")
          body must include("Manage a saved notification")
          body must include("You do not have a saved notification")
          body must not include "View, continue or delete a notification"
          body must include(startUrl)
        }
      }

      "for a Private Individual with drafts renders the heading as an enabled link and the has-drafts body" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], stubConnector(summaryWithDrafts))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("View, continue or delete a notification you’ve started but not yet submitted")
          body must not include "You do not have a saved notification"
          body must include("""<a class="govuk-link" href="/nova-imports/saved-notifications">Manage a saved notification</a>""")
        }
      }

      "for a Private Individual when the summary call fails defaults to no drafts" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], failingSummaryConnector)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("You do not have a saved notification")
        }
      }

      "for a Private Individual with no trader name renders LP1.0 without a name caption" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], stubConnector(summaryNoName))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Notification of Vehicle Arrivals (NOVA)")
          body must not include "govuk-caption-l"
          body must not include testTrader
        }
      }

      "for a non-VAT Organisation renders LP1.0 the same as a Private Individual" in {
        given application: Application = applicationWith(classOf[FakeOrganisationIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Notification of Vehicle Arrivals (NOVA)")
          body must include("""<span class="govuk-caption-l">Tester Trader</span>""")
          body must include("Create a new notification")
          body must include("Update a submitted notification")
          body must include("Manage a saved notification")
          body must include("You do not have a saved notification")
        }
      }

      "for a VAT-registered Organisation with no drafts renders LP2.0 with trader name, VRN and the empty saved-notification message" in {
        given application: Application = applicationWith(classOf[FakeVatTraderIdentifierAction])

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Notification of Vehicle Arrivals (NOVA)")
          body must include("Tester")
          body must include("VAT registration number: GB000000000")
          body must include("Create a new notification")
          body must include("Update a submitted notification")
          body must include("Manage a saved notification")
          body must include("You do not have a saved notification")
          body must not include "View, continue or delete a notification"
          body must include(startUrl)
        }
      }

      "for a VAT-registered Organisation with drafts renders the has-drafts saved-notification message" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], stubConnector(summaryWithDrafts))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("View, continue or delete a notification you’ve started but not yet submitted")
          body must not include "You do not have a saved notification"
        }
      }

      "for a VAT-registered Organisation when the summary call fails redirects to JourneyRecovery" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], failingSummaryConnector)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "for a VAT-registered Organisation when the summary returns an unexpected agent shape redirects to JourneyRecovery" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], stubConnector(agentSummaryWithoutDrafts))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "for a VAT-registered Organisation with no trader name renders LP2.0 with the VRN caption and no name, without redirecting to JourneyRecovery" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], stubConnector(summaryNoName))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("VAT registration number: GB000000000")
          body must not include testTrader
          redirectLocation(result) mustBe None
        }
      }

      "for a deregistered VAT-registered Organisation renders LP2.1 with the de-registered banner and no update link" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], stubConnector(deregisteredSummary))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("You are de-registered for VAT")
          body must include("VAT registration number: GB000000000")
          body must include("Create a new notification")
          body must include(startUrl)
          body must not include "Update a submitted notification"
          body must include("You do not have a saved notification")
        }
      }

      "for a VAT-registered Organisation saves the deregistered status from the summary into the session" in {
        val sessionRepo                = mockSessionRepository
        given application: Application =
          applicationWithRepo(classOf[FakeVatTraderIdentifierAction], stubConnector(deregisteredSummary), sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          status(route(application, request).value) mustEqual OK
          verify(sessionRepo).setPage(any(), eqTo(NotDeregisteredPage), eqTo(false))(any())
        }
      }

      "for an Agent with no client renders LP3.0 with the agent name caption and the empty saved-notification message" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryWithoutDrafts))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Notification of Vehicle Arrivals (NOVA)")
          body must include("ABC Consultancy")
          body must include("Create a new notification")
          body must include("Update a submitted notification")
          body must include("Manage a saved notification")
          body must include("You do not have a saved notification")
          body must include("Manage your clients")
          body must include(startUrl)
          body must include(clientselection.routes.LoadingClientListController.onPageLoad().url)
          body must not include "View, continue or delete a notification"
        }
      }

      "for an Agent with no client and drafts renders the has-drafts saved-notification body" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryWithDrafts))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("View, continue or delete a notification you’ve started but not yet submitted")
          body must not include "You do not have a saved notification"
          body must include("""<a class="govuk-link" href="/nova-imports/saved-notifications">Manage a saved notification</a>""")
        }
      }

      "for an Agent with no client when the summary call fails defaults to no drafts and omits the agent caption" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], failingSummaryConnector)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("You do not have a saved notification")
          body must include("Manage your clients")
          body must not include "ABC Consultancy"
        }
      }

      "for an Agent with no client and no agent name renders LP3.0 without a name caption" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryNoName))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must not include "ABC Consultancy"
          body must include("Manage your clients")
        }
      }

      "for an Agent with a selected client passes the client VRN to the backend and renders the agent landing page" in {
        val connector = stubConnector(agentSummaryWithClient)

        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], connector, userAnswers = Some(userAnswersWithClient))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientLandingRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("ABC Consultancy")
          verify(connector).getNotificationSummary(eqTo(Some("700011916")))(using any[HeaderCarrier])
        }
      }

      "for an Agent with a selected client and drafts renders LP3.1 with the agent caption, client details and an enabled saved-notification link" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryWithClient), userAnswers = Some(userAnswersWithClient))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientLandingRoute)

          val result   = route(application, request).value
          val document = Jsoup.parse(contentAsString(result))

          status(result) mustEqual OK
          document.select(".govuk-caption-l").text mustEqual "ABC Consultancy"
          document
            .select(".govuk-summary-card__title")
            .text mustEqual s"Notifying on behalf of ${agentSummaryWithClient.clientTraderName.getOrElse("")}"
          document.select(".govuk-summary-list__value").eachText.asScala.toSeq mustEqual Seq("GB700011916")
          document
            .select("a:containsOwn(Manage a saved notification)")
            .attr("href") mustEqual controllers.notification.routes.ViewSavedNotificationsController.onPageLoad(client = Some(testClientRef)).url
          document.text must include("View, continue or delete a notification you’ve started but not yet submitted")
          document.text must not include "You do not have a saved notification"
        }
      }

      "for an Agent with a selected client and no drafts renders the saved-notification heading disabled with the empty copy" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            stubConnector(agentSummaryWithClientNoDrafts),
            userAnswers = Some(userAnswersWithClient)
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientLandingRoute)

          val result   = route(application, request).value
          val document = Jsoup.parse(contentAsString(result))

          status(result) mustEqual OK
          document.select("a:containsOwn(Manage a saved notification)").isEmpty mustBe true
          document.select("h2.app-text-secondary").text mustEqual "Manage a saved notification"
          document.text must include("You do not have a saved notification")
        }
      }

      "for an Agent with a selected client falls back to the session client name when the summary has no client trader name" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            stubConnector(agentSummaryWithClientNoTraderName),
            userAnswers = Some(userAnswersWithClient)
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientLandingRoute)

          val result   = route(application, request).value
          val document = Jsoup.parse(contentAsString(result))

          status(result) mustEqual OK
          document
            .select(".govuk-summary-card__title")
            .text mustEqual s"Notifying on behalf of ${agentSummaryWithClient.clientTraderName.getOrElse("")}"
          document.select(".govuk-summary-list__value").eachText.asScala.toSeq mustEqual Seq("GB700011916")
        }
      }

      "for an Agent with a selected client when the summary call fails renders LP3.1 from the session client with no drafts and no caption" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], failingSummaryConnector, userAnswers = Some(userAnswersWithClient))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientLandingRoute)

          val result   = route(application, request).value
          val document = Jsoup.parse(contentAsString(result))

          status(result) mustEqual OK
          document.select(".govuk-caption-l").isEmpty mustBe true
          document
            .select(".govuk-summary-card__title")
            .text mustEqual s"Notifying on behalf of ${agentSummaryWithClient.clientTraderName.getOrElse("")}"
          document.select(".govuk-summary-list__value").eachText.asScala.toSeq mustEqual Seq("GB700011916")
          document.text must include("You do not have a saved notification")
        }
      }

      "for an Agent with a selected client when the summary returns an unexpected shape renders LP3.1 from the session client with no drafts" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryWithDrafts), userAnswers = Some(userAnswersWithClient))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientLandingRoute)

          val result   = route(application, request).value
          val document = Jsoup.parse(contentAsString(result))

          status(result) mustEqual OK
          document
            .select(".govuk-summary-card__title")
            .text mustEqual s"Notifying on behalf of ${agentSummaryWithClient.clientTraderName.getOrElse("")}"
          document.select(".govuk-summary-list__value").eachText.asScala.toSeq mustEqual Seq("GB700011916")
          document.text must include("You do not have a saved notification")
        }
      }

      "for an Agent with no client does not render the client summary card" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryWithoutDrafts))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val result   = route(application, request).value
          val document = Jsoup.parse(contentAsString(result))

          status(result) mustEqual OK
          document.select(".govuk-summary-card").isEmpty mustBe true
        }
      }
    }

    "onPageLoad with a client reference" - {

      "must redirect to the landing page without a client when this session does not know the reference" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryWithClient), userAnswers = Some(emptyUserAnswers))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientLandingRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual landingPageRoute
        }
      }

      "must link to before you continue and saved notifications with the client reference" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryWithClient), userAnswers = Some(userAnswersWithClient))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, clientLandingRoute)

          val html = contentAsString(route(application, request).value)

          html must include(controllers.introduction.routes.BeforeYouContinueController.onPageLoad(Some(testClientRef)).url)
          html must include(controllers.introduction.routes.BeforeYouContinueController.onPageLoadAmend(Some(testClientRef)).url)
          html must include(controllers.notification.routes.ViewSavedNotificationsController.onPageLoad(client = Some(testClientRef)).url)
        }
      }

      "must show the agent without a client when the URL has no client reference" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], stubConnector(agentSummaryWithDrafts), userAnswers = Some(userAnswersWithClient))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, landingPageRoute)

          val html = contentAsString(route(application, request).value)

          html must not include "Client Co"
          html must include(controllers.introduction.routes.BeforeYouContinueController.onPageLoad().url)
        }
      }
    }

    "onPageLoadForDraft" - {

      def draftApplication(draftRecord: UserAnswers, userRecord: Option[UserAnswers], repo: SessionRepository): Application =
        new GuiceApplicationBuilder()
          .overrides(
            bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeAgentIdentifierAction],
            bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(Some(draftRecord))),
            bind[SessionRepository].toInstance(repo)
          )
          .build()

      "must go to the landing page for the draft's client, reusing the client's reference" in {
        val repo = sessionRepository
        when(repo.get(any())).thenReturn(Future.successful(Some(userAnswersWithClient)))
        val draftRecord = emptyUserAnswers.set(AgentSelectedClientPage, AgentSelectedClient("700011916", Some("Client Co"))).success.value

        given application: Application = draftApplication(draftRecord, Some(userAnswersWithClient), repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, routes.LandingPageController.onPageLoadForDraft(testDraftId).url)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual clientLandingRoute
          verify(repo, never()).set(any())
        }
      }

      "must give the draft's client a reference when this session has none for it" in {
        val repo = sessionRepository
        when(repo.get(any())).thenReturn(Future.successful(None))
        val draftRecord = emptyUserAnswers.set(AgentSelectedClientPage, AgentSelectedClient("111111111")).success.value

        given application: Application = draftApplication(draftRecord, None, repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, routes.LandingPageController.onPageLoadForDraft(testDraftId).url)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
          verify(repo).set(captor.capture())
          val (ref, client) = captor.getValue.get(AgentClientsPage).value.head
          client.vrn mustEqual "111111111"
          redirectLocation(result).value mustEqual routes.LandingPageController.onPageLoad(Some(ClientRef(ref))).url
        }
      }

      "must go to the landing page without a client for a draft that has none" in {
        val repo = sessionRepository

        given application: Application = draftApplication(emptyUserAnswers, None, repo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, routes.LandingPageController.onPageLoadForDraft(testDraftId).url)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual landingPageRoute
          verify(repo, never()).set(any())
        }
      }
    }
  }
}

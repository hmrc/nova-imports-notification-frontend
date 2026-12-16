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

package connectors

import com.github.tomakehurst.wiremock.client.WireMock.*
import models.{ClientList, ClientListQuery, ClientListStatus, ClientSummary, DraftId, DraftNotificationSummary, DraftNotifications, NotificationSummary, TraderInformation}
import models.responses.{ClientListRefresh, CreateDraftResponse, DeleteFileUploadResponse, GetFileUploadSummaryResponse}
import play.api.libs.json.Json
import org.scalatest.concurrent.{IntegrationPatience, ScalaFutures}
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.Application
import play.api.inject.guice.GuiceApplicationBuilder
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.http.test.WireMockSupport

import java.time.LocalDate

class NovaImportsBackendConnectorISpec
    extends AnyFreeSpec
    with Matchers
    with ScalaFutures
    with IntegrationPatience
    with GuiceOneAppPerSuite
    with WireMockSupport {

  override def fakeApplication(): Application =
    GuiceApplicationBuilder()
      .configure(
        "microservice.services.nova-imports-backend.protocol" -> "http",
        "microservice.services.nova-imports-backend.host"     -> wireMockHost,
        "microservice.services.nova-imports-backend.port"     -> wireMockPort
      )
      .build()

  private given HeaderCarrier = HeaderCarrier()

  private val connector = app.injector.instanceOf[NovaImportsBackendConnector]

  "createDraft" - {

    "returns a CreateDraftResponse on 201 when no client is selected" in {
      wireMockServer.stubFor(
        post(urlEqualTo("/nova-imports/draft-notifications"))
          .willReturn(aResponse().withStatus(201).withBody("""{"draftId":"12345","versionId":1}"""))
      )

      connector.createDraft(None).futureValue mustEqual Right(CreateDraftResponse("12345", 1L))
    }

    "sends the {clientVrn} JSON body and returns a CreateDraftResponse when an agent has a selected client" in {
      wireMockServer.stubFor(
        post(urlEqualTo("/nova-imports/draft-notifications"))
          .withRequestBody(equalToJson("""{"clientVrn":"700011916"}"""))
          .willReturn(aResponse().withStatus(201).withBody("""{"draftId":"67890","versionId":2}"""))
      )

      connector.createDraft(Some("700011916")).futureValue mustEqual Right(CreateDraftResponse("67890", 2L))
    }

    "returns ClientNotFound on 403" in {
      wireMockServer.stubFor(
        post(urlEqualTo("/nova-imports/draft-notifications"))
          .willReturn(aResponse().withStatus(403))
      )

      connector.createDraft(Some("000000000")).futureValue mustEqual Left(CreateDraftError.ClientNotFound)
    }

    "returns UpstreamError on a 5xx response" in {
      wireMockServer.stubFor(
        post(urlEqualTo("/nova-imports/draft-notifications"))
          .willReturn(aResponse().withStatus(503).withBody("upstream down"))
      )

      connector.createDraft(None).futureValue mustEqual Left(CreateDraftError.UpstreamError(503, "upstream down"))
    }

    "returns UpstreamError on 201 when the response body cannot be parsed as a CreateDraftResponse" in {
      wireMockServer.stubFor(
        post(urlEqualTo("/nova-imports/draft-notifications"))
          .willReturn(aResponse().withStatus(201).withBody("""{"unexpected":"shape"}"""))
      )

      connector.createDraft(None).futureValue match {
        case Left(CreateDraftError.UpstreamError(201, message)) =>
          message must startWith("Malformed create draft response")
        case other =>
          fail(s"expected UpstreamError(201, ...) but got $other")
      }
    }
  }

  "getNotificationSummary" - {

    "returns IndividualOrOrganisation when the backend omits vrn and hasClients" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/notification-summary"))
          .willReturn(
            okJson(
              """{"traderName":"ABC LTD","hasDraftNotifications":true,"isDeregistered":false}"""
            )
          )
      )

      connector.getNotificationSummary(None).futureValue mustEqual Right(
        NotificationSummary.IndividualOrOrganisation(
          traderName = Some("ABC LTD"),
          vrn = None,
          hasDraftNotifications = true,
          isDeregistered = false
        )
      )
    }

    "returns ClientNotFound on 403" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/notification-summary"))
          .willReturn(aResponse().withStatus(403).withBody("""{"code":"CLIENT_NOT_FOUND","message":"no relationship"}"""))
      )

      connector.getNotificationSummary(Some("123456789")).futureValue mustEqual Left(GetNotificationSummaryError.ClientNotFound)
    }

    "returns IndividualOrOrganisation with vrn when the backend includes an enrolment" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/notification-summary"))
          .willReturn(
            okJson(
              """{"traderName":"ABC LTD","vrn":"123456789","hasDraftNotifications":true,"isDeregistered":false}"""
            )
          )
      )

      connector.getNotificationSummary(None).futureValue mustEqual Right(
        NotificationSummary.IndividualOrOrganisation(
          traderName = Some("ABC LTD"),
          vrn = Some("123456789"),
          hasDraftNotifications = true,
          isDeregistered = false
        )
      )
    }

    "returns AgentWithoutClient when hasClients is null" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/notification-summary"))
          .willReturn(
            okJson(
              """{"agentName":"ABC LTD","hasDraftNotifications":false,"hasClients":null}"""
            )
          )
      )

      connector.getNotificationSummary(None).futureValue mustEqual Right(
        NotificationSummary.AgentWithoutClient(
          agentName = Some("ABC LTD"),
          hasDraftNotifications = false
        )
      )
    }

    "sends the client VRN body and returns AgentWithClient when an agent has a selected client" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/notification-summary"))
          .withRequestBody(equalToJson("""{"clientVrn":"700011916"}"""))
          .willReturn(
            okJson(
              """{"agentName":"ABC LTD","clientTraderName":"CLIENT LTD","clientVrn":"700011916","clientHasDraftNotifications":true,"clientIsDeregistered":false,"hasClients":true}"""
            )
          )
      )

      connector.getNotificationSummary(Some("700011916")).futureValue mustEqual Right(
        NotificationSummary.AgentWithClient(
          agentName = Some("ABC LTD"),
          clientTraderName = Some("CLIENT LTD"),
          clientVrn = "700011916",
          clientHasDraftNotifications = true,
          clientIsDeregistered = false
        )
      )
    }

    "sends no body when no client is selected" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/notification-summary"))
          .willReturn(
            okJson(
              """{"traderName":"ABC LTD","hasDraftNotifications":false,"isDeregistered":false}"""
            )
          )
      )

      connector.getNotificationSummary(None).futureValue mustEqual Right(
        NotificationSummary.IndividualOrOrganisation(
          traderName = Some("ABC LTD"),
          vrn = None,
          hasDraftNotifications = false,
          isDeregistered = false
        )
      )
    }

    "returns UpstreamError on a 5xx response" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/notification-summary"))
          .willReturn(aResponse().withStatus(500).withBody("boom"))
      )

      connector.getNotificationSummary(None).futureValue mustEqual Left(
        GetNotificationSummaryError.UpstreamError(500, "boom")
      )
    }

    "returns UpstreamError when the 200 body cannot be parsed as a NotificationSummary" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/notification-summary"))
          .willReturn(okJson("""{"unexpected":"shape"}"""))
      )

      connector.getNotificationSummary(None).futureValue match {
        case Left(GetNotificationSummaryError.UpstreamError(200, message)) =>
          message must startWith("Malformed notification summary")
        case other =>
          fail(s"expected UpstreamError(200, ...) but got $other")
      }
    }
  }

  "updateDraftSection" - {

    val draftId   = DraftId("abc-123")
    val sectionId = "initial-questions"
    val url       = s"/nova-imports/draft-notifications/${draftId.value}/sections/$sectionId"
    val body      = Json.obj("vehicleFromEuToNi" -> true)

    "returns the new versionId on 200" in {
      wireMockServer.stubFor(
        put(urlEqualTo(url))
          .withRequestBody(equalToJson(body.toString))
          .willReturn(aResponse().withStatus(200).withBody("""{"versionId":3}"""))
      )

      connector.updateDraftSection(draftId, sectionId, body).futureValue mustEqual Right(3L)
    }

    "escapes slashes in a supplierNumber section Id so backend handles as a single section id" in {
      val supplierSectionId = "supplier/1/details"
      val supplierUrl       = s"/nova-imports/draft-notifications/${draftId.value}/sections/supplier%2F1%2Fdetails"

      wireMockServer.stubFor(
        put(urlEqualTo(supplierUrl))
          .withRequestBody(equalToJson(body.toString))
          .willReturn(aResponse().withStatus(200).withBody("""{"versionId":4}"""))
      )

      connector.updateDraftSection(draftId, supplierSectionId, body).futureValue mustEqual Right(4L)
    }

    "returns Forbidden on 403" in {
      wireMockServer.stubFor(
        put(urlEqualTo(url))
          .willReturn(aResponse().withStatus(403))
      )

      connector.updateDraftSection(draftId, sectionId, body).futureValue mustEqual Left(UpdateSectionError.Forbidden)
    }

    "returns NotFound on 404" in {
      wireMockServer.stubFor(
        put(urlEqualTo(url))
          .willReturn(aResponse().withStatus(404))
      )

      connector.updateDraftSection(draftId, sectionId, body).futureValue mustEqual Left(UpdateSectionError.NotFound)
    }

    "returns UpstreamError on a 5xx response" in {
      wireMockServer.stubFor(
        put(urlEqualTo(url))
          .willReturn(aResponse().withStatus(500).withBody("upstream error"))
      )

      connector.updateDraftSection(draftId, sectionId, body).futureValue mustEqual Left(
        UpdateSectionError.UpstreamError(500, "upstream error")
      )
    }
  }

  "deleteDraftSections" - {

    val draftId    = DraftId("12345")
    val url        = s"/nova-imports/draft-notifications/${draftId.value}/sections"
    val sectionIds = Seq("supplier/1/vehicle/2/type", "supplier/1/vehicle/2/details", "supplier/1/vehicle/2/additional-information")

    "returns the new versionId on 200" in {
      wireMockServer.stubFor(
        delete(urlEqualTo(url))
          .withRequestBody(equalToJson(Json.obj("versionId" -> 6, "sectionIds" -> sectionIds).toString))
          .willReturn(aResponse().withStatus(200).withBody("""{"draftId":"12345","versionId":7,"lastUpdatedDate":"2026-11-19"}"""))
      )

      connector.deleteDraftSections(draftId, sectionIds, 6L).futureValue mustEqual Right(7L)
    }

    "returns Forbidden on 403" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(aResponse().withStatus(403)))

      connector.deleteDraftSections(draftId, sectionIds, 6L).futureValue mustEqual Left(UpdateSectionError.Forbidden)
    }

    "returns NotFound on 404" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(aResponse().withStatus(404)))

      connector.deleteDraftSections(draftId, sectionIds, 6L).futureValue mustEqual Left(UpdateSectionError.NotFound)
    }

    "returns UpstreamError on a 5xx response" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(aResponse().withStatus(502).withBody("upstream error")))

      connector.deleteDraftSections(draftId, sectionIds, 6L).futureValue mustEqual Left(UpdateSectionError.UpstreamError(502, "upstream error"))
    }
  }

  "getTraderInformation" - {

    val url = "/nova-imports/trader-information"

    "returns the trader information on 200" in {
      wireMockServer.stubFor(
        get(urlEqualTo(url))
          .willReturn(
            okJson(
              """{"traderName":"ABC LTD","tradingName":"ABC Trading",
                |"addressLine1":"1 High Street","addressLine2":"Testtown","postcode":"TF3 4ER"}""".stripMargin
            )
          )
      )

      connector.getTraderInformation().futureValue mustEqual Right(
        TraderInformation(
          traderName = Some("ABC LTD"),
          tradingName = Some("ABC Trading"),
          addressLine1 = Some("1 High Street"),
          addressLine2 = Some("Testtown"),
          addressLine3 = None,
          addressLine4 = None,
          postcode = Some("TF3 4ER")
        )
      )
    }

    "ignores any field the backend adds that this journey does not display" in {
      wireMockServer.stubFor(
        get(urlEqualTo(url))
          .willReturn(okJson("""{"traderName":"ABC LTD","vrn":"123456789","status":"Registered","email":"test@test.com"}"""))
      )

      connector.getTraderInformation().futureValue mustEqual Right(
        TraderInformation(Some("ABC LTD"), None, None, None, None, None, None)
      )
    }

    "returns NotFound on 404 when the vrn has no trader record" in {
      wireMockServer.stubFor(
        get(urlEqualTo(url))
          .willReturn(aResponse().withStatus(404).withBody("""{"code":"TRADER_NOT_FOUND","message":"No trader found"}"""))
      )

      connector.getTraderInformation().futureValue mustEqual Left(GetTraderInformationError.NotFound)
    }

    "returns UpstreamError on a 5xx response" in {
      wireMockServer.stubFor(
        get(urlEqualTo(url))
          .willReturn(aResponse().withStatus(502).withBody("downstream service error"))
      )

      connector.getTraderInformation().futureValue mustEqual Left(
        GetTraderInformationError.UpstreamError(502, "downstream service error")
      )
    }

    "returns UpstreamError when the 200 body is not trader information" in {
      wireMockServer.stubFor(
        get(urlEqualTo(url))
          .willReturn(okJson("""["not","an","object"]"""))
      )

      connector.getTraderInformation().futureValue match {
        case Left(GetTraderInformationError.UpstreamError(200, message)) =>
          message must startWith("Malformed trader information")
        case other =>
          fail(s"expected UpstreamError(200, ...) but got $other")
      }
    }
  }

  "createUploadTracking" - {

    val draftId = DraftId("DRAFT-001")
    val successRedirect = "http://localhost:10300/nova-imports/notification/12345/vehicle-spreadsheet-upload"
    val errorRedirect   = "http://localhost:10300/nova-imports/notification/12345/upload-vehicle-spreadsheet"
    val path            = s"/nova-imports/draft-notifications/${draftId.value}/create-upload-tracking"

    // Upscan sends the browser back to the redirects, so they must reach the backend unchanged
    def uploadTrackingRequest =
      post(urlPathEqualTo(path))
        .withQueryParam("isAmendment", equalTo("false"))
        .withQueryParam("successRedirect", equalTo(successRedirect))
        .withQueryParam("errorRedirect", equalTo(errorRedirect))

    "returns NotFound on 404 when there is no draft with that id" in {
      wireMockServer.stubFor(
        uploadTrackingRequest
          .willReturn(aResponse().withStatus(404).withBody("""{"errorCode":"DRAFT_NOTIFICATION_NOT_FOUND"}"""))
      )

      connector.createUploadTracking(draftId, None, successRedirect, errorRedirect).futureValue mustEqual Left(CreateUploadTrackingError.NotFound)
    }

    "returns Forbidden on 403 when the draft belongs to another user" in {
      wireMockServer.stubFor(
        uploadTrackingRequest
          .willReturn(aResponse().withStatus(403).withBody("""{"errorCode":"FORBIDDEN"}"""))
      )

      connector.createUploadTracking(draftId, None, successRedirect, errorRedirect).futureValue mustEqual Left(CreateUploadTrackingError.Forbidden)
    }

    "returns UpstreamError on 502 when upscan-initiate fails" in {
      wireMockServer.stubFor(
        uploadTrackingRequest
          .willReturn(aResponse().withStatus(502).withBody("upscan unavailable"))
      )

      connector.createUploadTracking(draftId, None, successRedirect, errorRedirect).futureValue mustEqual Left(
        CreateUploadTrackingError.UpstreamError(502, "upscan unavailable")
      )
    }

    "returns UpstreamError on 201 when the response body cannot be parsed" in {
      wireMockServer.stubFor(
        uploadTrackingRequest
          .willReturn(aResponse().withStatus(201).withBody("""{"unexpected":"shape"}"""))
      )

      connector.createUploadTracking(draftId, None, successRedirect, errorRedirect).futureValue match {
        case Left(CreateUploadTrackingError.UpstreamError(201, message)) =>
          message must startWith("Malformed create upload tracking response")
        case other =>
          fail(s"expected UpstreamError(201, ...) but got $other")
      }
    }
  }

  "getClientListStatus" - {

    val url = "/nova-imports/client-list-status"

    "returns the status on 200" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(okJson("""{"status":"InProgress"}""")))

      connector.getClientListStatus().futureValue mustEqual Right(ClientListStatus.InProgress)
    }

    "returns UpstreamError on an unknown status" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(okJson("""{"status":"Pending"}""")))

      connector.getClientListStatus().futureValue match {
        case Left(GetClientListStatusError.UpstreamError(200, message)) => message must include("Malformed client list status")
        case other                                                      => fail(s"expected UpstreamError(200, ...) but got $other")
      }
    }

    "returns UpstreamError on 500" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(aResponse().withStatus(500).withBody("boom")))

      connector.getClientListStatus().futureValue mustEqual Left(GetClientListStatusError.UpstreamError(500, "boom"))
    }
  }

  "refreshClientList" - {

    val url = "/nova-imports/client/refresh"

    "returns the browser interval when the refresh started" in {
      wireMockServer.stubFor(post(urlEqualTo(url)).willReturn(okJson("""{"success":true,"browserInterval":8000}""")))

      connector.refreshClientList().futureValue mustEqual Right(ClientListRefresh(success = true, browserInterval = Some(8000)))
    }

    "returns success false without an interval when the refresh did not start" in {
      wireMockServer.stubFor(post(urlEqualTo(url)).willReturn(okJson("""{"success":false}""")))

      connector.refreshClientList().futureValue mustEqual Right(ClientListRefresh(success = false, browserInterval = None))
    }

    "returns UpstreamError on 500" in {
      wireMockServer.stubFor(post(urlEqualTo(url)).willReturn(aResponse().withStatus(500).withBody("boom")))

      connector.refreshClientList().futureValue mustEqual Left(RefreshClientListError.UpstreamError(500, "boom"))
    }
  }

  "getClientList" - {

    val body =
      """{"clients":[{"name":"TARI Limited","vatRegistrationNumber":"123456789"}],"totalCount":42,"clientNameStartingCharacters":["B","T"]}"""

    val expected = ClientList(Seq(ClientSummary("TARI Limited", "123456789")), 42, Seq("B", "T"))

    "requests a page of all clients when there is no search" in {
      wireMockServer.stubFor(get(urlEqualTo("/nova-imports/clients?start=10&count=10")).willReturn(okJson(body)))

      connector.getClientList(ClientListQuery(start = 10, count = 10)).futureValue mustEqual Right(expected)
    }

    "searches by name" in {
      wireMockServer.stubFor(get(urlEqualTo("/nova-imports/clients?name=TARI+Limited&start=0&count=10")).willReturn(okJson(body)))

      connector.getClientList(ClientListQuery(name = Some("TARI Limited"), start = 0, count = 10)).futureValue mustEqual Right(expected)
    }

    "searches by vrn" in {
      wireMockServer.stubFor(get(urlEqualTo("/nova-imports/clients?vrn=123456789&start=0&count=10")).willReturn(okJson(body)))

      connector.getClientList(ClientListQuery(vrn = Some("123456789"), start = 0, count = 10)).futureValue mustEqual Right(expected)
    }

    "requests every client when the query is the default" in {
      wireMockServer.stubFor(get(urlEqualTo("/nova-imports/clients?start=0&count=-1")).willReturn(okJson(body)))

      connector.getClientList(ClientListQuery()).futureValue mustEqual Right(expected)
    }

    "returns UpstreamError on a malformed body" in {
      wireMockServer.stubFor(get(urlPathEqualTo("/nova-imports/clients")).willReturn(okJson("""{"clients":[]}""")))

      connector.getClientList(ClientListQuery()).futureValue match {
        case Left(GetClientListError.UpstreamError(200, message)) => message must include("Malformed client list")
        case other                                                => fail(s"expected UpstreamError(200, ...) but got $other")
      }
    }

    "returns UpstreamError on 502" in {
      wireMockServer.stubFor(get(urlPathEqualTo("/nova-imports/clients")).willReturn(aResponse().withStatus(502).withBody("down")))

      connector.getClientList(ClientListQuery()).futureValue mustEqual Left(GetClientListError.UpstreamError(502, "down"))
    }
  }

  "removeClient" - {

    "sends a DELETE for the client VRN and returns success on 202" in {
      wireMockServer.stubFor(delete(urlEqualTo("/nova-imports/clients/123456789")).willReturn(aResponse().withStatus(202)))

      connector.removeClient("123456789").futureValue mustEqual Right(())
    }

    "escapes slashes in the VRN so it stays a single path segment" in {
      wireMockServer.stubFor(delete(urlEqualTo("/nova-imports/clients/..%2Fdraft-notifications")).willReturn(aResponse().withStatus(202)))

      connector.removeClient("../draft-notifications").futureValue mustEqual Right(())
    }

    "returns UpstreamError on 400 when the VRN is not all digits" in {
      val body = """{"code":"BAD_REQUEST","message":"Client VRN must be all digits"}"""
      wireMockServer.stubFor(delete(urlEqualTo("/nova-imports/clients/12345678X")).willReturn(aResponse().withStatus(400).withBody(body)))

      connector.removeClient("12345678X").futureValue mustEqual Left(RemoveClientError.UpstreamError(400, body))
    }

    "returns UpstreamError on 403 when the agent no longer has the client" in {
      val body = """{"code":"CLIENT_NOT_FOUND","message":"The agent does not have an active relationship with client VRN 123456789"}"""
      wireMockServer.stubFor(delete(urlEqualTo("/nova-imports/clients/123456789")).willReturn(aResponse().withStatus(403).withBody(body)))

      connector.removeClient("123456789").futureValue mustEqual Left(RemoveClientError.UpstreamError(403, body))
    }

    "returns UpstreamError on 502" in {
      val body = """{"code":"ACTIVEMQ_PROXY_ERROR","message":"downstream service error"}"""
      wireMockServer.stubFor(delete(urlEqualTo("/nova-imports/clients/123456789")).willReturn(aResponse().withStatus(502).withBody(body)))

      connector.removeClient("123456789").futureValue mustEqual Left(RemoveClientError.UpstreamError(502, body))
    }
  }

  "getDraftNotifications" - {

    "returns page 2 of the drafts when the backend returns status 200" in {
      val body =
        """{"drafts":[
          |{"draftId":"12345","purchaserName":"Purchaser Company 1 Ltd","purchaseLocation":"withinEu","numberOfVehicles":3,"createdDate":"2026-03-01"},
          |{"draftId":"12347","purchaserName":null,"purchaseLocation":null,"numberOfVehicles":null,"createdDate":"2026-03-05"}
          |],"totalCount":12,"page":2,"pageSize":10}""".stripMargin

      wireMockServer.stubFor(get(urlEqualTo("/nova-imports/draft-notifications?page=2&pageSize=10")).willReturn(okJson(body)))

      connector.getDraftNotifications(None, 2, 10).futureValue mustEqual Right(
        DraftNotifications(
          Seq(
            DraftNotificationSummary("12345", Some("Purchaser Company 1 Ltd"), Some("withinEu"), Some(3), LocalDate.of(2026, 3, 1)),
            DraftNotificationSummary("12347", None, None, None, LocalDate.of(2026, 3, 5))
          ),
          totalCount = 12,
          page = 2,
          pageSize = 10
        )
      )
    }

    "returns an empty drafts list on status 200 for clientVrn 123456789" in {
      wireMockServer.stubFor(
        get(urlEqualTo("/nova-imports/draft-notifications?clientVrn=123456789&page=1&pageSize=10"))
          .willReturn(okJson("""{"drafts":[],"totalCount":0,"page":1,"pageSize":10}"""))
      )

      connector.getDraftNotifications(Some("123456789"), 1, 10).futureValue mustEqual Right(DraftNotifications(Seq.empty, 0, 1, 10))
    }

    "returns UpstreamError on 500" in {
      wireMockServer.stubFor(get(urlPathEqualTo("/nova-imports/draft-notifications")).willReturn(aResponse().withStatus(500).withBody("boom")))

      connector.getDraftNotifications(None, 1, 10).futureValue mustEqual Left(GetDraftNotificationsError.UpstreamError(500, "boom"))
    }
  }

  "getFileUploadSummary" - {

    val draftId = DraftId("12345")
    val url     = s"/nova-imports/draft-notifications/${draftId.value}/upload-results"

    "returns the summary on 200" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(okJson("""{"fileStatus":"VALIDATING"}""")))

      connector.getFileUploadSummary(draftId).futureValue mustEqual Right(GetFileUploadSummaryResponse("VALIDATING", None, None))
    }

    "returns the failure reason when verification failed" in {
      wireMockServer.stubFor(
        get(urlEqualTo(url)).willReturn(
          okJson("""{"fileStatus":"VERIFICATION_FAILED","failureDetails":{"failureReason":"QUARANTINE","message":"virus found"}}""")
        )
      )

      connector.getFileUploadSummary(draftId).futureValue mustEqual Right(
        GetFileUploadSummaryResponse("VERIFICATION_FAILED", Some("QUARANTINE"), None)
      )
    }

    "returns the fileName once known" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(okJson("""{"fileStatus":"VALIDATING","fileName":"car_spreadsheet.ods"}""")))

      connector.getFileUploadSummary(draftId).futureValue mustEqual Right(
        GetFileUploadSummaryResponse("VALIDATING", None, Some("car_spreadsheet.ods"))
      )
    }

    "returns Forbidden on 403" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(aResponse().withStatus(403)))

      connector.getFileUploadSummary(draftId).futureValue mustEqual Left(GetFileUploadSummaryError.Forbidden)
    }

    "returns NotFound on 404" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(aResponse().withStatus(404)))

      connector.getFileUploadSummary(draftId).futureValue mustEqual Left(GetFileUploadSummaryError.NotFound)
    }

    "returns UpstreamError on a malformed body" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(okJson("""{"unexpected":"shape"}""")))

      connector.getFileUploadSummary(draftId).futureValue match {
        case Left(GetFileUploadSummaryError.UpstreamError(200, message)) => message must include("Malformed upload summary response")
        case other                                                       => fail(s"expected UpstreamError(200, ...) but got $other")
      }
    }

    "returns UpstreamError on 500" in {
      wireMockServer.stubFor(get(urlEqualTo(url)).willReturn(aResponse().withStatus(500).withBody("boom")))

      connector.getFileUploadSummary(draftId).futureValue mustEqual Left(GetFileUploadSummaryError.UpstreamError(500, "boom"))
    }
  }

  "deleteFileUpload" - {

    val draftId = DraftId("12345")
    val url     = s"/nova-imports/draft-notifications/${draftId.value}/upload-results"

    "returns success on 200" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(okJson("""{"success":true}""")))

      connector.deleteFileUpload(draftId).futureValue mustEqual Right(DeleteFileUploadResponse(true))
    }

    "returns Forbidden on 403" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(aResponse().withStatus(403)))

      connector.deleteFileUpload(draftId).futureValue mustEqual Left(DeleteFileUploadError.Forbidden)
    }

    "returns NotFound on 404" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(aResponse().withStatus(404)))

      connector.deleteFileUpload(draftId).futureValue mustEqual Left(DeleteFileUploadError.NotFound)
    }

    "returns UpstreamError on a malformed body" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(okJson("""{"unexpected":"shape"}""")))

      connector.deleteFileUpload(draftId).futureValue match {
        case Left(DeleteFileUploadError.UpstreamError(200, message)) => message must include("Malformed delete file upload response")
        case other                                                   => fail(s"expected UpstreamError(200, ...) but got $other")
      }
    }

    "returns UpstreamError on 500" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(aResponse().withStatus(500).withBody("boom")))

      connector.deleteFileUpload(draftId).futureValue mustEqual Left(DeleteFileUploadError.UpstreamError(500, "boom"))
    }
  }

  "deleteDraftNotification" - {

    val draftId = DraftId("12345")
    val url     = s"/nova-imports/draft-notifications/${draftId.value}"

    "sends clientVrn 700700700 as a query parameter and returns success on 204" in {
      wireMockServer.stubFor(delete(urlEqualTo(s"$url?clientVrn=700700700")).willReturn(aResponse().withStatus(204)))

      connector.deleteDraftNotification(draftId, Some("700700700")).futureValue mustEqual Right(true)
    }

    "sends no query parameter when there is no clientVrn" in {
      wireMockServer.stubFor(delete(urlEqualTo(url)).willReturn(aResponse().withStatus(204)))

      connector.deleteDraftNotification(draftId, None).futureValue mustEqual Right(true)
    }
  }

  "submitDraftNotification" - {

    val draftId = DraftId("12345")
    val url     = s"/nova-imports/draft-notifications/${draftId.value}/submit"

    "sends clientVrn 700700700 as a query parameter and returns success on 204" in {
      wireMockServer.stubFor(post(urlEqualTo(s"$url?clientVrn=700700700")).willReturn(aResponse().withStatus(200)))

      connector.submitDraftNotification(draftId, "en", Some("700700700")).futureValue mustEqual Right(true)
    }

    "sends no query parameter when there is no clientVrn" in {
      wireMockServer.stubFor(post(urlEqualTo(url)).willReturn(aResponse().withStatus(200)))

      connector.submitDraftNotification(draftId, "en", None).futureValue mustEqual Right(true)
    }
  }
}

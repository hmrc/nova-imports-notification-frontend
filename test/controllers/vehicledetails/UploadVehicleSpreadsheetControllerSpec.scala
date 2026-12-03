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

package controllers.vehicledetails

import base.SpecBase
import com.google.inject.name.Names
import config.FrontendAppConfig
import connectors.{CreateUploadTrackingError, DeleteFileUploadError, GetFileUploadSummaryError, NovaImportsBackendConnector}
import controllers.actions.*
import controllers.{routes, vehicledetails}
import models.responses.{CreateUploadTrackingResponse, DeleteFileUploadResponse, GetFileUploadSummaryResponse}
import models.{AgentSelectedClient, DraftId, SpreadsheetUploadError, UserAnswers}
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.introduction.AmendSubmittedNotificationPage
import pages.{AgentSelectedClientPage, DraftIdPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import uk.gov.hmrc.http.HeaderCarrier
import views.html.UploadVehicleSpreadsheetView

import scala.concurrent.Future

class UploadVehicleSpreadsheetControllerSpec extends SpecBase with MockitoSugar {

  private lazy val onPageLoadRoute = vehicledetails.routes.UploadVehicleSpreadsheetController.onPageLoad(testDraftId).url
  private lazy val restartRoute    = vehicledetails.routes.UploadVehicleSpreadsheetController.onPageLoad(testDraftId, restart = true).url

  private val draftId = testDraftId

  private val uploadTracking = CreateUploadTrackingResponse(
    reference = "11370e18-6e24-453e-b45a-76d3e32ea33d",
    uploadUrl = "https://bucketName.s3.eu-west-2.amazonaws.com",
    fields = Map("key" -> "11370e18-6e24-453e-b45a-76d3e32ea33d", "policy" -> "xxxxxxxx==")
  )

  private val acquisitionAnswers: UserAnswers =
    emptyUserAnswers.unsafeSet(DraftIdPage, draftId).unsafeSet(VehicleFromEuPage, true)

  private def connectorReturning(
    createResult: Either[CreateUploadTrackingError, CreateUploadTrackingResponse] = Right(uploadTracking),
    summaryResult: Either[GetFileUploadSummaryError, GetFileUploadSummaryResponse] = Left(GetFileUploadSummaryError.NotFound),
    deleteResult: Either[DeleteFileUploadError, DeleteFileUploadResponse] = Right(DeleteFileUploadResponse(true))
  ): NovaImportsBackendConnector = {
    val connector = mock[NovaImportsBackendConnector]
    when(connector.createUploadTracking(any[DraftId], any[Option[Boolean]], any[String], any[String])(using any[HeaderCarrier]))
      .thenReturn(Future.successful(createResult))
    when(connector.getFileUploadSummary(any[DraftId])(using any[HeaderCarrier]))
      .thenReturn(Future.successful(summaryResult))
    when(connector.deleteFileUpload(any[DraftId])(using any[HeaderCarrier]))
      .thenReturn(Future.successful(deleteResult))
    connector
  }

  private def applicationFor(
    standardIdentifier: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers],
    connector: NovaImportsBackendConnector = connectorReturning()
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(standardIdentifier),
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers)),
        bind[NovaImportsBackendConnector].toInstance(connector)
      )
      .build()

  "UploadVehicleSpreadsheetController.onPageLoad" - {

    "must return OK and render the upload form from the upscan details for a VAT-registered organisation" in {
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers))

      running(application) {
        val request   = FakeRequest(GET, onPageLoadRoute)
        val result    = route(application, request).value
        val view      = application.injector.instanceOf[UploadVehicleSpreadsheetView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          uploadTracking.uploadUrl,
          uploadTracking.fields,
          appConfig.multipleVehiclesSpreadsheetsUrl,
          None
        )(request, messages(application)).toString
      }
    }

    "must render the error upscan reported when it redirected the user back here" in {
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers))

      running(application) {
        val request =
          FakeRequest(GET, s"$onPageLoadRoute?errorMessage=%27file%27+field+not+found&key=abc&errorCode=InvalidArgument")
        val result    = route(application, request).value
        val view      = application.injector.instanceOf[UploadVehicleSpreadsheetView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          uploadTracking.uploadUrl,
          uploadTracking.fields,
          appConfig.multipleVehiclesSpreadsheetsUrl,
          Some(SpreadsheetUploadError.NoFileSelected)
        )(request, messages(application)).toString
      }
    }

    "must fall back to the generic upload error for an errorCode it does not recognise" in {
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers))

      running(application) {
        val request   = FakeRequest(GET, s"$onPageLoadRoute?errorCode=AccessDenied")
        val result    = route(application, request).value
        val view      = application.injector.instanceOf[UploadVehicleSpreadsheetView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          uploadTracking.uploadUrl,
          uploadTracking.fields,
          appConfig.multipleVehiclesSpreadsheetsUrl,
          Some(SpreadsheetUploadError.UploadFailed)
        )(request, messages(application)).toString
      }
    }

    "must ask the backend to start an upload for the current draft when none exists yet" in {
      val connector   = connectorReturning()
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual OK
        verify(connector).createUploadTracking(eqTo(draftId), eqTo(None), any[String], any[String])(using any[HeaderCarrier])
      }
    }

    "must give Upscan return URLs that name the draft, so the browser comes back to the same notification" in {
      val connector   = connectorReturning()
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val host   = application.injector.instanceOf[FrontendAppConfig].host
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual OK
        verify(connector).createUploadTracking(
          eqTo(draftId),
          eqTo(None),
          eqTo(s"$host/nova-imports/notification/${draftId.value}/vehicle-spreadsheet-upload"),
          eqTo(s"$host/nova-imports/notification/${draftId.value}/upload-vehicle-spreadsheet")
        )(using any[HeaderCarrier])
      }
    }

    "must forward the amendment flag from AmendSubmittedNotificationPage to the backend" in {
      val connector   = connectorReturning()
      val answers     = acquisitionAnswers.unsafeSet(AmendSubmittedNotificationPage, true)
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual OK
        verify(connector).createUploadTracking(eqTo(draftId), eqTo(Some(true)), any[String], any[String])(using any[HeaderCarrier])
      }
    }

    "must render the form when the existing upload for this draft is still AwaitingUpload" in {
      val connector   = connectorReturning(summaryResult = Right(GetFileUploadSummaryResponse("AWAITING_UPLOAD", None, None)))
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual OK
        verify(connector).createUploadTracking(eqTo(draftId), eqTo(None), any[String], any[String])(using any[HeaderCarrier])
      }
    }

    "must redirect to the upload status page instead of starting a new upload when one is already in progress or resolved" in {
      val connector   = connectorReturning(summaryResult = Right(GetFileUploadSummaryResponse("VALIDATED", None, Some("car.ods"))))
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual vehicledetails.routes.VehicleSpreadsheetUploadController.onPageLoad(testDraftId).url
        verify(connector, never).createUploadTracking(any[DraftId], any[Option[Boolean]], any[String], any[String])(using any[HeaderCarrier])
      }
    }

    "must redirect to Unauthorised when the existing upload summary lookup returns Forbidden" in {
      val connector   = connectorReturning(summaryResult = Left(GetFileUploadSummaryError.Forbidden))
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery when the existing upload summary lookup fails upstream" in {
      val connector   = connectorReturning(summaryResult = Left(GetFileUploadSummaryError.UpstreamError(502, "boom")))
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must not delete anything when restart is not requested" in {
      val connector   = connectorReturning()
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual OK
        verify(connector, never).deleteFileUpload(any[DraftId])(using any[HeaderCarrier])
      }
    }

    "must delete the existing upload before starting a fresh one when restart is requested" in {
      // the mocked getFileUploadSummary can't dynamically reflect the delete happening, so it's set up
      // as NotFound throughout - representing the real backend state once the delete has taken effect
      val connector   = connectorReturning(summaryResult = Left(GetFileUploadSummaryError.NotFound))
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, restartRoute)).value

        status(result) mustEqual OK
        verify(connector).deleteFileUpload(eqTo(draftId))(using any[HeaderCarrier])
        verify(connector).createUploadTracking(eqTo(draftId), eqTo(None), any[String], any[String])(using any[HeaderCarrier])
      }
    }

    "must still start a fresh upload when restart is requested but the delete call fails" in {
      val connector = connectorReturning(
        summaryResult = Left(GetFileUploadSummaryError.NotFound),
        deleteResult = Left(DeleteFileUploadError.UpstreamError(502, "boom"))
      )
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(acquisitionAnswers), connector)

      running(application) {
        val result = route(application, FakeRequest(GET, restartRoute)).value

        status(result) mustEqual OK
        verify(connector).createUploadTracking(eqTo(draftId), eqTo(None), any[String], any[String])(using any[HeaderCarrier])
      }
    }

    "must allow an agent who has selected a client" in {
      val answers     = acquisitionAnswers.unsafeSet(AgentSelectedClientPage, AgentSelectedClient("700011916", Some("Client Co")))
      val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answers))

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual OK
      }
    }

    "must redirect to Unauthorised for an agent who has not selected a client" in {
      val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(acquisitionAnswers))

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a private individual" in {
      val application = applicationFor(classOf[FakeIdentifierAction], Some(acquisitionAnswers))

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a non-VAT organisation" in {
      val application = applicationFor(classOf[FakeOrganisationIdentifierAction], Some(acquisitionAnswers))

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when the draft id is missing" in {
      val answersWithoutDraft = emptyUserAnswers.unsafeSet(VehicleFromEuPage, true)
      val application         = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithoutDraft))

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when the vehicle origin question has not been answered" in {
      val answersWithoutOrigin = emptyUserAnswers.unsafeSet(DraftIdPage, draftId)
      val application          = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithoutOrigin))

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised if no session data is found" in {
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], None)

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery when the backend has no draft with that id" in {
      val application =
        applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(acquisitionAnswers),
          connectorReturning(createResult = Left(CreateUploadTrackingError.NotFound))
        )

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery when the draft belongs to another user" in {
      val application =
        applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(acquisitionAnswers),
          connectorReturning(createResult = Left(CreateUploadTrackingError.Forbidden))
        )

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery when the backend cannot start the upload" in {
      val application = applicationFor(
        classOf[FakeVatTraderIdentifierAction],
        Some(acquisitionAnswers),
        connectorReturning(createResult = Left(CreateUploadTrackingError.UpstreamError(502, "upscan unavailable")))
      )

      running(application) {
        val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }
  }
}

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
import connectors.{NovaImportsBackendConnector, UpdateSectionError}
import controllers.actions.*
import controllers.{routes, vehicledetails}
import forms.DeleteImportFormProvider
import models.*
import org.mockito.ArgumentMatchers.{any, argThat, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.*
import pages.{DraftIdPage, DraftVersionIdPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllImportsQuery, AllVehiclesQuery}
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier
import views.html.DeleteImportView

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import scala.concurrent.Future

class DeleteImportControllerSpec extends SpecBase with MockitoSugar {

  val form = new DeleteImportFormProvider()()

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(2)

  val importEntryNumber          = "12345"
  val formatter                  = DateTimeFormatter.ofPattern("dd/MM/yy")
  val importEntryDate: LocalDate = LocalDate.parse("27/03/26", formatter)

  lazy val deleteImportRoute = vehicledetails.routes.DeleteImportController.onPageLoad(testDraftId, importNumber).url
  lazy val importListRoute   = vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(testDraftId, NormalMode).url

  private val importDetails = Seq(
    "deleteImport.inset.importEntryNumber" -> importEntryNumber,
    "deleteImport.inset.importEntryDate"   -> "27/03/2026",
    "deleteImport.inset.vehicleCount"      -> "2"
  )

  private val vehicleOne   = Json.obj("importNumber" -> 1, "details" -> Json.obj("vehicleIdentificationNumber" -> "1ZYXW8V76UT543210"))
  private val vehicleTwo   = Json.obj("importNumber" -> 1, "details" -> Json.obj("vehicleIdentificationNumber" -> "2ZYXW8V76UT543210"))
  private val vehicleThree = Json.obj("importNumber" -> 2, "details" -> Json.obj("vehicleIdentificationNumber" -> "2ZYXW8V76UT543210"))

  val importAnswers: UserAnswers =
    emptyUserAnswers
      .unsafeSet(DraftIdPage, testDraftId)
      .unsafeSet(DraftVersionIdPage, 3L)
      .unsafeSet(VehicleFromEuPage, false)
      .unsafeSet(AllImportsQuery, Map("1" -> Json.obj("importEntryNumber" -> importEntryNumber)))
      .unsafeSet(AllVehiclesQuery, Map("1" -> vehicleOne, "2" -> vehicleTwo, "3" -> vehicleThree))
      .unsafeSet(VehicleIdentificationNumberPage(vehicleNumber), "1ABCD2E03FG456789")
      .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Hcv)
      .unsafeSet(ImportEntryNumberPage(importNumber), importEntryNumber)
      .unsafeSet(ImportEntryDatePage(importNumber), importEntryDate)
      .unsafeSet(
        AddVehicleDetailsHeavyCommercialPage(vehicleNumber),
        AddVehicleDetailsHeavyCommercial("Volvo", "FH16", "Tractor unit", "Sleeper cab")
      )

  private val deletedVehicle = Json.obj("deleted" -> true)

  val deletedAnswers: UserAnswers =
    emptyUserAnswers
      .unsafeSet(DraftIdPage, testDraftId)
      .unsafeSet(DraftVersionIdPage, 3L)
      .unsafeSet(VehicleFromEuPage, false)
      .unsafeSet(AllImportsQuery, Map("1" -> Json.obj("deleted" -> true)))
      .unsafeSet(AllVehiclesQuery, Map("1" -> deletedVehicle, "2" -> deletedVehicle, "3" -> vehicleThree))

  private def stubSessionRepository(answers: UserAnswers): SessionRepository = {
    val repository = mock[SessionRepository]
    when(repository.setPage(any(), any(), any())(any())).thenReturn(Future.successful(answers))
    when(repository.set(any())).thenReturn(Future.successful(true))
    repository
  }

  private def successfulConnector: NovaImportsBackendConnector = {
    val connector = mock[NovaImportsBackendConnector]
    when(connector.deleteDraftSections(any(), any(), any())(any[HeaderCarrier])).thenReturn(Future.successful(Right(4L)))
    connector
  }

  private def application(
    answers: Option[UserAnswers],
    connector: NovaImportsBackendConnector = mock[NovaImportsBackendConnector],
    repository: SessionRepository = mock[SessionRepository]
  ): Application =
    applicationBuilderWithVatTrader(answers)
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[NovaImportsBackendConnector].toInstance(connector),
        bind[SessionRepository].toInstance(repository)
      )
      .build()

  private def applicationFor(identifierAction: Class[? <: IdentifierAction], answers: Option[UserAnswers]): play.api.Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(answers))
      )
      .build()

  private def mustBeUnauthorised(app: Application, url: String, method: String = GET): Unit =
    running(app) {
      val result = route(app, FakeRequest(method, url).withFormUrlEncodedBody(("value", "true"))).value

      status(result) mustEqual SEE_OTHER
      redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
    }

  "DeleteImportController" - {

    "must return OK and the correct view with the Import Entry Number, Import Entry Date and Vehicle Count for a GET" in {
      val app = application(Some(importAnswers))

      running(app) {
        val request = FakeRequest(GET, deleteImportRoute)
        val result  = route(app, request).value
        val view    = app.injector.instanceOf[DeleteImportView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          form,
          importDetails,
          vehicledetails.routes.DeleteImportController.onSubmit(testDraftId, importNumber)
        )(request, messages(app)).toString
      }
    }

    "must return a Bad Request and an error message when nothing is selected" in {
      val app = application(Some(importAnswers))

      running(app) {
        val result = route(app, FakeRequest(POST, deleteImportRoute).withFormUrlEncodedBody(("value", ""))).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) must include("Select yes if you want to delete this import entry")
      }
    }

    "must go back to the list of imports (AVD-IE6.0) without deleting anything when No is selected" in {
      val connector  = mock[NovaImportsBackendConnector]
      val repository = mock[SessionRepository]
      val app        = application(Some(importAnswers), connector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteImportRoute).withFormUrlEncodedBody(("value", "false"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual importListRoute
        verify(connector, never()).deleteDraftSections(any(), any(), any())(any[HeaderCarrier])
        verify(repository, never()).setPage(any(), any(), any())(any())
      }
    }

    "must delete the import entry and their vehicles from FormP and the session and go back to the import list (AVD-IE6.0) when Yes is selected" in {
      val connector  = successfulConnector
      val repository = stubSessionRepository(importAnswers)
      val app        = application(Some(importAnswers), connector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteImportRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual importListRoute
        verify(connector).deleteDraftSections(
          eqTo(testDraftId),
          eqTo(
            Seq(
              "import/1/vehicle/1/type",
              "import/1/vehicle/1/details",
              "import/1/vehicle/1/multiple-vins",
              "import/1/vehicle/1/multiple-vehicles",
              "import/1/vehicle/1/additional-information",
              "import/1/vehicle/2/type",
              "import/1/vehicle/2/details",
              "import/1/vehicle/2/multiple-vins",
              "import/1/vehicle/2/multiple-vehicles",
              "import/1/vehicle/2/additional-information",
              "import/1/details"
            )
          ),
          eqTo(3L)
        )(any[HeaderCarrier])
        verify(repository).setPage(any(), eqTo(DraftVersionIdPage), eqTo(4L))(any())
        verify(repository).set(
          argThat[UserAnswers] { updatedAnswers =>
            updatedAnswers.id == deletedAnswers.id &&
            updatedAnswers.data == deletedAnswers.data
          }
        )
      }
    }

    "must redirect to There is a problem and keep the import when the FormP delete fails" in {
      val connector = mock[NovaImportsBackendConnector]
      when(connector.deleteDraftSections(any(), any(), any())(any[HeaderCarrier]))
        .thenReturn(Future.successful(Left(UpdateSectionError.UpstreamError(502, "error"))))
      val repository = mock[SessionRepository]
      val app        = application(Some(importAnswers), connector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteImportRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        verify(repository, never()).setPage(any(), any(), any())(any())
      }
    }

    "must redirect to Unauthorised and keep the import when the draft belongs to another user" in {
      val connector = mock[NovaImportsBackendConnector]
      when(connector.deleteDraftSections(any(), any(), any())(any[HeaderCarrier])).thenReturn(Future.successful(Left(UpdateSectionError.Forbidden)))
      val repository = mock[SessionRepository]
      val app        = application(Some(importAnswers), connector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteImportRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        verify(repository, never()).setPage(any(), any(), any())(any())
      }
    }

    "must redirect to There is a problem without calling FormP when the version id is missing" in {
      val connector = mock[NovaImportsBackendConnector]
      val app       = application(Some(importAnswers.remove(DraftVersionIdPage).success.value), connector)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteImportRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        verify(connector, never()).deleteDraftSections(any(), any(), any())(any[HeaderCarrier])
      }
    }

    "must redirect to Unauthorised if no session data is found" in {
      mustBeUnauthorised(application(None), deleteImportRoute)
    }

    "must redirect to Unauthorised for a GET and a POST if no draft is in progress" in {
      val answers = importAnswers.remove(DraftIdPage).success.value

      mustBeUnauthorised(application(Some(answers)), deleteImportRoute)
      mustBeUnauthorised(application(Some(answers)), deleteImportRoute, POST)
    }

    "must redirect to Unauthorised if the vehicle was brought from the EU" in {
      mustBeUnauthorised(application(Some(importAnswers.unsafeSet(VehicleFromEuPage, true))), deleteImportRoute)
    }

    "must redirect to Unauthorised if the import number in the URL is not one of the user's import entries" in {
      mustBeUnauthorised(
        application(Some(importAnswers)),
        vehicledetails.routes.DeleteImportController.onPageLoad(testDraftId, ImportNumber(2)).url
      )
    }

    "must redirect to Unauthorised if the import has already been deleted" in {
      mustBeUnauthorised(application(Some(deletedAnswers)), deleteImportRoute, POST)
    }

    "must display Not Provided for import name if no answer is available" in {
      val ans = importAnswers.remove(ImportEntryNumberPage(importNumber)).get
      val app = application(Some(ans))

      val expectedImportDetails = Seq(
        "deleteImport.inset.importEntryNumber" -> "Not provided",
        "deleteImport.inset.importEntryDate"   -> "27/03/2026",
        "deleteImport.inset.vehicleCount"      -> "2"
      )

      running(app) {
        val request = FakeRequest(GET, deleteImportRoute)
        val result  = route(app, request).value
        val view    = app.injector.instanceOf[DeleteImportView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          form,
          expectedImportDetails,
          vehicledetails.routes.DeleteImportController.onSubmit(testDraftId, importNumber)
        )(request, messages(app)).toString
      }
    }

    "must display Not Provided for VAT if no answer is available" in {
      val ans = importAnswers.remove(ImportEntryDatePage(importNumber)).get
      val app = application(Some(ans))

      val expectedImportDetails = Seq(
        "deleteImport.inset.importEntryNumber" -> importEntryNumber,
        "deleteImport.inset.importEntryDate"   -> "Not provided",
        "deleteImport.inset.vehicleCount"      -> "2"
      )

      running(app) {
        val request = FakeRequest(GET, deleteImportRoute)
        val result  = route(app, request).value
        val view    = app.injector.instanceOf[DeleteImportView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          form,
          expectedImportDetails,
          vehicledetails.routes.DeleteImportController.onSubmit(testDraftId, importNumber)
        )(request, messages(app)).toString
      }
    }

    "must display 0 for vehicle count if import has no vehicles" in {
      val ans = importAnswers.unsafeSet(AllVehiclesQuery, Map())
      val app = application(Some(ans))

      val expectedImportDetails = Seq(
        "deleteImport.inset.importEntryNumber" -> importEntryNumber,
        "deleteImport.inset.importEntryDate"   -> "27/03/2026",
        "deleteImport.inset.vehicleCount"      -> "0"
      )

      running(app) {
        val request = FakeRequest(GET, deleteImportRoute)
        val result  = route(app, request).value
        val view    = app.injector.instanceOf[DeleteImportView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          form,
          expectedImportDetails,
          vehicledetails.routes.DeleteImportController.onSubmit(testDraftId, importNumber)
        )(request, messages(app)).toString
      }
    }

    "must delete the import from the session and redirect to AVD-IE6.0 even if the import has not been saved to FormP" in {
      val failedToRemoveConnector = mock[NovaImportsBackendConnector]
      when(failedToRemoveConnector.deleteDraftSections(any(), any(), any())(any[HeaderCarrier]))
        .thenReturn(Future.successful(Left(UpdateSectionError.NotFound)))
      val repository = stubSessionRepository(importAnswers)
      val app        = application(Some(importAnswers), failedToRemoveConnector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteImportRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual importListRoute
        verify(failedToRemoveConnector).deleteDraftSections(
          eqTo(testDraftId),
          eqTo(
            Seq(
              "import/1/vehicle/1/type",
              "import/1/vehicle/1/details",
              "import/1/vehicle/1/multiple-vins",
              "import/1/vehicle/1/multiple-vehicles",
              "import/1/vehicle/1/additional-information",
              "import/1/vehicle/2/type",
              "import/1/vehicle/2/details",
              "import/1/vehicle/2/multiple-vins",
              "import/1/vehicle/2/multiple-vehicles",
              "import/1/vehicle/2/additional-information",
              "import/1/details"
            )
          ),
          eqTo(3L)
        )(any[HeaderCarrier])
        verify(repository).setPage(any(), eqTo(DraftVersionIdPage), eqTo(3L))(any())
        verify(repository).set(
          argThat[UserAnswers] { updatedAnswers =>
            updatedAnswers.id == deletedAnswers.id &&
            updatedAnswers.data == deletedAnswers.data
          }
        )
      }
    }

    "must redirect a GET to Unauthorised for a private individual" in {
      val application = applicationFor(classOf[FakeIdentifierAction], Some(importAnswers))

      running(application) {
        val result = route(application, FakeRequest(GET, deleteImportRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect a GET to Unauthorised for a non-VAT organisation" in {
      val application = applicationFor(classOf[FakeOrganisationIdentifierAction], Some(importAnswers))

      running(application) {
        val result = route(application, FakeRequest(GET, deleteImportRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

  }

}

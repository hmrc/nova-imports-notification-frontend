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
import forms.DeleteSupplierFormProvider
import models.*
import org.mockito.ArgumentMatchers.{any, argThat, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.supplierdetails.{SupplierBusinessOrIndividualPage, SupplierNamePage, SupplierVatRegistrationNumberPage}
import pages.sections.vehicledetails.{AddVehicleDetailsHeavyCommercialPage, AddVehicleTypePage, VehicleIdentificationNumberPage}
import pages.{DraftIdPage, DraftVersionIdPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllSuppliersQuery, AllVehiclesQuery}
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier
import views.html.DeleteSupplierView

import scala.concurrent.Future

class DeleteSupplierControllerSpec extends SpecBase with MockitoSugar {

  val form = new DeleteSupplierFormProvider()()

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(2)

  lazy val deleteSupplierRoute = vehicledetails.routes.DeleteSupplierController.onPageLoad(testDraftId, supplierNumber).url
  lazy val supplierListRoute   = vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId).url

  private val supplierDetails = Seq(
    "deleteSupplier.inset.supplierName" -> "Mr FirstName LastName",
    "deleteSupplier.inset.vat"          -> "VAT123",
    "deleteSupplier.int.vehicleCount"   -> "2"
  )

  private val vehicleOne   = Json.obj("supplierNumber" -> 1, "details" -> Json.obj("vehicleIdentificationNumber" -> "1ZYXW8V76UT543210"))
  private val vehicleTwo   = Json.obj("supplierNumber" -> 1, "details" -> Json.obj("vehicleIdentificationNumber" -> "2ZYXW8V76UT543210"))
  private val vehicleThree = Json.obj("supplierNumber" -> 2, "details" -> Json.obj("vehicleIdentificationNumber" -> "2ZYXW8V76UT543210"))

  val supplierAnswers: UserAnswers =
    emptyUserAnswers
      .unsafeSet(DraftIdPage, testDraftId)
      .unsafeSet(DraftVersionIdPage, 3L)
      .unsafeSet(VehicleFromEuPage, true)
      .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
      .unsafeSet(AllVehiclesQuery, Map("1" -> vehicleOne, "2" -> vehicleTwo, "3" -> vehicleThree))
      .unsafeSet(VehicleIdentificationNumberPage(vehicleNumber), "1ABCD2E03FG456789")
      .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Hcv)
      .unsafeSet(SupplierBusinessOrIndividualPage(supplierNumber), BusinessOrPrivateIndividual.PrivateIndividual)
      .unsafeSet(SupplierNamePage(supplierNumber), NameDetails("Mr", "FirstName", "LastName"))
      .unsafeSet(SupplierVatRegistrationNumberPage(supplierNumber), VatNumberDetails("FR", "VAT123"))
      .unsafeSet(
        AddVehicleDetailsHeavyCommercialPage(vehicleNumber),
        AddVehicleDetailsHeavyCommercial("Volvo", "FH16", "Tractor unit", "Sleeper cab")
      )

  private val deletedVehicle = Json.obj("deleted" -> true)

  val deletedAnswers: UserAnswers =
    emptyUserAnswers
      .unsafeSet(DraftIdPage, testDraftId)
      .unsafeSet(DraftVersionIdPage, 3L)
      .unsafeSet(VehicleFromEuPage, true)
      .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("deleted" -> true)))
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
    identifierAction: Class[? <: IdentifierAction],
    answers: Option[UserAnswers],
    connector: NovaImportsBackendConnector = mock[NovaImportsBackendConnector],
    repository: SessionRepository = mock[SessionRepository]
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(answers)),
        bind[NovaImportsBackendConnector].toInstance(connector),
        bind[SessionRepository].toInstance(repository)
      )
      .build()

  private def mustBeUnauthorised(app: Application, url: String, method: String = GET): Unit =
    running(app) {
      val result = route(app, FakeRequest(method, url).withFormUrlEncodedBody(("value", "true"))).value

      status(result) mustEqual SEE_OTHER
      redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
    }

  "DeleteSupplierController" - {

    "must return OK and the correct view with the Supplier Name, Vat and Vehicle Count for a GET" in {
      val app = application(classOf[FakeIdentifierAction], Some(supplierAnswers))

      running(app) {
        val request = FakeRequest(GET, deleteSupplierRoute)
        val result  = route(app, request).value
        val view    = app.injector.instanceOf[DeleteSupplierView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          form,
          supplierDetails,
          vehicledetails.routes.DeleteSupplierController.onSubmit(testDraftId, supplierNumber)
        )(request, messages(app)).toString
      }
    }

    "must return a Bad Request and an error message when nothing is selected" in {
      val app = application(classOf[FakeIdentifierAction], Some(supplierAnswers))

      running(app) {
        val result = route(app, FakeRequest(POST, deleteSupplierRoute).withFormUrlEncodedBody(("value", ""))).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) must include("Select yes if you want to delete this supplier")
      }
    }

    "must go back to the list of suppliers (AVD13) without deleting anything when No is selected" in {
      val connector  = mock[NovaImportsBackendConnector]
      val repository = mock[SessionRepository]
      val app        = application(classOf[FakeIdentifierAction], Some(supplierAnswers), connector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteSupplierRoute).withFormUrlEncodedBody(("value", "false"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual supplierListRoute
        verify(connector, never()).deleteDraftSections(any(), any(), any())(any[HeaderCarrier])
        verify(repository, never()).setPage(any(), any(), any())(any())
      }
    }

    "must delete the supplier and their vehicles from FormP and the session and go back to the supplier list (AVD13) when Yes is selected" in {
      val connector  = successfulConnector
      val repository = stubSessionRepository(supplierAnswers)
      val app        = application(classOf[FakeIdentifierAction], Some(supplierAnswers), connector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteSupplierRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual supplierListRoute
        verify(connector).deleteDraftSections(
          eqTo(testDraftId),
          eqTo(
            Seq(
              "supplier/1/vehicle/1/type",
              "supplier/1/vehicle/1/details",
              "supplier/1/vehicle/1/multiple-vins",
              "supplier/1/vehicle/1/multiple-vehicles",
              "supplier/1/vehicle/1/additional-information",
              "supplier/1/vehicle/2/type",
              "supplier/1/vehicle/2/details",
              "supplier/1/vehicle/2/multiple-vins",
              "supplier/1/vehicle/2/multiple-vehicles",
              "supplier/1/vehicle/2/additional-information",
              "supplier/1/self-supply",
              "supplier/1/details"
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

    "must redirect to There is a problem and keep the supplier when the FormP delete fails" in {
      val connector = mock[NovaImportsBackendConnector]
      when(connector.deleteDraftSections(any(), any(), any())(any[HeaderCarrier]))
        .thenReturn(Future.successful(Left(UpdateSectionError.UpstreamError(502, "error"))))
      val repository = mock[SessionRepository]
      val app        = application(classOf[FakeIdentifierAction], Some(supplierAnswers), connector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteSupplierRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        verify(repository, never()).setPage(any(), any(), any())(any())
      }
    }

    "must redirect to Unauthorised and keep the supplier when the draft belongs to another user" in {
      val connector = mock[NovaImportsBackendConnector]
      when(connector.deleteDraftSections(any(), any(), any())(any[HeaderCarrier])).thenReturn(Future.successful(Left(UpdateSectionError.Forbidden)))
      val repository = mock[SessionRepository]
      val app        = application(classOf[FakeIdentifierAction], Some(supplierAnswers), connector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteSupplierRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        verify(repository, never()).setPage(any(), any(), any())(any())
      }
    }

    "must redirect to There is a problem without calling FormP when the version id is missing" in {
      val connector = mock[NovaImportsBackendConnector]
      val app       = application(classOf[FakeIdentifierAction], Some(supplierAnswers.remove(DraftVersionIdPage).success.value), connector)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteSupplierRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        verify(connector, never()).deleteDraftSections(any(), any(), any())(any[HeaderCarrier])
      }
    }

    "must return OK for a GET from a non-VAT organisation, a VAT organisation and an agent" in {
      Seq(classOf[FakeOrganisationIdentifierAction], classOf[FakeVatTraderIdentifierAction], classOf[FakeAgentIdentifierAction]).foreach {
        identifierAction =>
          val app = application(identifierAction, Some(supplierAnswers))

          running(app) {
            status(route(app, FakeRequest(GET, deleteSupplierRoute)).value) mustEqual OK
          }
      }
    }

    "must redirect to Unauthorised if no session data is found" in {
      mustBeUnauthorised(application(classOf[FakeIdentifierAction], None), deleteSupplierRoute)
    }

    "must redirect to Unauthorised for a GET and a POST if no draft is in progress" in {
      val answers = supplierAnswers.remove(DraftIdPage).success.value

      mustBeUnauthorised(application(classOf[FakeIdentifierAction], Some(answers)), deleteSupplierRoute)
      mustBeUnauthorised(application(classOf[FakeIdentifierAction], Some(answers)), deleteSupplierRoute, POST)
    }

    "must redirect to Unauthorised if the vehicle was not brought from the EU" in {
      mustBeUnauthorised(application(classOf[FakeIdentifierAction], Some(supplierAnswers.unsafeSet(VehicleFromEuPage, false))), deleteSupplierRoute)
    }

    "must redirect to Unauthorised if the supplier number in the URL is not one of the user's suppliers" in {
      mustBeUnauthorised(
        application(classOf[FakeIdentifierAction], Some(supplierAnswers)),
        vehicledetails.routes.DeleteSupplierController.onPageLoad(testDraftId, SupplierNumber(2)).url
      )
    }

    "must redirect to Unauthorised if the supplier has already been deleted" in {
      mustBeUnauthorised(application(classOf[FakeIdentifierAction], Some(deletedAnswers)), deleteSupplierRoute, POST)
    }

    "must display Not Provided for supplier name if no answer is available" in {
      val ans = supplierAnswers.remove(SupplierNamePage(supplierNumber)).get
      val app = application(classOf[FakeIdentifierAction], Some(ans))

      val expectedSupplierDetails = Seq(
        "deleteSupplier.inset.supplierName" -> "Not provided",
        "deleteSupplier.inset.vat"          -> "VAT123",
        "deleteSupplier.int.vehicleCount"   -> "2"
      )

      running(app) {
        val request = FakeRequest(GET, deleteSupplierRoute)
        val result  = route(app, request).value
        val view    = app.injector.instanceOf[DeleteSupplierView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          form,
          expectedSupplierDetails,
          vehicledetails.routes.DeleteSupplierController.onSubmit(testDraftId, supplierNumber)
        )(request, messages(app)).toString
      }
    }

    "must display Not Provided for VAT if no answer is available" in {
      val ans = supplierAnswers.remove(SupplierVatRegistrationNumberPage(supplierNumber)).get
      val app = application(classOf[FakeIdentifierAction], Some(ans))

      val expectedSupplierDetails = Seq(
        "deleteSupplier.inset.supplierName" -> "Mr FirstName LastName",
        "deleteSupplier.inset.vat"          -> "Not provided",
        "deleteSupplier.int.vehicleCount"   -> "2"
      )

      running(app) {
        val request = FakeRequest(GET, deleteSupplierRoute)
        val result  = route(app, request).value
        val view    = app.injector.instanceOf[DeleteSupplierView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          form,
          expectedSupplierDetails,
          vehicledetails.routes.DeleteSupplierController.onSubmit(testDraftId, supplierNumber)
        )(request, messages(app)).toString
      }
    }

    "must display 0 for vehicle count if supplier has no vehicles" in {
      val ans = supplierAnswers.unsafeSet(AllVehiclesQuery, Map())
      val app = application(classOf[FakeIdentifierAction], Some(ans))

      val expectedSupplierDetails = Seq(
        "deleteSupplier.inset.supplierName" -> "Mr FirstName LastName",
        "deleteSupplier.inset.vat"          -> "VAT123",
        "deleteSupplier.int.vehicleCount"   -> "0"
      )

      running(app) {
        val request = FakeRequest(GET, deleteSupplierRoute)
        val result  = route(app, request).value
        val view    = app.injector.instanceOf[DeleteSupplierView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          form,
          expectedSupplierDetails,
          vehicledetails.routes.DeleteSupplierController.onSubmit(testDraftId, supplierNumber)
        )(request, messages(app)).toString
      }
    }

    "must delete the supplier from the session and redirect to AVD13 even if the supplier has not been saved to FormP" in {
      val failedToRemoveConnector = mock[NovaImportsBackendConnector]
      when(failedToRemoveConnector.deleteDraftSections(any(), any(), any())(any[HeaderCarrier]))
        .thenReturn(Future.successful(Left(UpdateSectionError.NotFound)))
      val repository = stubSessionRepository(supplierAnswers)
      val app        = application(classOf[FakeIdentifierAction], Some(supplierAnswers), failedToRemoveConnector, repository)

      running(app) {
        val result = route(app, FakeRequest(POST, deleteSupplierRoute).withFormUrlEncodedBody(("value", "true"))).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual supplierListRoute
        verify(failedToRemoveConnector).deleteDraftSections(
          eqTo(testDraftId),
          eqTo(
            Seq(
              "supplier/1/vehicle/1/type",
              "supplier/1/vehicle/1/details",
              "supplier/1/vehicle/1/multiple-vins",
              "supplier/1/vehicle/1/multiple-vehicles",
              "supplier/1/vehicle/1/additional-information",
              "supplier/1/vehicle/2/type",
              "supplier/1/vehicle/2/details",
              "supplier/1/vehicle/2/multiple-vins",
              "supplier/1/vehicle/2/multiple-vehicles",
              "supplier/1/vehicle/2/additional-information",
              "supplier/1/self-supply",
              "supplier/1/details"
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

  }

}

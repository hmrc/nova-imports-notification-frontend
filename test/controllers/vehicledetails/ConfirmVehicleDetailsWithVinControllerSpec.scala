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
import connectors.{GetDraftNotificationError, NovaImportsBackendConnector, UpdateSectionError}
import controllers.actions.*
import controllers.{routes, vehicledetails}
import models.*
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.introduction.AmendSubmittedNotificationPage
import pages.sections.vehicledetails.*
import pages.{AgentSelectedClientPage, DraftIdPage, DraftVersionIdPage, ValidatedVinListPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.{JsObject, Json}
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllImportsQuery, AllSuppliersQuery, AllVehiclesQuery}
import repositories.SessionRepository
import services.UserDataService
import uk.gov.hmrc.http.HeaderCarrier
import viewmodels.checkAnswers.{ConfirmAdditionalVehicleDetailsHelper, ConfirmVehicleDetailsHelper, ConfirmVehicleTypeDetailsHelper}
import views.html.ConfirmVehicleDetailsWithVinView

import java.time.LocalDate
import scala.concurrent.Future

class ConfirmVehicleDetailsWithVinControllerSpec extends SpecBase with MockitoSugar {

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  lazy val supplierRoute =
    vehicledetails.routes.ConfirmVehicleDetailsWithVinController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber).url
  lazy val importRoute =
    vehicledetails.routes.ConfirmVehicleDetailsWithVinController.importOnPageLoad(testDraftId, importNumber, vehicleNumber).url

  val vin = "1ABCD2E03FG456789"

  val carDetails = AddVehicleDetailsCar("Make", "Model", "2.0", "GTi", "Hatchback")

  val supplierAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(DraftVersionIdPage, 3L)
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(AmendSubmittedNotificationPage, false)
    .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
    .unsafeSet(VehicleDatesPage(supplierNumber, vehicleNumber), Set(VehicleDates.PurchaseInvoiceDate))
    .unsafeSet(PurchaseInvoiceDatePage(supplierNumber, vehicleNumber), LocalDate.of(2026, 3, 27))
    .unsafeSet(PurchaseInvoiceNumberPage(supplierNumber, vehicleNumber), "INV-001")
    .unsafeSet(TotalAmountPaidPage(vehicleNumber), "45000")
    .unsafeSet(PaymentCurrencyPage(vehicleNumber), "EUR")
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)
    .unsafeSet(AddVehicleDetailsCarPage(vehicleNumber), carDetails)
    .unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.One, None))
    .unsafeSet(VehicleIdentificationNumberPage(vehicleNumber), vin)
    .unsafeSet(VehicleRegistrationNumberKnownPage(vehicleNumber), false)
    .unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.MILES, "25000"))
    .unsafeSet(VatReliefPage(vehicleNumber), false)

  val importAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(DraftVersionIdPage, 3L)
    .unsafeSet(VehicleFromEuPage, false)
    .unsafeSet(AmendSubmittedNotificationPage, false)
    .unsafeSet(AllImportsQuery, Map("1" -> Json.obj("importEntryNumber" -> "123456789A")))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))
    .unsafeSet(DateOfFirstRegistrationKnownPage(vehicleNumber), false)
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)
    .unsafeSet(AddVehicleDetailsCarPage(vehicleNumber), carDetails)
    .unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.One, None))
    .unsafeSet(VehicleIdentificationNumberPage(vehicleNumber), vin)
    .unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.KM, "1200"))
    .unsafeSet(TotalAmountPaidPage(vehicleNumber), "15000")
    .unsafeSet(PaymentCurrencyPage(vehicleNumber), "EUR")
    .unsafeSet(VatReliefPage(vehicleNumber), false)

  private def mockSessionRepository(userAnswers: UserAnswers = supplierAnswers): SessionRepository = {
    val repo = mock[SessionRepository]
    when(repo.setPage(any(), any(), any())(any())).thenReturn(Future.successful(userAnswers))
    repo
  }

  // by default the reload finds FormP holding exactly what the session holds
  private def userDataServiceReloading(result: UserAnswers => Either[GetDraftNotificationError, UserAnswers] = Right(_)): UserDataService = {
    val service = mock[UserDataService]
    when(service.reloadVehicle(any(), any(), any())(any[HeaderCarrier]))
      .thenAnswer(invocation => Future.successful(result(invocation.getArgument[UserAnswers](2))))
    service
  }

  private def applicationFor(
    identifierAction: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers],
    sessionRepository: SessionRepository = mockSessionRepository(),
    userDataService: UserDataService = userDataServiceReloading()
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers)),
        bind[SessionRepository].toInstance(sessionRepository),
        bind[UserDataService].toInstance(userDataService)
      )
      .build()

  private def applicationForSubmit(
    userAnswers: Option[UserAnswers],
    connector: NovaImportsBackendConnector,
    sessionRepository: SessionRepository = mockSessionRepository()
  ): Application =
    applicationBuilderWithVatTrader(userAnswers)
      .overrides(
        bind[SessionRepository].toInstance(sessionRepository),
        bind[NovaImportsBackendConnector].toInstance(connector)
      )
      .build()

  private def connectorReturning(result: Either[UpdateSectionError, Long]): NovaImportsBackendConnector = {
    val connector = mock[NovaImportsBackendConnector]
    when(connector.updateDraftSection(any(), any(), any())(any[HeaderCarrier])).thenReturn(Future.successful(result))
    connector
  }

  private def mustReturnOk(application: Application, url: String) =
    running(application) {
      status(route(application, FakeRequest(GET, url)).value) mustEqual OK
    }

  private def mustBeUnauthorised(application: Application, url: String) =
    running(application) {
      val result = route(application, FakeRequest(GET, url)).value

      status(result) mustEqual SEE_OTHER
      redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
    }

  private val agentClient = AgentSelectedClient(vrn = "123456789", name = Some("Company 1 Ltd"))

  "ConfirmVehicleDetailsWithVinController" - {

    "supplierOnPageLoad" - {

      "must return OK and the C-AVD4.0 view for supplier 1 vehicle 1 for a GET" in {

        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers))

        running(application) {
          val request   = FakeRequest(GET, supplierRoute)
          val result    = route(application, request).value
          val view      = application.injector.instanceOf[ConfirmVehicleDetailsWithVinView]
          val appConfig = application.injector.instanceOf[FrontendAppConfig]
          val msgs      = messages(application)

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(
            vin,
            ConfirmVehicleDetailsHelper
              .supplierSummaryList(testDraftId, supplierAnswers, supplierNumber, vehicleNumber, appConfig.countries, appConfig.currencies)(msgs),
            ConfirmVehicleTypeDetailsHelper.supplierSummaryList(testDraftId, supplierAnswers, supplierNumber, vehicleNumber)(msgs),
            ConfirmAdditionalVehicleDetailsHelper
              .supplierSummaryList(testDraftId, supplierAnswers, supplierNumber, vehicleNumber, appConfig.currencies)(msgs),
            vehicledetails.routes.ConfirmVehicleDetailsWithVinController.supplierOnSubmit(testDraftId, supplierNumber, vehicleNumber)
          )(request, msgs).toString
        }
      }

      "must save edit mode on for vehicle 1 to the session for a GET" in {

        val repository  = mockSessionRepository()
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers), repository)

        mustReturnOk(application, supplierRoute)
        verify(repository).setPage(any(), eqTo(ConfirmVehicleDetailsWithVinPage(vehicleNumber)), eqTo(true))(any())
      }

      "must reload the vehicle from FormP and show it, dropping changes not confirmed, for a GET without the changed flag" in {

        val unconfirmed     = supplierAnswers.unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.MILES, "99999"))
        val userDataService = userDataServiceReloading(_ => Right(supplierAnswers))
        val application     = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(unconfirmed), userDataService = userDataService)

        running(application) {
          val result  = route(application, FakeRequest(GET, supplierRoute)).value
          val content = contentAsString(result)

          status(result) mustEqual OK
          content must include("25000")
          content must not include "99999"
        }
        verify(userDataService).reloadVehicle(eqTo(testDraftId), eqTo(vehicleNumber), eqTo(unconfirmed))(any[HeaderCarrier])
      }

      "must show the session, without reloading, for a GET returning from a change" in {

        val changed         = supplierAnswers.unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.MILES, "99999"))
        val userDataService = userDataServiceReloading()
        val application     = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(changed), userDataService = userDataService)
        val changedRoute    =
          vehicledetails.routes.ConfirmVehicleDetailsWithVinController
            .supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, changed = true)
            .url

        running(application) {
          val result = route(application, FakeRequest(GET, changedRoute)).value

          status(result) mustEqual OK
          contentAsString(result) must include("99999")
        }
        verify(userDataService, never()).reloadVehicle(any(), any(), any())(any[HeaderCarrier])
      }

      "must redirect a GET to Journey Recovery when the vehicle cannot be reloaded from FormP" in {

        val application = applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(supplierAnswers),
          userDataService = userDataServiceReloading(_ => Left(GetDraftNotificationError.NotFound))
        )

        running(application) {
          val result = route(application, FakeRequest(GET, supplierRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "must show the vehicle's own VIN from the session for a GET" in {

        val answers = supplierAnswers
          .unsafeSet(NumberOfVehiclesPage(vehicleNumber), NumberOfVehicles(OneMultiVehicle.More, Some(2)))
          .unsafeSet(ValidatedVinListPage, Seq(vin, "1ABCD2E03FG456702"))
          .unsafeSet(VehicleIdentificationNumberPage(vehicleNumber), vin)

        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answers))

        running(application) {
          val result  = route(application, FakeRequest(GET, supplierRoute)).value
          val content = contentAsString(result)

          status(result) mustEqual OK
          content must include(
            vehicledetails.routes.VehicleIdentificationNumberController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, CheckMode).url
          )
          content must not include "1ABCD2E03FG456702"
        }
      }

      "must return OK for a GET from a private individual" in {
        mustReturnOk(applicationFor(classOf[FakeIdentifierAction], Some(supplierAnswers)), supplierRoute)
      }

      "must return OK for a GET from a non-VAT organisation" in {
        mustReturnOk(applicationFor(classOf[FakeOrganisationIdentifierAction], Some(supplierAnswers)), supplierRoute)
      }

      "must return OK for a GET from an agent" in {
        mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(supplierAnswers)), supplierRoute)
      }

      "must return OK for a GET from an agent with a client selected" in {
        mustReturnOk(
          applicationFor(classOf[FakeAgentIdentifierAction], Some(supplierAnswers.unsafeSet(AgentSelectedClientPage, agentClient))),
          supplierRoute
        )
      }

      "must redirect a GET to Unauthorised when no draft is in progress" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers.remove(DraftIdPage).success.value)),
          supplierRoute
        )
      }

      "must redirect a GET to Unauthorised when IQ1.0 was answered No" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers.unsafeSet(VehicleFromEuPage, false))),
          supplierRoute
        )
      }

      "must redirect a GET to Unauthorised when URL has vehicle 2 but the session only has vehicle 1" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers)),
          vehicledetails.routes.ConfirmVehicleDetailsWithVinController.supplierOnPageLoad(testDraftId, supplierNumber, VehicleNumber(2)).url
        )
      }

      "must redirect a GET to Unauthorised when vehicle 1 has no VIN saved in session" in {
        mustBeUnauthorised(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(supplierAnswers.remove(VehicleIdentificationNumberPage(vehicleNumber)).success.value)
          ),
          supplierRoute
        )
      }
    }

    "importOnPageLoad" - {

      "must return OK and the C-AVD4.0 view for import 1 vehicle 1 for a GET" in {

        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers))

        running(application) {
          val request   = FakeRequest(GET, importRoute)
          val result    = route(application, request).value
          val view      = application.injector.instanceOf[ConfirmVehicleDetailsWithVinView]
          val appConfig = application.injector.instanceOf[FrontendAppConfig]
          val msgs      = messages(application)

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(
            vin,
            ConfirmVehicleDetailsHelper.importSummaryList(testDraftId, importAnswers, importNumber, vehicleNumber, appConfig.countries)(msgs),
            ConfirmVehicleTypeDetailsHelper.importSummaryList(testDraftId, importAnswers, importNumber, vehicleNumber)(msgs),
            ConfirmAdditionalVehicleDetailsHelper
              .importSummaryList(testDraftId, importAnswers, importNumber, vehicleNumber, appConfig.currencies)(msgs),
            vehicledetails.routes.ConfirmVehicleDetailsWithVinController.importOnSubmit(testDraftId, importNumber, vehicleNumber)
          )(request, msgs).toString
        }
      }

      "must return OK for a GET from a VAT organisation" in {
        mustReturnOk(applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must reload the vehicle from FormP and show it for a GET without the changed flag" in {

        val unconfirmed     = importAnswers.unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.KM, "99999"))
        val userDataService = userDataServiceReloading(_ => Right(importAnswers))
        val application     = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(unconfirmed), userDataService = userDataService)

        running(application) {
          val result  = route(application, FakeRequest(GET, importRoute)).value
          val content = contentAsString(result)

          status(result) mustEqual OK
          content must include("1200")
          content must not include "99999"
        }
      }

      "must show the session, without reloading, for a GET returning from a change" in {

        val changed         = importAnswers.unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.KM, "99999"))
        val userDataService = userDataServiceReloading()
        val application     = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(changed), userDataService = userDataService)
        val changedRoute    =
          vehicledetails.routes.ConfirmVehicleDetailsWithVinController.importOnPageLoad(testDraftId, importNumber, vehicleNumber, changed = true).url

        running(application) {
          val result = route(application, FakeRequest(GET, changedRoute)).value

          status(result) mustEqual OK
          contentAsString(result) must include("99999")
        }
        verify(userDataService, never()).reloadVehicle(any(), any(), any())(any[HeaderCarrier])
      }

      "must return OK for a GET from an agent" in {
        mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must return OK for a GET from an agent with a client selected" in {
        mustReturnOk(
          applicationFor(classOf[FakeAgentIdentifierAction], Some(importAnswers.unsafeSet(AgentSelectedClientPage, agentClient))),
          importRoute
        )
      }

      "must redirect a GET to Unauthorised for a private individual" in {
        mustBeUnauthorised(applicationFor(classOf[FakeIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must redirect a GET to Unauthorised for a non-VAT organisation" in {
        mustBeUnauthorised(applicationFor(classOf[FakeOrganisationIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must redirect a GET to Unauthorised when IQ1.0 was answered Yes" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers.unsafeSet(VehicleFromEuPage, true))),
          importRoute
        )
      }
    }

    "supplierOnSubmit" - {

      "must redirect a POST to AVD12.0 for supplier 1 when the save succeeds" in {

        val application = applicationForSubmit(Some(supplierAnswers), connectorReturning(Right(4L)))

        running(application) {
          val result = route(application, FakeRequest(POST, supplierRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, supplierNumber).url
        }
      }

      "must save the vehicle type, details and additional information for supplier 1 vehicle 1 to the draft for a POST" in {

        val connector = connectorReturning(Right(4L))

        val application = applicationForSubmit(Some(supplierAnswers), connector)

        running(application) {
          val result = route(application, FakeRequest(POST, supplierRoute)).value
          status(result) mustEqual SEE_OTHER

          val typeCaptor = ArgumentCaptor.forClass(classOf[JsObject])
          verify(connector).updateDraftSection(any[DraftId], eqTo("supplier/1/vehicle/1/type"), typeCaptor.capture())(any[HeaderCarrier])
          val sentType = typeCaptor.getValue

          (sentType \ "versionId").as[Long] mustEqual 3L

          val detailsCaptor = ArgumentCaptor.forClass(classOf[JsObject])
          verify(connector).updateDraftSection(any[DraftId], eqTo("supplier/1/vehicle/1/details"), detailsCaptor.capture())(any[HeaderCarrier])
          val sentDetails = detailsCaptor.getValue

          (sentDetails \ "versionId").as[Long] mustEqual 4L
          (sentDetails \ "make").as[String] mustEqual "Make"

          val additionalInformationCaptor = ArgumentCaptor.forClass(classOf[JsObject])
          verify(connector)
            .updateDraftSection(any[DraftId], eqTo("supplier/1/vehicle/1/additional-information"), additionalInformationCaptor.capture())(
              any[HeaderCarrier]
            )
          val sentAdditionalInformation = additionalInformationCaptor.getValue

          (sentAdditionalInformation \ "versionId").as[Long] mustEqual 4L
          (sentAdditionalInformation \ "vehicleIdNumber").as[String] mustEqual vin
        }
      }

      "must save the vehicle's own VIN in the session to FormP when there is no AVD10.0 answer for a POST" in {

        val connector   = connectorReturning(Right(4L))
        val answers     = supplierAnswers.remove(NumberOfVehiclesPage(vehicleNumber)).success.value
        val application = applicationForSubmit(Some(answers), connector)

        running(application) {
          val result = route(application, FakeRequest(POST, supplierRoute)).value
          status(result) mustEqual SEE_OTHER

          val additionalInformationCaptor = ArgumentCaptor.forClass(classOf[JsObject])
          verify(connector)
            .updateDraftSection(any[DraftId], eqTo("supplier/1/vehicle/1/additional-information"), additionalInformationCaptor.capture())(
              any[HeaderCarrier]
            )
          val sentAdditionalInformation = additionalInformationCaptor.getValue

          (sentAdditionalInformation \ "vehicleIdNumber").as[String] mustEqual vin
          (sentAdditionalInformation \ "confirmVehicleIdNumber").as[String] mustEqual vin
        }
      }

      "must save the new draft and remove edit mode for vehicle 1 in the session for a POST" in {

        val answers     = supplierAnswers.unsafeSet(ConfirmVehicleDetailsWithVinPage(vehicleNumber), true)
        val repository  = mockSessionRepository(answers)
        val application = applicationForSubmit(Some(answers), connectorReturning(Right(4L)), repository)

        running(application) {
          val result = route(application, FakeRequest(POST, supplierRoute)).value
          status(result) mustEqual SEE_OTHER

          val saved = ArgumentCaptor.forClass(classOf[UserAnswers])
          verify(repository).setPage(saved.capture(), eqTo(DraftVersionIdPage), eqTo(4L))(any())
          saved.getValue.get(ConfirmVehicleDetailsWithVinPage(vehicleNumber)) mustBe None
        }
      }

      "must redirect a POST to Journey Recovery when the save to the draft fails" in {

        val application =
          applicationForSubmit(Some(supplierAnswers), connectorReturning(Left(UpdateSectionError.UpstreamError(500, "error"))))

        running(application) {
          val result = route(application, FakeRequest(POST, supplierRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "must redirect a POST to Journey Recovery when the session has no draft version" in {

        val answersWithoutVersionId = supplierAnswers.remove(DraftVersionIdPage).success.value

        val application = applicationForSubmit(Some(answersWithoutVersionId), mock[NovaImportsBackendConnector])

        running(application) {
          val result = route(application, FakeRequest(POST, supplierRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }
    }

    "importOnSubmit" - {

      "must redirect a POST to AVD-IE5.0 for import 1 when the save succeeds" in {

        val application = applicationForSubmit(Some(importAnswers), connectorReturning(Right(4L)), mockSessionRepository(importAnswers))

        running(application) {
          val result = route(application, FakeRequest(POST, importRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, importNumber).url
        }
      }

      "must save the vehicle type, details and additional information for import 1 vehicle 1 to the draft for a POST" in {

        val connector = connectorReturning(Right(4L))

        val application = applicationForSubmit(Some(importAnswers), connector, mockSessionRepository(importAnswers))

        running(application) {
          val result = route(application, FakeRequest(POST, importRoute)).value
          status(result) mustEqual SEE_OTHER

          verify(connector).updateDraftSection(any[DraftId], eqTo("import/1/vehicle/1/type"), any[JsObject])(any[HeaderCarrier])
          verify(connector).updateDraftSection(any[DraftId], eqTo("import/1/vehicle/1/details"), any[JsObject])(any[HeaderCarrier])
          verify(connector).updateDraftSection(any[DraftId], eqTo("import/1/vehicle/1/additional-information"), any[JsObject])(any[HeaderCarrier])
        }
      }
    }
  }
}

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

package controllers.submission

import base.SpecBase
import com.google.inject.name.Names
import connectors.{NovaImportsBackendConnector, SubmitDraftNotificationError}
import controllers.actions.*
import controllers.{routes, submission}
import forms.NotificationDeclarationFormProvider
import models.{AddVehicleType, Address, AgentSelectedClient, BusinessOrPrivateIndividual, ContactNumbers, Country, DraftId, ImportNumber, NameDetails, PurchaserOrOnBehalf, SectionStatus, SupplierNumber, UserAnswers, VatNumberDetails, VehicleNumber}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.sections.initialquestions.*
import pages.sections.notifieraddress.AddressPage
import pages.sections.notifierdetails.{BusinessNamePage, EmailAddressPage, NameDetailsPage, PhoneNumberPage}
import pages.sections.purchaseraddress.PurchaserAddressPage
import pages.sections.purchaserdetails.PurchaserNamePage
import pages.sections.submission.NotificationSubmittedPage
import pages.sections.supplierdetails.{SupplierBusinessNamePage, SupplierBusinessOrIndividualPage, SupplierVatRegistrationNumberPage}
import pages.sections.vehicledetails.{AddVehicleTypePage, ImportEntryDatePage, ImportEntryNumberPage}
import pages.{AgentSelectedClientPage, DraftIdPage, SavedSectionsPage, VehiclesSectionStatusPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.{JsObject, Json}
import play.api.mvc.{Call, Cookie}
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllSuppliersQuery, AllVehiclesQuery}
import repositories.SessionRepository
import services.UserDataService
import views.html.{NotificationDeclarationView, PageNotFoundView}

import java.time.LocalDate
import scala.concurrent.Future

class NotificationDeclarationControllerSpec extends SpecBase with MockitoSugar {

  def onwardRoute = Call("GET", "/foo")

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  val formProvider = new NotificationDeclarationFormProvider()
  val form         = formProvider()

  lazy val notificationDeclarationRoute       = submission.routes.NotificationDeclarationController.onPageLoad(testDraftId).url
  lazy val notificationDeclarationSubmitRoute = submission.routes.NotificationDeclarationController.onSubmit(testDraftId).url

  val address = Address(Seq("1 Street", "Town"), Some("AA1 1AA"), Country("GB", "United Kingdom"))

  val completedAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehiclesSectionStatusPage, SectionStatus.Completed)
    .unsafeSet(SavedSectionsPage, UserDataService.sectionsSavedFromTaskList)
    .unsafeSet(PhoneNumberPage, ContactNumbers(Some("0123456789"), None))
    .unsafeSet(EmailAddressPage, "test@example.com")

  val supplierAnswers: UserAnswers = completedAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
    .unsafeSet(SupplierBusinessOrIndividualPage(supplierNumber), BusinessOrPrivateIndividual.Business)
    .unsafeSet(SupplierBusinessNamePage(supplierNumber), "Supplier Company 1 Ltd")
    .unsafeSet(SupplierVatRegistrationNumberPage(supplierNumber), VatNumberDetails("FR", "12345678901"))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)

  val importAnswers: UserAnswers = completedAnswers
    .unsafeSet(VehicleFromEuPage, false)
    .unsafeSet(VehicleBusinessUsePage, true)
    .unsafeSet(ImportEntryNumberPage(importNumber), "12GB3456ACD789EF21")
    .unsafeSet(ImportEntryDatePage(importNumber), LocalDate.of(2026, 4, 10))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)

  val vatOrganisationAnswers: UserAnswers = supplierAnswers
    .unsafeSet(VehicleBusinessUsePage, true)

  val privateIndividualAnswers: UserAnswers = supplierAnswers
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
    .unsafeSet(NameDetailsPage, NameDetails("Mr", "FirstName", "LastName"))
    .unsafeSet(AddressPage, address)

  val nonVatOrganisationAnswers: UserAnswers = supplierAnswers
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
    .unsafeSet(BusinessNamePage, "Company 1 Ltd")
    .unsafeSet(AddressPage, address)

  val agentAnswers: UserAnswers = supplierAnswers
    .unsafeSet(PurchaserNamePage, NameDetails("Mr", "PurchaserFirstName", "PurchaserLastName"))
    .unsafeSet(PurchaserAddressPage, address)

  private val agentClient = AgentSelectedClient(vrn = "123456789", name = Some("Company 1 Ltd"))

  val agentWithClientAnswers: UserAnswers = supplierAnswers
    .unsafeSet(AgentSelectedClientPage, agentClient)
    .unsafeSet(AgentClientVehicleBusinessUsePage, true)

  private def mockSessionRepository(userAnswers: UserAnswers = vatOrganisationAnswers): SessionRepository = {
    val repo = mock[SessionRepository]
    when(repo.setPage(any(), any(), any())(any())).thenReturn(Future.successful(userAnswers))
    when(repo.set(any())).thenReturn(Future.successful(true))
    repo
  }

  private def mockBackendConnector(result: Either[SubmitDraftNotificationError, Boolean] = Right(true)): NovaImportsBackendConnector = {
    val connector = mock[NovaImportsBackendConnector]
    when(connector.submitDraftNotification(any(), any(), any())(any())) thenReturn Future.successful(result)
    connector
  }

  private def applicationFor(
    identifierAction: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers],
    sessionRepository: SessionRepository = mockSessionRepository(),
    backendConnector: NovaImportsBackendConnector = mockBackendConnector()
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers)),
        bind[SessionRepository].toInstance(sessionRepository),
        bind[NovaImportsBackendConnector].toInstance(backendConnector)
      )
      .build()

  private def savedAnswers(mockSessionRepository: SessionRepository): UserAnswers = {
    val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
    verify(mockSessionRepository).set(captor.capture())
    captor.getValue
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

  "NotificationDeclarationController" - {

    "must return OK and the correct view for a GET when IQ1.0 was answered Yes" in {

      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers))

      running(application) {
        val request = FakeRequest(GET, notificationDeclarationRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[NotificationDeclarationView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form)(request, messages(application)).toString
      }
    }

    "must return OK and the correct view for a GET when IQ1.0 was answered No" in {

      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers), mockSessionRepository(importAnswers))

      running(application) {
        val request = FakeRequest(GET, notificationDeclarationRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[NotificationDeclarationView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form)(request, messages(application)).toString
      }
    }

    "must redirect to the next page and submit the notification when valid data is submitted" in {

      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any()))
        .thenReturn(Future.successful(true))

      val backendConnector: NovaImportsBackendConnector = mock[NovaImportsBackendConnector]
      when(backendConnector.submitDraftNotification(any(), any(), any())(any())) thenReturn Future.successful(Right(true))

      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers), mockSessionRepository, backendConnector)

      running(application) {
        val request = FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", "true"))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        // TODO: update with NS3.0 when built
        redirectLocation(result).value mustEqual controllers.routes.LandingPageController.onPageLoad().url

        verify(backendConnector).submitDraftNotification(eqTo(testDraftId), eqTo("en"), eqTo(None))(any())
        verify(mockSessionRepository).set(any())
        savedAnswers(mockSessionRepository).get(NotificationSubmittedPage) mustBe Some(true)
      }
    }

    "must submit with correct language provided to backend call based on language cookie" in {

      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any()))
        .thenReturn(Future.successful(true))

      val backendConnector: NovaImportsBackendConnector = mock[NovaImportsBackendConnector]
      when(backendConnector.submitDraftNotification(any(), any(), any())(any())) thenReturn Future.successful(Right(true))

      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers), mockSessionRepository, backendConnector)

      running(application) {
        val request =
          FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", "true")).withCookies(Cookie("PLAY_LANG", "cy"))
        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        // TODO: update with NS3.0 when built
        redirectLocation(result).value mustEqual controllers.routes.LandingPageController.onPageLoad().url

        verify(backendConnector).submitDraftNotification(eqTo(testDraftId), eqTo("cy"), eqTo(None))(any())
        verify(mockSessionRepository).set(any())
        savedAnswers(mockSessionRepository).get(NotificationSubmittedPage) mustBe Some(true)
      }
    }

    "must redirect to unauthorised (ERR1.0) page if the backend connector submit notification returns Forbidden failure response" in {

      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any()))
        .thenReturn(Future.successful(true))

      val application = applicationFor(
        classOf[FakeVatTraderIdentifierAction],
        Some(vatOrganisationAnswers),
        mockSessionRepository,
        mockBackendConnector(Left(SubmitDraftNotificationError.Forbidden))
      )

      running(application) {
        val request = FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", "true"))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must show Page Not Found (ERR3.0) if the backend connector submit notification returns NotFound failure response" in {

      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any()))
        .thenReturn(Future.successful(true))

      val application = applicationFor(
        classOf[FakeVatTraderIdentifierAction],
        Some(vatOrganisationAnswers),
        mockSessionRepository,
        mockBackendConnector(Left(SubmitDraftNotificationError.NotFound))
      )

      running(application) {
        val request = FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", "true"))
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[PageNotFoundView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view("https://www.gov.uk/find-hmrc-contacts/technical-support-with-hmrc-online-services")(
          request,
          messages(application)
        ).toString
      }
    }

    "must redirect to Problem submitting the notification (NS4.0) if the backend connector submit notification returns Conflict failure response" in {

      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any()))
        .thenReturn(Future.successful(true))

      val application = applicationFor(
        classOf[FakeVatTraderIdentifierAction],
        Some(vatOrganisationAnswers),
        mockSessionRepository,
        mockBackendConnector(Left(SubmitDraftNotificationError.Conflict))
      )

      running(application) {
        val request = FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", "true"))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.submission.routes.ProblemSubmittingNotificationController.onPageLoad(testDraftId).url
      }
    }

    "must redirect to Problem submitting the notification (NS4.0) if the backend connector submit notification returns BadRequest failure response" in {

      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any()))
        .thenReturn(Future.successful(true))

      val application = applicationFor(
        classOf[FakeVatTraderIdentifierAction],
        Some(vatOrganisationAnswers),
        mockSessionRepository,
        mockBackendConnector(Left(SubmitDraftNotificationError.BadRequest))
      )

      running(application) {
        val request = FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", "true"))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.submission.routes.ProblemSubmittingNotificationController.onPageLoad(testDraftId).url
      }
    }

    "must redirect to Problem submitting the notification (NS4.0) if the backend connector submit notification returns UpstreamError failure response" in {

      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any()))
        .thenReturn(Future.successful(true))

      val application = applicationFor(
        classOf[FakeVatTraderIdentifierAction],
        Some(vatOrganisationAnswers),
        mockSessionRepository,
        mockBackendConnector(Left(SubmitDraftNotificationError.UpstreamError(500, "failed")))
      )

      running(application) {
        val request = FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", "true"))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.submission.routes.ProblemSubmittingNotificationController.onPageLoad(testDraftId).url
      }
    }

    "must redirect to Problem submitting the notification (NS4.0) and not mark it submitted if the submit call fails with an exception" in {

      val mockSessionRepository = mock[SessionRepository]
      val connector             = mock[NovaImportsBackendConnector]
      when(connector.submitDraftNotification(any(), any(), any())(any()))
        .thenReturn(Future.failed(new RuntimeException("connection refused")))

      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers), mockSessionRepository, connector)

      running(application) {
        val request = FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", "true"))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.submission.routes.ProblemSubmittingNotificationController.onPageLoad(testDraftId).url
        verify(mockSessionRepository, org.mockito.Mockito.never()).set(any())
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any()))
        .thenReturn(Future.successful(true))

      val backendConnector: NovaImportsBackendConnector = mock[NovaImportsBackendConnector]
      when(backendConnector.submitDraftNotification(any(), any(), any())(any())) thenReturn Future.successful(Right(true))

      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers), mockSessionRepository, backendConnector)

      running(application) {
        val request   = FakeRequest(POST, notificationDeclarationSubmitRoute).withFormUrlEncodedBody(("value[0]", ""))
        val boundForm = form.bind(Map("value[0]" -> ""))
        val view      = application.injector.instanceOf[NotificationDeclarationView]
        val result    = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, boundForm)(request, messages(application)).toString
      }
    }

    "must redirect to Unauthorised for a GET if no draft is in session" in {
      mustBeUnauthorised(
        applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers.remove(DraftIdPage).success.value)),
        notificationDeclarationRoute
      )
    }

    "must redirect to NS3 when loading page if the notification submitted flag has already been set" in {

      val userAnswers = vatOrganisationAnswers.unsafeSet(NotificationSubmittedPage, true)
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(userAnswers))

      running(application) {
        val request = FakeRequest(GET, notificationDeclarationRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        // TODO: update with NS3.0 when built
        redirectLocation(result).value mustEqual controllers.routes.LandingPageController.onPageLoad().url
      }
    }

    "must redirect to CheckNotificationDetails NS1.0 for a GET if the vehicles section is not completed" in {

      val userAnswers = vatOrganisationAnswers.unsafeSet(VehiclesSectionStatusPage, SectionStatus.Incomplete)
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(userAnswers))

      running(application) {
        val request = FakeRequest(GET, notificationDeclarationRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.routes.NotificationTaskListController.onPageLoad(testDraftId).url
      }
    }

    "must redirect to Unauthorised for a GET when auth check rejects user (OGD agent, user types 7 and 8)" in {
      mustBeUnauthorised(applicationFor(classOf[UnauthorisedIdentifierAction], Some(vatOrganisationAnswers)), notificationDeclarationRoute)
    }

    "must return OK for a GET from a private individual" in {
      mustReturnOk(applicationFor(classOf[FakeIdentifierAction], Some(privateIndividualAnswers)), notificationDeclarationRoute)
    }

    "must return OK for a GET from a non-VAT organisation" in {
      mustReturnOk(applicationFor(classOf[FakeOrganisationIdentifierAction], Some(nonVatOrganisationAnswers)), notificationDeclarationRoute)
    }

    "must return OK for a GET from an agent" in {
      mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(agentAnswers)), notificationDeclarationRoute)
    }

    "must return OK for a GET from an agent with a client selected" in {
      mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(agentWithClientAnswers)), notificationDeclarationRoute)
    }

  }
}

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
import connectors.{GetDraftNotificationError, NovaImportsBackendConnector}
import controllers.actions.*
import controllers.{routes, submission}
import models.*
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.sections.initialquestions.{AgentClientVehicleBusinessUsePage, BusinessOrPrivatePage, NotifyingAsPurchaserPage, VehicleBusinessUsePage, VehicleFromEuPage}
import pages.sections.notifieraddress.AddressPage
import pages.sections.notifierdetails.{BusinessNamePage, EmailAddressPage, NameDetailsPage, PhoneNumberPage}
import pages.sections.purchaseraddress.PurchaserAddressPage
import pages.sections.purchaserdetails.PurchaserNamePage
import pages.sections.submission.CheckNotificationDetailsPage
import pages.sections.supplierdetails.{SupplierBusinessNamePage, SupplierBusinessOrIndividualPage, SupplierEditModePage, SupplierVatRegistrationNumberPage, UsePersonalDetailsAsSupplierPage}
import pages.sections.vehicledetails.{AddVehicleTypePage, ImportEditModePage, ImportEntryDatePage, ImportEntryNumberPage}
import pages.{AgentSelectedClientPage, DraftIdPage, NotificationTaskListPage, SavedSectionsPage, VehiclesSectionStatusPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllSuppliersQuery, AllVehiclesQuery}
import repositories.SessionRepository
import services.{UserDataService, UserDataServiceImpl}
import uk.gov.hmrc.auth.core.{AffinityGroup, Enrolment, EnrolmentIdentifier, Enrolments}
import uk.gov.hmrc.http.HeaderCarrier
import viewmodels.Pager
import viewmodels.checkAnswers.{YourAddressCheckYourAnswersHelper, YourDetailsCheckYourAnswersHelper}
import viewmodels.govuk.summarylist.*
import views.html.{CheckNotificationDetailsImportView, CheckNotificationDetailsSupplierView}

import java.time.LocalDate
import scala.concurrent.{ExecutionContext, Future}

class CheckNotificationDetailsControllerSpec extends SpecBase with MockitoSugar {

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  lazy val checkNotificationDetailsRoute = submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId).url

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

  private val vatOrganisationEnrolments =
    Enrolments(Set(Enrolment("HMRC-MTD-VAT", Seq(EnrolmentIdentifier("VRN", "123456789")), "Activated")))

  private def mockSessionRepository(userAnswers: UserAnswers = vatOrganisationAnswers): SessionRepository = {
    val repo = mock[SessionRepository]
    when(repo.setPage(any(), any(), any())(any())).thenReturn(Future.successful(userAnswers))
    when(repo.set(any())).thenReturn(Future.successful(true))
    repo
  }

  private def userDataServiceReturning(reloadResult: Either[GetDraftNotificationError, UserAnswers]): UserDataService = {
    val userDataServiceImpl = new UserDataServiceImpl(mock[SessionRepository], mock[NovaImportsBackendConnector])(ExecutionContext.global)
    val mockUserDataService = mock[UserDataService]
    when(mockUserDataService.clearAndReloadDraftNotification(any[String], any[DraftId], any[UserContext])(using any[HeaderCarrier]))
      .thenReturn(Future.successful(reloadResult))
    when(mockUserDataService.determineAndUpdateStatus(any[UserAnswers], any[UserContext]))
      .thenAnswer(inv => userDataServiceImpl.determineAndUpdateStatus(inv.getArgument[UserAnswers](0), inv.getArgument[UserContext](1)))
    mockUserDataService
  }

  private def applicationFor(
    identifierAction: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers],
    sessionRepository: SessionRepository = mockSessionRepository(),
    reloadResult: Option[Either[GetDraftNotificationError, UserAnswers]] = None
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers)),
        bind[SessionRepository].toInstance(sessionRepository),
        bind[UserDataService].toInstance(userDataServiceReturning(reloadResult.getOrElse(Right(userAnswers.getOrElse(emptyUserAnswers)))))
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

  "CheckNotificationDetailsController" - {

    "onPageLoad" - {

      "must return OK and the NS1.0 supplier view for a GET when IQ1.0 was answered Yes" in {

        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers))

        running(application) {
          val request     = FakeRequest(GET, checkNotificationDetailsRoute)
          val result      = route(application, request).value
          val view        = application.injector.instanceOf[CheckNotificationDetailsSupplierView]
          val msgs        = messages(application)
          val userContext = UserContext.from(AffinityGroup.Organisation, vatOrganisationEnrolments, vatOrganisationAnswers)

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(
            testDraftId,
            SummaryListViewModel(rows =
              YourDetailsCheckYourAnswersHelper.buildSummaryList(testDraftId, userContext, vatOrganisationAnswers)(msgs).rows ++
                YourAddressCheckYourAnswersHelper.buildSummaryList(testDraftId, vatOrganisationAnswers)(msgs).rows
            ),
            None,
            Pager.page(Seq(SupplierSummary(supplierNumber, Some("Supplier Company 1 Ltd"), Some("12345678901"), Nil, 1)), 1),
            pageNumber => submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId, pageNumber).url
          )(request, msgs).toString
        }
      }

      "must return OK and the NS1.0 import view for a GET when IQ1.0 was answered No" in {

        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers), mockSessionRepository(importAnswers))

        running(application) {
          val request     = FakeRequest(GET, checkNotificationDetailsRoute)
          val result      = route(application, request).value
          val view        = application.injector.instanceOf[CheckNotificationDetailsImportView]
          val msgs        = messages(application)
          val userContext = UserContext.from(AffinityGroup.Organisation, vatOrganisationEnrolments, importAnswers)

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(
            testDraftId,
            SummaryListViewModel(rows =
              YourDetailsCheckYourAnswersHelper.buildSummaryList(testDraftId, userContext, importAnswers)(msgs).rows ++
                YourAddressCheckYourAnswersHelper.buildSummaryList(testDraftId, importAnswers)(msgs).rows
            ),
            None,
            Pager.page(Seq(ImportSummary(importNumber, "12GB3456ACD789EF21", LocalDate.of(2026, 4, 10), 1)), 1),
            pageNumber => submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId, pageNumber).url
          )(request, msgs).toString
        }
      }

      "must leave an import with no import entry date out of the NS1.0 import view for a GET" in {
        val answers = importAnswers.unsafeSet(ImportEntryNumberPage(ImportNumber(2)), "12GB3456ACD789EF22")

        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answers), mockSessionRepository(answers))

        running(application) {
          val request     = FakeRequest(GET, checkNotificationDetailsRoute)
          val result      = route(application, request).value
          val view        = application.injector.instanceOf[CheckNotificationDetailsImportView]
          val msgs        = messages(application)
          val userContext = UserContext.from(AffinityGroup.Organisation, vatOrganisationEnrolments, answers)

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(
            testDraftId,
            SummaryListViewModel(rows =
              YourDetailsCheckYourAnswersHelper.buildSummaryList(testDraftId, userContext, answers)(msgs).rows ++
                YourAddressCheckYourAnswersHelper.buildSummaryList(testDraftId, answers)(msgs).rows
            ),
            None,
            Pager.page(Seq(ImportSummary(importNumber, "12GB3456ACD789EF21", LocalDate.of(2026, 4, 10), 1)), 1),
            pageNumber => submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId, pageNumber).url
          )(request, msgs).toString
        }
      }

      "must return OK and the About the purchaser heading for a GET when IQ3.0 was answered on behalf of a purchaser" in {

        val answers = privateIndividualAnswers
          .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
          .unsafeSet(PurchaserNamePage, NameDetails("Mr", "PurchaserFirstName", "PurchaserLastName"))
          .unsafeSet(PurchaserAddressPage, address)

        val application = applicationFor(classOf[FakeIdentifierAction], Some(answers))

        running(application) {
          val result = route(application, FakeRequest(GET, checkNotificationDetailsRoute)).value

          status(result) mustEqual OK
          contentAsString(result) must include(messages(application)("checkNotificationDetails.aboutThePurchaser.heading"))
        }
      }

      "must save edit mode on to the session for a GET" in {

        val repository  = mockSessionRepository()
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers), repository)

        mustReturnOk(application, checkNotificationDetailsRoute)
        savedAnswers(repository).get(CheckNotificationDetailsPage) mustBe Some(true)
      }

      "must save the notification task list visited flag after reloading the draft for a GET" in {

        val repository  = mockSessionRepository()
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers), repository)

        mustReturnOk(application, checkNotificationDetailsRoute)
        savedAnswers(repository).get(NotificationTaskListPage) mustBe Some(true)
      }

      "must leave supplier 2 out of the NS1.0 supplier view for a GET when it is not saved to FormP" in {

        val answersWithUnsavedSupplierTwo = vatOrganisationAnswers.unsafeSet(UsePersonalDetailsAsSupplierPage(SupplierNumber(2)), false)
        val application                   = applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(answersWithUnsavedSupplierTwo),
          reloadResult = Some(Right(vatOrganisationAnswers))
        )

        running(application) {
          val result = route(application, FakeRequest(GET, checkNotificationDetailsRoute)).value

          status(result) mustEqual OK
          contentAsString(result) must include(submission.routes.CheckNotificationDetailsController.onChangeSupplier(testDraftId, supplierNumber).url)
          contentAsString(result) must not include submission.routes.CheckNotificationDetailsController
            .onChangeSupplier(testDraftId, SupplierNumber(2))
            .url
        }
      }

      "must redirect to Journey Recovery for a GET when the draft is not found" in {

        val application = applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(vatOrganisationAnswers),
          reloadResult = Some(Left(GetDraftNotificationError.NotFound))
        )

        running(application) {
          val result = route(application, FakeRequest(GET, checkNotificationDetailsRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "must remove edit mode for supplier 1 from the session for a GET" in {

        val repository  = mockSessionRepository()
        val application = applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(vatOrganisationAnswers.unsafeSet(SupplierEditModePage(supplierNumber), true)),
          repository
        )

        mustReturnOk(application, checkNotificationDetailsRoute)
        savedAnswers(repository).get(SupplierEditModePage(supplierNumber)) mustBe None
      }

      "must remove edit mode for import 1 from the session for a GET" in {

        val repository  = mockSessionRepository(importAnswers)
        val application = applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(importAnswers.unsafeSet(ImportEditModePage(importNumber), true)),
          repository
        )

        mustReturnOk(application, checkNotificationDetailsRoute)
        savedAnswers(repository).get(ImportEditModePage(importNumber)) mustBe None
      }

      "must redirect to pagination page 1 for a GET of page 5 when there is one supplier" in {

        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers))

        running(application) {
          val request = FakeRequest(GET, submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId, 5).url)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId, 1).url
        }
      }

      "must return OK for a GET from a private individual" in {
        mustReturnOk(applicationFor(classOf[FakeIdentifierAction], Some(privateIndividualAnswers)), checkNotificationDetailsRoute)
      }

      "must return OK for a GET from a non-VAT organisation" in {
        mustReturnOk(applicationFor(classOf[FakeOrganisationIdentifierAction], Some(nonVatOrganisationAnswers)), checkNotificationDetailsRoute)
      }

      "must return OK for a GET from an agent" in {
        mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(agentAnswers)), checkNotificationDetailsRoute)
      }

      "must return OK for a GET from an agent with a client selected" in {
        mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(agentWithClientAnswers)), checkNotificationDetailsRoute)
      }

      "must redirect to Unauthorised for a GET if no draft is in session" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers.remove(DraftIdPage).success.value)),
          checkNotificationDetailsRoute
        )
      }

      "must redirect to Unauthorised for a GET if the vehicles section is not completed" in {
        mustBeUnauthorised(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(vatOrganisationAnswers.unsafeSet(VehiclesSectionStatusPage, SectionStatus.Incomplete))
          ),
          checkNotificationDetailsRoute
        )
      }

      "must redirect to Unauthorised for a GET when auth check rejects user (OGD agent, user types 7 and 8)" in {
        mustBeUnauthorised(applicationFor(classOf[UnauthorisedIdentifierAction], Some(vatOrganisationAnswers)), checkNotificationDetailsRoute)
      }
    }

    "onSubmit" - {

      "must remove edit mode from the session and redirect a POST to the Submit Notification Declaration NS2.0 page" in {

        val repository  = mockSessionRepository()
        val application = applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(vatOrganisationAnswers.unsafeSet(CheckNotificationDetailsPage, true).unsafeSet(SupplierEditModePage(supplierNumber), true)),
          repository
        )

        running(application) {
          val result = route(application, FakeRequest(POST, checkNotificationDetailsRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.submission.routes.NotificationDeclarationController.onPageLoad(testDraftId).url

          val saved = savedAnswers(repository)
          saved.get(CheckNotificationDetailsPage) mustBe None
          saved.get(SupplierEditModePage(supplierNumber)) mustBe None
        }
      }

      "must redirect to Unauthorised for a POST if no draft is in session" in {

        val application =
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers.remove(DraftIdPage).success.value))

        running(application) {
          val result = route(application, FakeRequest(POST, checkNotificationDetailsRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }
    }

    "onChangeSupplier" - {

      "must save edit mode for supplier 1 and redirect to AVD-S9.0 for a GET" in {

        val repository  = mockSessionRepository()
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers), repository)

        running(application) {
          val request = FakeRequest(GET, submission.routes.CheckNotificationDetailsController.onChangeSupplier(testDraftId, supplierNumber).url)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            controllers.supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, supplierNumber).url
          verify(repository).setPage(any(), eqTo(SupplierEditModePage(supplierNumber)), eqTo(true))(any())
        }
      }
    }

    "onChangeImport" - {

      "must save edit mode for import 1 and redirect to AVD-IE2.1 for a GET" in {

        val repository  = mockSessionRepository(importAnswers)
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers), repository)

        running(application) {
          val request = FakeRequest(GET, submission.routes.CheckNotificationDetailsController.onChangeImport(testDraftId, importNumber).url)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            controllers.vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(testDraftId, importNumber).url
          verify(repository).setPage(any(), eqTo(ImportEditModePage(importNumber)), eqTo(true))(any())
        }
      }
    }
  }
}

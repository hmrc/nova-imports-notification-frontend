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
import connectors.GetDraftNotificationError
import controllers.actions.*
import controllers.{routes, supplierdetails, vehicledetails}
import forms.{AddVehicleDetailsFormProvider, AddVehicleDetailsWithSuppliersFormProvider, AddVehicleDetailsWithSuppliersYesNoFormProvider}
import models.{AddVehicleDetails, AddVehicleDetailsWithSuppliers, Address, AgentSelectedClient, BusinessOrPrivateIndividual, Country, DraftId, NormalMode, PurchaserOrOnBehalf, SupplierNumber, SupplierSummary, UserAnswers, UserContext, VatNumberDetails}
import play.api.libs.json.Json
import queries.{AllSuppliersQuery, AllVehiclesQuery}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.AgentSelectedClientPage
import pages.DraftIdPage
import pages.sections.initialquestions.{NotifyingAsPurchaserPage, VehicleFromEuPage}
import pages.sections.introduction.NotDeregisteredPage
import pages.sections.supplieraddress.SupplierAddressPage
import pages.sections.supplierdetails.{SupplierBusinessNamePage, SupplierBusinessOrIndividualPage, SupplierVatRegistrationNumberPage, UseClientDetailsAsSupplierPage, UsePersonalDetailsAsSupplierPage, UsePurchaserDetailsAsSupplierPage}
import pages.sections.vehicledetails.AddVehicleDetailsPage
import viewmodels.PageOf
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.*
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import services.UserDataService
import uk.gov.hmrc.http.HeaderCarrier
import views.html.{AddVehicleDetailsBySupplierOnlyView, AddVehicleDetailsBySupplierOnlyWithSuppliersView, AddVehicleDetailsView, AddVehicleDetailsWithSuppliersView}

import scala.concurrent.Future

class AddVehicleDetailsControllerSpec extends SpecBase with MockitoSugar {

  def onwardRoute = Call("GET", "/foo")

  val formProvider = new AddVehicleDetailsFormProvider()
  val form         = formProvider()

  lazy val addVehicleDetailsRoute = vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId).url

  val userAnswersWithIQ1Yes: UserAnswers = emptyUserAnswers
    .set(DraftIdPage, testDraftId)
    .success
    .value
    .set(VehicleFromEuPage, true)
    .success
    .value

  private def spreadsheetUrl(app: play.api.Application): String =
    app.injector.instanceOf[FrontendAppConfig].multipleVehiclesSpreadsheetsUrl

  private def userDataServiceReturning(result: Either[GetDraftNotificationError, UserAnswers]): UserDataService = {
    val userDataService = mock[UserDataService]
    when(userDataService.clearAndReloadDraftNotification(any[String], any[DraftId], any[UserContext])(using any[HeaderCarrier]))
      .thenReturn(Future.successful(result))
    userDataService
  }

  private def applicationFor(
    standardIdentifier: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers]
  ): play.api.Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(standardIdentifier),
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers))
      )
      .build()

  private def agentApplicationBuilder(userAnswers: UserAnswers): GuiceApplicationBuilder =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeAgentIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeAgentIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeAgentIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(Some(userAnswers))),
        bind[UserDataService].toInstance(userDataServiceReturning(Right(userAnswers)))
      )

  private def agentNoEnrolmentsApplicationBuilder(userAnswers: UserAnswers): GuiceApplicationBuilder =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeAgentNoEnrolmentsIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeAgentNoEnrolmentsIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeAgentNoEnrolmentsIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(Some(userAnswers))),
        bind[UserDataService].toInstance(userDataServiceReturning(Right(userAnswers)))
      )

  private def organisationApplicationBuilder(userAnswers: UserAnswers): GuiceApplicationBuilder =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeOrganisationIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeOrganisationIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(Some(userAnswers))),
        bind[UserDataService].toInstance(userDataServiceReturning(Right(userAnswers)))
      )

  private def applicationWithMockRepository(
    userAnswers: UserAnswers,
    builder: Option[GuiceApplicationBuilder] = None
  ): (play.api.Application, SessionRepository) = {

    val mockSessionRepository = mock[SessionRepository]
    when(mockSessionRepository.set(any())) thenReturn Future.successful(true)
    when(mockSessionRepository.setPage(any(), any(), any())(any())) thenReturn Future.successful(userAnswers)

    val application =
      builder
        .getOrElse(applicationBuilder(userAnswers = Some(userAnswers)))
        .overrides(
          bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
          bind[SessionRepository].toInstance(mockSessionRepository)
        )
        .build()

    (application, mockSessionRepository)
  }

  "AddVehicleDetailsController" - {

    "must return OK and the simplified by-supplier-only view for a GET for a private individual" in {

      val application = applicationBuilder(userAnswers = Some(userAnswersWithIQ1Yes)).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[AddVehicleDetailsBySupplierOnlyView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId)(request, messages(application)).toString
      }
    }

    "must return OK and the simplified by-supplier-only view for a GET for a non-VAT organisation" in {

      val application = organisationApplicationBuilder(userAnswersWithIQ1Yes).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[AddVehicleDetailsBySupplierOnlyView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId)(request, messages(application)).toString
      }
    }

    "must return OK and the simplified by-supplier-only view for a GET for an agent without a selected client" in {

      val application = agentApplicationBuilder(userAnswersWithIQ1Yes).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[AddVehicleDetailsBySupplierOnlyView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId)(request, messages(application)).toString
      }
    }

    "must return OK and the radio-choice view for a GET for a VAT-registered organisation" in {

      val application = applicationBuilderWithVatTrader(userAnswers = Some(userAnswersWithIQ1Yes)).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[AddVehicleDetailsView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, spreadsheetUrl(application))(request, messages(application)).toString
      }
    }

    "must return OK and the simplified by-supplier-only view for a GET for a deregistered VAT-registered organisation" in {

      val answers     = userAnswersWithIQ1Yes.unsafeSet(NotDeregisteredPage, false)
      val application = applicationBuilderWithVatTrader(userAnswers = Some(answers)).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[AddVehicleDetailsBySupplierOnlyView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId)(request, messages(application)).toString
      }
    }

    "must return OK and the radio-choice view for a GET for an agent with a selected client" in {

      val sampleClient = AgentSelectedClient(vrn = "GB123456789", name = Some("Acme Ltd"))
      val answers      = userAnswersWithIQ1Yes.set(AgentSelectedClientPage, sampleClient).success.value
      val application  = agentApplicationBuilder(answers).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[AddVehicleDetailsView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, spreadsheetUrl(application))(request, messages(application)).toString
      }
    }

    "must populate the radio-choice view correctly on a GET when the question has previously been answered" in {

      val userAnswers = userAnswersWithIQ1Yes
        .set(AddVehicleDetailsPage, AddVehicleDetails.BySupplier)
        .success
        .value

      val application = applicationBuilderWithVatTrader(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val view = application.injector.instanceOf[AddVehicleDetailsView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form.fill(AddVehicleDetails.BySupplier), spreadsheetUrl(application))(
          request,
          messages(application)
        ).toString
      }
    }

    "must redirect to the next page when valid data is submitted" in {

      val mockSessionRepository = mock[SessionRepository]

      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilderWithVatTrader(userAnswers = Some(userAnswersWithIQ1Yes))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, addVehicleDetailsRoute)
            .withFormUrlEncodedBody(("value", AddVehicleDetails.BySpreadsheet.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must add supplier 1 and send the user to that supplier's first screen when a private individual submits the by-supplier-only page" in {

      val (application, _) = applicationWithMockRepository(userAnswersWithIQ1Yes)

      running(application) {
        val request = FakeRequest(POST, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePersonalDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must add supplier 1 and send a non-VAT organisation to UsePersonalDetailsAsSupplierController" in {

      val (application, _) = applicationWithMockRepository(userAnswersWithIQ1Yes, Some(organisationApplicationBuilder(userAnswersWithIQ1Yes)))

      running(application) {
        val request = FakeRequest(POST, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePersonalDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must send a private individual who answered 'As the purchaser' to IQ3 to UsePersonalDetailsAsSupplierController" in {

      val answers          = userAnswersWithIQ1Yes.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser).success.value
      val (application, _) = applicationWithMockRepository(answers)

      running(application) {
        val request = FakeRequest(POST, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePersonalDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must send a non-VAT organisation who answered 'As the purchaser' to IQ3 to UsePersonalDetailsAsSupplierController" in {

      val answers          = userAnswersWithIQ1Yes.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser).success.value
      val (application, _) = applicationWithMockRepository(answers, Some(organisationApplicationBuilder(answers)))

      running(application) {
        val request = FakeRequest(POST, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePersonalDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must send a private individual who answered 'On behalf of purchaser' to IQ3 to UsePurchaserDetailsAsSupplierController" in {

      val answers          = userAnswersWithIQ1Yes.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser).success.value
      val (application, _) = applicationWithMockRepository(answers)

      running(application) {
        val request = FakeRequest(POST, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePurchaserDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must send a non-VAT organisation who answered 'On behalf of purchaser' to IQ3 to UsePurchaserDetailsAsSupplierController" in {

      val answers          = userAnswersWithIQ1Yes.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser).success.value
      val (application, _) = applicationWithMockRepository(answers, Some(organisationApplicationBuilder(answers)))

      running(application) {
        val request = FakeRequest(POST, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePurchaserDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must add supplier 1 and send an agent without a selected client to UsePurchaserDetailsAsSupplierController" in {

      val (application, _) = applicationWithMockRepository(userAnswersWithIQ1Yes, Some(agentApplicationBuilder(userAnswersWithIQ1Yes)))

      running(application) {
        val request = FakeRequest(POST, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePurchaserDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must send an agent without a selected client to UsePurchaserDetailsAsSupplierController even if they answered 'As the purchaser' to IQ3" in {

      val answers          = userAnswersWithIQ1Yes.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser).success.value
      val (application, _) = applicationWithMockRepository(answers, Some(agentApplicationBuilder(answers)))

      running(application) {
        val request = FakeRequest(POST, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePurchaserDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must add supplier 1 and send an agent with a selected client to UseClientDetailsAsSupplierController" in {

      val sampleClient     = AgentSelectedClient(vrn = "GB123456789", name = Some("Acme Ltd"))
      val answers          = userAnswersWithIQ1Yes.set(AgentSelectedClientPage, sampleClient).success.value
      val (application, _) = applicationWithMockRepository(answers, Some(agentApplicationBuilder(answers)))

      running(application) {
        val request =
          FakeRequest(POST, addVehicleDetailsRoute)
            .withFormUrlEncodedBody(("value", AddVehicleDetails.BySupplier.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UseClientDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must add supplier 1 and send a VAT-registered organisation who bought on behalf of the purchaser to UsePersonalDetailsAsSupplierController" in {

      val answers          = userAnswersWithIQ1Yes.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser).success.value
      val (application, _) = applicationWithMockRepository(answers, Some(applicationBuilderWithVatTrader(Some(answers))))

      running(application) {
        val request =
          FakeRequest(POST, addVehicleDetailsRoute)
            .withFormUrlEncodedBody(("value", AddVehicleDetails.BySupplier.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          supplierdetails.routes.UsePersonalDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val application = applicationBuilderWithVatTrader(userAnswers = Some(userAnswersWithIQ1Yes)).build()

      running(application) {
        val request =
          FakeRequest(POST, addVehicleDetailsRoute)
            .withFormUrlEncodedBody(("value", ""))

        val boundForm = form.bind(Map("value" -> ""))

        val view = application.injector.instanceOf[AddVehicleDetailsView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, boundForm, spreadsheetUrl(application))(request, messages(application)).toString
      }
    }

    "when supplier 1 is in the session (AVD13.0)" - {

      val supplierOne = SupplierNumber(1)
      val supplierTwo = SupplierNumber(2)

      val withSuppliersForm      = new AddVehicleDetailsWithSuppliersFormProvider()()
      val withSuppliersYesNoForm = new AddVehicleDetailsWithSuppliersYesNoFormProvider()()

      val answersWithSupplierOne: UserAnswers = userAnswersWithIQ1Yes
        .unsafeSet(UsePersonalDetailsAsSupplierPage(supplierOne), false)
        .unsafeSet(SupplierBusinessOrIndividualPage(supplierOne), BusinessOrPrivateIndividual.Business)
        .unsafeSet(SupplierBusinessNamePage(supplierOne), "Supplier Company 1 Ltd")
        .unsafeSet(SupplierVatRegistrationNumberPage(supplierOne), VatNumberDetails("DE", "123456789"))
        .unsafeSet(SupplierAddressPage(supplierOne), Address(Seq("1 Street", "Town"), Some("10115"), Country("DE", Some("Germany"))))

      val supplierOneSummary =
        SupplierSummary(supplierOne, Some("Supplier Company 1 Ltd"), Some("123456789"), Seq("1 Street", "Town", "10115", "Germany"), 0)

      val suppliersPage = PageOf(Seq(supplierOneSummary), 1, 10, 1)

      val answersWithOneHundredVehicles: UserAnswers = answersWithSupplierOne.unsafeSet(
        AllVehiclesQuery,
        (1 to 100)
          .map(number => number.toString -> Json.obj("supplierNumber" -> 1, "details" -> Json.obj("purchaseInvoiceNumber" -> "INV-001")))
          .toMap
      )

      val suppliersPageWithOneHundredVehicles = PageOf(Seq(supplierOneSummary.copy(numberOfVehicles = 100)), 1, 10, 1)

      val urlForPage = (page: Int) => vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId, page).url

      val clientAnswers = (answers: UserAnswers) =>
        answers.unsafeSet(AgentSelectedClientPage, AgentSelectedClient(vrn = "GB123456789", name = Some("Client Company 1 Ltd")))

      def withSuppliersViewFor(
        application: play.api.Application,
        request: Request[?],
        boundForm: play.api.data.Form[?] = withSuppliersForm,
        suppliers: PageOf[SupplierSummary] = suppliersPage,
        vehicleLimitReached: Boolean = false
      ): String =
        val view = application.injector.instanceOf[AddVehicleDetailsWithSuppliersView]
        view(testDraftId, boundForm, suppliers, urlForPage, vehicleLimitReached)(request, messages(application)).toString

      def bySupplierOnlyViewFor(
        application: play.api.Application,
        request: Request[?],
        boundForm: play.api.data.Form[?] = withSuppliersYesNoForm,
        suppliers: PageOf[SupplierSummary] = suppliersPage,
        vehicleLimitReached: Boolean = false
      ): String =
        val view = application.injector.instanceOf[AddVehicleDetailsBySupplierOnlyWithSuppliersView]
        view(testDraftId, boundForm, suppliers, urlForPage, vehicleLimitReached)(request, messages(application)).toString

      def savedAnswers(mockSessionRepository: SessionRepository): UserAnswers = {
        val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(mockSessionRepository).set(captor.capture())
        captor.getValue
      }

      "must return OK and AVD13.0a for a GET for a VAT-registered organisation" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithSupplierOne))
          .overrides(bind[UserDataService].toInstance(userDataServiceReturning(Right(answersWithSupplierOne))))
          .build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual withSuppliersViewFor(application, request)
        }
      }

      "must return OK and AVD13.0a for a GET for an agent with a selected client" in {

        val application = agentApplicationBuilder(clientAnswers(answersWithSupplierOne)).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual withSuppliersViewFor(application, request)
        }
      }

      "must return OK and AVD13.0b for a GET for a private individual" in {

        val application = applicationBuilder(userAnswers = Some(answersWithSupplierOne))
          .overrides(bind[UserDataService].toInstance(userDataServiceReturning(Right(answersWithSupplierOne))))
          .build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual bySupplierOnlyViewFor(application, request)
        }
      }

      "must return OK and AVD13.0b for a GET for a non-VAT organisation" in {

        val application = organisationApplicationBuilder(answersWithSupplierOne).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual bySupplierOnlyViewFor(application, request)
        }
      }

      "must return OK and AVD13.0b for a GET for an agent without a selected client" in {

        val application = agentApplicationBuilder(answersWithSupplierOne).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual bySupplierOnlyViewFor(application, request)
        }
      }

      "must return OK and AVD13.0b for a GET for an agent with no enrolments and no selected client" in {

        val application = agentNoEnrolmentsApplicationBuilder(answersWithSupplierOne).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual bySupplierOnlyViewFor(application, request)
        }
      }

      "must redirect to page 1 for a GET of page 5 when there is just one supplier" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithSupplierOne))
          .overrides(bind[UserDataService].toInstance(userDataServiceReturning(Right(answersWithSupplierOne))))
          .build()

        running(application) {
          val request = FakeRequest(GET, vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId, 5).url)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId, 1).url
        }
      }

      "must not list supplier 2 on AVD13.0 for a GET when it is not saved to FormP" in {

        val answersWithUnsavedSupplierTwo = answersWithSupplierOne.unsafeSet(UsePersonalDetailsAsSupplierPage(supplierTwo), false)
        val application                   = applicationBuilderWithVatTrader(userAnswers = Some(answersWithUnsavedSupplierTwo))
          .overrides(bind[UserDataService].toInstance(userDataServiceReturning(Right(answersWithSupplierOne))))
          .build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual withSuppliersViewFor(application, request)
        }
      }

      "must return OK and AVD1.0 for a GET when supplier 1 is not saved to FormP" in {

        val answersWithUnsavedSupplierOne = userAnswersWithIQ1Yes.unsafeSet(UsePersonalDetailsAsSupplierPage(supplierOne), false)
        val application                   = applicationBuilderWithVatTrader(userAnswers = Some(answersWithUnsavedSupplierOne))
          .overrides(bind[UserDataService].toInstance(userDataServiceReturning(Right(userAnswersWithIQ1Yes))))
          .build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(testDraftId, form, spreadsheetUrl(application))(request, messages(application)).toString
        }
      }

      "must redirect to Journey Recovery for a GET when the draft is not found" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithSupplierOne))
          .overrides(bind[UserDataService].toInstance(userDataServiceReturning(Left(GetDraftNotificationError.NotFound))))
          .build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "must add supplier 2 and redirect to AVD-S1.0 when add by supplier is selected and supplier 1 answered No to AVD-S1.0" in {

        val (application, _) =
          applicationWithMockRepository(answersWithSupplierOne, Some(applicationBuilderWithVatTrader(Some(answersWithSupplierOne))))

        running(application) {
          val request =
            FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", AddVehicleDetailsWithSuppliers.BySupplier.toString))
          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            supplierdetails.routes.UsePersonalDetailsAsSupplierController.onPageLoad(testDraftId, supplierTwo, NormalMode).url
        }
      }

      "must save add by supplier as the AVD1.0 answer when add by supplier is selected" in {

        val (application, repository) =
          applicationWithMockRepository(answersWithSupplierOne, Some(applicationBuilderWithVatTrader(Some(answersWithSupplierOne))))

        running(application) {
          val request =
            FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", AddVehicleDetailsWithSuppliers.BySupplier.toString))
          status(route(application, request).value) mustEqual SEE_OTHER

          val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
          verify(repository).setPage(captor.capture(), any(), any())(any())
          captor.getValue.get(AddVehicleDetailsPage).value mustEqual AddVehicleDetails.BySupplier
        }
      }

      "must add supplier 2, answer false to AVD-S1.0 for it and redirect to AVD-S2.0 when supplier 1 answered Yes to AVD-S1.0 already" in {

        val answers                   = userAnswersWithIQ1Yes.unsafeSet(UsePersonalDetailsAsSupplierPage(supplierOne), true)
        val (application, repository) = applicationWithMockRepository(answers, Some(applicationBuilderWithVatTrader(Some(answers))))

        running(application) {
          val request =
            FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", AddVehicleDetailsWithSuppliers.BySupplier.toString))
          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(testDraftId, supplierTwo, NormalMode).url
          savedAnswers(repository).get(UsePersonalDetailsAsSupplierPage(supplierTwo)).value mustEqual false
        }
      }

      "must add supplier 2, answer false to AVD-S1.2 for it and redirect to AVD-S2.0 when supplier 1 answered Yes already to AVD-S1.2" in {

        val answers                   = clientAnswers(userAnswersWithIQ1Yes.unsafeSet(UseClientDetailsAsSupplierPage(supplierOne), true))
        val (application, repository) = applicationWithMockRepository(answers, Some(agentApplicationBuilder(answers)))

        running(application) {
          val request =
            FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", AddVehicleDetailsWithSuppliers.BySupplier.toString))
          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(testDraftId, supplierTwo, NormalMode).url
          savedAnswers(repository).get(UseClientDetailsAsSupplierPage(supplierTwo)).value mustEqual false
        }
      }

      "must redirect to AVD14.0 when upload a vehicle spreadsheet is selected" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithSupplierOne)).build()

        running(application) {
          val request =
            FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", AddVehicleDetailsWithSuppliers.BySpreadsheet.toString))
          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.UploadVehicleSpreadsheetConfirmController.onPageLoad(testDraftId).url
        }
      }

      "must redirect to the NTL when no more vehicles to add is selected" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithSupplierOne)).build()

        running(application) {
          val request =
            FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", AddVehicleDetailsWithSuppliers.NoMoreVehicles.toString))
          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url
        }
      }

      "must return a Bad Request and an error when nothing is selected on AVD13.0a" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithSupplierOne)).build()

        running(application) {
          val request = FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", ""))
          val result  = route(application, request).value

          status(result) mustEqual BAD_REQUEST
          contentAsString(result) mustEqual withSuppliersViewFor(application, request, withSuppliersForm.bind(Map("value" -> "")))
        }
      }

      "must add supplier 2 and redirect to AVD-S1.0 when yes is selected on AVD13.0b and supplier 1 answered No to AVD-S1.0 previously" in {

        val supplierOneAnswers  = Json.obj("usePersonalDetailsAsSupplier" -> false)
        val answersWithSupplier = userAnswersWithIQ1Yes.set(AllSuppliersQuery, Map("1" -> supplierOneAnswers)).success.value
        val (application, _)    = applicationWithMockRepository(answersWithSupplier)

        running(application) {
          val request = FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", "true"))

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            supplierdetails.routes.UsePersonalDetailsAsSupplierController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode).url
        }
      }

      "must add supplier 2 and redirect to AVD-S1.1 when yes is selected on AVD13.0b and supplier 1 answered No to AVD-S1.1 previously" in {

        val answers = userAnswersWithIQ1Yes
          .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
          .unsafeSet(UsePurchaserDetailsAsSupplierPage(supplierOne), false)
        val (application, _) = applicationWithMockRepository(answers)

        running(application) {
          val request = FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", "true"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            supplierdetails.routes.UsePurchaserDetailsAsSupplierController.onPageLoad(testDraftId, supplierTwo, NormalMode).url
        }
      }

      "must add supplier 2, answer No to AVD-S1.1 for it and redirect to AVD-S2.0 when yes selected on AVD13.0b and supplier 1 answered Yes to AVD-S1.1" in {

        val answers = userAnswersWithIQ1Yes
          .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
          .unsafeSet(UsePurchaserDetailsAsSupplierPage(supplierOne), true)
        val (application, repository) = applicationWithMockRepository(answers)

        running(application) {
          val request = FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", "true"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(testDraftId, supplierTwo, NormalMode).url
          savedAnswers(repository).get(UsePurchaserDetailsAsSupplierPage(supplierTwo)).value mustEqual false
        }
      }

      "must redirect to the NTL when no is selected on AVD13.0b" in {

        val application = applicationBuilder(userAnswers = Some(answersWithSupplierOne)).build()

        running(application) {
          val request = FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", "false"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url
        }
      }

      "must return a Bad Request and an error when nothing is selected on AVD13.0b" in {

        val application = applicationBuilder(userAnswers = Some(answersWithSupplierOne)).build()

        running(application) {
          val request = FakeRequest(POST, addVehicleDetailsRoute).withFormUrlEncodedBody(("value", ""))
          val result  = route(application, request).value

          status(result) mustEqual BAD_REQUEST
          contentAsString(result) mustEqual bySupplierOnlyViewFor(application, request, withSuppliersYesNoForm.bind(Map("value" -> "")))
        }
      }

      "must return OK and AVD13.0a with the 100 vehicle limit inset for a GET when there are 100 vehicles" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithOneHundredVehicles))
          .overrides(bind[UserDataService].toInstance(userDataServiceReturning(Right(answersWithOneHundredVehicles))))
          .build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual
            withSuppliersViewFor(application, request, suppliers = suppliersPageWithOneHundredVehicles, vehicleLimitReached = true)
        }
      }

      "must return OK and AVD13.0b with the 100 vehicle limit inset for a GET when there are 100 vehicles" in {

        val application = applicationBuilder(userAnswers = Some(answersWithOneHundredVehicles))
          .overrides(bind[UserDataService].toInstance(userDataServiceReturning(Right(answersWithOneHundredVehicles))))
          .build()

        running(application) {
          val request = FakeRequest(GET, addVehicleDetailsRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual
            bySupplierOnlyViewFor(application, request, suppliers = suppliersPageWithOneHundredVehicles, vehicleLimitReached = true)
        }
      }

      "must redirect to the NTL for a POST on AVD13.0a when there are 100 vehicles" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithOneHundredVehicles)).build()

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleDetailsRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url
        }
      }

      "must redirect to the NTL for a POST on AVD13.0b when there are 100 vehicles" in {

        val application = applicationBuilder(userAnswers = Some(answersWithOneHundredVehicles)).build()

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleDetailsRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url
        }
      }
    }

    "must redirect to Unauthorised for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request =
          FakeRequest(POST, addVehicleDetailsRoute)
            .withFormUrlEncodedBody(("value", AddVehicleDetails.BySupplier.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if IQ1 has not been answered" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if IQ1 was answered No" in {

      val answersIq1No = emptyUserAnswers.set(VehicleFromEuPage, false).success.value
      val application  = applicationBuilder(userAnswers = Some(answersIq1No)).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must show the Unauthorised (ERR1) screen for an Agent who has a draft but answered No to IQ1" in {

      // QA scenario: an agent completes CYA1.0 answering No to IQ1.0, then tries to access AVD1.0.
      val answersIq1No = emptyUserAnswers
        .set(DraftIdPage, testDraftId)
        .success
        .value
        .set(VehicleFromEuPage, false)
        .success
        .value
      val application = agentApplicationBuilder(answersIq1No).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if draftId is missing" in {

      val answersWithoutDraftId = emptyUserAnswers.set(VehicleFromEuPage, true).success.value
      val application           = applicationBuilder(userAnswers = Some(answersWithoutDraftId)).build()

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if draftId is missing" in {

      val answersWithoutDraftId = emptyUserAnswers.set(VehicleFromEuPage, true).success.value
      val application           = applicationBuilder(userAnswers = Some(answersWithoutDraftId)).build()

      running(application) {
        val request =
          FakeRequest(POST, addVehicleDetailsRoute)
            .withFormUrlEncodedBody(("value", AddVehicleDetails.BySupplier.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to the unauthorised page for a GET when the user is not allowed to access the service" in {

      val application = applicationFor(classOf[UnauthorisedIdentifierAction], Some(userAnswersWithIQ1Yes))

      running(application) {
        val request = FakeRequest(GET, addVehicleDetailsRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to the unauthorised page for a POST when the user is not allowed to access the service" in {

      val application = applicationFor(classOf[UnauthorisedIdentifierAction], Some(userAnswersWithIQ1Yes))

      running(application) {
        val request =
          FakeRequest(POST, addVehicleDetailsRoute)
            .withFormUrlEncodedBody(("value", AddVehicleDetails.BySupplier.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }
}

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

package controllers.notifierdetails

import base.SpecBase
import com.google.inject.name.Names
import controllers.actions.{DataRequiredAction, DataRequiredActionImpl, DraftDataRetrieval, FakeAgentIdentifierAction, FakeAgentNoEnrolmentsIdentifierAction, FakeDraftDataRetrieval, FakeIdentifierAction, FakeVatTraderIdentifierAction, IdentifierAction}
import controllers.{notifierdetails, routes}
import forms.PhoneNumberFormProvider
import models.{BusinessOrPrivateIndividual, CheckMode, ContactNumbers, DraftId, NameDetails, NormalMode, PurchaserOrOnBehalf, UserAnswers}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import pages.*
import pages.sections.initialquestions.{AgentClientVehicleBusinessUsePage, BusinessOrPrivatePage, NotifyingAsPurchaserPage, VehicleBusinessUsePage, VehicleFromEuPage}
import pages.sections.notifierdetails.{AboutYourDetailsPage, EmailAddressPage, NameDetailsPage, PhoneNumberPage}
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.Call
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import views.html.PhoneNumberView

import scala.concurrent.Future

class PhoneNumberControllerSpec extends SpecBase with MockitoSugar {

  def onwardRoute: Call = Call("GET", "/foo")

  val formProvider = new PhoneNumberFormProvider()
  val form         = formProvider()

  val validPhoneNumber                    = "01632 960 001"
  val validMobileNumber                   = "07700 900 982"
  val validContactNumbers: ContactNumbers = ContactNumbers(Some(validPhoneNumber), None)

  val baseRequiredAnswers: UserAnswers = UserAnswers(userAnswersId).set(DraftIdPage, testDraftId).success.value

  val requiredAnswers: UserAnswers =
    baseRequiredAnswers.set(NameDetailsPage, NameDetails("Mr", "John", "Doe")).success.value

  val vatOrgRequiredAnswers: UserAnswers =
    baseRequiredAnswers
      .set(AboutYourDetailsPage, true)
      .success
      .value
      .set(VehicleBusinessUsePage, true)
      .success
      .value

  lazy val phoneNumberRoute       = notifierdetails.routes.PhoneNumberController.onPageLoad(testDraftId, NormalMode).url
  lazy val phoneNumberSubmitRoute = notifierdetails.routes.PhoneNumberController.onSubmit(testDraftId, NormalMode).url
  lazy val phoneNumberChangeRoute = notifierdetails.routes.PhoneNumberController.onPageLoad(testDraftId, CheckMode).url

  val cyaCompleteAnswers: UserAnswers =
    baseRequiredAnswers
      .set(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
      .success
      .value
      .set(NameDetailsPage, NameDetails("Mr", "John", "Doe"))
      .success
      .value
      .set(PhoneNumberPage, validContactNumbers)
      .success
      .value
      .set(EmailAddressPage, "name@example.com")
      .success
      .value

  // Built fresh (not via SpecBase.applicationBuilder) so the IdentifierAction bindings are declared in a single
  // .overrides(...) call — chaining a second .overrides on top of SpecBase's bindings trips Guice's
  // "BindingAlreadySet" guard in this Play version.
  private def vatTraderApplicationBuilder(userAnswers: Option[UserAnswers]): GuiceApplicationBuilder =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeVatTraderIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeVatTraderIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeVatTraderIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers))
      )

  private def agentWithClientApplicationBuilder(userAnswers: Option[UserAnswers]): GuiceApplicationBuilder =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeAgentIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeAgentIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeAgentIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers))
      )

  private def nonVatAgentApplicationBuilder(userAnswers: Option[UserAnswers]): GuiceApplicationBuilder =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeAgentNoEnrolmentsIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[FakeAgentNoEnrolmentsIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeAgentNoEnrolmentsIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers))
      )

  "PhoneNumberController" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[PhoneNumberView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, NormalMode)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val userAnswers = requiredAnswers.set(PhoneNumberPage, validContactNumbers).success.value

      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)

        val view = application.injector.instanceOf[PhoneNumberView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form.fill(validContactNumbers), NormalMode)(request, messages(application)).toString
      }
    }

    "must redirect to the next page when valid data is submitted" in {

      val mockSessionRepository = mock[SessionRepository]

      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilder(userAnswers = Some(requiredAnswers))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, phoneNumberSubmitRoute)
            .withFormUrlEncodedBody(("phoneNumber", validPhoneNumber))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must redirect to the next page when only a mobile number is submitted" in {

      val mockSessionRepository = mock[SessionRepository]

      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilder(userAnswers = Some(requiredAnswers))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, phoneNumberSubmitRoute)
            .withFormUrlEncodedBody(("mobileNumber", validMobileNumber))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must show an error when neither number has been entered" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request =
          FakeRequest(POST, phoneNumberSubmitRoute)
            .withFormUrlEncodedBody(("phoneNumber", ""), ("mobileNumber", ""))

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST

        val content = contentAsString(result)
        // error line is linked to the first phone field
        content must include(messages(application)("phoneNumber.error.required"))
        content must include("href=\"#phoneNumber\"")
        content must include(messages(application)("phoneNumber.error.phoneRequired"))
        content must include(messages(application)("phoneNumber.error.mobileRequired"))
      }
    }

    "must return OK for a VAT organisation that came directly from AYD1.0 (OQ1.0 = Yes, no NameDetailsPage)" in {

      val application = vatTraderApplicationBuilder(Some(vatOrgRequiredAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    // Regression: agents have no AYD1.0 step in their journey. An agent acting for a
    // client with AQ1.0 = Yes (business use) skips the name page and reaches /phone-number
    // directly — the guard must accept that without an AboutYourDetailsPage flag.
    "must return OK for an agent acting for a client with AQ1.0 = Yes (no AboutYourDetailsPage, no NameDetailsPage)" in {

      val agentBusinessUseAnswers = baseRequiredAnswers
        .set(AgentSelectedClientPage, models.AgentSelectedClient("123456789"))
        .success
        .value
        .set(AgentClientVehicleBusinessUsePage, true)
        .success
        .value

      val application = agentWithClientApplicationBuilder(Some(agentBusinessUseAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must return OK for a VAT agent (HMCE-VAT-AGNT) without a client who answered they are a private individual" in {

      val agentWithoutClientPrivate = baseRequiredAnswers
        .set(VehicleFromEuPage, true)
        .success
        .value
        .set(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .success
        .value
        .set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
        .success
        .value

      val application = agentWithClientApplicationBuilder(Some(agentWithoutClientPrivate)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must return OK for a VAT agent (HMCE-VAT-AGNT) without a client who answered business" in {

      val agentWithoutClientBusiness = baseRequiredAnswers
        .set(VehicleFromEuPage, true)
        .success
        .value
        .set(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
        .success
        .value
        .set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
        .success
        .value

      val application = agentWithClientApplicationBuilder(Some(agentWithoutClientBusiness)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must return OK for a VAT agent (HMCE-VAT-AGNT) without a client on the import journey" in {

      val agentWithoutClientImport = baseRequiredAnswers
        .unsafeSet(VehicleFromEuPage, false)
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

      val application = agentWithClientApplicationBuilder(Some(agentWithoutClientImport)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must return OK for a non-VAT agent without a client on the import journey who answered business" in {

      val nonVatAgentImportBusiness = baseRequiredAnswers
        .unsafeSet(VehicleFromEuPage, false)
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
        .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

      val application = nonVatAgentApplicationBuilder(Some(nonVatAgentImportBusiness)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must return OK for a non-VAT agent without a client who answered business" in {

      val nonVatAgentBusiness = baseRequiredAnswers
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
        .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

      val application = nonVatAgentApplicationBuilder(Some(nonVatAgentBusiness)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must redirect to Unauthorised for a non-VAT agent without a client who answered private individual and has not yet entered a name" in {

      val nonVatAgentPrivateNoName = baseRequiredAnswers
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

      val application = nonVatAgentApplicationBuilder(Some(nonVatAgentPrivateNoName)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must return OK for a non-VAT agent without a client who answered private individual once a name is entered" in {

      val nonVatAgentPrivateWithName = baseRequiredAnswers
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
        .unsafeSet(NameDetailsPage, NameDetails("Mr", "John", "Doe"))

      val application = nonVatAgentApplicationBuilder(Some(nonVatAgentPrivateWithName)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must redirect to Unauthorised for an agent without a client whose initial questions are incomplete" in {

      val agentWithoutClientIncomplete = baseRequiredAnswers
        .set(VehicleFromEuPage, true)
        .success
        .value

      val application = agentWithClientApplicationBuilder(Some(agentWithoutClientIncomplete)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for an agent without a client notifying on behalf of a purchaser without the purchaser type" in {

      val agentWithoutClientMissingPurchaserType = baseRequiredAnswers
        .set(VehicleFromEuPage, true)
        .success
        .value
        .set(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
        .success
        .value
        .set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
        .success
        .value

      val application = agentWithClientApplicationBuilder(Some(agentWithoutClientMissingPurchaserType)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when neither NameDetailsPage nor the VAT-org-direct path is satisfied" in {

      val application = applicationBuilder(userAnswers = Some(baseRequiredAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when AboutYourDetailsPage is set but VehicleBusinessUsePage is false (the /name path should have been taken)" in {

      val answersWithoutVatOrgPath = baseRequiredAnswers
        .set(AboutYourDetailsPage, true)
        .success
        .value
        .set(VehicleBusinessUsePage, false)
        .success
        .value

      val application = applicationBuilder(userAnswers = Some(answersWithoutVatOrgPath)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must allow CheckMode access from completed CYA2 data without AboutYourDetailsPage" in {

      val application = applicationBuilder(userAnswers = Some(cyaCompleteAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberChangeRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must redirect to Unauthorised for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET when no draft is in progress" in {

      val answersWithoutDraft = emptyUserAnswers.unsafeSet(NameDetailsPage, NameDetails("Mr", "John", "Doe"))

      val application = applicationBuilder(userAnswers = Some(answersWithoutDraft)).build()

      running(application) {
        val request = FakeRequest(GET, phoneNumberRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request =
          FakeRequest(POST, phoneNumberSubmitRoute)
            .withFormUrlEncodedBody(("phoneNumber", validPhoneNumber))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }
}

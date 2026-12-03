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

package controllers.supplierdetails

import base.SpecBase
import connectors.NovaImportsBackendConnector
import controllers.{routes, supplierdetails}
import forms.SupplierBusinessNameFormProvider
import models.{Address, AddressJourney, BusinessOrPrivateIndividual, CheckMode, Country, DraftId, EuMemberStates, NormalMode, SupplierNumber, UserAnswers}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{atLeastOnce, never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.DraftIdPage
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.supplieraddress.SupplierAddressPage
import pages.sections.supplierdetails.{SupplierBusinessNamePage, SupplierBusinessOrIndividualPage, SupplierEuMemberStatesPage}
import play.api.libs.json.Json
import queries.AllSuppliersQuery
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import services.AddressLookupService
import uk.gov.hmrc.http.HeaderCarrier
import views.html.SupplierBusinessNameView

import scala.concurrent.Future

class SupplierBusinessNameControllerSpec extends SpecBase with MockitoSugar {

  val formProvider = new SupplierBusinessNameFormProvider()
  val form         = formProvider()

  lazy val supplierBusinessNameRoute =
    supplierdetails.routes.SupplierBusinessNameController.onPageLoad(testDraftId, SupplierNumber(1), NormalMode).url
  lazy val supplierBusinessNameChangeRoute =
    supplierdetails.routes.SupplierBusinessNameController.onPageLoad(testDraftId, SupplierNumber(1), CheckMode).url

  val validName = "Acme Trading Co Ltd"

  private val supplierOne = SupplierNumber(1)

  private val testEuCountries = Set(Country("FR", "France"))
  private val journeyUrl      = "http://alf.example.com/lookup/journey-123"

  private val existingAddress =
    Address(lines = Seq("12 High Street", "Reading"), postcode = Some("RE12 9GC"), country = Country("GB", "United Kingdom"))

  private val requiredAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
    .unsafeSet(SupplierBusinessOrIndividualPage(supplierOne), BusinessOrPrivateIndividual.Business)

  private def applicationWithMockRepository(
    userAnswers: UserAnswers,
    supplierNumber: SupplierNumber = supplierOne
  ): (play.api.Application, SessionRepository) = {

    val mockSessionRepository = mock[SessionRepository]
    val mockAlfService        = mock[AddressLookupService]
    val mockBackendConnector  = mock[NovaImportsBackendConnector]
    when(mockSessionRepository.set(any())) thenReturn Future.successful(true)
    when(mockBackendConnector.getEuMemberStates()(any())) thenReturn Future.successful(Right(EuMemberStates(testEuCountries)))
    when(
      mockAlfService.initJourney(eqTo(testDraftId), eqTo(AddressJourney.Supplier(supplierNumber)), eqTo(false), any[Seq[String]])(any[HeaderCarrier])
    )
      .thenReturn(Future.successful(Right(journeyUrl)))

    val application =
      applicationBuilder(userAnswers = Some(userAnswers))
        .overrides(
          bind[SessionRepository].toInstance(mockSessionRepository),
          bind[AddressLookupService].toInstance(mockAlfService),
          bind[NovaImportsBackendConnector].toInstance(mockBackendConnector)
        )
        .build()

    (application, mockSessionRepository)
  }

  private def savedAnswers(mockSessionRepository: SessionRepository): UserAnswers = {
    val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
    verify(mockSessionRepository, atLeastOnce()).set(captor.capture())
    captor.getValue
  }

  "SupplierBusinessNameController" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[SupplierBusinessNameView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, SupplierNumber(1), NormalMode)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val application =
        applicationBuilder(userAnswers = Some(requiredAnswers.unsafeSet(SupplierBusinessNamePage(supplierOne), validName))).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameRoute)

        val view = application.injector.instanceOf[SupplierBusinessNameView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form.fill(validName), SupplierNumber(1), NormalMode)(
          request,
          messages(application)
        ).toString
      }
    }

    "must save the business name and redirect to the ALF journey when valid data is submitted" in {

      val (application, mockSessionRepository) = applicationWithMockRepository(requiredAnswers)

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameRoute).withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual journeyUrl

        val answers = savedAnswers(mockSessionRepository)
        answers.get(SupplierBusinessNamePage(supplierOne)) mustEqual Some(validName)
        answers.get(SupplierEuMemberStatesPage(supplierOne)) mustEqual Some(testEuCountries)
      }
    }

    "must save the supplier's business name and save the SupplierOrBusiness as Business when answer is submitted in CheckMode" in {

      val existingAnswers = emptyUserAnswers
        .unsafeSet(DraftIdPage, testDraftId)
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
      val (application, mockSessionRepository) = applicationWithMockRepository(existingAnswers)

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameChangeRoute).withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual journeyUrl

        val answers = savedAnswers(mockSessionRepository)
        answers.get(SupplierBusinessNamePage(supplierOne)) mustEqual Some(validName)
        answers.get(SupplierBusinessOrIndividualPage(supplierOne)) mustEqual Some(BusinessOrPrivateIndividual.Business)
        answers.get(SupplierEuMemberStatesPage(supplierOne)) mustEqual Some(testEuCountries)
      }
    }

    "must save the business name and redirect back to CYA, without going through ALF, when an address is already on file (CYA change-name edit)" in {

      val answersWithExistingAddress = requiredAnswers.unsafeSet(SupplierAddressPage(supplierOne), existingAddress)

      val (application, mockSessionRepository) = applicationWithMockRepository(answersWithExistingAddress)
      val mockAlfService                       = application.injector.instanceOf[AddressLookupService]

      running(application) {
        val request = FakeRequest(POST, supplierdetails.routes.SupplierBusinessNameController.onSubmit(testDraftId, supplierOne, CheckMode).url)
          .withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual supplierdetails.routes.SupplierDetailsCheckYourAnswersController
          .onPageLoad(testDraftId, supplierOne)
          .url

        savedAnswers(mockSessionRepository).get(SupplierBusinessNamePage(supplierOne)) mustEqual Some(validName)
        verify(mockAlfService, never()).initJourney(eqTo(testDraftId), any(), any(), any())(any())
      }
    }

    "must still redirect to the ALF journey in NormalMode even when an address is already on file (e.g. user navigates back and resubmits)" in {

      val answersWithExistingAddress = requiredAnswers.unsafeSet(SupplierAddressPage(supplierOne), existingAddress)

      val (application, mockSessionRepository) = applicationWithMockRepository(answersWithExistingAddress)

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameRoute).withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual journeyUrl

        savedAnswers(mockSessionRepository).get(SupplierBusinessNamePage(supplierOne)) mustEqual Some(validName)
      }
    }

    "must save the answer matching that of the supplier number in the URL" in {

      val supplierThree = SupplierNumber(3)

      val answersForThirdSupplier = requiredAnswers
        .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj(), "3" -> Json.obj()))
        .unsafeSet(SupplierBusinessOrIndividualPage(supplierThree), BusinessOrPrivateIndividual.Business)

      val (application, mockSessionRepository) = applicationWithMockRepository(answersForThirdSupplier, supplierThree)

      running(application) {
        val request = FakeRequest(POST, supplierdetails.routes.SupplierBusinessNameController.onSubmit(testDraftId, supplierThree, NormalMode).url)
          .withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value
        status(result) mustEqual SEE_OTHER

        val answers = savedAnswers(mockSessionRepository)

        answers.get(SupplierBusinessNamePage(supplierThree)) mustEqual Some(validName)
      }
    }

    "must return a Bad Request and errors when the business name is blank" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameRoute).withFormUrlEncodedBody(("value", ""))

        val view = application.injector.instanceOf[SupplierBusinessNameView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, form.bind(Map("value" -> "")), SupplierNumber(1), NormalMode)(
          request,
          messages(application)
        ).toString
      }
    }

    "must return a Bad Request and errors when the business name exceeds 160 characters" in {

      val tooLong = "a" * 161

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameRoute).withFormUrlEncodedBody(("value", tooLong))

        val view = application.injector.instanceOf[SupplierBusinessNameView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, form.bind(Map("value" -> tooLong)), SupplierNumber(1), NormalMode)(
          request,
          messages(application)
        ).toString
      }
    }

    "must return a Bad Request and errors when the business name contains invalid characters" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameRoute).withFormUrlEncodedBody(("value", "Acme#Ltd"))

        val view = application.injector.instanceOf[SupplierBusinessNameView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, form.bind(Map("value" -> "Acme#Ltd")), SupplierNumber(1), NormalMode)(
          request,
          messages(application)
        ).toString
      }
    }

    "must redirect to Unauthorised for a GET if no existing session data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if no existing session data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameRoute).withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if draftId is missing" in {

      val answersWithoutDraftId = emptyUserAnswers
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
        .unsafeSet(SupplierBusinessOrIndividualPage(supplierOne), BusinessOrPrivateIndividual.Business)

      val application = applicationBuilder(userAnswers = Some(answersWithoutDraftId)).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if draftId is missing" in {

      val answersWithoutDraftId = emptyUserAnswers
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
        .unsafeSet(SupplierBusinessOrIndividualPage(supplierOne), BusinessOrPrivateIndividual.Business)

      val application = applicationBuilder(userAnswers = Some(answersWithoutDraftId)).build()

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameRoute).withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if the vehicle was not brought from the EU" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers.unsafeSet(VehicleFromEuPage, false))).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if the supplier is a private individual" in {

      val answersForPrivateIndividual =
        requiredAnswers.unsafeSet(SupplierBusinessOrIndividualPage(supplierOne), BusinessOrPrivateIndividual.PrivateIndividual)

      val application = applicationBuilder(userAnswers = Some(answersForPrivateIndividual)).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if the supplier is a private individual" in {

      val answersForPrivateIndividual =
        requiredAnswers.unsafeSet(SupplierBusinessOrIndividualPage(supplierOne), BusinessOrPrivateIndividual.PrivateIndividual)

      val application = applicationBuilder(userAnswers = Some(answersForPrivateIndividual)).build()

      running(application) {
        val request = FakeRequest(POST, supplierBusinessNameRoute).withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if the supplier type has not been answered" in {

      val answersWithoutSupplierType = emptyUserAnswers
        .unsafeSet(DraftIdPage, testDraftId)
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))

      val application = applicationBuilder(userAnswers = Some(answersWithoutSupplierType)).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if the supplier number in the URL is not one of the user's suppliers" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request =
          FakeRequest(GET, supplierdetails.routes.SupplierBusinessNameController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode).url)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if the supplier number in the URL is not one of the user's suppliers" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request =
          FakeRequest(POST, supplierdetails.routes.SupplierBusinessNameController.onSubmit(testDraftId, SupplierNumber(2), NormalMode).url)
            .withFormUrlEncodedBody(("value", validName))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if the user has no suppliers" in {

      val answersWithoutSuppliers = emptyUserAnswers
        .unsafeSet(DraftIdPage, testDraftId)
        .unsafeSet(VehicleFromEuPage, true)

      val application = applicationBuilder(userAnswers = Some(answersWithoutSuppliers)).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must allow access when the user returns to change their answer" in {

      val application = applicationBuilder(userAnswers = Some(requiredAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, supplierBusinessNameChangeRoute)

        val result = route(application, request).value

        status(result) mustEqual OK
      }
    }
  }
}

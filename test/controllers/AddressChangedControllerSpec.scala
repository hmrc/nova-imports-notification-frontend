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

package controllers

import base.SpecBase
import connectors.{NovaImportsBackendConnector, UpdateSectionError}
import models.DraftNotification.SectionId
import models.draftsections.{NotifierAddress, PurchaserAddress}
import models.{Address, BusinessOrPrivateIndividual, CheckMode, Country, DraftId, NormalMode, PurchaserOrOnBehalf, SupplierNumber, UserAnswers}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{DraftIdPage, DraftVersionIdPage, SavedSectionsPage}
import pages.sections.initialquestions.NotifyingAsPurchaserPage
import pages.sections.notifieraddress.{AddressJourneyIdPage, AddressPage}
import pages.sections.purchaseraddress.{PurchaserAddressJourneyIdPage, PurchaserAddressPage}
import pages.sections.submission.CheckNotificationDetailsPage
import queries.AllSuppliersQuery
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.supplieraddress.{SupplierAddressJourneyIdPage, SupplierAddressPage}
import pages.sections.supplierdetails.SupplierBusinessOrIndividualPage
import play.api.Application
import play.api.inject.bind
import play.api.libs.json.{JsObject, Json}
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier
import views.html.AddressChangedView

import scala.concurrent.Future

class AddressChangedControllerSpec extends SpecBase with MockitoSugar {

  private lazy val onPageLoadRoute: String      = routes.AddressChangedController.onPageLoad(testDraftId).url
  private lazy val onSubmitRoute: String        = routes.AddressChangedController.onSubmit(testDraftId).url
  private lazy val onChangeAddressRoute: String = routes.AddressChangedController.onChangeAddress(testDraftId).url

  private val draftId = testDraftId
  private val address = Address(
    lines = Seq("12 High Street", "Reading"),
    postcode = Some("RE12 9GC"),
    country = Country("GB", "United Kingdom")
  )

  private val answersWithAddressAndDraft: UserAnswers =
    emptyUserAnswers
      .set(AddressPage, address)
      .success
      .value
      .set(DraftIdPage, draftId)
      .success
      .value
      .set(DraftVersionIdPage, 0L)
      .success
      .value

  private def stubBackendConnector(result: Either[UpdateSectionError, Long] = Right(0L)): NovaImportsBackendConnector = {
    val m = mock[NovaImportsBackendConnector]
    when(m.updateDraftSection(any, any, any)(any)).thenReturn(Future.successful(result))
    m
  }

  private def stubSessionRepository(): SessionRepository = {
    val m = mock[SessionRepository]
    when(m.setPage(any(), any(), any())(any())).thenReturn(Future.successful(answersWithAddressAndDraft))
    when(m.set(any())).thenReturn(Future.successful(true))
    m
  }

  private def applicationWith(
    userAnswers: Option[UserAnswers] = Some(answersWithAddressAndDraft),
    backendConnector: NovaImportsBackendConnector = stubBackendConnector(),
    sessionRepository: SessionRepository = stubSessionRepository()
  ): Application =
    applicationBuilder(userAnswers)
      .overrides(
        bind[NovaImportsBackendConnector].toInstance(backendConnector),
        bind[SessionRepository].toInstance(sessionRepository)
      )
      .build()

  "AddressChanged Controller" - {

    "must return OK and the correct view for a GET" in {
      val application = applicationWith()

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[AddressChangedView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          address,
          "addressChanged",
          routes.AddressChangedController.onChangeAddress(testDraftId),
          routes.AddressChangedController.onSubmit(testDraftId)
        )(request, messages(application)).toString
      }
    }

    "must redirect to Unauthorised for a GET if no session data is found" in {
      val application = applicationWith(userAnswers = None)

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must save the stored address and redirect to the next section on submit" in {
      val backendConnector = stubBackendConnector()
      val application      = applicationWith(backendConnector = backendConnector)

      running(application) {
        val request = FakeRequest(POST, onSubmitRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url

        val body = ArgumentCaptor.forClass(classOf[JsObject])
        verify(backendConnector).updateDraftSection(eqTo(draftId), eqTo("notifier-address"), body.capture())(any[HeaderCarrier])
        body.getValue mustBe Json.toJson(NotifierAddress.fromAddress(address)).as[JsObject] + ("versionId", Json.toJson(0L))
      }
    }

    "must mark your address as saved once it has been saved" in {
      val sessionRepository = stubSessionRepository()
      val application       = applicationWith(sessionRepository = sessionRepository)

      running(application) {
        route(application, FakeRequest(POST, onSubmitRoute)).value.futureValue

        val answers = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).setPage(answers.capture(), eqTo(DraftVersionIdPage), any())(any())
        answers.getValue.get(SavedSectionsPage) mustBe Some(Set(SectionId.NotifierAddress))
      }
    }

    "must redirect to NS1.0 on AYA3.0 submit when NS1.0 edit mode is on" in {
      val application = applicationWith(userAnswers = Some(answersWithAddressAndDraft.unsafeSet(CheckNotificationDetailsPage, true)))

      running(application) {
        val result = route(application, FakeRequest(POST, onSubmitRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId).url
      }
    }

    "must redirect to Journey Recovery on submit when saving fails" in {
      val backendConnector = stubBackendConnector(Left(UpdateSectionError.UpstreamError(503, "downstream")))
      val application      = applicationWith(backendConnector = backendConnector)

      running(application) {
        val request = FakeRequest(POST, onSubmitRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery on submit when DraftId is missing" in {
      val answersWithoutDraft = emptyUserAnswers.set(AddressPage, address).success.value
      val backendConnector    = stubBackendConnector()
      val application         = applicationWith(userAnswers = Some(answersWithoutDraft), backendConnector = backendConnector)

      running(application) {
        val request = FakeRequest(POST, onSubmitRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url

        verify(backendConnector, org.mockito.Mockito.never).updateDraftSection(any, any, any)(any)
      }
    }

    "must clear the stored address and journey id from the session on change address" in {
      val answersWithJourneyId = answersWithAddressAndDraft
        .set(AddressJourneyIdPage, "journey-123")
        .success
        .value

      val sessionRepository = stubSessionRepository()
      val application       = applicationWith(userAnswers = Some(answersWithJourneyId), sessionRepository = sessionRepository)

      running(application) {
        val request = FakeRequest(GET, onChangeAddressRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual notifieraddress.routes.IsYourAddressInTheUkController.onPageLoad(testDraftId, NormalMode).url

        val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(captor.capture())
        captor.getValue.get(AddressPage) mustBe None
        captor.getValue.get(AddressJourneyIdPage) mustBe None
      }
    }

    "must redirect to Unauthorised on change address if no session data is found" in {
      val application = applicationWith(userAnswers = None)

      running(application) {
        val request = FakeRequest(GET, onChangeAddressRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }

  "AddressChanged Controller with Supplier" - {

    val supplierNumber = SupplierNumber(1)

    lazy val supplierPageLoadRoute      = routes.AddressChangedController.supplierOnPageLoad(testDraftId, supplierNumber).url
    lazy val supplierSubmitRoute        = routes.AddressChangedController.supplierOnSubmit(testDraftId, supplierNumber).url
    lazy val supplierChangeAddressRoute = routes.AddressChangedController.supplierOnChangeAddress(testDraftId, supplierNumber).url

    val supplierAnswers: UserAnswers =
      emptyUserAnswers
        .set(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
        .success
        .value
        .set(SupplierAddressPage(supplierNumber), address)
        .success
        .value
        .set(VehicleFromEuPage, true)
        .success
        .value
        .set(SupplierBusinessOrIndividualPage(supplierNumber), BusinessOrPrivateIndividual.Business)
        .success
        .value
        .set(DraftIdPage, draftId)
        .success
        .value
        .set(DraftVersionIdPage, 0L)
        .success
        .value

    "must render the supplier copy and post to the supplier routes" in {
      val application = applicationWith(userAnswers = Some(supplierAnswers))

      running(application) {
        val request = FakeRequest(GET, supplierPageLoadRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[AddressChangedView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          address,
          "supplierAddressChanged",
          routes.AddressChangedController.supplierOnChangeAddress(testDraftId, supplierNumber),
          routes.AddressChangedController.supplierOnSubmit(testDraftId, supplierNumber)
        )(request, messages(application)).toString
      }
    }

    "must Not save supplier's draft section on submit" in {
      val backendConnector = stubBackendConnector()
      val application      = applicationWith(userAnswers = Some(supplierAnswers), backendConnector = backendConnector)

      running(application) {
        val result = route(application, FakeRequest(POST, supplierSubmitRoute)).value

        status(result) mustEqual SEE_OTHER

        val body = ArgumentCaptor.forClass(classOf[JsObject])
        verify(backendConnector, never()).updateDraftSection(eqTo(draftId), eqTo("supplier/1/details"), body.capture())(any[HeaderCarrier])
      }
    }

    "must redirect to AVD-S8.0 is the supplier VAT registered after saving the supplier address" in {
      val application = applicationWith(userAnswers = Some(supplierAnswers), backendConnector = stubBackendConnector())

      running(application) {
        val result = route(application, FakeRequest(POST, supplierSubmitRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual supplierdetails.routes.IsSupplierVatRegisteredController
          .onPageLoad(testDraftId, supplierNumber, NormalMode)
          .url
      }
    }

    "must clear only the supplier address on change address" in {
      val sessionRepository = stubSessionRepository()
      val application       = applicationWith(userAnswers = Some(supplierAnswers), sessionRepository = sessionRepository)

      running(application) {
        val result = route(application, FakeRequest(GET, supplierChangeAddressRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual supplierdetails.routes.SupplierBusinessNameController
          .onPageLoad(testDraftId, supplierNumber, CheckMode)
          .url

        val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(captor.capture())
        captor.getValue.get(SupplierAddressPage(supplierNumber)) mustBe None
        captor.getValue.get(SupplierAddressJourneyIdPage(supplierNumber)) mustBe None
      }
    }

    "must redirect to Unauthorised when the supplier number is not one held in session" in {
      val application = applicationWith(userAnswers = Some(supplierAnswers))

      running(application) {
        val route9 = routes.AddressChangedController.supplierOnPageLoad(testDraftId, SupplierNumber(9)).url
        val result = route(application, FakeRequest(GET, route9)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when no supplier address has been stored" in {
      val answers     = supplierAnswers.remove(SupplierAddressPage(supplierNumber)).success.value
      val application = applicationWith(userAnswers = Some(answers))

      running(application) {
        val result = route(application, FakeRequest(GET, supplierPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }

  "AddressChanged Controller with Purchaser" - {

    lazy val purchaserPageLoadRoute      = routes.AddressChangedController.purchaserOnPageLoad(testDraftId).url
    lazy val purchaserSubmitRoute        = routes.AddressChangedController.purchaserOnSubmit(testDraftId).url
    lazy val purchaserChangeAddressRoute = routes.AddressChangedController.purchaserOnChangeAddress(testDraftId).url

    val purchaserAnswers: UserAnswers =
      emptyUserAnswers
        .set(PurchaserAddressPage, address)
        .success
        .value
        .set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
        .success
        .value
        .set(DraftIdPage, draftId)
        .success
        .value
        .set(DraftVersionIdPage, 0L)
        .success
        .value

    "must render the purchaser copy and post to the purchaser routes" in {
      val application = applicationWith(userAnswers = Some(purchaserAnswers))

      running(application) {
        val request = FakeRequest(GET, purchaserPageLoadRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[AddressChangedView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          address,
          "purchaserAddressChanged",
          routes.AddressChangedController.purchaserOnChangeAddress(testDraftId),
          routes.AddressChangedController.purchaserOnSubmit(testDraftId)
        )(request, messages(application)).toString
      }
    }

    "must save to the purchaser-address draft section on submit" in {
      val backendConnector = stubBackendConnector()
      val application      = applicationWith(userAnswers = Some(purchaserAnswers), backendConnector = backendConnector)

      running(application) {
        val result = route(application, FakeRequest(POST, purchaserSubmitRoute)).value

        status(result) mustEqual SEE_OTHER

        val body = ArgumentCaptor.forClass(classOf[JsObject])
        verify(backendConnector).updateDraftSection(eqTo(draftId), eqTo("purchaser-address"), body.capture())(any[HeaderCarrier])
        body.getValue mustBe Json.toJson(PurchaserAddress.fromAddress(address)).as[JsObject] + ("versionId", Json.toJson(0L))
      }
    }

    "must redirect to NS1.0 on APA3.0 submit when NS1.0 edit mode is on" in {
      val application = applicationWith(userAnswers = Some(purchaserAnswers.unsafeSet(CheckNotificationDetailsPage, true)))

      running(application) {
        val result = route(application, FakeRequest(POST, purchaserSubmitRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId).url
      }
    }

    "must clear only the purchaser address on change address" in {
      val sessionRepository = stubSessionRepository()
      val application       = applicationWith(userAnswers = Some(purchaserAnswers), sessionRepository = sessionRepository)

      running(application) {
        val result = route(application, FakeRequest(GET, purchaserChangeAddressRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual purchaseraddress.routes.IsPurchaserAddressInTheUkController.onPageLoad(testDraftId, NormalMode).url

        val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(captor.capture())
        captor.getValue.get(PurchaserAddressPage) mustBe None
        captor.getValue.get(PurchaserAddressJourneyIdPage) mustBe None
      }
    }

    "must redirect to Unauthorised when a non-agent has not answered on behalf of the purchaser" in {
      val answers     = purchaserAnswers.remove(NotifyingAsPurchaserPage).success.value
      val application = applicationWith(userAnswers = Some(answers))

      running(application) {
        val result = route(application, FakeRequest(GET, purchaserPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when no purchaser address has been stored" in {
      val answers     = purchaserAnswers.remove(PurchaserAddressPage).success.value
      val application = applicationWith(userAnswers = Some(answers))

      running(application) {
        val result = route(application, FakeRequest(GET, purchaserPageLoadRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }
}

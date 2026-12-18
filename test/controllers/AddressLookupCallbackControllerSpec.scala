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
import connectors.{AddressLookupConnector, AddressLookupError, NovaImportsBackendConnector, UpdateSectionError}
import models.DraftNotification.SectionId
import models.draftsections.{NotifierAddress, PurchaserAddress}
import models.{Address, BusinessOrPrivateIndividual, Country, DraftId, PurchaserOrOnBehalf, SupplierNumber, UserAnswers}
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
import services.AddressSanitiser
import uk.gov.hmrc.http.HeaderCarrier

import java.util.UUID
import scala.concurrent.Future

class AddressLookupCallbackControllerSpec extends SpecBase with MockitoSugar {

  private val journeyId         = "abc-123"
  private val draftId           = testDraftId
  private lazy val callbackOk   = routes.AddressLookupCallbackController.callback(testDraftId, Some(journeyId)).url
  private lazy val callbackNoId = routes.AddressLookupCallbackController.callback(testDraftId, None).url

  private val cleanAddress = Address(
    lines = Seq("12 High Street", "Reading"),
    postcode = Some("RE12 9GC"),
    country = Country("GB", "United Kingdom")
  )

  private val dirtyAddress = cleanAddress.copy(lines = Seq("12 High Street £", "Reading"))

  private val answersWithDraftId: UserAnswers =
    emptyUserAnswers
      .set(DraftIdPage, draftId)
      .success
      .value
      .set(AddressJourneyIdPage, UUID.randomUUID().toString)
      .success
      .value

  private def stubAlfConnector(result: Either[AddressLookupError, Address]): AddressLookupConnector = {
    val m = mock[AddressLookupConnector]
    when(m.confirmedAddress(any[String])(any[HeaderCarrier])).thenReturn(Future.successful(result))
    m
  }

  private def stubBackendConnector(result: Either[UpdateSectionError, Long] = Right(0L)): NovaImportsBackendConnector = {
    val m = mock[NovaImportsBackendConnector]
    when(m.updateDraftSection(any, any, any)(any)).thenReturn(Future.successful(result))
    m
  }

  private def stubSessionRepository(userAnswers: UserAnswers = answersWithDraftId): SessionRepository = {
    val m = mock[SessionRepository]
    when(m.set(any())).thenReturn(Future.successful(true))
    when(m.setPage(any(), any(), any())(any())).thenReturn(Future.successful(userAnswers))
    m
  }

  private def applicationWith(
    userAnswers: Option[UserAnswers] = Some(answersWithDraftId),
    alfConnector: AddressLookupConnector = stubAlfConnector(Right(cleanAddress)),
    backendConnector: NovaImportsBackendConnector = stubBackendConnector(),
    sessionRepository: SessionRepository = stubSessionRepository()
  ): Application =
    applicationBuilder(userAnswers)
      .overrides(
        bind[AddressLookupConnector].toInstance(alfConnector),
        bind[NovaImportsBackendConnector].toInstance(backendConnector),
        bind[SessionRepository].toInstance(sessionRepository)
      )
      .build()

  "AddressLookupCallbackController.callback" - {

    "must redirect to JourneyRecovery when id query parameter is missing" in {
      val app = applicationWith()
      running(app) {
        val result = route(app, FakeRequest(GET, callbackNoId)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must save the address and redirect to the next section when no sanitising is needed" in {
      val backendConnector  = stubBackendConnector()
      val sessionRepository = stubSessionRepository()
      val app               = applicationWith(backendConnector = backendConnector, sessionRepository = sessionRepository)

      running(app) {
        val result = route(app, FakeRequest(GET, callbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url

        val answers = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(answers.capture())
        answers.getValue.get(AddressPage) mustBe Some(cleanAddress)

        val body = ArgumentCaptor.forClass(classOf[JsObject])
        verify(backendConnector).updateDraftSection(eqTo(draftId), eqTo("notifier-address"), body.capture())(any[HeaderCarrier])
        body.getValue mustBe Json.toJson(NotifierAddress.fromAddress(cleanAddress)).as[JsObject] + ("versionId", Json.toJson(0L))
      }
    }

    "must redirect to NS1.0 on the AYA1.0 address lookup return when NS1.0 edit mode is on" in {
      val app = applicationWith(userAnswers = Some(answersWithDraftId.unsafeSet(CheckNotificationDetailsPage, true)))

      running(app) {
        val result = route(app, FakeRequest(GET, callbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId).url
      }
    }

    "must save the sanitised address and redirect to AddressChanged when sanitiser altered the address" in {
      val backendConnector  = stubBackendConnector()
      val sessionRepository = stubSessionRepository()
      val app               = applicationWith(
        alfConnector = stubAlfConnector(Right(dirtyAddress)),
        backendConnector = backendConnector,
        sessionRepository = sessionRepository
      )

      running(app) {
        val result = route(app, FakeRequest(GET, callbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.AddressChangedController.onPageLoad(testDraftId).url

        val answers = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(answers.capture())
        answers.getValue.get(AddressPage) mustBe Some(AddressSanitiser.sanitise(dirtyAddress))

        verify(backendConnector, org.mockito.Mockito.never).updateDraftSection(any, any, any)(any)
      }
    }

    "must redirect to JourneyRecovery (and NOT touch the session) when the sanitiser empties a mandatory line" in {
      val junkAddress       = cleanAddress.copy(lines = Seq("@", "###"))
      val backendConnector  = stubBackendConnector()
      val sessionRepository = stubSessionRepository()
      val app               = applicationWith(
        alfConnector = stubAlfConnector(Right(junkAddress)),
        backendConnector = backendConnector,
        sessionRepository = sessionRepository
      )

      running(app) {
        val result = route(app, FakeRequest(GET, callbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url

        verify(sessionRepository, org.mockito.Mockito.never).set(any())
        verify(backendConnector, org.mockito.Mockito.never).updateDraftSection(any, any, any)(any)
      }
    }

    "must redirect to JourneyRecovery when the ALF connector returns an error" in {
      val app = applicationWith(alfConnector = stubAlfConnector(Left(AddressLookupError.UpstreamError(500, "boom"))))

      running(app) {
        val result = route(app, FakeRequest(GET, callbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to JourneyRecovery when saving the section fails" in {
      val app = applicationWith(backendConnector = stubBackendConnector(Left(UpdateSectionError.UpstreamError(503, "downstream"))))

      running(app) {
        val result = route(app, FakeRequest(GET, callbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to JourneyRecovery when DraftId is missing" in {
      val app = applicationWith(
        userAnswers = Some(emptyUserAnswers),
        sessionRepository = stubSessionRepository(emptyUserAnswers)
      )

      running(app) {
        val result = route(app, FakeRequest(GET, callbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if no user answers are present" in {
      val app = applicationWith(userAnswers = None)

      running(app) {
        val result = route(app, FakeRequest(GET, callbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }

  "AddressLookupCallbackController, returning from a supplier journey" - {

    val supplierNumber = SupplierNumber(1)

    lazy val supplierCallbackOk = routes.AddressLookupCallbackController.supplierCallback(testDraftId, supplierNumber, Some(journeyId)).url

    val supplierAnswers: UserAnswers =
      emptyUserAnswers
        .set(DraftIdPage, draftId)
        .success
        .value
        .set(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
        .success
        .value
        .set(VehicleFromEuPage, true)
        .success
        .value
        .set(SupplierBusinessOrIndividualPage(supplierNumber), BusinessOrPrivateIndividual.Business)
        .success
        .value

    "must store the address against the supplier, not the notifier" in {
      val sessionRepository = stubSessionRepository(supplierAnswers)
      val app               = applicationWith(userAnswers = Some(supplierAnswers), sessionRepository = sessionRepository)

      running(app) {
        val result = route(app, FakeRequest(GET, supplierCallbackOk)).value

        status(result) mustEqual SEE_OTHER

        val answers = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(answers.capture())
        answers.getValue.get(SupplierAddressPage(supplierNumber)) mustBe Some(cleanAddress)
        answers.getValue.get(AddressPage) mustBe None
      }
    }

    "must Not save to the supplier's draft section" in {
      val backendConnector = stubBackendConnector()
      val app              = applicationWith(
        userAnswers = Some(supplierAnswers),
        backendConnector = backendConnector,
        sessionRepository = stubSessionRepository(supplierAnswers)
      )

      running(app) {
        route(app, FakeRequest(GET, supplierCallbackOk)).value.futureValue

        val body = ArgumentCaptor.forClass(classOf[JsObject])
        verify(backendConnector, never()).updateDraftSection(eqTo(draftId), eqTo("supplier/1/details"), body.capture())(any[HeaderCarrier])
      }
    }

    "must route a truncated supplier address to the supplier address-changed page, not the notifier's" in {
      val app = applicationWith(
        userAnswers = Some(supplierAnswers),
        alfConnector = stubAlfConnector(Right(dirtyAddress)),
        sessionRepository = stubSessionRepository(supplierAnswers)
      )

      running(app) {
        val result = route(app, FakeRequest(GET, supplierCallbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.AddressChangedController.supplierOnPageLoad(testDraftId, supplierNumber).url
      }
    }

    "must store the ALF journey id against the supplier section" in {
      val sessionRepository = stubSessionRepository(supplierAnswers)
      val app               = applicationWith(userAnswers = Some(supplierAnswers), sessionRepository = sessionRepository)

      running(app) {
        route(app, FakeRequest(GET, supplierCallbackOk)).value.futureValue

        verify(sessionRepository).setPage(any(), eqTo(SupplierAddressJourneyIdPage(supplierNumber)), eqTo(journeyId))(any())
      }
    }

    "must redirect to Unauthorised when the supplier number is not one held in session" in {
      val app = applicationWith(userAnswers = Some(supplierAnswers), sessionRepository = stubSessionRepository(supplierAnswers))

      running(app) {
        val route9 = routes.AddressLookupCallbackController.supplierCallback(testDraftId, SupplierNumber(9), Some(journeyId)).url
        val result = route(app, FakeRequest(GET, route9)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when the supplier business-or-individual question is unanswered" in {
      val answers = supplierAnswers.remove(SupplierBusinessOrIndividualPage(supplierNumber)).success.value
      val app     = applicationWith(userAnswers = Some(answers), sessionRepository = stubSessionRepository(answers))

      running(app) {
        val result = route(app, FakeRequest(GET, supplierCallbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }

  "AddressLookupCallbackController, returning from a purchaser journey" - {

    lazy val purchaserCallbackOk = routes.AddressLookupCallbackController.purchaserCallback(testDraftId, Some(journeyId)).url

    val purchaserAnswers: UserAnswers =
      emptyUserAnswers
        .set(DraftIdPage, draftId)
        .success
        .value
        .set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
        .success
        .value

    "must store the address against the purchaser, not the notifier" in {
      val sessionRepository = stubSessionRepository(purchaserAnswers)
      val app               = applicationWith(userAnswers = Some(purchaserAnswers), sessionRepository = sessionRepository)

      running(app) {
        val result = route(app, FakeRequest(GET, purchaserCallbackOk)).value

        status(result) mustEqual SEE_OTHER

        val answers = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(answers.capture())
        answers.getValue.get(PurchaserAddressPage) mustBe Some(cleanAddress)
        answers.getValue.get(AddressPage) mustBe None
      }
    }

    "must save to the purchaser-address draft section, not notifier-address" in {
      val backendConnector = stubBackendConnector()
      val app              = applicationWith(
        userAnswers = Some(purchaserAnswers),
        backendConnector = backendConnector,
        sessionRepository = stubSessionRepository(purchaserAnswers)
      )

      running(app) {
        route(app, FakeRequest(GET, purchaserCallbackOk)).value.futureValue

        val body = ArgumentCaptor.forClass(classOf[JsObject])
        verify(backendConnector).updateDraftSection(eqTo(draftId), eqTo("purchaser-address"), body.capture())(any[HeaderCarrier])
        body.getValue mustBe Json.toJson(PurchaserAddress.fromAddress(cleanAddress)).as[JsObject] + ("versionId", Json.toJson(0L))
      }
    }

    "must mark the purchaser address as saved once it has been saved" in {
      val sessionRepository = stubSessionRepository(purchaserAnswers)
      val app               = applicationWith(userAnswers = Some(purchaserAnswers), sessionRepository = sessionRepository)

      running(app) {
        route(app, FakeRequest(GET, purchaserCallbackOk)).value.futureValue

        val answers = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).setPage(answers.capture(), eqTo(DraftVersionIdPage), any())(any())
        answers.getValue.get(SavedSectionsPage) mustBe Some(Set(SectionId.PurchaserAddress))
      }
    }

    "must not keep the purchaser address marked as saved when a new address is truncated and not saved yet" in {
      val answers           = purchaserAnswers.unsafeSet(SavedSectionsPage, Set(SectionId.PurchaserAddress))
      val sessionRepository = stubSessionRepository(answers)
      val app               = applicationWith(
        userAnswers = Some(answers),
        alfConnector = stubAlfConnector(Right(dirtyAddress)),
        sessionRepository = sessionRepository
      )

      running(app) {
        route(app, FakeRequest(GET, purchaserCallbackOk)).value.futureValue

        val stored = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(stored.capture())
        stored.getValue.get(SavedSectionsPage) mustBe Some(Set.empty)
      }
    }

    "must not keep the purchaser address marked as saved when saving a new address fails" in {
      val answers           = purchaserAnswers.unsafeSet(SavedSectionsPage, Set(SectionId.PurchaserAddress))
      val sessionRepository = stubSessionRepository(answers)
      val app               = applicationWith(
        userAnswers = Some(answers),
        backendConnector = stubBackendConnector(Left(UpdateSectionError.UpstreamError(503, "downstream"))),
        sessionRepository = sessionRepository
      )

      running(app) {
        route(app, FakeRequest(GET, purchaserCallbackOk)).value.futureValue

        val stored = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(sessionRepository).set(stored.capture())
        stored.getValue.get(SavedSectionsPage) mustBe Some(Set.empty)
        verify(sessionRepository, org.mockito.Mockito.never).setPage(any(), eqTo(DraftVersionIdPage), any())(any())
      }
    }

    "must route a truncated purchaser address to the purchaser address-changed page, not the notifier's" in {
      val app = applicationWith(
        userAnswers = Some(purchaserAnswers),
        alfConnector = stubAlfConnector(Right(dirtyAddress)),
        sessionRepository = stubSessionRepository(purchaserAnswers)
      )

      running(app) {
        val result = route(app, FakeRequest(GET, purchaserCallbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.AddressChangedController.purchaserOnPageLoad(testDraftId).url
      }
    }

    "must redirect to NS1.0 on the APA1.0 address lookup return when NS1.0 edit mode is on" in {
      val answers = purchaserAnswers.unsafeSet(CheckNotificationDetailsPage, true)
      val app     = applicationWith(userAnswers = Some(answers), sessionRepository = stubSessionRepository(answers))

      running(app) {
        val result = route(app, FakeRequest(GET, purchaserCallbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId).url
      }
    }

    "must store the ALF journey id against the purchaser section" in {
      val sessionRepository = stubSessionRepository(purchaserAnswers)
      val app               = applicationWith(userAnswers = Some(purchaserAnswers), sessionRepository = sessionRepository)

      running(app) {
        route(app, FakeRequest(GET, purchaserCallbackOk)).value.futureValue

        verify(sessionRepository).setPage(any(), eqTo(PurchaserAddressJourneyIdPage), eqTo(journeyId))(any())
      }
    }

    "must redirect to Unauthorised when the guard fails because no draft has been created" in {
      val app = applicationWith(
        userAnswers = Some(emptyUserAnswers),
        sessionRepository = stubSessionRepository(emptyUserAnswers)
      )

      running(app) {
        val result = route(app, FakeRequest(GET, purchaserCallbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when a non-agent has not answered on behalf of the purchaser" in {
      val answers = purchaserAnswers.remove(NotifyingAsPurchaserPage).success.value
      val app     = applicationWith(userAnswers = Some(answers), sessionRepository = stubSessionRepository(answers))

      running(app) {
        val result = route(app, FakeRequest(GET, purchaserCallbackOk)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }
}

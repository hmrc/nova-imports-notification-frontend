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

package controllers.notifieraddress

import base.SpecBase
import com.google.inject.name.Names
import connectors.AddressLookupError
import controllers.actions.*
import controllers.{notifieraddress, routes}
import forms.IsYourAddressInTheUkFormProvider
import models.{AddressJourney, DraftId, NormalMode, UserAnswers}
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{DraftIdPage, NotificationTaskListPage}
import pages.sections.initialquestions.VehicleBusinessUsePage
import pages.sections.notifieraddress.IsYourAddressInTheUkPage
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import services.AddressLookupService
import uk.gov.hmrc.http.HeaderCarrier
import views.html.IsYourAddressInTheUkView

import scala.concurrent.Future

class IsYourAddressInTheUkControllerSpec extends SpecBase with MockitoSugar {

  val formProvider = new IsYourAddressInTheUkFormProvider()
  val form         = formProvider()

  lazy val isYourAddressInTheUkRoute       = notifieraddress.routes.IsYourAddressInTheUkController.onPageLoad(testDraftId, NormalMode).url
  lazy val isYourAddressInTheUkSubmitRoute = notifieraddress.routes.IsYourAddressInTheUkController.onSubmit(testDraftId, NormalMode).url

  private val piAnswersSatisfyingGuard: UserAnswers =
    emptyUserAnswers.set(DraftIdPage, testDraftId).success.value

  private val vatAnswersSatisfyingGuard: UserAnswers =
    piAnswersSatisfyingGuard
      .set(NotificationTaskListPage, true)
      .success
      .value
      .set(VehicleBusinessUsePage, false)
      .success
      .value

  private val answersSatisfyingGuard: UserAnswers = piAnswersSatisfyingGuard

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

  private def agentApplicationBuilder(userAnswers: Option[UserAnswers]): GuiceApplicationBuilder =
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

  "IsYourAddressInTheUkController" - {

    "must return OK and the correct view for a GET when guard passes" in {

      val application = applicationBuilder(userAnswers = Some(answersSatisfyingGuard)).build()

      running(application) {
        val request = FakeRequest(GET, isYourAddressInTheUkRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[IsYourAddressInTheUkView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, NormalMode)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val userAnswers = answersSatisfyingGuard.set(IsYourAddressInTheUkPage, true).success.value
      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, isYourAddressInTheUkRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[IsYourAddressInTheUkView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form.fill(true), NormalMode)(request, messages(application)).toString
      }
    }

    "must redirect to the ALF journey URL on successful submission (Yes -> UK journey)" in {

      val journeyUrl            = "http://localhost:9028/lookup-address/abc123/lookup"
      val mockSessionRepository = mock[SessionRepository]
      val mockAlfService        = mock[AddressLookupService]
      when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))
      when(mockAlfService.initJourney(eqTo(testDraftId), eqTo(AddressJourney.Notifier), eqTo(true), any[Seq[String]])(any[HeaderCarrier]))
        .thenReturn(Future.successful(Right(journeyUrl)))

      val application = applicationBuilder(userAnswers = Some(answersSatisfyingGuard))
        .overrides(
          bind[SessionRepository].toInstance(mockSessionRepository),
          bind[AddressLookupService].toInstance(mockAlfService)
        )
        .build()

      running(application) {
        val request = FakeRequest(POST, isYourAddressInTheUkSubmitRoute).withFormUrlEncodedBody("value" -> "true")
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual journeyUrl
        verify(mockAlfService).initJourney(eqTo(testDraftId), eqTo(AddressJourney.Notifier), eqTo(true), any[Seq[String]])(any[HeaderCarrier])
      }
    }

    "must redirect to the ALF journey URL on successful submission (No -> non-UK journey)" in {

      val journeyUrl            = "http://localhost:9028/lookup-address/xyz789/international/edit"
      val mockSessionRepository = mock[SessionRepository]
      val mockAlfService        = mock[AddressLookupService]
      when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))
      when(mockAlfService.initJourney(eqTo(testDraftId), eqTo(AddressJourney.Notifier), eqTo(false), any[Seq[String]])(any[HeaderCarrier]))
        .thenReturn(Future.successful(Right(journeyUrl)))

      val application = applicationBuilder(userAnswers = Some(answersSatisfyingGuard))
        .overrides(
          bind[SessionRepository].toInstance(mockSessionRepository),
          bind[AddressLookupService].toInstance(mockAlfService)
        )
        .build()

      running(application) {
        val request = FakeRequest(POST, isYourAddressInTheUkSubmitRoute).withFormUrlEncodedBody("value" -> "false")
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual journeyUrl
        verify(mockAlfService).initJourney(eqTo(testDraftId), eqTo(AddressJourney.Notifier), eqTo(false), any[Seq[String]])(any[HeaderCarrier])
      }
    }

    "must redirect to Journey Recovery when ALF init fails" in {

      val mockSessionRepository = mock[SessionRepository]
      val mockAlfService        = mock[AddressLookupService]
      when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))
      when(mockAlfService.initJourney(any[DraftId], any[AddressJourney], any[Boolean], any[Seq[String]])(any[HeaderCarrier]))
        .thenReturn(Future.successful(Left(AddressLookupError.UpstreamError(500, "boom"))))

      val application = applicationBuilder(userAnswers = Some(answersSatisfyingGuard))
        .overrides(
          bind[SessionRepository].toInstance(mockSessionRepository),
          bind[AddressLookupService].toInstance(mockAlfService)
        )
        .build()

      running(application) {
        val request = FakeRequest(POST, isYourAddressInTheUkSubmitRoute).withFormUrlEncodedBody("value" -> "true")
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val application = applicationBuilder(userAnswers = Some(answersSatisfyingGuard)).build()

      running(application) {
        val request   = FakeRequest(POST, isYourAddressInTheUkSubmitRoute).withFormUrlEncodedBody("value" -> "")
        val boundForm = form.bind(Map("value" -> ""))
        val view      = application.injector.instanceOf[IsYourAddressInTheUkView]
        val result    = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, boundForm, NormalMode)(request, messages(application)).toString
      }
    }

    "must redirect to Unauthorised for a VAT trader when NotificationTaskListPage is not set (bypassed NTL)" in {

      val answersWithoutNtl = piAnswersSatisfyingGuard.set(VehicleBusinessUsePage, false).success.value
      val application       = vatTraderApplicationBuilder(Some(answersWithoutNtl)).build()

      running(application) {
        val request = FakeRequest(GET, isYourAddressInTheUkRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a VAT trader when VehicleBusinessUsePage = true (address section hidden when OQ1.0 = Yes)" in {

      val answersBusinessUse =
        piAnswersSatisfyingGuard
          .set(NotificationTaskListPage, true)
          .success
          .value
          .set(VehicleBusinessUsePage, true)
          .success
          .value
      val application = vatTraderApplicationBuilder(Some(answersBusinessUse)).build()

      running(application) {
        val request = FakeRequest(GET, isYourAddressInTheUkRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, isYourAddressInTheUkRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(POST, isYourAddressInTheUkSubmitRoute).withFormUrlEncodedBody("value" -> "true")
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must return OK for a VAT trader who reached this from NTL with OQ1.0 = No" in {

      val application = vatTraderApplicationBuilder(Some(vatAnswersSatisfyingGuard)).build()

      running(application) {
        val request = FakeRequest(GET, isYourAddressInTheUkRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must redirect to Unauthorised for an agent (agents have no address section)" in {

      val application = agentApplicationBuilder(Some(piAnswersSatisfyingGuard)).build()

      running(application) {
        val request = FakeRequest(GET, isYourAddressInTheUkRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a private individual when no draft has been created" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, isYourAddressInTheUkRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }
}

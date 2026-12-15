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

package controllers.initialquestions

import base.SpecBase
import com.google.inject.name.Names
import config.FrontendAppConfig
import controllers.actions.*
import controllers.{initialquestions, routes}
import forms.VehicleFromEuFormProvider
import models.{NormalMode, UserAnswers}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.introduction.NotDeregisteredPage
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.Call
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import views.html.VehicleFromEuView

import scala.concurrent.Future

class VehicleFromEuControllerSpec extends SpecBase with MockitoSugar {

  def onwardRoute = Call("GET", "/foo")

  val formProvider = new VehicleFromEuFormProvider()
  val form         = formProvider()

  lazy val vehicleFromEuRoute = initialquestions.routes.VehicleFromEuController.onPageLoad(testDraftId, NormalMode).url

  private def applicationWithStandardIdentifier(
    standardIdentifier: Class[? <: IdentifierAction],
    answers: UserAnswers = emptyUserAnswers
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(standardIdentifier),
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(Some(answers)))
      )
      .build()

  "VehicleFromEu Controller" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, vehicleFromEuRoute)

        val result = route(application, request).value

        val view      = application.injector.instanceOf[VehicleFromEuView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          testDraftId,
          form,
          NormalMode,
          appConfig.importingVehiclesIntoTheUKUrl,
          appConfig.euCountriesUrl,
          true
        )(
          request,
          messages(application)
        ).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val userAnswers = UserAnswers(userAnswersId).set(VehicleFromEuPage, true).success.value

      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, vehicleFromEuRoute)

        val view      = application.injector.instanceOf[VehicleFromEuView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          testDraftId,
          form.fill(true),
          NormalMode,
          appConfig.importingVehiclesIntoTheUKUrl,
          appConfig.euCountriesUrl,
          true
        )(request, messages(application)).toString
      }
    }

    "must redirect to the next page when valid data is submitted" in {

      val mockSessionRepository = mock[SessionRepository]

      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilder(userAnswers = Some(emptyUserAnswers))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, vehicleFromEuRoute)
            .withFormUrlEncodedBody(("value", "true"))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request =
          FakeRequest(POST, vehicleFromEuRoute)
            .withFormUrlEncodedBody(("value", ""))

        val boundForm = form.bind(Map("value" -> ""))

        val view      = application.injector.instanceOf[VehicleFromEuView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(
          testDraftId,
          boundForm,
          NormalMode,
          appConfig.importingVehiclesIntoTheUKUrl,
          appConfig.euCountriesUrl,
          true
        )(request, messages(application)).toString
      }
    }

    "must show the first two paragraphs for a private individual (user type 1)" in {
      val application = applicationWithStandardIdentifier(classOf[FakeIdentifierAction])

      running(application) {
        val request = FakeRequest(GET, vehicleFromEuRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must include(messages(application)("vehicleFromEu.paragraph.1"))
        contentAsString(result) must include(messages(application)("vehicleFromEu.paragraph.2.linkText"))
      }
    }

    "must not show the first two paragraphs for a VAT-registered organisation (user type 4/5)" in {
      val application = applicationWithStandardIdentifier(classOf[FakeVatTraderIdentifierAction])

      running(application) {
        val request = FakeRequest(GET, vehicleFromEuRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must not include messages(application)("vehicleFromEu.paragraph.1")
        contentAsString(result) must not include messages(application)("vehicleFromEu.paragraph.2.linkText")
        // The EU countries paragraph remains for all user types
        contentAsString(result) must include(messages(application)("vehicleFromEu.paragraph.3.linkText"))
      }
    }

    "must show the first two paragraphs for a deregistered VAT-registered organisation" in {
      val application =
        applicationWithStandardIdentifier(classOf[FakeVatTraderIdentifierAction], emptyUserAnswers.unsafeSet(NotDeregisteredPage, false))

      running(application) {
        val request = FakeRequest(GET, vehicleFromEuRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must include(messages(application)("vehicleFromEu.paragraph.1"))
        contentAsString(result) must include(messages(application)("vehicleFromEu.paragraph.2.linkText"))
      }
    }

    "must not show the first two paragraphs for an agent (user type 3/6)" in {
      val application = applicationWithStandardIdentifier(classOf[FakeAgentIdentifierAction])

      running(application) {
        val request = FakeRequest(GET, vehicleFromEuRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) must not include messages(application)("vehicleFromEu.paragraph.1")
        contentAsString(result) must not include messages(application)("vehicleFromEu.paragraph.2.linkText")
      }
    }

    "must redirect to Unauthorised for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, vehicleFromEuRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request =
          FakeRequest(POST, vehicleFromEuRoute)
            .withFormUrlEncodedBody(("value", "true"))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }
}

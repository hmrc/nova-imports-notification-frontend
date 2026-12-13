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
import controllers.{initialquestions, routes}
import forms.BusinessPrivateFormProvider
import models.{BusinessOrPrivateIndividual, NormalMode}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import pages.sections.initialquestions.{BusinessOrPrivatePage, VehicleFromEuPage}
import play.api.inject.bind
import play.api.mvc.Call
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import views.html.BusinessPrivateView

import scala.concurrent.Future

class BusinessPrivateControllerSpec extends SpecBase with MockitoSugar {

  def onwardRoute = Call("GET", "/foo")

  val formProvider = new BusinessPrivateFormProvider()
  val form         = formProvider()

  lazy val businessPrivateRoute = initialquestions.routes.BusinessPrivateController.onPageLoad(testDraftId, NormalMode).url

  val userAnswersWithVehicleFromEu = emptyUserAnswers.set(VehicleFromEuPage, true).success.value

  "BusinessPrivate Controller" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(userAnswersWithVehicleFromEu)).build()

      running(application) {
        val request = FakeRequest(GET, businessPrivateRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[BusinessPrivateView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, NormalMode)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val userAnswers = userAnswersWithVehicleFromEu.set(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business).success.value

      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, businessPrivateRoute)

        val view = application.injector.instanceOf[BusinessPrivateView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form.fill(BusinessOrPrivateIndividual.Business), NormalMode)(
          request,
          messages(application)
        ).toString
      }
    }

    "must redirect to the next page when Business is submitted" in {

      val mockSessionRepository = mock[SessionRepository]

      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilder(userAnswers = Some(userAnswersWithVehicleFromEu))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, businessPrivateRoute)
            .withFormUrlEncodedBody(("value", BusinessOrPrivateIndividual.Business.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must redirect to the next page when Private individual is submitted" in {

      val mockSessionRepository = mock[SessionRepository]

      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application =
        applicationBuilder(userAnswers = Some(userAnswersWithVehicleFromEu))
          .overrides(
            bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
            bind[SessionRepository].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, businessPrivateRoute)
            .withFormUrlEncodedBody(("value", BusinessOrPrivateIndividual.PrivateIndividual.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val application = applicationBuilder(userAnswers = Some(userAnswersWithVehicleFromEu)).build()

      running(application) {
        val request =
          FakeRequest(POST, businessPrivateRoute)
            .withFormUrlEncodedBody(("value", "invalid"))

        val boundForm = form.bind(Map("value" -> "invalid"))

        val view = application.injector.instanceOf[BusinessPrivateView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, boundForm, NormalMode)(request, messages(application)).toString
      }
    }

    "must return a Bad Request and errors when no answer is submitted" in {

      val application = applicationBuilder(userAnswers = Some(userAnswersWithVehicleFromEu)).build()

      running(application) {
        val request =
          FakeRequest(POST, businessPrivateRoute)
            .withFormUrlEncodedBody(("value", ""))

        val boundForm = form.bind(Map("value" -> ""))

        val view = application.injector.instanceOf[BusinessPrivateView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, boundForm, NormalMode)(request, messages(application)).toString
      }
    }

    "must redirect to Unauthorised for a GET if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, businessPrivateRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val request =
          FakeRequest(POST, businessPrivateRoute)
            .withFormUrlEncodedBody(("value", BusinessOrPrivateIndividual.Business.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET when user is a standard user and IQ1 was answered No" in {

      val userAnswers = emptyUserAnswers.set(VehicleFromEuPage, false).success.value
      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, businessPrivateRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET when IQ1 has not been answered" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, businessPrivateRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST when user is a standard user and IQ1 was answered No" in {

      val userAnswers = emptyUserAnswers.set(VehicleFromEuPage, false).success.value
      val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

      running(application) {
        val request =
          FakeRequest(POST, businessPrivateRoute)
            .withFormUrlEncodedBody(("value", BusinessOrPrivateIndividual.Business.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a POST when user is a standard user and IQ1 has not been answered" in {

      val application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

      running(application) {
        val request =
          FakeRequest(POST, businessPrivateRoute)
            .withFormUrlEncodedBody(("value", BusinessOrPrivateIndividual.Business.toString))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }
}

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
import controllers.actions.*
import controllers.{routes, vehicledetails}
import forms.UploadVehicleSpreadsheetConfirmFormProvider
import models.{AgentSelectedClient, UserAnswers}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.{AgentSelectedClientPage, DraftIdPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import views.html.UploadVehicleSpreadsheetConfirmView

class UploadVehicleSpreadsheetConfirmControllerSpec extends SpecBase {

  private lazy val pageRoute = vehicledetails.routes.UploadVehicleSpreadsheetConfirmController.onPageLoad(testDraftId).url

  private val form = new UploadVehicleSpreadsheetConfirmFormProvider()()

  private val answersWithDraftIdAndEuAnswer: UserAnswers =
    emptyUserAnswers.unsafeSet(DraftIdPage, testDraftId).unsafeSet(VehicleFromEuPage, true)

  private val agentAnswersWithClient: UserAnswers =
    answersWithDraftIdAndEuAnswer.unsafeSet(AgentSelectedClientPage, AgentSelectedClient("700011916", Some("Client Co")))

  private def applicationFor(standardIdentifier: Class[? <: IdentifierAction], userAnswers: Option[UserAnswers]): Application =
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

  "UploadVehicleSpreadsheetConfirmController" - {

    "onPageLoad" - {

      "must return OK and the correct view for a VAT-registered organisation" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithDraftIdAndEuAnswer))

        running(application) {
          val request = FakeRequest(GET, pageRoute)
          val result  = route(application, request).value
          val view    = application.injector.instanceOf[UploadVehicleSpreadsheetConfirmView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(testDraftId, form)(request, messages(application)).toString
        }
      }

      "must return OK for an agent who has selected a client" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(agentAnswersWithClient))

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual OK
        }
      }

      "must redirect to Unauthorised for an agent who has not selected a client" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersWithDraftIdAndEuAnswer))

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised for a private individual" in {
        val application = applicationFor(classOf[FakeIdentifierAction], Some(answersWithDraftIdAndEuAnswer))

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised for a non-VAT organisation" in {
        val application = applicationFor(classOf[FakeOrganisationIdentifierAction], Some(answersWithDraftIdAndEuAnswer))

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised when the vehicle from EU question has not been answered" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(emptyUserAnswers.unsafeSet(DraftIdPage, testDraftId)))

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised if draftId is missing" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(emptyUserAnswers.unsafeSet(VehicleFromEuPage, true)))

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised if no existing session data is found" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], None)

        running(application) {
          val result = route(application, FakeRequest(GET, pageRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }
    }

    "onSubmit" - {

      "must redirect to UVS1.0 Upload a vehicle spreadsheet when Yes is selected" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithDraftIdAndEuAnswer))

        running(application) {
          val request = FakeRequest(POST, pageRoute).withFormUrlEncodedBody("value" -> "true")
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.UploadVehicleSpreadsheetController
            .onPageLoad(testDraftId, restart = true)
            .url
        }
      }

      "must redirect to AVD13.0a when No is selected and IQ1.0 was answered Yes" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(agentAnswersWithClient))

        running(application) {
          val request = FakeRequest(POST, pageRoute).withFormUrlEncodedBody("value" -> "false")
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId).url
        }
      }

      "must redirect to the landing page when No is selected and IQ1.0 was answered No" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(agentAnswersWithClient.unsafeSet(VehicleFromEuPage, false)))

        running(application) {
          val request = FakeRequest(POST, pageRoute).withFormUrlEncodedBody("value" -> "false")
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
//          TODO: update to AVD-IE6.0 when built
          redirectLocation(result).value mustEqual routes.LandingPageController.onPageLoadForDraft(testDraftId).url
        }
      }

      "must return a Bad Request and errors when nothing is selected" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithDraftIdAndEuAnswer))

        running(application) {
          val request   = FakeRequest(POST, pageRoute).withFormUrlEncodedBody("value" -> "")
          val boundForm = form.bind(Map("value" -> ""))
          val view      = application.injector.instanceOf[UploadVehicleSpreadsheetConfirmView]
          val result    = route(application, request).value

          status(result) mustEqual BAD_REQUEST
          contentAsString(result) mustEqual view(testDraftId, boundForm)(request, messages(application)).toString
          contentAsString(result) must include(messages(application)("uploadVehicleSpreadsheetConfirm.error.required"))
        }
      }

      "must redirect to Unauthorised for a private individual" in {
        val application = applicationFor(classOf[FakeIdentifierAction], Some(answersWithDraftIdAndEuAnswer))

        running(application) {
          val request = FakeRequest(POST, pageRoute).withFormUrlEncodedBody("value" -> "true")
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised for an agent who has not selected a client" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersWithDraftIdAndEuAnswer))

        running(application) {
          val request = FakeRequest(POST, pageRoute).withFormUrlEncodedBody("value" -> "true")
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }
    }
  }
}

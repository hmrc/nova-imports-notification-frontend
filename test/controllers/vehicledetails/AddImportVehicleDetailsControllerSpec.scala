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
import controllers.actions.*
import controllers.{routes, vehicledetails}
import forms.{AddImportVehicleDetailsFormProvider, AddImportVehicleDetailsWithImportsFormProvider, AddImportVehicleDetailsWithImportsYesNoFormProvider}
import models.{AddImportVehicleDetails, AddImportVehicleDetailsWithImports, AgentSelectedClient, DraftId, ImportNumber, ImportSummary, NormalMode, UserAnswers}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import pages.{AgentSelectedClientPage, DraftIdPage}
import pages.sections.vehicledetails.{AddImportVehicleDetailsPage, ImportEntryDatePage, ImportEntryNumberPage}
import pages.sections.initialquestions.VehicleFromEuPage
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.mvc.*
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllImportsQuery, AllVehiclesQuery}
import repositories.SessionRepository
import viewmodels.PageOf
import views.html.{AddImportVehicleDetailsNoSpreadsheetView, AddImportVehicleDetailsNoSpreadsheetWithImportsView, AddImportVehicleDetailsView, AddImportVehicleDetailsWithImportsView}

import java.time.LocalDate

import scala.concurrent.Future

class AddImportVehicleDetailsControllerSpec extends SpecBase with MockitoSugar {

  private def onwardRoute = Call("GET", "/foo")

  private val formProvider = new AddImportVehicleDetailsFormProvider()
  private val form         = formProvider()

  private lazy val onPageLoadRoute = vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(testDraftId, NormalMode).url
  private lazy val onSubmitRoute   = vehicledetails.routes.AddImportVehicleDetailsController.onSubmit(testDraftId, NormalMode).url

  // Guard: draft created + IQ1.0 answered No. Access user type is set via the "standard" identifier binding.
  private val answersSatisfyingGuard: UserAnswers = emptyUserAnswers
    .set(DraftIdPage, testDraftId)
    .success
    .value
    .set(VehicleFromEuPage, false)
    .success
    .value

  private def spreadsheetUrl(app: Application): String =
    app.injector.instanceOf[FrontendAppConfig].multipleVehiclesSpreadsheetsUrl

  private def builderFor(
    standardIdentifier: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers]
  ): GuiceApplicationBuilder =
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

  private def applicationFor(
    standardIdentifier: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers]
  ): Application =
    builderFor(standardIdentifier, userAnswers).build()

  "AddImportVehicleDetailsController" - {

    "must return OK and the correct view for a GET (VAT-registered organisation)" in {
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersSatisfyingGuard))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[AddImportVehicleDetailsView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, NormalMode, spreadsheetUrl(application))(request, messages(application)).toString
      }
    }

    "must return OK and the correct view for a GET (agent without selected client)" in {
      val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersSatisfyingGuard))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[AddImportVehicleDetailsNoSpreadsheetView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, NormalMode)(request, messages(application)).toString
      }
    }

    "must return OK and the correct view for a GET (agent with selected client)" in {
      val ansWithSelectedClient = answersSatisfyingGuard.unsafeSet(AgentSelectedClientPage, AgentSelectedClient("client vrn", Some("name")))
      val application           = applicationFor(classOf[FakeAgentIdentifierAction], Some(ansWithSelectedClient))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[AddImportVehicleDetailsView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(testDraftId, form, NormalMode, spreadsheetUrl(application))(request, messages(application)).toString
      }
    }

    "must allow an agent to access the page" in {
      val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersSatisfyingGuard))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual OK
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {
      val userAnswers = answersSatisfyingGuard.set(AddImportVehicleDetailsPage, AddImportVehicleDetails.ByImportEntryNumber).success.value
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(userAnswers))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[AddImportVehicleDetailsView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          testDraftId,
          form.fill(AddImportVehicleDetails.ByImportEntryNumber),
          NormalMode,
          spreadsheetUrl(application)
        )(
          request,
          messages(application)
        ).toString
      }
    }

    "must redirect to the next page when valid data is submitted" in {
      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

      val application = builderFor(classOf[FakeVatTraderIdentifierAction], Some(answersSatisfyingGuard))
        .overrides(
          bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
          bind[SessionRepository].toInstance(mockSessionRepository)
        )
        .build()

      running(application) {
        val request = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", AddImportVehicleDetails.BySpreadsheet.toString))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must add import 1 and send a VAT-registered organisation to AVD-IE1.0 placeholder for import 1" in {
      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.setPage(any(), any(), any())(any())) thenReturn Future.successful(answersSatisfyingGuard)

      val application = builderFor(classOf[FakeVatTraderIdentifierAction], Some(answersSatisfyingGuard))
        .overrides(bind[SessionRepository].toInstance(mockSessionRepository))
        .build()

      running(application) {
        val request = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", AddImportVehicleDetails.ByImportEntryNumber.toString))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          vehicledetails.routes.ImportEntryNumberController.onPageLoad(testDraftId, ImportNumber(1), NormalMode).url
      }
    }

    "must add import 2 when the user already has import 1 in session with an answer" in {
      val importOne             = Json.obj("importEntryNumber" -> "123456789A")
      val answersWithImport     = answersSatisfyingGuard.set(AllImportsQuery, Map("1" -> importOne)).success.value
      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.setPage(any(), any(), any())(any())) thenReturn Future.successful(answersWithImport)

      val application = builderFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithImport))
        .overrides(bind[SessionRepository].toInstance(mockSessionRepository))
        .build()

      running(application) {
        val request = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", AddImportVehicleDetails.ByImportEntryNumber.toString))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          vehicledetails.routes.ImportEntryNumberController.onPageLoad(testDraftId, ImportNumber(2), NormalMode).url
      }
    }

    "must add import and redirect to the next page when no data is submitted for an Agent with no clients" in {
      val mockSessionRepository = mock[SessionRepository]
      when(mockSessionRepository.setPage(any(), any(), any())(any())) thenReturn Future.successful(answersSatisfyingGuard)

      val application = builderFor(classOf[FakeAgentIdentifierAction], Some(answersSatisfyingGuard))
        .overrides(bind[SessionRepository].toInstance(mockSessionRepository))
        .build()

      running(application) {
        val request = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", ""))
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          vehicledetails.routes.ImportEntryNumberController.onPageLoad(testDraftId, ImportNumber(1), NormalMode).url
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersSatisfyingGuard))

      running(application) {
        val request   = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", ""))
        val boundForm = form.bind(Map("value" -> ""))
        val view      = application.injector.instanceOf[AddImportVehicleDetailsView]
        val result    = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(testDraftId, boundForm, NormalMode, spreadsheetUrl(application))(
          request,
          messages(application)
        ).toString
      }
    }

    "when import 1 is in the session (AVD-IE6.0)" - {

      val importOne       = ImportNumber(1)
      val importEntryDate = LocalDate.of(2026, 3, 20)

      val withImportsForm      = new AddImportVehicleDetailsWithImportsFormProvider()()
      val withImportsYesNoForm = new AddImportVehicleDetailsWithImportsYesNoFormProvider()()

      val answersWithImportOne: UserAnswers = answersSatisfyingGuard
        .unsafeSet(ImportEntryNumberPage(importOne), "26GB1234567890ABCD")
        .unsafeSet(ImportEntryDatePage(importOne), importEntryDate)
        .unsafeSet(
          AllVehiclesQuery,
          Map(
            "1" -> Json.obj(UserAnswers.VehicleImportNumberKey -> 1, "details" -> Json.obj("vehicleIdentificationNumber" -> "VIN1")),
            "2" -> Json.obj(UserAnswers.VehicleImportNumberKey -> 1, "details" -> Json.obj("vehicleIdentificationNumber" -> "VIN2"))
          )
        )

      val clientAnswers = (answers: UserAnswers) => answers.unsafeSet(AgentSelectedClientPage, AgentSelectedClient("GB123456789", Some("name")))

      val importsPage = PageOf(Seq(ImportSummary(importOne, "26GB1234567890ABCD", importEntryDate, 2)), 1, 10, 1)

      val answersWithOneHundredVehicles: UserAnswers = answersWithImportOne.unsafeSet(
        AllVehiclesQuery,
        (1 to 100)
          .map(number =>
            number.toString -> Json
              .obj(UserAnswers.VehicleImportNumberKey -> 1, "details" -> Json.obj("vehicleIdentificationNumber" -> s"VIN$number"))
          )
          .toMap
      )

      val importsPageWithOneHundredVehicles = PageOf(Seq(ImportSummary(importOne, "26GB1234567890ABCD", importEntryDate, 100)), 1, 10, 1)

      val urlForPage = (page: Int) => vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(testDraftId, NormalMode, page).url

      def withImportsViewFor(
        application: Application,
        request: Request[?],
        boundForm: play.api.data.Form[?] = withImportsForm,
        imports: PageOf[ImportSummary] = importsPage,
        vehicleLimitReached: Boolean = false
      ): String =
        application.injector
          .instanceOf[AddImportVehicleDetailsWithImportsView]
          .apply(testDraftId, boundForm, imports, urlForPage, vehicleLimitReached, NormalMode)(request, messages(application))
          .toString

      def noSpreadsheetViewFor(
        application: Application,
        request: Request[?],
        boundForm: play.api.data.Form[?] = withImportsYesNoForm,
        imports: PageOf[ImportSummary] = importsPage,
        vehicleLimitReached: Boolean = false
      ): String =
        application.injector
          .instanceOf[AddImportVehicleDetailsNoSpreadsheetWithImportsView]
          .apply(testDraftId, boundForm, imports, urlForPage, vehicleLimitReached, NormalMode)(request, messages(application))
          .toString

      def addImportApplication(standardIdentifier: Class[? <: IdentifierAction], answers: UserAnswers): Application = {
        val mockSessionRepository = mock[SessionRepository]
        when(mockSessionRepository.setPage(any(), any(), any())(any())) thenReturn Future.successful(answers)
        builderFor(standardIdentifier, Some(answers)).overrides(bind[SessionRepository].toInstance(mockSessionRepository)).build()
      }

      "must return OK and AVD-IE6.0 for a GET for a VAT-registered organisation" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val request = FakeRequest(GET, onPageLoadRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual withImportsViewFor(application, request)
        }
      }

      "must return OK and AVD-IE6.0 for a GET for an agent with a selected client" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(clientAnswers(answersWithImportOne)))

        running(application) {
          val request = FakeRequest(GET, onPageLoadRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual withImportsViewFor(application, request)
        }
      }

      "must return OK and AVD-IE6.0a for a GET for an agent without a selected client" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val request = FakeRequest(GET, onPageLoadRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual noSpreadsheetViewFor(application, request)
        }
      }

      "must return OK and AVD-IE6.0a for a GET for an agent with no enrolments and no selected client" in {
        val application = applicationFor(classOf[FakeAgentNoEnrolmentsIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val request = FakeRequest(GET, onPageLoadRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual noSpreadsheetViewFor(application, request)
        }
      }

      "must not list an import whose import entry date has not been answered" in {
        val answersWithImportTwoPartial = answersWithImportOne.unsafeSet(ImportEntryNumberPage(ImportNumber(2)), "123-456789A")
        val application                 = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithImportTwoPartial))

        running(application) {
          val request = FakeRequest(GET, onPageLoadRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual withImportsViewFor(application, request)
        }
      }

      "must redirect to page 1 for a GET of page 5 when there is just one import" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val request = FakeRequest(GET, vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(testDraftId, NormalMode, 5).url)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual urlForPage(1)
        }
      }

      "must add import 2 and redirect to AVD-IE1.0 when add by import entry number is selected" in {
        val application = addImportApplication(classOf[FakeVatTraderIdentifierAction], answersWithImportOne)

        running(application) {
          val request = FakeRequest(POST, onSubmitRoute)
            .withFormUrlEncodedBody(("value", AddImportVehicleDetailsWithImports.ByImportEntryNumber.toString))
          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            vehicledetails.routes.ImportEntryNumberController.onPageLoad(testDraftId, ImportNumber(2), NormalMode).url
        }
      }

      "must redirect to AVD14.0 when upload a vehicle spreadsheet is selected" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val request =
            FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", AddImportVehicleDetailsWithImports.BySpreadsheet.toString))
          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.UploadVehicleSpreadsheetConfirmController.onPageLoad(testDraftId).url
        }
      }

      "must redirect to the NTL when no more vehicles to add is selected" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(clientAnswers(answersWithImportOne)))

        running(application) {
          val request =
            FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", AddImportVehicleDetailsWithImports.NoMoreVehicles.toString))
          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url
        }
      }

      "must return a Bad Request and an error when nothing is selected on AVD-IE6.0" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val request = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", ""))
          val result  = route(application, request).value

          status(result) mustEqual BAD_REQUEST
          contentAsString(result) mustEqual withImportsViewFor(application, request, boundForm = withImportsForm.bind(Map("value" -> "")))
        }
      }

      "must add import 2 and redirect to AVD-IE1.0 when yes is selected on AVD-IE6.0a" in {
        val application = addImportApplication(classOf[FakeAgentIdentifierAction], answersWithImportOne)

        running(application) {
          val request = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", "true"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            vehicledetails.routes.ImportEntryNumberController.onPageLoad(testDraftId, ImportNumber(2), NormalMode).url
        }
      }

      "must redirect to the NTL when no is selected on AVD-IE6.0a" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val request = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", "false"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url
        }
      }

      "must return a Bad Request and an error when nothing is selected on AVD-IE6.0a" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val request = FakeRequest(POST, onSubmitRoute).withFormUrlEncodedBody(("value", ""))
          val result  = route(application, request).value

          status(result) mustEqual BAD_REQUEST
          contentAsString(result) mustEqual noSpreadsheetViewFor(application, request, boundForm = withImportsYesNoForm.bind(Map("value" -> "")))
        }
      }

      "must return OK and AVD-IE6.0 with the 100 vehicle limit inset for a GET when there are 100 vehicles" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithOneHundredVehicles))

        running(application) {
          val request = FakeRequest(GET, onPageLoadRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual
            withImportsViewFor(application, request, imports = importsPageWithOneHundredVehicles, vehicleLimitReached = true)
        }
      }

      "must return OK and AVD-IE6.0a with the 100 vehicle limit inset for a GET when there are 100 vehicles" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersWithOneHundredVehicles))

        running(application) {
          val request = FakeRequest(GET, onPageLoadRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual
            noSpreadsheetViewFor(application, request, imports = importsPageWithOneHundredVehicles, vehicleLimitReached = true)
        }
      }

      "must redirect to the NTL for a POST on AVD-IE6.0 when there are 100 vehicles" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithOneHundredVehicles))

        running(application) {
          val result = route(application, FakeRequest(POST, onSubmitRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url
        }
      }

      "must redirect to the NTL for a POST on AVD-IE6.0a when there are 100 vehicles" in {
        val application = applicationFor(classOf[FakeAgentIdentifierAction], Some(answersWithOneHundredVehicles))

        running(application) {
          val result = route(application, FakeRequest(POST, onSubmitRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.NotificationTaskListController.onPageLoad(testDraftId).url
        }
      }

      "must redirect to Unauthorised for a GET when IQ1 was answered Yes" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersWithImportOne.unsafeSet(VehicleFromEuPage, true)))

        running(application) {
          val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised for a GET for a private individual (user type 1)" in {
        val application = applicationFor(classOf[FakeIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised for a GET for a non-VAT organisation (user type 2)" in {
        val application = applicationFor(classOf[FakeOrganisationIdentifierAction], Some(answersWithImportOne))

        running(application) {
          val result = route(application, FakeRequest(GET, onPageLoadRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }
    }

    "must redirect to Unauthorised for a private individual (user type 1)" in {
      val application = applicationFor(classOf[FakeIdentifierAction], Some(answersSatisfyingGuard))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a non-VAT organisation (user type 2)" in {
      val application = applicationFor(classOf[FakeOrganisationIdentifierAction], Some(answersSatisfyingGuard))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET when IQ1 was answered Yes" in {
      val answersIq1Yes = answersSatisfyingGuard.set(VehicleFromEuPage, true).success.value
      val application   = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersIq1Yes))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET when IQ1 has not been answered" in {
      val answersNoIq1 = emptyUserAnswers.set(DraftIdPage, testDraftId).success.value
      val application  = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersNoIq1))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET when the draft id is missing" in {
      val answersNoDraft = emptyUserAnswers.set(VehicleFromEuPage, false).success.value
      val application    = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(answersNoDraft))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if no session data is found" in {
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], None)

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised when the identifier rejects the user (user types 7/8 - OGD agent)" in {
      val application = applicationFor(classOf[UnauthorisedIdentifierAction], Some(answersSatisfyingGuard))

      running(application) {
        val request = FakeRequest(GET, onPageLoadRoute)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }
  }
}

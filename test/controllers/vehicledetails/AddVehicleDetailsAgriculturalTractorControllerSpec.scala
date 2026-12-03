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
import forms.AddVehicleDetailsAgriculturalTractorFormProvider
import models.{AddVehicleDetailsAgriculturalTractor, AddVehicleType, CheckMode, DraftId, ImportNumber, Mode, NormalMode, SupplierNumber, UserAnswers, VehicleNumber}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.DraftIdPage
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{AddVehicleDetailsAgriculturalTractorPage, AddVehicleTypePage}
import play.api.Application
import play.api.data.Form
import play.api.i18n.Messages
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.mvc.Call
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllImportsQuery, AllSuppliersQuery, AllVehiclesQuery}
import repositories.SessionRepository
import views.html.AddVehicleDetailsAgriculturalTractorView

import scala.concurrent.Future

class AddVehicleDetailsAgriculturalTractorControllerSpec extends SpecBase with MockitoSugar {

  def onwardRoute = Call("GET", "/foo")

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  val answer: AddVehicleDetailsAgriculturalTractor =
    AddVehicleDetailsAgriculturalTractor(make = "John Deere", model = "SR", derivative = "5090M", brakeHorsepower = "240.75")

  val validFormData: Map[String, String] = Map(
    "make"            -> answer.make,
    "model"           -> answer.model,
    "derivative"      -> answer.derivative,
    "brakeHorsepower" -> answer.brakeHorsepower
  )

  lazy val supplierRoute =
    vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController
      .supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, NormalMode)
      .url
  lazy val importRoute =
    vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController.importOnPageLoad(testDraftId, importNumber, vehicleNumber, NormalMode).url

  val supplierJourneyAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1, "details" -> Json.obj("vehicleType" -> "AGRICULTURAL_TRACTOR"))))
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.AgriculturalTractor)

  val importJourneyAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehicleFromEuPage, false)
    .unsafeSet(AllImportsQuery, Map("1" -> Json.obj("importEntryNumber" -> "123456789A")))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1, "details" -> Json.obj("vehicleType" -> "AGRICULTURAL_TRACTOR"))))
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.AgriculturalTractor)

  private def formFor(application: Application): Form[AddVehicleDetailsAgriculturalTractor] =
    application.injector.instanceOf[AddVehicleDetailsAgriculturalTractorFormProvider].apply()

  private def supplierSubmitCall(mode: Mode): Call =
    vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController.supplierOnSubmit(testDraftId, supplierNumber, vehicleNumber, mode)

  private def importSubmitCall(mode: Mode): Call =
    vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController.importOnSubmit(testDraftId, importNumber, vehicleNumber, mode)

  private def applicationWithMockRepository(userAnswers: UserAnswers): (Application, SessionRepository) = {

    val mockSessionRepository = mock[SessionRepository]
    when(mockSessionRepository.set(any())) thenReturn Future.successful(true)

    val application =
      applicationBuilder(userAnswers = Some(userAnswers))
        .overrides(
          bind[Navigator].toInstance(new FakeNavigator(onwardRoute)),
          bind[SessionRepository].toInstance(mockSessionRepository)
        )
        .build()

    (application, mockSessionRepository)
  }

  private def savedAnswers(mockSessionRepository: SessionRepository): UserAnswers = {
    val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
    verify(mockSessionRepository).set(captor.capture())
    captor.getValue
  }

  private def assertUnauthorisedOnGet(userAnswers: Option[UserAnswers], url: String) = {

    val application = applicationBuilder(userAnswers = userAnswers).build()

    running(application) {
      val result = route(application, FakeRequest(GET, url)).value

      status(result) mustEqual SEE_OTHER
      redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
    }
  }

  private def assertUnauthorisedOnPost(userAnswers: Option[UserAnswers], url: String) = {

    val application = applicationBuilder(userAnswers = userAnswers).build()

    running(application) {
      val result = route(application, FakeRequest(POST, url).withFormUrlEncodedBody(validFormData.toSeq*)).value

      status(result) mustEqual SEE_OTHER
      redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
    }
  }

  private def unauthorisedIdentifierApplication(userAnswers: UserAnswers): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to[UnauthorisedIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(Some(userAnswers)))
      )
      .build()

  private def assertUnauthorisedWhenIdentifierRejectsOnGet(userAnswers: UserAnswers, url: String) = {

    val application = unauthorisedIdentifierApplication(userAnswers)

    running(application) {
      val result = route(application, FakeRequest(GET, url)).value

      status(result) mustEqual SEE_OTHER
      redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
    }
  }

  private def assertBadRequestWithError(userAnswers: UserAnswers, url: String, formData: Map[String, String])(
    expectedError: Messages => String
  ) = {

    val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

    running(application) {
      val result = route(application, FakeRequest(POST, url).withFormUrlEncodedBody(formData.toSeq*)).value

      status(result) mustEqual BAD_REQUEST
      contentAsString(result) must include(expectedError(messages(application)))
    }
  }

  "AddVehicleDetailsAgriculturalTractorController" - {

    "on the supplier journey" - {

      "must return OK and the correct view for a GET" in {

        val application = applicationBuilder(userAnswers = Some(supplierJourneyAnswers)).build()

        running(application) {
          val request = FakeRequest(GET, supplierRoute)

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsAgriculturalTractorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application), supplierSubmitCall(NormalMode))(request, messages(application)).toString
        }
      }

      "must return OK and the correct view for a GET in CheckMode" in {

        val application = applicationBuilder(userAnswers = Some(supplierJourneyAnswers)).build()

        running(application) {
          val request =
            FakeRequest(
              GET,
              vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController
                .supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, CheckMode)
                .url
            )

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsAgriculturalTractorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application), supplierSubmitCall(CheckMode))(request, messages(application)).toString
        }
      }

      "must show a back link on the page" in {

        val application = applicationBuilder(userAnswers = Some(supplierJourneyAnswers)).build()

        running(application) {
          val result = route(application, FakeRequest(GET, supplierRoute)).value

          contentAsString(result) must include("govuk-back-link")
        }
      }

      "must populate the view correctly on a GET when the question has previously been answered" in {

        val userAnswers = supplierJourneyAnswers.unsafeSet(AddVehicleDetailsAgriculturalTractorPage(vehicleNumber), answer)

        val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

        running(application) {
          val request = FakeRequest(GET, supplierRoute)

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsAgriculturalTractorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application).fill(answer), supplierSubmitCall(NormalMode))(
            request,
            messages(application)
          ).toString
        }
      }

      "must redirect to the next page and save the agricultural tractor details when valid data is submitted" in {

        val (application, mockSessionRepository) = applicationWithMockRepository(supplierJourneyAnswers)

        running(application) {
          val request = FakeRequest(POST, supplierRoute).withFormUrlEncodedBody(validFormData.toSeq*)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual onwardRoute.url

          savedAnswers(mockSessionRepository).get(AddVehicleDetailsAgriculturalTractorPage(vehicleNumber)) mustEqual Some(answer)
        }
      }

      "must return a Bad Request and the required errors when no fields are entered" in {
        val emptyData = validFormData.view.mapValues(_ => "").toMap

        Seq("make", "model", "derivative", "brakeHorsepower").foreach { field =>
          assertBadRequestWithError(supplierJourneyAnswers, supplierRoute, emptyData)(msgs =>
            msgs(s"addVehicleDetailsAgriculturalTractor.$field.error.required")
          )
        }
      }

      "must return a Bad Request and the format error when the make contains disallowed characters" in {
        assertBadRequestWithError(supplierJourneyAnswers, supplierRoute, validFormData.updated("make", "John Deere #1"))(msgs =>
          msgs("addVehicleDetailsAgriculturalTractor.make.error.format")
        )
      }

      "must return a Bad Request and the length error when the make is too long" in {
        assertBadRequestWithError(supplierJourneyAnswers, supplierRoute, validFormData.updated("make", "a" * 51))(msgs =>
          msgs("addVehicleDetailsAgriculturalTractor.make.error.length")
        )
      }

      "must return a Bad Request and the format error when the brake horsepower is not a valid number" in {
        assertBadRequestWithError(supplierJourneyAnswers, supplierRoute, validFormData.updated("brakeHorsepower", "240.7"))(msgs =>
          msgs("addVehicleDetailsAgriculturalTractor.brakeHorsepower.error.format")
        )
      }

      "must return a Bad Request and the length error when the brake horsepower has more than 4 digits before the decimal point" in {
        assertBadRequestWithError(supplierJourneyAnswers, supplierRoute, validFormData.updated("brakeHorsepower", "12345.00"))(msgs =>
          msgs("addVehicleDetailsAgriculturalTractor.brakeHorsepower.error.length")
        )
      }

      "must redirect to Unauthorised for a GET if no existing session data is found" in {
        assertUnauthorisedOnGet(None, supplierRoute)
      }

      "must redirect to Unauthorised when the identifier rejects the user" in {
        assertUnauthorisedWhenIdentifierRejectsOnGet(supplierJourneyAnswers, supplierRoute)
      }

      "must redirect to Unauthorised for a POST if no existing session data is found" in {
        assertUnauthorisedOnPost(None, supplierRoute)
      }

      "must redirect to Unauthorised for a GET if draftId is missing" in {
        assertUnauthorisedOnGet(Some(supplierJourneyAnswers.remove(DraftIdPage).success.value), supplierRoute)
      }

      "must redirect to Unauthorised for a POST if draftId is missing" in {
        assertUnauthorisedOnPost(Some(supplierJourneyAnswers.remove(DraftIdPage).success.value), supplierRoute)
      }

      "must redirect to Unauthorised for a GET if the vehicle was not brought from the EU" in {
        assertUnauthorisedOnGet(Some(supplierJourneyAnswers.unsafeSet(VehicleFromEuPage, false)), supplierRoute)
      }

      "must redirect to Unauthorised for a GET if the vehicle type is not Agricultural tractor" in {
        assertUnauthorisedOnGet(Some(supplierJourneyAnswers.unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Lcv)), supplierRoute)
      }

      "must redirect to Unauthorised for a GET if the vehicle type has not been answered yet" in {
        assertUnauthorisedOnGet(Some(supplierJourneyAnswers.remove(AddVehicleTypePage(vehicleNumber)).success.value), supplierRoute)
      }

      "must redirect to Unauthorised for a GET if the supplier number in the URL is not one of the user's suppliers" in {
        assertUnauthorisedOnGet(
          Some(supplierJourneyAnswers),
          vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController
            .supplierOnPageLoad(testDraftId, SupplierNumber(2), vehicleNumber, NormalMode)
            .url
        )
      }

      "must redirect to Unauthorised for a GET if the vehicle number in the URL is not one of the user's vehicles" in {
        assertUnauthorisedOnGet(
          Some(supplierJourneyAnswers),
          vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController
            .supplierOnPageLoad(testDraftId, supplierNumber, VehicleNumber(999), NormalMode)
            .url
        )
      }

      "must redirect to Unauthorised for a GET if the vehicle in the URL belongs to a different supplier" in {

        val answers = supplierJourneyAnswers
          .unsafeSet(
            AllSuppliersQuery,
            Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false), "2" -> Json.obj("usePersonalDetailsAsSupplier" -> false))
          )
          .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 2, "details" -> Json.obj("vehicleType" -> "AGRICULTURAL_TRACTOR"))))

        assertUnauthorisedOnGet(Some(answers), supplierRoute)
      }

      "must redirect to Unauthorised for a GET when the vehicle has no answers yet" in {

        val answers = supplierJourneyAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))

        assertUnauthorisedOnGet(Some(answers), supplierRoute)
      }
    }

    "on the import journey" - {

      "must return OK and the correct view for a GET" in {

        val application = applicationBuilder(userAnswers = Some(importJourneyAnswers)).build()

        running(application) {
          val request = FakeRequest(GET, importRoute)

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsAgriculturalTractorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application), importSubmitCall(NormalMode))(request, messages(application)).toString
        }
      }

      "must return OK and the correct view for a GET in CheckMode" in {

        val application = applicationBuilder(userAnswers = Some(importJourneyAnswers)).build()

        running(application) {
          val request =
            FakeRequest(
              GET,
              vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController
                .importOnPageLoad(testDraftId, importNumber, vehicleNumber, CheckMode)
                .url
            )

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsAgriculturalTractorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application), importSubmitCall(CheckMode))(request, messages(application)).toString
        }
      }

      "must populate the view correctly on a GET when the question has previously been answered" in {

        val userAnswers = importJourneyAnswers.unsafeSet(AddVehicleDetailsAgriculturalTractorPage(vehicleNumber), answer)

        val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

        running(application) {
          val request = FakeRequest(GET, importRoute)

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsAgriculturalTractorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application).fill(answer), importSubmitCall(NormalMode))(
            request,
            messages(application)
          ).toString
        }
      }

      "must redirect to the next page and save the agricultural tractor details when valid data is submitted" in {

        val (application, mockSessionRepository) = applicationWithMockRepository(importJourneyAnswers)

        running(application) {
          val request = FakeRequest(POST, importRoute).withFormUrlEncodedBody(validFormData.toSeq*)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual onwardRoute.url

          savedAnswers(mockSessionRepository).get(AddVehicleDetailsAgriculturalTractorPage(vehicleNumber)) mustEqual Some(answer)
        }
      }

      "must return a Bad Request and the required errors when no fields are entered" in {
        val emptyData = validFormData.view.mapValues(_ => "").toMap

        assertBadRequestWithError(importJourneyAnswers, importRoute, emptyData)(msgs =>
          msgs("addVehicleDetailsAgriculturalTractor.make.error.required")
        )
      }

      "must redirect to Unauthorised for a GET if the vehicle was brought from the EU" in {
        assertUnauthorisedOnGet(Some(importJourneyAnswers.unsafeSet(VehicleFromEuPage, true)), importRoute)
      }

      "must redirect to Unauthorised for a GET if the vehicle type is not Agricultural tractor" in {
        assertUnauthorisedOnGet(Some(importJourneyAnswers.unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Hcv)), importRoute)
      }

      "must redirect to Unauthorised for a GET if the import number in the URL is not one of the user's imports" in {
        assertUnauthorisedOnGet(
          Some(importJourneyAnswers),
          vehicledetails.routes.AddVehicleDetailsAgriculturalTractorController
            .importOnPageLoad(testDraftId, ImportNumber(2), vehicleNumber, NormalMode)
            .url
        )
      }

      "must redirect to Unauthorised for a GET if the import has no answers yet" in {
        assertUnauthorisedOnGet(Some(importJourneyAnswers.unsafeSet(AllImportsQuery, Map("1" -> Json.obj()))), importRoute)
      }

      "must redirect to Unauthorised for a GET if the vehicle in the URL belongs to a different import" in {

        val answers = importJourneyAnswers
          .unsafeSet(AllImportsQuery, Map("1" -> Json.obj("importEntryNumber" -> "123456789A"), "2" -> Json.obj("importEntryNumber" -> "987654321B")))
          .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 2, "details" -> Json.obj("vehicleType" -> "AGRICULTURAL_TRACTOR"))))

        assertUnauthorisedOnGet(Some(answers), importRoute)
      }

      "must redirect to Unauthorised for a GET when the vehicle has no answers yet" in {
        assertUnauthorisedOnGet(Some(importJourneyAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))), importRoute)
      }

      "must redirect to Unauthorised for a GET if draftId is missing" in {
        assertUnauthorisedOnGet(Some(importJourneyAnswers.remove(DraftIdPage).success.value), importRoute)
      }

      "must redirect to Unauthorised for a POST if draftId is missing" in {
        assertUnauthorisedOnPost(Some(importJourneyAnswers.remove(DraftIdPage).success.value), importRoute)
      }

      "must redirect to Unauthorised when the identifier rejects the user" in {
        assertUnauthorisedWhenIdentifierRejectsOnGet(importJourneyAnswers, importRoute)
      }
    }
  }
}

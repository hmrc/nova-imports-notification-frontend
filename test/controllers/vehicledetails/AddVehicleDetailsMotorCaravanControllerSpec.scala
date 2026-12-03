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
import forms.AddVehicleDetailsMotorCaravanFormProvider
import models.{AddVehicleDetailsMotorCaravan, AddVehicleType, CheckMode, DraftId, ImportNumber, Mode, NormalMode, SupplierNumber, UserAnswers, VehicleNumber}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.DraftIdPage
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{AddVehicleDetailsMotorCaravanPage, AddVehicleTypePage}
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
import views.html.AddVehicleDetailsMotorCaravanView

import scala.concurrent.Future

class AddVehicleDetailsMotorCaravanControllerSpec extends SpecBase with MockitoSugar {

  def onwardRoute = Call("GET", "/foo")

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  val answer: AddVehicleDetailsMotorCaravan =
    AddVehicleDetailsMotorCaravan(
      make = "Swift",
      bodyType = "a coachbuilt",
      model = "Voyager",
      version = "Voyager 685FB 4 berth",
      makeOfBaseVehicle = "Fiat",
      derivative = "2.3TD"
    )

  val validFormData: Map[String, String] = Map(
    "make"              -> answer.make,
    "bodyType"          -> answer.bodyType,
    "model"             -> answer.model,
    "version"           -> answer.version,
    "makeOfBaseVehicle" -> answer.makeOfBaseVehicle,
    "derivative"        -> answer.derivative
  )

  lazy val supplierRoute =
    vehicledetails.routes.AddVehicleDetailsMotorCaravanController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, NormalMode).url
  lazy val importRoute =
    vehicledetails.routes.AddVehicleDetailsMotorCaravanController.importOnPageLoad(testDraftId, importNumber, vehicleNumber, NormalMode).url

  val supplierJourneyAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1, "details" -> Json.obj("vehicleType" -> "MOTOR_CARAVAN"))))
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.MotorCaravan)

  val importJourneyAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehicleFromEuPage, false)
    .unsafeSet(AllImportsQuery, Map("1" -> Json.obj("importEntryNumber" -> "123456789A")))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1, "details" -> Json.obj("vehicleType" -> "MOTOR_CARAVAN"))))
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.MotorCaravan)

  private def formFor(application: Application): Form[AddVehicleDetailsMotorCaravan] =
    application.injector.instanceOf[AddVehicleDetailsMotorCaravanFormProvider].apply()

  private def supplierSubmitCall(mode: Mode): Call =
    vehicledetails.routes.AddVehicleDetailsMotorCaravanController.supplierOnSubmit(testDraftId, supplierNumber, vehicleNumber, mode)

  private def importSubmitCall(mode: Mode): Call =
    vehicledetails.routes.AddVehicleDetailsMotorCaravanController.importOnSubmit(testDraftId, importNumber, vehicleNumber, mode)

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

  "AddVehicleDetailsMotorCaravanController" - {

    "on the supplier journey" - {

      "must return OK and the correct view for a GET" in {

        val application = applicationBuilder(userAnswers = Some(supplierJourneyAnswers)).build()

        running(application) {
          val request = FakeRequest(GET, supplierRoute)

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsMotorCaravanView]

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
              vehicledetails.routes.AddVehicleDetailsMotorCaravanController
                .supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, CheckMode)
                .url
            )

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsMotorCaravanView]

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

        val userAnswers = supplierJourneyAnswers.unsafeSet(AddVehicleDetailsMotorCaravanPage(vehicleNumber), answer)

        val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

        running(application) {
          val request = FakeRequest(GET, supplierRoute)

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsMotorCaravanView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application).fill(answer), supplierSubmitCall(NormalMode))(
            request,
            messages(application)
          ).toString
        }
      }

      "must redirect to the next page and save the motor caravan details when valid data is submitted" in {

        val (application, mockSessionRepository) = applicationWithMockRepository(supplierJourneyAnswers)

        running(application) {
          val request = FakeRequest(POST, supplierRoute).withFormUrlEncodedBody(validFormData.toSeq*)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual onwardRoute.url

          savedAnswers(mockSessionRepository).get(AddVehicleDetailsMotorCaravanPage(vehicleNumber)) mustEqual Some(answer)
        }
      }

      "must redirect to the next page and default the body type to 'N/A' when it is left blank" in {

        val (application, mockSessionRepository) = applicationWithMockRepository(supplierJourneyAnswers)

        running(application) {
          val request = FakeRequest(POST, supplierRoute).withFormUrlEncodedBody(validFormData.updated("bodyType", "").toSeq*)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual onwardRoute.url

          savedAnswers(mockSessionRepository).get(AddVehicleDetailsMotorCaravanPage(vehicleNumber)) mustEqual Some(answer.copy(bodyType = "N/A"))
        }
      }

      "must return a Bad Request and the required errors when no fields are entered" in {
        val emptyData = validFormData.view.mapValues(_ => "").toMap

        assertBadRequestWithError(supplierJourneyAnswers, supplierRoute, emptyData)(msgs => msgs("addVehicleDetailsMotorCaravan.make.error.required"))
      }

      "must return a Bad Request and the format error when the make contains disallowed characters" in {
        assertBadRequestWithError(supplierJourneyAnswers, supplierRoute, validFormData.updated("make", "Swift #1"))(msgs =>
          msgs("addVehicleDetailsMotorCaravan.make.error.format")
        )
      }

      "must return a Bad Request and the length error when the body type is too long" in {
        assertBadRequestWithError(supplierJourneyAnswers, supplierRoute, validFormData.updated("bodyType", "a" * 31))(msgs =>
          msgs("addVehicleDetailsMotorCaravan.bodyType.error.length")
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

      "must redirect to Unauthorised for a GET if the vehicle type is not Motor Caravan" in {
        assertUnauthorisedOnGet(Some(supplierJourneyAnswers.unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Lcv)), supplierRoute)
      }

      "must redirect to Unauthorised for a GET if the vehicle type has not been answered yet" in {
        assertUnauthorisedOnGet(Some(supplierJourneyAnswers.remove(AddVehicleTypePage(vehicleNumber)).success.value), supplierRoute)
      }

      "must redirect to Unauthorised for a GET if the supplier number in the URL is not one of the user's suppliers" in {
        assertUnauthorisedOnGet(
          Some(supplierJourneyAnswers),
          vehicledetails.routes.AddVehicleDetailsMotorCaravanController
            .supplierOnPageLoad(testDraftId, SupplierNumber(2), vehicleNumber, NormalMode)
            .url
        )
      }

      "must redirect to Unauthorised for a GET if the vehicle number in the URL is not one of the user's vehicles" in {
        assertUnauthorisedOnGet(
          Some(supplierJourneyAnswers),
          vehicledetails.routes.AddVehicleDetailsMotorCaravanController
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
          .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 2, "details" -> Json.obj("vehicleType" -> "MOTOR_CARAVAN"))))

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

          val view = application.injector.instanceOf[AddVehicleDetailsMotorCaravanView]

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
              vehicledetails.routes.AddVehicleDetailsMotorCaravanController.importOnPageLoad(testDraftId, importNumber, vehicleNumber, CheckMode).url
            )

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsMotorCaravanView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application), importSubmitCall(CheckMode))(request, messages(application)).toString
        }
      }

      "must populate the view correctly on a GET when the question has previously been answered" in {

        val userAnswers = importJourneyAnswers.unsafeSet(AddVehicleDetailsMotorCaravanPage(vehicleNumber), answer)

        val application = applicationBuilder(userAnswers = Some(userAnswers)).build()

        running(application) {
          val request = FakeRequest(GET, importRoute)

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleDetailsMotorCaravanView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(formFor(application).fill(answer), importSubmitCall(NormalMode))(
            request,
            messages(application)
          ).toString
        }
      }

      "must redirect to the next page and save the motor caravan details when valid data is submitted" in {

        val (application, mockSessionRepository) = applicationWithMockRepository(importJourneyAnswers)

        running(application) {
          val request = FakeRequest(POST, importRoute).withFormUrlEncodedBody(validFormData.toSeq*)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual onwardRoute.url

          savedAnswers(mockSessionRepository).get(AddVehicleDetailsMotorCaravanPage(vehicleNumber)) mustEqual Some(answer)
        }
      }

      "must return a Bad Request and the required errors when no fields are entered" in {
        val emptyData = validFormData.view.mapValues(_ => "").toMap

        assertBadRequestWithError(importJourneyAnswers, importRoute, emptyData)(msgs => msgs("addVehicleDetailsMotorCaravan.make.error.required"))
      }

      "must redirect to Unauthorised for a GET if the vehicle was brought from the EU" in {
        assertUnauthorisedOnGet(Some(importJourneyAnswers.unsafeSet(VehicleFromEuPage, true)), importRoute)
      }

      "must redirect to Unauthorised for a GET if the vehicle type is not Motor Caravan" in {
        assertUnauthorisedOnGet(Some(importJourneyAnswers.unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Hcv)), importRoute)
      }

      "must redirect to Unauthorised for a GET if the import number in the URL is not one of the user's imports" in {
        assertUnauthorisedOnGet(
          Some(importJourneyAnswers),
          vehicledetails.routes.AddVehicleDetailsMotorCaravanController.importOnPageLoad(testDraftId, ImportNumber(2), vehicleNumber, NormalMode).url
        )
      }

      "must redirect to Unauthorised for a GET if the import has no answers yet" in {
        assertUnauthorisedOnGet(Some(importJourneyAnswers.unsafeSet(AllImportsQuery, Map("1" -> Json.obj()))), importRoute)
      }

      "must redirect to Unauthorised for a GET if the vehicle in the URL belongs to a different import" in {

        val answers = importJourneyAnswers
          .unsafeSet(AllImportsQuery, Map("1" -> Json.obj("importEntryNumber" -> "123456789A"), "2" -> Json.obj("importEntryNumber" -> "987654321B")))
          .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 2, "details" -> Json.obj("vehicleType" -> "MOTOR_CARAVAN"))))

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

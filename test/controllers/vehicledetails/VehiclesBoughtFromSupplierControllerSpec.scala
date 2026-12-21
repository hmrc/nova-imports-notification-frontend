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
import config.FrontendAppConfig
import controllers.{routes, vehicledetails}
import forms.AdditionalVehicleFormProvider
import models.{AddVehicleDetailsCar, AddVehicleType, BusinessOrPrivateIndividual, CheckMode, DraftId, NormalMode, NumberOfVehicles, OneMultiVehicle, SupplierNumber, UserAnswers, VehicleNumber, VehicleVinSummary}
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.DraftIdPage
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.supplierdetails.{SupplierBusinessNamePage, SupplierBusinessOrIndividualPage, UsePersonalDetailsAsSupplierPage}
import pages.sections.vehicledetails.{AddVehicleDetailsCarPage, AddVehicleTypePage, NumberOfVehiclesPage, VehicleIdentificationNumberPage}
import play.api.inject.bind
import play.api.libs.json.{JsObject, Json}
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllSuppliersQuery, AllVehiclesQuery}
import repositories.SessionRepository
import viewmodels.Pager
import views.html.VehiclesBoughtFromSupplierView

import scala.concurrent.Future

class VehiclesBoughtFromSupplierControllerSpec extends SpecBase with MockitoSugar {

  val supplierNumber: SupplierNumber = SupplierNumber(1)

  val formProvider = new AdditionalVehicleFormProvider()
  val form         = formProvider()

  val pageUrl = (pageNumber: Int) =>
    controllers.vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, supplierNumber, pageNumber).url

  val userAnswersWithGuardData: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))

  lazy val vehiclesBoughtFromSupplierRoute: String =
    vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, supplierNumber).url

  private def vehicleFor(supplier: Int, invoiceNumber: String): JsObject =
    Json.obj("supplierNumber" -> supplier, "details" -> Json.obj("purchaseInvoiceNumber" -> invoiceNumber))

  private def withListedCar(answers: UserAnswers): UserAnswers =
    answers
      .unsafeSet(AddVehicleTypePage(VehicleNumber(1)), AddVehicleType.Car)
      .unsafeSet(AddVehicleDetailsCarPage(VehicleNumber(1)), AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "BodyType"))
      .unsafeSet(VehicleIdentificationNumberPage(VehicleNumber(1)), "1ABCD2E03FG456701")

  private def vehiclesForSupplierOne(total: Int): Map[String, JsObject] =
    (1 to total).map(number => number.toString -> vehicleFor(1, "INV-001")).toMap

  private def unfinishedRows(total: Int): Seq[VehicleVinSummary] =
    (1 to total).map { n =>
      VehicleVinSummary(
        VehicleNumber(n),
        None,
        "",
        Some(vehicledetails.routes.VehicleDatesController.onPageLoad(testDraftId, supplierNumber, VehicleNumber(n), CheckMode))
      )
    }

  private def mockSessionRepository(userAnswers: UserAnswers): SessionRepository = {
    val repo = mock[SessionRepository]
    when(repo.setPage(any(), any(), any())(any())) thenReturn Future.successful(userAnswers)
    repo
  }

  private def applicationWith(userAnswers: UserAnswers, repo: SessionRepository): play.api.Application =
    applicationBuilder(userAnswers = Some(userAnswers))
      .overrides(bind[SessionRepository].toInstance(repo))
      .build()

  private def applicationWithMockRepository(userAnswers: UserAnswers): play.api.Application =
    applicationWith(userAnswers, mockSessionRepository(userAnswers))

  "VehiclesBoughtFromSupplierController" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(userAnswers = Some(userAnswersWithGuardData)).build()

      running(application) {
        val request = FakeRequest(GET, vehiclesBoughtFromSupplierRoute)

        val result = route(application, request).value

        val view      = application.injector.instanceOf[VehiclesBoughtFromSupplierView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(testDraftId, form, Pager.page(Seq.empty, 1), pageUrl, None, supplierNumber, appConfig.personalTransportUnitUrl, false)(
            request,
            messages(application)
          ).toString
      }
    }

    "must add vehicle 1 for the supplier and send the user to AVD3.0 for that vehicle" in {

      val application = applicationWithMockRepository(userAnswersWithGuardData)

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          vehicledetails.routes.VehicleDatesController.onPageLoad(testDraftId, supplierNumber, VehicleNumber(1), NormalMode).url
      }
    }

    "must pass the supplier number from URL to addForSupplier so the vehicle is saved with supplierNumber 1" in {

      val repo        = mockSessionRepository(userAnswersWithGuardData)
      val application = applicationWith(userAnswersWithGuardData, repo)

      running(application) {
        route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute)).value.futureValue

        verify(repo).setPage(any(), eqTo(AllVehiclesQuery), eqTo(Map("1" -> Json.obj("supplierNumber" -> 1))))(any())
      }
    }

    "must redirect to Unauthorised for a POST if there is no draft id in session" in {

      val answers = emptyUserAnswers
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))

      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual controllers.routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if there is no draft id in session" in {

      val answers = emptyUserAnswers
        .unsafeSet(VehicleFromEuPage, true)
        .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))

      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val result = route(application, FakeRequest(GET, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if the vehicle was not brought from the EU" in {

      val answers = userAnswersWithGuardData.unsafeSet(VehicleFromEuPage, false)

      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val result = route(application, FakeRequest(GET, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised for a GET if the supplier number in the URL is not one of the user's suppliers" in {

      val application = applicationBuilder(userAnswers = Some(userAnswersWithGuardData)).build()

      running(application) {
        val otherSupplierRoute = vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, SupplierNumber(2)).url

        val result = route(application, FakeRequest(GET, otherSupplierRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must redirect to Unauthorised if no existing data is found" in {

      val application = applicationBuilder(userAnswers = None).build()

      running(application) {
        val result = route(application, FakeRequest(GET, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
      }
    }

    "must render the supplier name in the heading" in {

      val answers = userAnswersWithGuardData
        .unsafeSet(UsePersonalDetailsAsSupplierPage(supplierNumber), false)
        .unsafeSet(SupplierBusinessOrIndividualPage(supplierNumber), BusinessOrPrivateIndividual.Business)
        .unsafeSet(SupplierBusinessNamePage(supplierNumber), "Test Co")

      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val result = route(application, FakeRequest(GET, vehiclesBoughtFromSupplierRoute)).value

        contentAsString(result) must include("Vehicles bought from Test Co")
      }
    }

    "must render the fallback heading when there is no supplier name" in {

      val application = applicationBuilder(userAnswers = Some(userAnswersWithGuardData)).build()

      running(application) {
        val result = route(application, FakeRequest(GET, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual OK
        contentAsString(result) must include("""<h1 class="govuk-heading-l">Vehicles bought from this supplier</h1>""")
      }
    }
  }

  "VehiclesBoughtFromSupplierController - with list of vehicles" - {

    "must add the next vehicle and redirect to the vehicle dates page when the notification already has a listed vehicle and the user selected Yes" in {

      val vehicleOne  = Json.obj("supplierNumber" -> 1, "details" -> Json.obj("purchaseInvoiceNumber" -> "INV-2026-001"))
      val answers     = withListedCar(userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, Map("1" -> vehicleOne)))
      val application = applicationWithMockRepository(answers)

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute).withFormUrlEncodedBody("value" -> "true")).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          vehicledetails.routes.VehicleDatesController.onPageLoad(testDraftId, supplierNumber, VehicleNumber(2), NormalMode).url
      }
    }

    "must redirect to the add vehicle details page when the notification already has a listed vehicle and the user selected No" in {

      val vehicleOne  = Json.obj("supplierNumber" -> 1, "details" -> Json.obj("purchaseInvoiceNumber" -> "INV-2026-001"))
      val answers     = withListedCar(userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, Map("1" -> vehicleOne)))
      val application = applicationWithMockRepository(answers)

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute).withFormUrlEncodedBody("value" -> "false")).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId).url
      }
    }

    "must return a BadRequest if there is a listed vehicle and no option is selected" in {

      val vehicleOne  = Json.obj("supplierNumber" -> 1, "details" -> Json.obj("purchaseInvoiceNumber" -> "INV-2026-001"))
      val answers     = withListedCar(userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, Map("1" -> vehicleOne)))
      val application = applicationWithMockRepository(answers)

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual BAD_REQUEST
      }
    }

    "must add vehicle 3 for supplier 1 and send the user to AVD3.0 for vehicle 3 when supplier already has existing vehicles" in {

      val answers = withListedCar(
        userAnswersWithGuardData
          .unsafeSet(AllVehiclesQuery, Map("1" -> vehicleFor(1, "INV-2026-001"), "2" -> vehicleFor(1, "INV-2026-002")))
      )

      val application = applicationWith(answers, mockSessionRepository(answers))

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute).withFormUrlEncodedBody("value" -> "true")).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          vehicledetails.routes.VehicleDatesController.onPageLoad(testDraftId, supplierNumber, VehicleNumber(3), NormalMode).url
      }
    }

    "must ask again when the supplier's only vehicle has no VIN yet and no option is selected" in {

      val answers = userAnswersWithGuardData
        .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
        .unsafeSet(AddVehicleTypePage(VehicleNumber(1)), AddVehicleType.Car)
        .unsafeSet(AddVehicleDetailsCarPage(VehicleNumber(1)), AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "BodyType"))

      val application = applicationWithMockRepository(answers)

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual BAD_REQUEST
      }
    }

    "must add the next vehicle on Yes when the supplier's only vehicle has no VIN yet" in {

      val answers = userAnswersWithGuardData
        .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
        .unsafeSet(AddVehicleTypePage(VehicleNumber(1)), AddVehicleType.Car)
        .unsafeSet(AddVehicleDetailsCarPage(VehicleNumber(1)), AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "BodyType"))

      val application = applicationWithMockRepository(answers)

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute).withFormUrlEncodedBody("value" -> "true")).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual
          vehicledetails.routes.VehicleDatesController.onPageLoad(testDraftId, supplierNumber, VehicleNumber(2), NormalMode).url
      }
    }

    "must list each vehicle for the supplier with its own VIN in the session for a GET" in {

      val carDetails = AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "BodyType")
      val answers    = userAnswersWithGuardData
        .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1), "2" -> Json.obj("supplierNumber" -> 1)))
        .unsafeSet(AddVehicleTypePage(VehicleNumber(1)), AddVehicleType.Car)
        .unsafeSet(AddVehicleDetailsCarPage(VehicleNumber(1)), carDetails)
        .unsafeSet(VehicleIdentificationNumberPage(VehicleNumber(1)), "1ABCD2E03FG456701")
        .unsafeSet(AddVehicleTypePage(VehicleNumber(2)), AddVehicleType.Car)
        .unsafeSet(AddVehicleDetailsCarPage(VehicleNumber(2)), carDetails)
        .unsafeSet(VehicleIdentificationNumberPage(VehicleNumber(2)), "1ABCD2E03FG456702")

      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val request = FakeRequest(GET, vehiclesBoughtFromSupplierRoute)

        val result = route(application, request).value

        val view      = application.injector.instanceOf[VehiclesBoughtFromSupplierView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]
        val rows      = Seq(
          VehicleVinSummary(VehicleNumber(1), Some("1ABCD2E03FG456701"), "Make Model Derivative Trim BodyType"),
          VehicleVinSummary(VehicleNumber(2), Some("1ABCD2E03FG456702"), "Make Model Derivative Trim BodyType")
        )

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(testDraftId, form, Pager.page(rows, 1), pageUrl, None, supplierNumber, appConfig.personalTransportUnitUrl, false)(
            request,
            messages(application)
          ).toString
      }
    }

    "must show the second page of vehicles for page 2" in {

      val answers     = userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, vehiclesForSupplierOne(12))
      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val request = FakeRequest(GET, s"$vehiclesBoughtFromSupplierRoute?page=2")
        val result  = route(application, request).value

        val view      = application.injector.instanceOf[VehiclesBoughtFromSupplierView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(testDraftId, form, Pager.page(unfinishedRows(12), 2), pageUrl, None, supplierNumber, appConfig.personalTransportUnitUrl, false)(
            request,
            messages(application)
          ).toString
      }
    }

    "must redirect a page beyond the last page to the last page" in {

      val answers     = userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, vehiclesForSupplierOne(12))
      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val result = route(application, FakeRequest(GET, s"$vehiclesBoughtFromSupplierRoute?page=5")).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual vehicledetails.routes.VehiclesBoughtFromSupplierController
          .onPageLoad(testDraftId, supplierNumber, 2)
          .url
      }
    }

    "must return OK with the 100 vehicle limit inset for a GET when there are 100 vehicles" in {

      val answers     = userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, vehiclesForSupplierOne(100))
      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val request = FakeRequest(GET, vehiclesBoughtFromSupplierRoute)
        val result  = route(application, request).value

        val view      = application.injector.instanceOf[VehiclesBoughtFromSupplierView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        val unfinished = unfinishedRows(100)

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(testDraftId, form, Pager.page(unfinished, 1), pageUrl, None, supplierNumber, appConfig.personalTransportUnitUrl, true)(
            request,
            messages(application)
          ).toString
      }
    }

    "must redirect to AVD13.0 for a POST when there are already 100 vehicles, regardless of form input" in {

      val answers     = userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, vehiclesForSupplierOne(100))
      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val result = route(application, FakeRequest(POST, vehiclesBoughtFromSupplierRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId).url
      }
    }

    "must list a vehicle with no VIN as incomplete with a link back to C-AVD2.0 for a GET" in {

      val answers = userAnswersWithGuardData
        .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
        .unsafeSet(AddVehicleTypePage(VehicleNumber(1)), AddVehicleType.Car)
        .unsafeSet(AddVehicleDetailsCarPage(VehicleNumber(1)), AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "BodyType"))
        .unsafeSet(NumberOfVehiclesPage(VehicleNumber(1)), NumberOfVehicles(OneMultiVehicle.More, Some(3)))

      val application = applicationBuilder(userAnswers = Some(answers)).build()

      running(application) {
        val request = FakeRequest(GET, vehiclesBoughtFromSupplierRoute)

        val result = route(application, request).value

        val view      = application.injector.instanceOf[VehiclesBoughtFromSupplierView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        val incomplete = VehicleVinSummary(
          VehicleNumber(1),
          None,
          "Make Model Derivative Trim BodyType",
          Some(vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, supplierNumber, VehicleNumber(1)))
        )

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(testDraftId, form, Pager.page(Seq(incomplete), 1), pageUrl, None, supplierNumber, appConfig.personalTransportUnitUrl, false)(
            request,
            messages(application)
          ).toString
      }
    }

  }

}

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
import forms.AdditionalVehicleFormProvider
import models.{AddVehicleDetailsCar, AddVehicleType, AgentSelectedClient, CheckMode, DraftId, ImportNumber, NormalMode, NumberOfVehicles, OneMultiVehicle, UserAnswers, VehicleNumber, VehicleVinSummary}
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{AgentSelectedClientPage, DraftIdPage, ValidatedVinListPage}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.introduction.AmendSubmittedNotificationPage
import pages.sections.vehicledetails.{AddVehicleDetailsCarPage, AddVehicleTypePage, ImportEntryDatePage, ImportEntryNumberPage, NumberOfVehiclesPage, VehicleIdentificationNumberPage}
import play.api.Application
import play.api.data.Form
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.AllVehiclesQuery
import repositories.SessionRepository
import viewmodels.Pager
import views.html.AddVehicleByImportEntryView

import java.time.LocalDate
import scala.concurrent.Future

class AddVehicleByImportEntryControllerSpec extends SpecBase with MockitoSugar {

  val importNumber = ImportNumber(1)

  val form: Form[Boolean] = new AdditionalVehicleFormProvider()()

  lazy val addVehicleByImportEntryRoute =
    vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, importNumber).url

  lazy val importTwoRoute =
    vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, ImportNumber(2)).url

  val userAnswersWithGuardData: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehicleFromEuPage, false)
    .unsafeSet(ImportEntryNumberPage(importNumber), "12GB3456ACD789EF21")
    .unsafeSet(ImportEntryDatePage(importNumber), LocalDate.of(2026, 3, 27))

  private val carDescription = "Ford Focus 1.0 EcoBoost Titanium Hatchback"

  private def withCarDetails(answers: UserAnswers, vehicle: Int): UserAnswers =
    answers
      .unsafeSet(AddVehicleTypePage(VehicleNumber(vehicle)), AddVehicleType.Car)
      .unsafeSet(AddVehicleDetailsCarPage(VehicleNumber(vehicle)), AddVehicleDetailsCar("Ford", "Focus", "1.0 EcoBoost", "Titanium", "Hatchback"))

  private def withOneCar(answers: UserAnswers, vehicle: Int, vin: String): UserAnswers =
    withCarDetails(answers, vehicle)
      .unsafeSet(NumberOfVehiclesPage(VehicleNumber(vehicle)), NumberOfVehicles(OneMultiVehicle.One, None))
      .unsafeSet(VehicleIdentificationNumberPage(VehicleNumber(vehicle)), vin)

  private def expectedRow(vehicle: Int, vin: String): VehicleVinSummary =
    VehicleVinSummary(VehicleNumber(vehicle), Some(vin), carDescription)

  private val oneCarOnImport: UserAnswers =
    withOneCar(userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1))), 1, "1ABCD2E03FG456789")

  private val oneCarOnEachOfTwoImports: UserAnswers =
    withOneCar(
      withOneCar(
        userAnswersWithGuardData.unsafeSet(
          AllVehiclesQuery,
          Map("1" -> Json.obj("importNumber" -> 1), "2" -> Json.obj("importNumber" -> 2))
        ),
        1,
        "1ABCD2E03FG456789"
      ),
      2,
      "9ZYXW8V76UT543210"
    )

  private val twelveCarsOnImport: UserAnswers =
    (1 to 12).foldLeft(
      userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, (1 to 12).map(n => n.toString -> Json.obj("importNumber" -> 1)).toMap)
    )((answers, n) => withOneCar(answers, n, f"VIN$n%014d"))

  private val twelveCarRows: List[VehicleVinSummary] = (1 to 12).toList.map(n => expectedRow(n, f"VIN$n%014d"))

  private def vehicleForImport(importNum: Int, invoiceNumber: String) =
    Json.obj("importNumber" -> importNum, "details" -> Json.obj("purchaseInvoiceNumber" -> invoiceNumber))

  private val oneHundredCarsOnImport: UserAnswers =
    userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, (1 to 100).map(n => n.toString -> vehicleForImport(1, "INV-001")).toMap)

  private def listView(
    application: Application,
    request: FakeRequest[?],
    rows: List[VehicleVinSummary],
    page: Int = 1,
    formToRender: Form[Boolean] = form,
    vehicleLimitReached: Boolean = false
  ) =
    application.injector
      .instanceOf[AddVehicleByImportEntryView]
      .apply(testDraftId, "12GB3456ACD789EF21", importNumber, formToRender, Pager.page(rows, page), vehicleLimitReached)(
        request,
        messages(application)
      )
      .toString

  private def applicationFor(
    identifierAction: Class[? <: IdentifierAction],
    userAnswers: UserAnswers = userAnswersWithGuardData
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(Some(userAnswers)))
      )
      .build()

  private def mockSessionRepository(userAnswers: UserAnswers): SessionRepository = {
    val repo = mock[SessionRepository]
    when(repo.setPage(any(), any(), any())(any())).thenReturn(Future.successful(userAnswers))
    repo
  }

  private def applicationForSubmit(userAnswers: UserAnswers, repo: SessionRepository): Application =
    applicationBuilderWithVatTrader(userAnswers = Some(userAnswers))
      .overrides(bind[SessionRepository].toInstance(repo))
      .build()

  "AddVehicleByImportEntryController" - {

    "onPageLoad" - {

      "must return OK and the add vehicle view with import entry 12GB3456ACD789EF21 for a VAT organisation GET when the import has no vehicles" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(userAnswersWithGuardData)).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleByImportEntryRoute)

          val result = route(application, request).value

          val view = application.injector.instanceOf[AddVehicleByImportEntryView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(testDraftId, "12GB3456ACD789EF21", importNumber, form, Pager.page(Nil, 1), false)(
            request,
            messages(application)
          ).toString
        }
      }

      "must return OK with the 100 vehicle limit inset for a GET when there are 100 vehicles" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(oneHundredCarsOnImport)).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleByImportEntryRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          val unfinished = (1 to 100).toList.map { n =>
            VehicleVinSummary(
              VehicleNumber(n),
              None,
              "",
              Some(vehicledetails.routes.DateOfFirstRegistrationKnownController.onPageLoad(testDraftId, importNumber, VehicleNumber(n), CheckMode))
            )
          }

          contentAsString(result) mustEqual listView(application, request, unfinished, vehicleLimitReached = true)
        }
      }

      "must list a single vehicle on the import with its VIN and the inset description" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(oneCarOnImport)).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleByImportEntryRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual listView(application, request, List(expectedRow(1, "1ABCD2E03FG456789")))
        }
      }

      "must list each of the multiplied vehicles against its own vehicle number" in {

        val vins    = List("VIN0000000000001", "VIN0000000000002", "VIN0000000000003")
        val rows    = vins.zipWithIndex.map { case (vin, index) => expectedRow(index + 1, vin) }
        val answers = rows.foldLeft(
          userAnswersWithGuardData
            .unsafeSet(AllVehiclesQuery, rows.map(_.vehicleNumber.value.toString -> Json.obj("importNumber" -> 1)).toMap)
            .unsafeSet(NumberOfVehiclesPage(VehicleNumber(1)), NumberOfVehicles(OneMultiVehicle.More, Some(3)))
            .unsafeSet(ValidatedVinListPage, vins)
        )((answers, row) =>
          withCarDetails(answers, row.vehicleNumber.value).unsafeSet(VehicleIdentificationNumberPage(row.vehicleNumber), row.vin.value)
        )

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answers)).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleByImportEntryRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual listView(application, request, rows)
        }
      }

      "must list an amendment vehicle that never answered how many vehicles" in {

        val answers =
          withCarDetails(userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1))), 1)
            .unsafeSet(AmendSubmittedNotificationPage, true)
            .unsafeSet(VehicleIdentificationNumberPage(VehicleNumber(1)), "1ABCD2E03FG456789")

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answers)).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleByImportEntryRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual listView(application, request, List(expectedRow(1, "1ABCD2E03FG456789")))
        }
      }

      "must not list vehicles that belong to another import" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(oneCarOnEachOfTwoImports)).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleByImportEntryRoute)
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual listView(application, request, List(expectedRow(1, "1ABCD2E03FG456789")))
        }
      }

      "must list the import's vehicle with no VIN yet as incomplete with a link back to C-AVD2.0" in {

        val answers =
          withCarDetails(userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1))), 1)
            .unsafeSet(NumberOfVehiclesPage(VehicleNumber(1)), NumberOfVehicles(OneMultiVehicle.One, None))

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answers)).build()

        running(application) {
          val request = FakeRequest(GET, addVehicleByImportEntryRoute)
          val result  = route(application, request).value

          val incomplete = VehicleVinSummary(
            VehicleNumber(1),
            None,
            carDescription,
            Some(vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, importNumber, VehicleNumber(1)))
          )

          status(result) mustEqual OK
          contentAsString(result) mustEqual listView(application, request, List(incomplete))
        }
      }

      "must show the second page of vehicles for page 2" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(twelveCarsOnImport)).build()

        running(application) {
          val request = FakeRequest(GET, s"$addVehicleByImportEntryRoute?page=2")
          val result  = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) mustEqual listView(application, request, twelveCarRows, page = 2)
        }
      }

      "must redirect a page beyond the last page to the last page" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(twelveCarsOnImport)).build()

        running(application) {
          val result = route(application, FakeRequest(GET, s"$addVehicleByImportEntryRoute?page=5")).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.AddVehicleByImportEntryController
            .onPageLoad(testDraftId, importNumber, 2)
            .url
        }
      }

      "must return OK for a GET from an agent without agent enrolment" in {

        val application = applicationFor(classOf[FakeAgentNoEnrolmentsIdentifierAction])

        running(application) {
          status(route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value) mustEqual OK
        }
      }

      "must return OK for a GET from an agent with the agent enrolment" in {

        val application = applicationFor(classOf[FakeAgentIdentifierAction])

        running(application) {
          status(route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value) mustEqual OK
        }
      }

      "must return OK for a GET from an agent with a client selected" in {

        val answersWithClient =
          userAnswersWithGuardData.unsafeSet(AgentSelectedClientPage, AgentSelectedClient(vrn = "123456789", name = Some("Company 1 Ltd")))

        val application = applicationFor(classOf[FakeAgentIdentifierAction], answersWithClient)

        running(application) {
          status(route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value) mustEqual OK
        }
      }

      "must redirect a GET to Unauthorised for a non-VAT organisation" in {

        val application = applicationFor(classOf[FakeOrganisationIdentifierAction])

        running(application) {
          val result = route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect a GET to Unauthorised for a private individual" in {

        val application = applicationFor(classOf[FakeIdentifierAction])

        running(application) {
          val result = route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect a GET to Unauthorised when IQ1.0 was answered Yes" in {

        val answersIq1Yes = userAnswersWithGuardData.unsafeSet(VehicleFromEuPage, true)

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersIq1Yes)).build()

        running(application) {
          val result = route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect a GET to Unauthorised when import 1 has no import entry number in session" in {

        val answersWithoutNumber = userAnswersWithGuardData.remove(ImportEntryNumberPage(importNumber)).success.value

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithoutNumber)).build()

        running(application) {
          val result = route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect a GET to Unauthorised when import 2 is not in the session" in {

        val application = applicationBuilderWithVatTrader(userAnswers = Some(userAnswersWithGuardData)).build()

        running(application) {
          val result = route(application, FakeRequest(GET, importTwoRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect a GET to Unauthorised when there is no draftId in session" in {

        val answersWithoutDraftId = userAnswersWithGuardData.remove(DraftIdPage).success.value

        val application = applicationBuilderWithVatTrader(userAnswers = Some(answersWithoutDraftId)).build()

        running(application) {
          val result = route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect a GET to Unauthorised when there is no session data" in {

        val application = applicationBuilderWithVatTrader(userAnswers = None).build()

        running(application) {
          val result = route(application, FakeRequest(GET, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }
    }

    "onSubmit" - {

      "must redirect a POST to AVD-IE4.0 for vehicle 1 against import 1" in {

        val application = applicationForSubmit(userAnswersWithGuardData, mockSessionRepository(userAnswersWithGuardData))

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            vehicledetails.routes.DateOfFirstRegistrationKnownController.onPageLoad(testDraftId, importNumber, VehicleNumber(1), NormalMode).url
        }
      }

      "must save vehicle 1 to the session against import 1 for a POST" in {

        val repo        = mockSessionRepository(userAnswersWithGuardData)
        val application = applicationForSubmit(userAnswersWithGuardData, repo)

        running(application) {
          route(application, FakeRequest(POST, addVehicleByImportEntryRoute)).value.futureValue

          verify(repo).setPage(any(), eqTo(AllVehiclesQuery), eqTo(Map("1" -> Json.obj("importNumber" -> 1))))(any())
        }
      }

      "must add the next vehicle to the import and go to the first registration question for it when Yes is selected" in {

        val answers     = oneCarOnEachOfTwoImports
        val repo        = mockSessionRepository(answers)
        val application = applicationForSubmit(answers, repo)

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleByImportEntryRoute).withFormUrlEncodedBody("value" -> "true")).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            vehicledetails.routes.DateOfFirstRegistrationKnownController.onPageLoad(testDraftId, importNumber, VehicleNumber(3), NormalMode).url
          verify(repo).setPage(
            any(),
            eqTo(AllVehiclesQuery),
            eqTo(answers.get(AllVehiclesQuery).value + ("3" -> Json.obj("importNumber" -> 1)))
          )(any())
        }
      }

      "must go to the vehicles brought from outside the UK and EU page without adding a vehicle when No is selected" in {

        val repo        = mockSessionRepository(oneCarOnImport)
        val application = applicationForSubmit(oneCarOnImport, repo)

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleByImportEntryRoute).withFormUrlEncodedBody("value" -> "false")).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(testDraftId, NormalMode).url
          verify(repo, never()).setPage(any(), any(), any())(any())
        }
      }

      "must redirect to the import vehicle details page for a POST when there are already 100 vehicles, regardless of form input" in {

        val application = applicationForSubmit(oneHundredCarsOnImport, mockSessionRepository(oneHundredCarsOnImport))

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(testDraftId, NormalMode).url
        }
      }

      "must return a Bad Request with the vehicle list when nothing is selected" in {

        val application = applicationForSubmit(oneCarOnImport, mockSessionRepository(oneCarOnImport))

        running(application) {
          val request = FakeRequest(POST, addVehicleByImportEntryRoute)
          val result  = route(application, request).value

          status(result) mustEqual BAD_REQUEST
          contentAsString(result) mustEqual
            listView(application, request, List(expectedRow(1, "1ABCD2E03FG456789")), formToRender = form.bind(Map.empty[String, String]))
          contentAsString(result) must include("Select yes if you need to add another vehicle")
        }
      }

      "must add another vehicle on Yes when the import's only vehicle has no VIN yet" in {

        val answers =
          withCarDetails(userAnswersWithGuardData.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1))), 1)
            .unsafeSet(NumberOfVehiclesPage(VehicleNumber(1)), NumberOfVehicles(OneMultiVehicle.One, None))

        val application = applicationForSubmit(answers, mockSessionRepository(answers))

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleByImportEntryRoute).withFormUrlEncodedBody("value" -> "true")).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual
            vehicledetails.routes.DateOfFirstRegistrationKnownController.onPageLoad(testDraftId, importNumber, VehicleNumber(2), NormalMode).url
        }
      }

      "must redirect a POST to Unauthorised for a non-VAT organisation" in {

        val application = applicationFor(classOf[FakeOrganisationIdentifierAction], oneCarOnImport)

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleByImportEntryRoute).withFormUrlEncodedBody("value" -> "true")).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }

      "must redirect a POST to Unauthorised when there is no draftId in session" in {

        val answersWithoutDraftId = userAnswersWithGuardData.remove(DraftIdPage).success.value

        val application = applicationForSubmit(answersWithoutDraftId, mockSessionRepository(answersWithoutDraftId))

        running(application) {
          val result = route(application, FakeRequest(POST, addVehicleByImportEntryRoute)).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
        }
      }
    }
  }
}

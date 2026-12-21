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
import models.*
import pages.{AgentSelectedClientPage, DraftIdPage}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.introduction.AmendSubmittedNotificationPage
import pages.sections.vehicledetails.{AddVehicleDetailsHeavyCommercialPage, AddVehicleTypePage, VehicleIdentificationNumberPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.mvc.Call
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllImportsQuery, AllSuppliersQuery, AllVehiclesQuery}
import views.html.AddingMultipleVehiclesErrorView

class AddingMultipleVehiclesErrorControllerSpec extends SpecBase {

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  lazy val supplierRoute =
    vehicledetails.routes.AddingMultipleVehiclesErrorController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber).url
  lazy val importRoute = vehicledetails.routes.AddingMultipleVehiclesErrorController.importOnPageLoad(testDraftId, importNumber, vehicleNumber).url
  lazy val halfAddedSupplierRoute =
    vehicledetails.routes.AddingMultipleVehiclesErrorController.supplierOnPageLoad(testDraftId, SupplierNumber(2), halfAddedVehicle).url
  lazy val halfAddedImportRoute =
    vehicledetails.routes.AddingMultipleVehiclesErrorController.importOnPageLoad(testDraftId, ImportNumber(2), halfAddedVehicle).url

  private def withVehicleDetails(answers: UserAnswers, number: VehicleNumber = vehicleNumber): UserAnswers =
    answers
      .unsafeSet(AddVehicleTypePage(number), AddVehicleType.Hcv)
      .unsafeSet(AddVehicleDetailsHeavyCommercialPage(number), AddVehicleDetailsHeavyCommercial("Make", "Model", "HcvType", "CabType"))

  private def withListedVehicle(answers: UserAnswers, number: VehicleNumber): UserAnswers =
    withVehicleDetails(answers, number).unsafeSet(VehicleIdentificationNumberPage(number), s"1ABCD2E03FG45670${number.value}")

  val supplierAnswers: UserAnswers = withVehicleDetails(
    emptyUserAnswers
      .unsafeSet(DraftIdPage, testDraftId)
      .unsafeSet(VehicleFromEuPage, true)
      .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
      .unsafeSet(
        AllVehiclesQuery,
        Map(
          "1" -> Json.obj("supplierNumber" -> 1, "details" -> Json.obj("bringingVehicleNI" -> true)),
          "2" -> Json.obj("supplierNumber" -> 1, "details" -> Json.obj("bringingVehicleNI" -> true))
        )
      )
  )

  val importAnswers: UserAnswers = withVehicleDetails(
    emptyUserAnswers
      .unsafeSet(DraftIdPage, testDraftId)
      .unsafeSet(VehicleFromEuPage, false)
      .unsafeSet(AllImportsQuery, Map("1" -> Json.obj("importEntryNumber" -> "123-456789A")))
      .unsafeSet(
        AllVehiclesQuery,
        Map(
          "1" -> Json.obj("importNumber" -> 1, "details" -> Json.obj("bringingVehicleNI" -> true)),
          "2" -> Json.obj("importNumber" -> 1, "details" -> Json.obj("bringingVehicleNI" -> true))
        )
      )
  )

  private val halfAddedVehicle = VehicleNumber(3)

  private val threeSupplierAnswers: UserAnswers = withVehicleDetails(
    supplierAnswers
      .unsafeSet(AllSuppliersQuery, (1 to 3).map(n => n.toString -> Json.obj("usePersonalDetailsAsSupplier" -> false)).toMap)
      .unsafeSet(
        AllVehiclesQuery,
        Map(
          "1" -> Json.obj("supplierNumber" -> 3),
          "2" -> Json.obj("supplierNumber" -> 1),
          "3" -> Json.obj("supplierNumber" -> 2),
          "4" -> Json.obj("supplierNumber" -> 2)
        )
      ),
    halfAddedVehicle
  )

  private val threeImportAnswers: UserAnswers = withVehicleDetails(
    importAnswers
      .unsafeSet(AllImportsQuery, (1 to 3).map(n => n.toString -> Json.obj("importEntryNumber" -> "123-456789A")).toMap)
      .unsafeSet(
        AllVehiclesQuery,
        Map(
          "1" -> Json.obj("importNumber" -> 3),
          "2" -> Json.obj("importNumber" -> 1),
          "3" -> Json.obj("importNumber" -> 2),
          "4" -> Json.obj("importNumber" -> 2)
        )
      ),
    halfAddedVehicle
  )

  private def applicationFor(
    identifierAction: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers]
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers))
      )
      .build()

  private def mustReturnOk(application: Application, url: String) =
    running(application) {
      status(route(application, FakeRequest(GET, url)).value) mustEqual OK
    }

  private def mustBeUnauthorised(application: Application, url: String) =
    running(application) {
      val result = route(application, FakeRequest(GET, url)).value

      status(result) mustEqual SEE_OTHER
      redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
    }

  private def mustLinkTo(application: Application, url: String, reviewVehiclesCall: Call) =
    running(application) {
      val request = FakeRequest(GET, url)
      val result  = route(application, request).value
      val view    = application.injector.instanceOf[AddingMultipleVehiclesErrorView]

      status(result) mustEqual OK
      contentAsString(result) mustEqual view(testDraftId, reviewVehiclesCall)(request, messages(application)).toString
    }

  private val agentClient = AgentSelectedClient(vrn = "123456789", name = Some("Company 1 Ltd"))

  "AddingMultipleVehiclesErrorController" - {

    "supplier journey" - {
      "must return OK and the correct view with the link to the AVD12.0 for a GET" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers))

        running(application) {
          val request = FakeRequest(GET, supplierRoute)
          val result  = route(application, request).value
          val view    = application.injector.instanceOf[AddingMultipleVehiclesErrorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(
            testDraftId,
            vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, supplierNumber)
          )(request, messages(application)).toString
        }
      }

      "must return OK for a GET from a private individual" in {
        mustReturnOk(applicationFor(classOf[FakeIdentifierAction], Some(supplierAnswers)), supplierRoute)
      }

      "must return OK for a GET from a non-VAT organisation" in {
        mustReturnOk(applicationFor(classOf[FakeOrganisationIdentifierAction], Some(supplierAnswers)), supplierRoute)
      }

      "must return OK for a GET from a VAT organisation" in {
        mustReturnOk(applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers)), supplierRoute)
      }

      "must return OK for a GET from an agent with the agent enrolment" in {
        mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(supplierAnswers)), supplierRoute)
      }

      "must return OK for a GET from an agent without agent enrolment" in {
        mustReturnOk(applicationFor(classOf[FakeAgentNoEnrolmentsIdentifierAction], Some(supplierAnswers)), supplierRoute)
      }

      "must return OK for a GET from an agent with a client selected" in {
        mustReturnOk(
          applicationFor(classOf[FakeAgentIdentifierAction], Some(supplierAnswers.unsafeSet(AgentSelectedClientPage, agentClient))),
          supplierRoute
        )
      }

      "must redirect to Unauthorised for a GET if no existing session data is found" in {
        mustBeUnauthorised(applicationFor(classOf[FakeVatTraderIdentifierAction], None), supplierRoute)
      }

      "must redirect to Unauthorised for a GET if no draft is in progress" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers.remove(DraftIdPage).success.value)),
          supplierRoute
        )
      }

      "must redirect to Unauthorised for a GET if the user is amending a submitted notification" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers.unsafeSet(AmendSubmittedNotificationPage, true))),
          supplierRoute
        )
      }

      "must redirect to Unauthorised for a GET if the vehicle was not brought from the EU" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers.unsafeSet(VehicleFromEuPage, false))),
          supplierRoute
        )
      }

      "must redirect to Unauthorised for a GET if the supplier number in the URL is not one of the user's suppliers in session" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(supplierAnswers)),
          vehicledetails.routes.AddingMultipleVehiclesErrorController.supplierOnPageLoad(testDraftId, SupplierNumber(2), vehicleNumber).url
        )
      }

      "must redirect to Unauthorised for a GET if the vehicle type details are missing" in {
        mustBeUnauthorised(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(supplierAnswers.remove(AddVehicleDetailsHeavyCommercialPage(vehicleNumber)).success.value)
          ),
          supplierRoute
        )
      }

      "must redirect to Unauthorised for a GET if there is only one vehicle in the notification" in {
        val answers = supplierAnswers.unsafeSet(
          AllVehiclesQuery,
          Map("1" -> Json.obj("supplierNumber" -> 1, "details" -> Json.obj("bringingVehicleNI" -> true)))
        )

        mustBeUnauthorised(applicationFor(classOf[FakeVatTraderIdentifierAction], Some(withVehicleDetails(answers))), supplierRoute)
      }

      "must link to the lowest numbered supplier with listed vehicles when the current supplier has none" in {
        mustLinkTo(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(withListedVehicle(withListedVehicle(threeSupplierAnswers, VehicleNumber(1)), VehicleNumber(2)))
          ),
          halfAddedSupplierRoute,
          vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, SupplierNumber(1))
        )
      }

      "must skip a supplier whose vehicles have no VIN when choosing the supplier to link to" in {
        mustLinkTo(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(withVehicleDetails(withListedVehicle(threeSupplierAnswers, VehicleNumber(1)), VehicleNumber(2)))
          ),
          halfAddedSupplierRoute,
          vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, SupplierNumber(3))
        )
      }

      "must link to the current supplier when it already has a listed vehicle" in {
        mustLinkTo(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(withListedVehicle(withListedVehicle(threeSupplierAnswers, VehicleNumber(2)), VehicleNumber(4)))
          ),
          halfAddedSupplierRoute,
          vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, SupplierNumber(2))
        )
      }

      "must link to the current supplier when no supplier has a listed vehicle" in {
        mustLinkTo(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(withVehicleDetails(threeSupplierAnswers, VehicleNumber(2)))),
          halfAddedSupplierRoute,
          vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(testDraftId, SupplierNumber(2))
        )
      }
    }

    "import journey" - {
      "must return OK and the correct view with the link to the import's vehicle list for a GET" in {
        val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers))

        running(application) {
          val request = FakeRequest(GET, importRoute)
          val result  = route(application, request).value
          val view    = application.injector.instanceOf[AddingMultipleVehiclesErrorView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(
            testDraftId,
            vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, importNumber)
          )(
            request,
            messages(application)
          ).toString
        }
      }

      "must return OK for a GET from a VAT organisation" in {
        mustReturnOk(applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must return OK for a GET from an agent with the agent enrolment" in {
        mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must return OK for a GET from an agent without agent enrolment" in {
        mustReturnOk(applicationFor(classOf[FakeAgentNoEnrolmentsIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must return OK for a GET from an agent with a client selected" in {
        mustReturnOk(
          applicationFor(classOf[FakeAgentIdentifierAction], Some(importAnswers.unsafeSet(AgentSelectedClientPage, agentClient))),
          importRoute
        )
      }

      "must redirect to Unauthorised for a GET from a private individual" in {
        mustBeUnauthorised(applicationFor(classOf[FakeIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must redirect to Unauthorised for a GET from a non-VAT organisation" in {
        mustBeUnauthorised(applicationFor(classOf[FakeOrganisationIdentifierAction], Some(importAnswers)), importRoute)
      }

      "must redirect to Unauthorised for a GET if the user is amending a submitted notification" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers.unsafeSet(AmendSubmittedNotificationPage, true))),
          importRoute
        )
      }

      "must redirect to Unauthorised for a GET if the vehicle was brought from the EU" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers.unsafeSet(VehicleFromEuPage, true))),
          importRoute
        )
      }

      "must redirect to Unauthorised for a GET if the import number in the URL is not one of the user's imports" in {
        mustBeUnauthorised(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers)),
          vehicledetails.routes.AddingMultipleVehiclesErrorController.importOnPageLoad(testDraftId, ImportNumber(2), vehicleNumber).url
        )
      }

      "must redirect to Unauthorised for a GET if there is only one vehicle in the notification" in {
        val answers = importAnswers.unsafeSet(
          AllVehiclesQuery,
          Map("1" -> Json.obj("importNumber" -> 1, "details" -> Json.obj("bringingVehicleNI" -> true)))
        )

        mustBeUnauthorised(applicationFor(classOf[FakeVatTraderIdentifierAction], Some(withVehicleDetails(answers))), importRoute)
      }

      "must link to the lowest numbered import with listed vehicles when the current import has none" in {
        mustLinkTo(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(withListedVehicle(withListedVehicle(threeImportAnswers, VehicleNumber(1)), VehicleNumber(2)))
          ),
          halfAddedImportRoute,
          vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, ImportNumber(1))
        )
      }

      "must skip an import whose vehicles have no VIN when choosing the import to link to" in {
        mustLinkTo(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(withVehicleDetails(withListedVehicle(threeImportAnswers, VehicleNumber(1)), VehicleNumber(2)))
          ),
          halfAddedImportRoute,
          vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, ImportNumber(3))
        )
      }

      "must link to the current import when it already has a listed vehicle" in {
        mustLinkTo(
          applicationFor(
            classOf[FakeVatTraderIdentifierAction],
            Some(withListedVehicle(withListedVehicle(threeImportAnswers, VehicleNumber(2)), VehicleNumber(4)))
          ),
          halfAddedImportRoute,
          vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, ImportNumber(2))
        )
      }

      "must link to the current import when no import has a listed vehicle" in {
        mustLinkTo(
          applicationFor(classOf[FakeVatTraderIdentifierAction], Some(withVehicleDetails(threeImportAnswers, VehicleNumber(2)))),
          halfAddedImportRoute,
          vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(testDraftId, ImportNumber(2))
        )
      }
    }
  }
}

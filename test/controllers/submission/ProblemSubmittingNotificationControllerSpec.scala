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

package controllers.submission

import base.SpecBase
import com.google.inject.name.Names
import config.FrontendAppConfig
import controllers.actions.*
import controllers.{routes, submission}
import models.{AddVehicleType, Address, AgentSelectedClient, BusinessOrPrivateIndividual, ContactNumbers, Country, ImportNumber, NameDetails, PurchaserOrOnBehalf, SectionStatus, SupplierNumber, UserAnswers, VatNumberDetails, VehicleNumber}
import pages.sections.initialquestions.*
import pages.sections.notifieraddress.AddressPage
import pages.sections.notifierdetails.{BusinessNamePage, EmailAddressPage, NameDetailsPage, PhoneNumberPage}
import pages.sections.purchaseraddress.PurchaserAddressPage
import pages.sections.purchaserdetails.PurchaserNamePage
import pages.sections.supplierdetails.{SupplierBusinessNamePage, SupplierBusinessOrIndividualPage, SupplierVatRegistrationNumberPage}
import pages.sections.vehicledetails.{AddVehicleTypePage, ImportEntryDatePage, ImportEntryNumberPage}
import pages.{AgentSelectedClientPage, DraftIdPage, SavedSectionsPage, VehiclesSectionStatusPage}
import play.api.Application
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.Json
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import queries.{AllSuppliersQuery, AllVehiclesQuery}
import services.UserDataService
import views.html.ProblemSubmittingNotificationView

import java.time.LocalDate

class ProblemSubmittingNotificationControllerSpec extends SpecBase {

  lazy val problemSubmittingRoute = submission.routes.ProblemSubmittingNotificationController.onPageLoad(testDraftId).url

  val supplierNumber = SupplierNumber(1)
  val importNumber   = ImportNumber(1)
  val vehicleNumber  = VehicleNumber(1)

  val address = Address(Seq("1 Street", "Town"), Some("AA1 1AA"), Country("GB", "United Kingdom"))

  val completedAnswers: UserAnswers = emptyUserAnswers
    .unsafeSet(DraftIdPage, testDraftId)
    .unsafeSet(VehiclesSectionStatusPage, SectionStatus.Completed)
    .unsafeSet(SavedSectionsPage, UserDataService.sectionsSavedFromTaskList)
    .unsafeSet(PhoneNumberPage, ContactNumbers(Some("0123456789"), None))
    .unsafeSet(EmailAddressPage, "test@example.com")

  val supplierAnswers: UserAnswers = completedAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(AllSuppliersQuery, Map("1" -> Json.obj("usePersonalDetailsAsSupplier" -> false)))
    .unsafeSet(SupplierBusinessOrIndividualPage(supplierNumber), BusinessOrPrivateIndividual.Business)
    .unsafeSet(SupplierBusinessNamePage(supplierNumber), "Supplier Company 1 Ltd")
    .unsafeSet(SupplierVatRegistrationNumberPage(supplierNumber), VatNumberDetails("FR", "12345678901"))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)

  val importAnswers: UserAnswers = completedAnswers
    .unsafeSet(VehicleFromEuPage, false)
    .unsafeSet(VehicleBusinessUsePage, true)
    .unsafeSet(ImportEntryNumberPage(importNumber), "12GB3456ACD789EF21")
    .unsafeSet(ImportEntryDatePage(importNumber), LocalDate.of(2026, 4, 10))
    .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))
    .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Car)

  val vatOrganisationAnswers: UserAnswers = supplierAnswers
    .unsafeSet(VehicleBusinessUsePage, true)

  val privateIndividualAnswers: UserAnswers = supplierAnswers
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
    .unsafeSet(NameDetailsPage, NameDetails("Mr", "FirstName", "LastName"))
    .unsafeSet(AddressPage, address)

  val nonVatOrganisationAnswers: UserAnswers = supplierAnswers
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
    .unsafeSet(BusinessNamePage, "Company 1 Ltd")
    .unsafeSet(AddressPage, address)

  val agentAnswers: UserAnswers = supplierAnswers
    .unsafeSet(PurchaserNamePage, NameDetails("Mr", "PurchaserFirstName", "PurchaserLastName"))
    .unsafeSet(PurchaserAddressPage, address)

  private val agentClient = AgentSelectedClient(vrn = "123456789", name = Some("Company 1 Ltd"))

  val agentWithClientAnswers: UserAnswers = supplierAnswers
    .unsafeSet(AgentSelectedClientPage, agentClient)
    .unsafeSet(AgentClientVehicleBusinessUsePage, true)

  private def applicationFor(identifierAction: Class[? <: IdentifierAction], userAnswers: Option[UserAnswers]): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers))
      )
      .build()

  private def mustReturnOk(application: Application) =
    running(application) {
      status(route(application, FakeRequest(GET, problemSubmittingRoute)).value) mustEqual OK
    }

  private def mustBeUnauthorised(application: Application) =
    running(application) {
      val result = route(application, FakeRequest(GET, problemSubmittingRoute)).value

      status(result) mustEqual SEE_OTHER
      redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
    }

  "ProblemSubmittingNotificationController" - {

    "must return OK and the correct view for a GET" in {
      val application = applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers))

      running(application) {
        val request   = FakeRequest(GET, problemSubmittingRoute)
        val result    = route(application, request).value
        val view      = application.injector.instanceOf[ProblemSubmittingNotificationView]
        val appConfig = application.injector.instanceOf[FrontendAppConfig]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(testDraftId, appConfig.vatOnlineServicesTechnicalSupportUrl)(request, messages(application)).toString
      }
    }

    "must return OK for a GET when IQ1.0 was answered No" in {
      mustReturnOk(applicationFor(classOf[FakeVatTraderIdentifierAction], Some(importAnswers)))
    }

    "must return OK for a GET from a private individual" in {
      mustReturnOk(applicationFor(classOf[FakeIdentifierAction], Some(privateIndividualAnswers)))
    }

    "must return OK for a GET from a non-VAT organisation" in {
      mustReturnOk(applicationFor(classOf[FakeOrganisationIdentifierAction], Some(nonVatOrganisationAnswers)))
    }

    "must return OK for a GET from an agent without a client selected" in {
      mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(agentAnswers)))
    }

    "must return OK for a GET from an agent with a client selected" in {
      mustReturnOk(applicationFor(classOf[FakeAgentIdentifierAction], Some(agentWithClientAnswers)))
    }

    "must redirect to Unauthorised for a GET if no draft is in session" in {
      mustBeUnauthorised(applicationFor(classOf[FakeVatTraderIdentifierAction], Some(vatOrganisationAnswers.remove(DraftIdPage).success.value)))
    }

    "must redirect to Unauthorised for a GET if a required section is not completed" in {
      mustBeUnauthorised(
        applicationFor(
          classOf[FakeVatTraderIdentifierAction],
          Some(vatOrganisationAnswers.unsafeSet(VehiclesSectionStatusPage, SectionStatus.Incomplete))
        )
      )
    }

    "must redirect to Unauthorised for a GET when auth check rejects user (OGD agent, user types 7 and 8)" in {
      mustBeUnauthorised(applicationFor(classOf[UnauthorisedIdentifierAction], Some(vatOrganisationAnswers)))
    }
  }
}

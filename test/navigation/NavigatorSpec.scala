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

package navigation

import base.SpecBase
import controllers.*
import models.*
import pages.*
import pages.sections.initialquestions.*
import pages.sections.introduction.{AmendSubmittedNotificationPage, NotDeregisteredPage}
import pages.sections.notifierdetails.*
import pages.sections.purchaseraddress.IsPurchaserAddressInTheUkPage
import pages.sections.purchaserdetails.{PurchaserBusinessNamePage, PurchaserNamePage}
import pages.sections.supplierdetails.*
import pages.sections.vehicledetails.*
import play.api.libs.json.Json
import queries.AllVehiclesQuery
import pages.sections.vehicledetails.{AddVehicleDetailsAgriculturalTractorPage, AddVehicleDetailsCarPage, AddVehicleTypePage, CountryOfFirstRegistrationPage, DateOfAvailabilityPage, DateOfFirstRegistrationKnownPage, DateOfFirstRegistrationPage, NoPurchaseInvoiceReasonPage, PaymentCurrencyPage, PurchaseInvoiceDatePage, PurchaseInvoiceNumberPage, TotalAmountPaidPage, VehicleDatesPage}

import java.time.LocalDate

class NavigatorSpec extends SpecBase {

  val navigator                = new Navigator
  val userAnswers: UserAnswers = UserAnswers("id").unsafeSet(DraftIdPage, testDraftId)

  val supplierVehicle: UserAnswers = userAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
  val importVehicle: UserAnswers   = userAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))

  "Navigator" - {

    "must route a page inside a notification to the draft whose record holds the answers" in {
      navigator.nextPage(PhoneNumberPage, NormalMode, userAnswers, NovaUserType.PrivateIndividual) mustBe
        notifierdetails.routes.EmailAddressController.onPageLoad(testDraftId, NormalMode)
    }

    "must send a page inside a notification to Journey Recovery when the answers have no draft" in {
      navigator.nextPage(PhoneNumberPage, NormalMode, UserAnswers("id"), NovaUserType.PrivateIndividual) mustBe
        routes.JourneyRecoveryController.onPageLoad()
    }

    "must route the initial questions within their draft" in {
      navigator.nextPage(VehicleBusinessUsePage, NormalMode, userAnswers, NovaUserType.VatRegisteredOrganisation) mustBe
        initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
    }

    "must go to Journey Recovery from an initial question with no draft" in {
      navigator.nextPage(VehicleBusinessUsePage, NormalMode, UserAnswers("id"), NovaUserType.VatRegisteredOrganisation) mustBe
        routes.JourneyRecoveryController.onPageLoad()
    }

    "in Normal mode" - {

      "must go from a page that doesn't exist in the route map to Index" in {
        case object UnknownPage extends Page
        navigator.nextPage(UnknownPage, NormalMode, userAnswers, NovaUserType.PrivateIndividual) mustBe routes.LandingPageController
          .onPageLoadForDraft(testDraftId)
      }

      "for a PrivateIndividual" - {

        "must go from VehicleFromEuPage to BusinessPrivateController when Yes is selected" in {
          val ua = userAnswers.set(VehicleFromEuPage, true).success.value
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            ua,
            NovaUserType.PrivateIndividual
          ) mustBe initialquestions.routes.BusinessPrivateController.onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to VehicleOutsideEUController when No is selected" in {
          val ua = userAnswers.set(VehicleFromEuPage, false).success.value
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            ua,
            NovaUserType.PrivateIndividual
          ) mustBe initialquestions.routes.VehicleOutsideEUController.onPageLoad(testDraftId)
        }

        "must go from VehicleFromEuPage to JourneyRecovery when no answer is found" in {
          navigator.nextPage(VehicleFromEuPage, NormalMode, userAnswers, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController
            .onPageLoad()
        }
      }

      "for a VatRegisteredOrganisation" - {

        "must go from VehicleFromEuPage to VehicleBusinessUseController when Yes is selected" in {
          val ua = userAnswers.set(VehicleFromEuPage, true).success.value
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            ua,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe initialquestions.routes.VehicleBusinessUseController
            .onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to VehicleBusinessUseController when No is selected" in {
          val ua = userAnswers.set(VehicleFromEuPage, false).success.value
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            ua,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe initialquestions.routes.VehicleBusinessUseController
            .onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to JourneyRecovery when no answer is found" in {
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            userAnswers,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe routes.JourneyRecoveryController.onPageLoad()
        }

        "must go from VehicleFromEuPage to VehicleBusinessUseController when the organisation is not deregistered" in {
          val ua = userAnswers.unsafeSet(NotDeregisteredPage, true).unsafeSet(VehicleFromEuPage, true)
          navigator.nextPage(VehicleFromEuPage, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            initialquestions.routes.VehicleBusinessUseController.onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to InitialQuestionsCheckYourAnswersController when a deregistered organisation selects Yes" in {
          val ua = userAnswers.unsafeSet(NotDeregisteredPage, false).unsafeSet(VehicleFromEuPage, true)
          navigator.nextPage(VehicleFromEuPage, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
        }

        "must go from VehicleFromEuPage to VehicleBusinessUseController for a deregistered organisation's notification saved before deregistration" in {
          val ua = userAnswers
            .unsafeSet(NotDeregisteredPage, false)
            .unsafeSet(VehicleBusinessUsePage, true)
            .unsafeSet(VehicleFromEuPage, false)
          navigator.nextPage(VehicleFromEuPage, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            initialquestions.routes.VehicleBusinessUseController.onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to VehicleOutsideEUController when a deregistered organisation selects No" in {
          val ua = userAnswers.unsafeSet(NotDeregisteredPage, false).unsafeSet(VehicleFromEuPage, false)
          navigator.nextPage(VehicleFromEuPage, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            initialquestions.routes.VehicleOutsideEUController.onPageLoad(testDraftId)
        }

        "must go from AboutYourDetailsPage to PhoneNumberController (AYD1.2) when OQ1.0 was answered yes" in {
          val ua = userAnswers.set(VehicleBusinessUsePage, true).success.value
          navigator.nextPage(
            AboutYourDetailsPage,
            NormalMode,
            ua,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe notifierdetails.routes.PhoneNumberController
            .onPageLoad(testDraftId, NormalMode)
        }

        "must go from AboutYourDetailsPage to correct next screen AddYourNamePage when OQ1.0 was answered no" in {
          val ua = userAnswers.set(VehicleBusinessUsePage, false).success.value
          navigator.nextPage(
            AboutYourDetailsPage,
            NormalMode,
            ua,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe notifierdetails.routes.AddYourNameController
            .onPageLoad(testDraftId, NormalMode)
        }

        "must go from AddYourNamePage to PhoneNumberController (AYD1.2)" in {
          val ua = userAnswers.set(NameDetailsPage, NameDetails("Mr", "John", "Smith")).success.value
          navigator.nextPage(
            NameDetailsPage,
            NormalMode,
            ua,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe notifierdetails.routes.PhoneNumberController
            .onPageLoad(testDraftId, NormalMode)
        }

        "must go from BusinessNamePage (AYD1.4) to PhoneNumberController (AYD1.2)" in {
          val ua = userAnswers.set(BusinessNamePage, "Acme Trading Co Ltd").success.value
          navigator.nextPage(BusinessNamePage, NormalMode, ua, NovaUserType.NonVatOrganisation) mustBe notifierdetails.routes.PhoneNumberController
            .onPageLoad(testDraftId, NormalMode)
        }

        "must go from PurchaserNamePage (APD1.0) to the purchaser details check your answers page (CYA4.0)" in {
          val ua = userAnswers.set(PurchaserNamePage, NameDetails("Mr", "John", "Smith")).success.value
          navigator.nextPage(
            PurchaserNamePage,
            NormalMode,
            ua,
            NovaUserType.PrivateIndividual
          ) mustBe purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController
            .onPageLoad(testDraftId)
        }

        "must go from AboutYourDetailsPage to JourneyRecovery when OQ1.0 has not been answered" in {
          navigator.nextPage(
            AboutYourDetailsPage,
            NormalMode,
            userAnswers,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe routes.JourneyRecoveryController
            .onPageLoad()
        }
      }

      "for an Agent with a selected client" - {

        val sampleClient = AgentSelectedClient(vrn = "GB123456789", name = Some("Acme Ltd"))

        val answersWithClient = userAnswers.set(AgentSelectedClientPage, sampleClient).success.value

        "must go from VehicleFromEuPage to AgentVehicleBusinessUseController when Yes is selected" in {
          val ua = answersWithClient.set(VehicleFromEuPage, true).success.value
          navigator.nextPage(VehicleFromEuPage, NormalMode, ua, NovaUserType.Agent) mustBe initialquestions.routes.AgentVehicleBusinessUseController
            .onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to AgentVehicleBusinessUseController when No is selected" in {
          val ua = answersWithClient.set(VehicleFromEuPage, false).success.value
          navigator.nextPage(VehicleFromEuPage, NormalMode, ua, NovaUserType.Agent) mustBe initialquestions.routes.AgentVehicleBusinessUseController
            .onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to JourneyRecovery when no answer is found" in {
          navigator.nextPage(VehicleFromEuPage, NormalMode, answersWithClient, NovaUserType.Agent) mustBe routes.JourneyRecoveryController
            .onPageLoad()
        }
      }

      "for an Agent without a selected client" - {

        "must go from VehicleFromEuPage to BusinessPrivateController when Yes is selected" in {
          val ua = userAnswers.set(VehicleFromEuPage, true).success.value
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            ua,
            NovaUserType.Agent
          ) mustBe initialquestions.routes.BusinessPrivateController.onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to BusinessPrivateController when No is selected" in {
          val ua = userAnswers.set(VehicleFromEuPage, false).success.value
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            ua,
            NovaUserType.Agent
          ) mustBe initialquestions.routes.BusinessPrivateController.onPageLoad(testDraftId, NormalMode)
        }
      }

      "for a NonVatOrganisation" - {

        "must go from VehicleFromEuPage to BusinessPrivateController when Yes is selected" in {
          val ua = userAnswers.set(VehicleFromEuPage, true).success.value
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            ua,
            NovaUserType.NonVatOrganisation
          ) mustBe initialquestions.routes.BusinessPrivateController.onPageLoad(testDraftId, NormalMode)
        }

        "must go from VehicleFromEuPage to VehicleOutsideEUController when No is selected" in {
          val ua = userAnswers.set(VehicleFromEuPage, false).success.value
          navigator.nextPage(
            VehicleFromEuPage,
            NormalMode,
            ua,
            NovaUserType.NonVatOrganisation
          ) mustBe initialquestions.routes.VehicleOutsideEUController
            .onPageLoad(testDraftId)
        }
      }

      "must go from VehicleBusinessUsePage OQ1.0 to InitialQuestionsCheckYourAnswersController" in {
        navigator.nextPage(
          VehicleBusinessUsePage,
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from AgentVehicleBusinessUsePage AQ1.0 to InitialQuestionsCheckYourAnswersController" in {
        navigator.nextPage(
          AgentClientVehicleBusinessUsePage,
          NormalMode,
          userAnswers,
          NovaUserType.Agent
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from BusinessPrivatePage IQ2.0 to PurchaserOrOnBehalfController" in {
        navigator.nextPage(
          BusinessOrPrivatePage,
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.PurchaserOrOnBehalfController
          .onPageLoad(testDraftId, NormalMode)
      }

      "must go from PurchaserOrOnBehalfPage IQ3.0 to InitialQuestionsCheckYourAnswersController when Purchaser is selected" in {
        val ua = userAnswers.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser).success.value
        navigator.nextPage(
          NotifyingAsPurchaserPage,
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from PurchaserOrOnBehalfPage to PurchaserBusinessOrIndividualController when OnBehalfOfPurchaser is selected" in {
        val ua = userAnswers.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser).success.value
        navigator.nextPage(
          NotifyingAsPurchaserPage,
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.PurchaserBusinessOrIndividualController.onPageLoad(testDraftId, NormalMode)
      }

      "must go from PurchaserOrOnBehalfPage to JourneyRecovery when no answer is found" in {
        navigator.nextPage(NotifyingAsPurchaserPage, NormalMode, userAnswers, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController
          .onPageLoad()
      }

      "must go from PurchaserBusinessOrIndividualPage to InitialQuestionsCheckYourAnswersController" in {
        val ua = userAnswers.set(PurchaserBusinessOrIndividualPage, PurchaserBusinessOrIndividual.NonVatRegisteredBusiness).success.value
        navigator.nextPage(
          PurchaserBusinessOrIndividualPage,
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from PhoneNumberPage to EmailAddressController (AYD1.3)" in {
        val ua = userAnswers.set(PhoneNumberPage, ContactNumbers(Some("01632 960 001"), None)).success.value
        navigator.nextPage(
          PhoneNumberPage,
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe notifierdetails.routes.EmailAddressController
          .onPageLoad(testDraftId, NormalMode)
      }

      "must go from EmailAddressPage to CYA2.0 - YourDetails check your answers" in {
        navigator.nextPage(
          EmailAddressPage,
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe notifierdetails.routes.YourDetailsCheckYourAnswersController
          .onPageLoad(testDraftId)
      }

      "must go from AddVehicleDetailsPage to the upload vehicle spreadsheet page when the user chose to upload a spreadsheet" in {
        val ua = userAnswers.set(AddVehicleDetailsPage, AddVehicleDetails.BySpreadsheet).success.value
        navigator.nextPage(
          AddVehicleDetailsPage,
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.UploadVehicleSpreadsheetController.onPageLoad(testDraftId)
      }

      "must go from AddVehicleDetailsPage AVD1.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          AddVehicleDetailsPage,
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddImportVehicleDetailsPage to the upload vehicle spreadsheet page when the user chose to upload a spreadsheet" in {
        val ua = userAnswers.set(AddImportVehicleDetailsPage, AddImportVehicleDetails.BySpreadsheet).success.value
        navigator.nextPage(
          AddImportVehicleDetailsPage,
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.UploadVehicleSpreadsheetController.onPageLoad(testDraftId)
      }

      "must go from AddImportVehicleDetailsPage AVD1.1 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          AddImportVehicleDetailsPage,
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from UsePersonalDetailsAsSupplierPage AVD-S1.0 to LandingPage when Yes is selected" in {
        val ua = userAnswers.set(UsePersonalDetailsAsSupplierPage(SupplierNumber(1)), true).success.value
        navigator.nextPage(
          UsePersonalDetailsAsSupplierPage(SupplierNumber(1)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(1))
      }

      "must go from UsePersonalDetailsAsSupplierPage AVD-S1.0 to SupplierBusinessOrIndividual AVD-S2.0 when No is selected" in {
        val ua = userAnswers.set(UsePersonalDetailsAsSupplierPage(SupplierNumber(2)), false).success.value
        navigator.nextPage(
          UsePersonalDetailsAsSupplierPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
      }

      "must go from UsePersonalDetailsAsSupplierPage AVD-S1.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          UsePersonalDetailsAsSupplierPage(SupplierNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from UsePurchaserDetailsAsSupplierPage AVD-S1.1 to LandingPage when Yes is selected" in {
        val ua = userAnswers.set(UsePurchaserDetailsAsSupplierPage(SupplierNumber(1)), true).success.value
        navigator.nextPage(
          UsePurchaserDetailsAsSupplierPage(SupplierNumber(1)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(1))
      }

      "must go from UsePurchaserDetailsAsSupplierPage AVD-S1.1 to SupplierBusinessOrIndividual AVD-S2.0 when No is selected" in {
        val ua = userAnswers.set(UsePurchaserDetailsAsSupplierPage(SupplierNumber(2)), false).success.value
        navigator.nextPage(
          UsePurchaserDetailsAsSupplierPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
      }

      "must go from UsePurchaserDetailsAsSupplierPage AVD-S1.1 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          UsePurchaserDetailsAsSupplierPage(SupplierNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from UseClientDetailsAsSupplierPage AVD-S1.2 to the supplier check your answers AVD-S9.0 when Yes is selected" in {
        val ua = userAnswers.set(UseClientDetailsAsSupplierPage(SupplierNumber(1)), true).success.value
        navigator.nextPage(
          UseClientDetailsAsSupplierPage(SupplierNumber(1)),
          NormalMode,
          ua,
          NovaUserType.Agent
        ) mustBe supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(1))
      }

      "must go from UseClientDetailsAsSupplierPage AVD-S1.2 to SupplierBusinessOrIndividual AVD-S2.0 when No is selected" in {
        val ua = userAnswers.set(UseClientDetailsAsSupplierPage(SupplierNumber(2)), false).success.value
        navigator.nextPage(
          UseClientDetailsAsSupplierPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.Agent
        ) mustBe supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
      }

      "must go from UseClientDetailsAsSupplierPage AVD-S1.2 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          UseClientDetailsAsSupplierPage(SupplierNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.Agent
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from IsSupplierVatRegisteredPage AVD-S8.0 to CheckSupplierDetails AVD-S9 when No is selected" in {
        val ua = userAnswers.set(IsSupplierVatRegisteredPage(SupplierNumber(2)), false).success.value
        navigator.nextPage(
          IsSupplierVatRegisteredPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(2))
      }

      "must go from IsSupplierVatRegisteredPage AVD-S8.0 to SupplierVatRegistrationDetails AVD-S8.1 when Yes is selected" in {
        val ua = userAnswers.set(IsSupplierVatRegisteredPage(SupplierNumber(2)), true).success.value
        navigator.nextPage(
          IsSupplierVatRegisteredPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierVatRegistrationDetailsController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
      }

      "must go from IsSupplierVatRegisteredPage AVD-S8.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          IsSupplierVatRegisteredPage(SupplierNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from SupplierVatRegistrationNumberPage AVD-S8.1 to CheckSupplierDetails AVD-S9 when continue is pressed" in {
        val ua = userAnswers.set(SupplierVatRegistrationNumberPage(SupplierNumber(2)), VatNumberDetails("FR", "AA123456789")).success.value
        navigator.nextPage(
          SupplierVatRegistrationNumberPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(2))
      }

      "must go from SupplierVatRegistrationNumberPage AVD-S8.1 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          SupplierVatRegistrationNumberPage(SupplierNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleDatesPage AVD3.0 to PurchaseInvoiceDate AVD4.0 for the supplier and vehicle in the URL" in {
        val ua = userAnswers.set(VehicleDatesPage(SupplierNumber(2), VehicleNumber(3)), Set(VehicleDates.PurchaseInvoiceDate)).success.value
        navigator.nextPage(
          VehicleDatesPage(SupplierNumber(2), VehicleNumber(3)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe vehicledetails.routes.PurchaseInvoiceDateController.onPageLoad(testDraftId, SupplierNumber(2), VehicleNumber(3), NormalMode)
      }

      "must go from PurchaseInvoiceDatePage AVD4.0 to PurchaseInvoiceNumber AVD4.1 when a date is entered" in {
        val ua = userAnswers.set(PurchaseInvoiceDatePage(SupplierNumber(1), VehicleNumber(1)), LocalDate.of(2026, 3, 27)).success.value
        navigator.nextPage(
          PurchaseInvoiceDatePage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe vehicledetails.routes.PurchaseInvoiceNumberController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from PurchaseInvoiceDatePage AVD4.0 to AVD4.1 for the supplier and vehicle in the URL" in {
        val ua = userAnswers.set(PurchaseInvoiceDatePage(SupplierNumber(2), VehicleNumber(3)), LocalDate.of(2026, 3, 27)).success.value
        navigator.nextPage(
          PurchaseInvoiceDatePage(SupplierNumber(2), VehicleNumber(3)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe vehicledetails.routes.PurchaseInvoiceNumberController.onPageLoad(testDraftId, SupplierNumber(2), VehicleNumber(3), NormalMode)
      }

      "must go from PurchaseInvoiceDatePage AVD4.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          PurchaseInvoiceDatePage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from PurchaseInvoiceNumberPage AVD4.1 to TotalAmountPaid AVD7.0" in {
        val ua = userAnswers
          .set(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), Set(VehicleDates.PurchaseInvoiceDate))
          .success
          .value
          .set(PurchaseInvoiceNumberPage(SupplierNumber(1), VehicleNumber(1)), "INV-001")
          .success
          .value
        navigator.nextPage(
          PurchaseInvoiceNumberPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe vehicledetails.routes.TotalAmountPaidController.onPageLoadSupplier(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from PurchaseInvoiceNumberPage AVD4.1 to JourneyRecovery when no invoice number is found" in {
        val ua = userAnswers
          .set(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), Set(VehicleDates.PurchaseInvoiceDate))
          .success
          .value
        navigator.nextPage(
          PurchaseInvoiceNumberPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleDatesPage AVD3.0 to DateOfFirstRegistration AVD5.1 when the date of first registration is selected" in {
        Seq(
          Set(VehicleDates.FirstRegistration, VehicleDates.MadeAvailable),
          Set(VehicleDates.FirstRegistration, VehicleDates.PurchaseInvoiceDate),
          Set(VehicleDates.FirstRegistration, VehicleDates.MadeAvailable, VehicleDates.PurchaseInvoiceDate)
        ).foreach { dates =>
          val ua = userAnswers.set(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), dates).success.value
          navigator.nextPage(
            VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)),
            NormalMode,
            ua,
            NovaUserType.PrivateIndividual
          ) mustBe vehicledetails.routes.DateOfFirstRegistrationController
            .supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
        }
      }

      "must go from VehicleDatesPage AVD3.0 to DateOfAvailability AVD5.0 when the vehicle was made available and there is an invoice" in {
        val ua = userAnswers
          .set(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), Set(VehicleDates.MadeAvailable, VehicleDates.PurchaseInvoiceDate))
          .success
          .value
        navigator.nextPage(
          VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe vehicledetails.routes.DateOfAvailabilityController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfAvailabilityPage AVD5.0 to PurchaseInvoiceDate AVD4.0 when the purchase invoice date was selected" in {
        val ua = userAnswers
          .set(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), Set(VehicleDates.MadeAvailable, VehicleDates.PurchaseInvoiceDate))
          .success
          .value
          .set(DateOfAvailabilityPage(SupplierNumber(1), VehicleNumber(1)), LocalDate.of(2026, 3, 27))
          .success
          .value
        navigator.nextPage(
          DateOfAvailabilityPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe vehicledetails.routes.PurchaseInvoiceDateController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfAvailabilityPage AVD5.0 to NoPurchaseInvoiceReason AVD6.0 when the purchase invoice date was not selected" in {
        val ua = userAnswers
          .set(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), Set(VehicleDates.FirstRegistration, VehicleDates.MadeAvailable))
          .success
          .value
          .set(DateOfAvailabilityPage(SupplierNumber(1), VehicleNumber(1)), LocalDate.of(2026, 3, 27))
          .success
          .value
        navigator.nextPage(
          DateOfAvailabilityPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe vehicledetails.routes.NoPurchaseInvoiceReasonController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfAvailabilityPage AVD5.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          DateOfAvailabilityPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to AVD5.1 for the vehicle's import when Yes is selected" in {
        val page = DateOfFirstRegistrationKnownPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.DateOfFirstRegistrationController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to AVD8.0 for the vehicle's import when No is selected" in {
        val page = DateOfFirstRegistrationKnownPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, false)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.AddVehicleTypeController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to JourneyRecovery when the vehicle has no import" in {
        val page = DateOfFirstRegistrationKnownPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          DateOfFirstRegistrationKnownPage(VehicleNumber(1)),
          NormalMode,
          importVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe
          routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from DateOfFirstRegistrationPage to the country of first registration page for the vehicle's supplier" in {
        val page = DateOfFirstRegistrationPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, LocalDate.of(2026, 3, 27))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.CountryOfFirstRegistrationController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfFirstRegistrationPage to the country of first registration page for the vehicle's import" in {
        val page = DateOfFirstRegistrationPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, LocalDate.of(2026, 3, 27))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.CountryOfFirstRegistrationController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfFirstRegistrationPage to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = DateOfFirstRegistrationPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, LocalDate.of(2026, 3, 27))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from DateOfFirstRegistrationPage to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          DateOfFirstRegistrationPage(VehicleNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from NoPurchaseInvoiceReasonPage AVD6.0 to TotalAmountPaid AVD7.0 when a reason is entered" in {
        val ua = userAnswers.set(NoPurchaseInvoiceReasonPage(SupplierNumber(1), VehicleNumber(1)), "No invoice was issued").success.value
        navigator.nextPage(
          NoPurchaseInvoiceReasonPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe vehicledetails.routes.TotalAmountPaidController.onPageLoadSupplier(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from NoPurchaseInvoiceReasonPage AVD6.0 to JourneyRecovery when no reason is found" in {
        navigator.nextPage(
          NoPurchaseInvoiceReasonPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from ImportEntryNumberPage AVD-IE1.0 for import 1 to AVD-IE2.0 for import 1" in {
        val ua = userAnswers.set(ImportEntryNumberPage(ImportNumber(1)), "12GB3456ACD789EF21").success.value
        navigator.nextPage(
          ImportEntryNumberPage(ImportNumber(1)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.ImportEntryDateController.onPageLoad(testDraftId, ImportNumber(1), NormalMode)
      }

      "must go from ImportEntryNumberPage AVD-IE1.0 to JourneyRecovery when import 1 has no import entry number" in {
        navigator.nextPage(
          ImportEntryNumberPage(ImportNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from ImportEntryDatePage AVD-IE2.0 for import 1 to AVD-IE2.1 for import 1" in {
        val ua = userAnswers.set(ImportEntryDatePage(ImportNumber(1)), LocalDate.of(2026, 3, 27)).success.value
        navigator.nextPage(
          ImportEntryDatePage(ImportNumber(1)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(testDraftId, ImportNumber(1))
      }

      "must go from ImportEntryDatePage AVD-IE2.0 to JourneyRecovery when import 1 has no import entry date" in {
        navigator.nextPage(
          ImportEntryDatePage(ImportNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from NotificationReferencePage AVD9.0 to VehicleIdentificationNumber AVD10.1 for the vehicle's supplier" in {
        val page = NotificationReferencePage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, "NOVA26E123456")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VehicleIdentificationNumberController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from NotificationReferencePage AVD9.0 to VehicleIdentificationNumber AVD10.1 for the vehicle's import" in {
        val page = NotificationReferencePage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, "NOVA26E123456")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VehicleIdentificationNumberController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from NotificationReferencePage AVD9.0 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = NotificationReferencePage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj())).unsafeSet(page, "NOVA26E123456")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleIdentificationNumberPage AVD10.1 to AVD10.2 for the vehicle's supplier" in {
        val page = VehicleIdentificationNumberPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, "1ABCD2E03FG456789")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VehicleRegistrationNumberKnownController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VehicleIdentificationNumberPage to the date of arrival page for the vehicle's import" in {
        val page = VehicleIdentificationNumberPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, "1ABCD2E03FG456789")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.DateOfArrivalController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VehicleIdentificationNumberPage AVD10.1 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = VehicleIdentificationNumberPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj())).unsafeSet(page, "1ABCD2E03FG456789")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleIdentificationNumberPage AVD10.1 to JourneyRecovery when the vehicle has no VIN" in {
        navigator.nextPage(
          VehicleIdentificationNumberPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from NotificationReferencePage AVD9.0 to JourneyRecovery when the vehicle has no notification reference" in {
        navigator.nextPage(
          NotificationReferencePage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from CommodityCodePage AVD10.4 to Mileage AVD10.5 for the vehicle's import" in {
        val page = CommodityCodePage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, "8703123456")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.MileageController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from CommodityCodePage AVD10.4 to JourneyRecovery when the vehicle has no import" in {
        val page = CommodityCodePage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, "8703123456")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from CommodityCodePage AVD10.4 to JourneyRecovery when the vehicle has no commodity code" in {
        navigator.nextPage(
          CommodityCodePage(VehicleNumber(1)),
          NormalMode,
          importVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleIdentificationNumbersPage AMV1.0 to EnterVinNumbersController AMV3.0 (supplier) when EnterManually is selected" in {
        val page = VehicleIdentificationNumbersPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, VehicleIdentificationNumbersMethod.EnterManually)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.EnterVinNumbersController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VehicleIdentificationNumbersPage AMV1.0 to EnterVinNumbersController AMV3.0 (import) when EnterManually is selected" in {
        val page = VehicleIdentificationNumbersPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, VehicleIdentificationNumbersMethod.EnterManually)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.EnterVinNumbersController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VehicleIdentificationNumbersPage AMV1.0 to UploadVinNumbersController AMV2.0 (supplier) when UploadCsv is selected" in {
        val page = VehicleIdentificationNumbersPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, VehicleIdentificationNumbersMethod.UploadCsv)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.UploadVinNumbersController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), restart = false)
      }

      "must go from VehicleIdentificationNumbersPage AMV1.0 to UploadVinNumbersController AMV2.0 (import) when UploadCsv is selected" in {
        val page = VehicleIdentificationNumbersPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, VehicleIdentificationNumbersMethod.UploadCsv)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.UploadVinNumbersController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), restart = false)
      }

      "must go from VehicleIdentificationNumbersPage AMV1.0 to JourneyRecovery when vehicle 1 has no answer" in {
        navigator.nextPage(
          VehicleIdentificationNumbersPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from NumberOfVehiclesPage AVD10.0 to VehicleIdentificationNumber AVD10.1 (supplier) when one vehicle is selected" in {
        val page = NumberOfVehiclesPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, NumberOfVehicles(OneMultiVehicle.One, None))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VehicleIdentificationNumberController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from NumberOfVehiclesPage AVD10.0 to VehicleIdentificationNumber AVD10.1 (import) when one vehicle is selected" in {
        val page = NumberOfVehiclesPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, NumberOfVehicles(OneMultiVehicle.One, None))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VehicleIdentificationNumberController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from NumberOfVehiclesPage AVD10.0 to DateOfArrival AVD10.3 (supplier) when more than one vehicle is selected" in {
        val page = NumberOfVehiclesPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, NumberOfVehicles(OneMultiVehicle.More, Some(5)))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.DateOfArrivalController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from NumberOfVehiclesPage AVD10.0 to DateOfArrival AVD10.3 (import) when more than one vehicle is selected" in {
        val page = NumberOfVehiclesPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, NumberOfVehicles(OneMultiVehicle.More, Some(5)))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.DateOfArrivalController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from NumberOfVehiclesPage AVD10.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          NumberOfVehiclesPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleRegistrationNumberKnownPage AVD10.2 to VehicleRegistrationNumberController AVD10.2a when the answer is Yes" in {
        val page = VehicleRegistrationNumberKnownPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.VehicleRegistrationNumberController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VehicleRegistrationNumberKnownPage to the date of arrival page when the answer is No" in {
        val page = VehicleRegistrationNumberKnownPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, false)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.DateOfArrivalController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VehicleRegistrationNumberKnownPage to JourneyRecovery when the answer is No and the vehicle has no supplier" in {
        val page = VehicleRegistrationNumberKnownPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, false)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleRegistrationNumberKnownPage AVD10.2 to JourneyRecovery when there is no answer" in {
        navigator.nextPage(
          VehicleRegistrationNumberKnownPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleRegistrationNumberPage to the date of arrival page" in {
        val page = VehicleRegistrationNumberPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, "AB12 CDE")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.DateOfArrivalController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VehicleRegistrationNumberPage to JourneyRecovery when the vehicle has no supplier" in {
        val page = VehicleRegistrationNumberPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, "AB12 CDE")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from MileagePage AVD10.5 to AVD10.6 for the vehicle's supplier route" in {
        val page = MileagePage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, Mileage(MileageUnit.MILES, "123"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.LeftOrRightHandDriveController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from MileagePage AVD10.5 to AVD10.6 for the vehicle's import route" in {
        val page = MileagePage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, Mileage(MileageUnit.MILES, "123"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.LeftOrRightHandDriveController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from MileagePage AVD10.5 to JourneyRecovery when the vehicle has no mileage" in {
        navigator.nextPage(
          MileagePage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from LeftOrRightHandDrivePage AVD10.6 to AVD10.7 for the vehicle's supplier route" in {
        val page = LeftOrRightHandDrivePage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, LeftOrRightHandDrive.LHD)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.TotalValueOfOptionsController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from LeftOrRightHandDrivePage AVD10.6 to AVD7.0 for the vehicle's import route" in {
        val page = LeftOrRightHandDrivePage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, LeftOrRightHandDrive.RHD)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.TotalAmountPaidController.onPageLoadImport(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from LeftOrRightHandDrivePage AVD10.6 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = LeftOrRightHandDrivePage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj())).unsafeSet(page, LeftOrRightHandDrive.LHD)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from LeftOrRightHandDrivePage AVD10.6 to JourneyRecovery when no answer is found in session" in {
        navigator.nextPage(
          LeftOrRightHandDrivePage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from TotalValueOfOptionsPage AVD10.7 to the CouldNotClaimVatPage AVD10.8 if supplier is VAT registered" in {
        val page = TotalValueOfOptionsPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, "1500").unsafeSet(IsSupplierVatRegisteredPage(SupplierNumber(1)), true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.CouldNotClaimVatController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from TotalValueOfOptionsPage AVD10.7 to the VatReliefPage AVD11.0 if supplier is not VAT registered" in {
        val page = TotalValueOfOptionsPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, "1500").unsafeSet(IsSupplierVatRegisteredPage(SupplierNumber(1)), false)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.VatReliefController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from TotalValueOfOptionsPage AVD10.7 to the VatReliefPage AVD11.0 if supplier is not defined" in {
        val page = TotalValueOfOptionsPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, "1500")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.VatReliefController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VatMarginSchemePage AVD10.9 to the VatReliefPage AVD11.0" in {
        val page = VatMarginSchemePage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VatReliefController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VatMarginSchemePage AVD10.9 to JourneyRecovery when there is no answer" in {
        navigator.nextPage(
          VatMarginSchemePage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VatReliefReasonPage AVD11.1 to C-AVD3.0 for the vehicle's supplier route" in {
        val page = VatReliefReasonPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, VatReliefReason.SubjectToReliefForCharity)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from VatReliefReasonPage AVD11.1 to C-AVD3.0 for the vehicle's import route" in {
        val page = VatReliefReasonPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, VatReliefReason.InheritedGoods)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from VatReliefReasonPage AVD11.1 to JourneyRecovery when there is no answer" in {
        navigator.nextPage(
          VatReliefReasonPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from TotalValueOfOptionsPage AVD10.7 to JourneyRecovery when there is no answer" in {
        navigator.nextPage(
          TotalValueOfOptionsPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from CouldNotClaimVatPage AVD10.8 to VatMarginSchemePage AVD10.9 when the vehicle belongs to a supplier" in {
        val page = CouldNotClaimVatPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.VatMarginSchemeController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from CouldNotClaimVatPage AVD10.8 to JourneyRecovery when there is no answer" in {
        navigator.nextPage(
          CouldNotClaimVatPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VatReliefPage AVD11.0 to VatReliefReasonPage AVD11.1a for the vehicle's supplier route when answer is Yes" in {
        val page = VatReliefPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VatReliefReasonController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VatReliefPage AVD11.0 to C-AVD3.0 for the vehicle's supplier route when answer is No" in {
        val page = VatReliefPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, false)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from VatReliefPage AVD11.0 to VatReliefReasonPage AVD11.1b for the vehicle's import route when answer is Yes" in {
        val page = VatReliefPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VatReliefReasonController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from VatReliefPage AVD11.0 to C-AVD3.0 for the vehicle's import route when answer is No" in {
        val page = VatReliefPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, false)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from VatReliefPage AVD11.0 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = VatReliefPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj())).unsafeSet(page, true)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VatReliefPage AVD11.0 to JourneyRecovery when no answer is found in session" in {
        navigator.nextPage(
          VatReliefPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from DateOfArrivalPage to the mileage page for a supplier vehicle" in {
        val page = DateOfArrivalPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, LocalDate.of(2026, 3, 27))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.MileageController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfArrivalPage to the commodity code page for an import vehicle" in {
        val page = DateOfArrivalPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, LocalDate.of(2026, 3, 27))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.CommodityCodeController.onPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfArrivalPage to the commodity code page for an import vehicle with no date entered" in {
        navigator.nextPage(DateOfArrivalPage(VehicleNumber(1)), NormalMode, importVehicle, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.CommodityCodeController.onPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from DateOfArrivalPage to JourneyRecovery when the vehicle belongs to neither a supplier nor an import" in {
        navigator.nextPage(DateOfArrivalPage(VehicleNumber(1)), NormalMode, userAnswers, NovaUserType.PrivateIndividual) mustBe
          routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from CountryOfFirstRegistrationPage AVD5.2 to DateOfAvailability AVD5.0 when the vehicle was made available" in {
        val page = CountryOfFirstRegistrationPage(VehicleNumber(1))
        val ua   = supplierVehicle
          .unsafeSet(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), Set(VehicleDates.FirstRegistration, VehicleDates.MadeAvailable))
          .unsafeSet(page, "FR")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.DateOfAvailabilityController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from CountryOfFirstRegistrationPage AVD5.2 to DateOfAvailability AVD5.0 when all three dates were selected" in {
        val page = CountryOfFirstRegistrationPage(VehicleNumber(1))
        val ua   = supplierVehicle
          .unsafeSet(
            VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)),
            Set(VehicleDates.FirstRegistration, VehicleDates.MadeAvailable, VehicleDates.PurchaseInvoiceDate)
          )
          .unsafeSet(page, "FR")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.DateOfAvailabilityController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from CountryOfFirstRegistrationPage AVD5.2 to PurchaseInvoiceDate AVD4.0 when the vehicle was not made available" in {
        val page = CountryOfFirstRegistrationPage(VehicleNumber(1))
        val ua   = supplierVehicle
          .unsafeSet(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), Set(VehicleDates.FirstRegistration, VehicleDates.PurchaseInvoiceDate))
          .unsafeSet(page, "FR")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.PurchaseInvoiceDateController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from CountryOfFirstRegistrationPage AVD5.2 to AddVehicleType AVD8.0 for import 1 vehicle 1" in {
        val page = CountryOfFirstRegistrationPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, "FR")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.AddVehicleTypeController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from CountryOfFirstRegistrationPage to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          CountryOfFirstRegistrationPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from CountryOfFirstRegistrationPage to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = CountryOfFirstRegistrationPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, "FR")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from TotalAmountPaidPage AVD7.0 to the supplier Currency AVD7.1 when the vehicle belongs to a supplier" in {
        val page = TotalAmountPaidPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, "15000")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.PaymentCurrencyController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from TotalAmountPaidPage AVD7.0 to the import Currency AVD7.1 when the vehicle belongs to an import" in {
        val page = TotalAmountPaidPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, "15000")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.PaymentCurrencyController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from TotalAmountPaidPage AVD7.0 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = TotalAmountPaidPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, "15000")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from PaymentCurrencyPage AVD7.1 to AddVehicleType AVD8.0 for supplier 1 vehicle 1" in {
        val page = PaymentCurrencyPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, "EUR")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.AddVehicleTypeController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from PaymentCurrencyPage AVD7.1 to the VatReliefPage AVD11.0 when the vehicle belongs to an import" in {
        val page = PaymentCurrencyPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, "JPY")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.VatReliefController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), NormalMode)
      }

      "must go from PaymentCurrencyPage AVD7.1 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(PaymentCurrencyPage(VehicleNumber(1)), NormalMode, supplierVehicle, NovaUserType.PrivateIndividual) mustBe
          routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from PaymentCurrencyPage AVD7.1 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = PaymentCurrencyPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, "EUR")
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from TotalAmountPaidPage AVD7.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          TotalAmountPaidPage(VehicleNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleTypePage AVD8.0 to C-AVD1.0 for supplier 1 vehicle 1" in {
        val page = AddVehicleTypePage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, AddVehicleType.Lcv)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.ConfirmVehicleDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleTypePage AVD8.0 to C-AVD1.0 for import 1 vehicle 1" in {
        val page = AddVehicleTypePage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, AddVehicleType.Lcv)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleTypePage AVD8.0 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = AddVehicleTypePage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, AddVehicleType.Lcv)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleTypePage AVD8.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          AddVehicleTypePage(VehicleNumber(1)),
          NormalMode,
          importVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleTypePage AVD8.0 to C-AVD1.0 for supplier 1 vehicle 1 when the vehicle type is Car" in {
        val page = AddVehicleTypePage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, AddVehicleType.Car)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.ConfirmVehicleDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleTypePage AVD8.0 to C-AVD1.0 for import 1 vehicle 1 when the vehicle type is Car" in {
        val page = AddVehicleTypePage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, AddVehicleType.Car)
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsCarPage AVD8.1 to C-AVD2.0 for supplier 1 vehicle 1" in {
        val page = AddVehicleDetailsCarPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, AddVehicleDetailsCar("Land Rover", "Discovery 4", "3.0TD", "XS", "station wagon"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsCarPage AVD8.1 to C-AVD2.0 for import 1 vehicle 1" in {
        val page = AddVehicleDetailsCarPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, AddVehicleDetailsCar("Land Rover", "Discovery 4", "3.0TD", "XS", "station wagon"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsCarPage AVD8.1 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = AddVehicleDetailsCarPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, AddVehicleDetailsCar("Land Rover", "Discovery 4", "3.0TD", "XS", "station wagon"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsCarPage AVD8.1 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          AddVehicleDetailsCarPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsMotorCaravanPage AVD8.5 to C-AVD2.0 for supplier 1 vehicle 1" in {
        val page = AddVehicleDetailsMotorCaravanPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, AddVehicleDetailsMotorCaravan("Swift", "N/A", "Voyager", "685FB 4 berth", "Fiat", "2.3TD"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsMotorCaravanPage AVD8.5 to C-AVD2.0 for import 1 vehicle 1" in {
        val page = AddVehicleDetailsMotorCaravanPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, AddVehicleDetailsMotorCaravan("Swift", "N/A", "Voyager", "685FB 4 berth", "Fiat", "2.3TD"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsMotorCaravanPage AVD8.5 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = AddVehicleDetailsMotorCaravanPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, AddVehicleDetailsMotorCaravan("Swift", "N/A", "Voyager", "685FB 4 berth", "Fiat", "2.3TD"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsMotorCaravanPage AVD8.5 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          AddVehicleDetailsMotorCaravanPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsHeavyCommercialPage AVD8.3 to C-AVD2.0 for supplier 1 vehicle 1" in {
        val page = AddVehicleDetailsHeavyCommercialPage(VehicleNumber(1))
        val ua = supplierVehicle.unsafeSet(page, AddVehicleDetailsHeavyCommercial("Renault Trucks", "Magnum", "midlift axle tractor", "sleeper cab"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsHeavyCommercialPage AVD8.3 to C-AVD2.0 for import 1 vehicle 1" in {
        val page = AddVehicleDetailsHeavyCommercialPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, AddVehicleDetailsHeavyCommercial("Renault Trucks", "Magnum", "midlift axle tractor", "sleeper cab"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsHeavyCommercialPage AVD8.3 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = AddVehicleDetailsHeavyCommercialPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, AddVehicleDetailsHeavyCommercial("Renault Trucks", "Magnum", "midlift axle tractor", "sleeper cab"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsHeavyCommercialPage AVD8.3 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          AddVehicleDetailsHeavyCommercialPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsAgriculturalTractorPage AVD8.6 to C-AVD2.0 for supplier 1 vehicle 1" in {
        val page = AddVehicleDetailsAgriculturalTractorPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, AddVehicleDetailsAgriculturalTractor("John Deere", "SR", "5090M", "240.75"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsAgriculturalTractorPage AVD8.6 to C-AVD2.0 for import 1 vehicle 1" in {
        val page = AddVehicleDetailsAgriculturalTractorPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, AddVehicleDetailsAgriculturalTractor("John Deere", "SR", "5090M", "240.75"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsAgriculturalTractorPage AVD8.6 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = AddVehicleDetailsAgriculturalTractorPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, AddVehicleDetailsAgriculturalTractor("John Deere", "SR", "5090M", "240.75"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsAgriculturalTractorPage AVD8.6 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          AddVehicleDetailsAgriculturalTractorPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsContractorsPlantPage AVD8.7 to C-AVD2.0 for supplier 1 vehicle 1" in {
        val page = AddVehicleDetailsContractorsPlantPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, AddVehicleDetailsContractorsPlant("Renault Trucks", "Magnum", "midlift axle tractor"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsContractorsPlantPage AVD8.7 to C-AVD2.0 for import 1 vehicle 1" in {
        val page = AddVehicleDetailsContractorsPlantPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, AddVehicleDetailsContractorsPlant("Renault Trucks", "Magnum", "midlift axle tractor"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from AddVehicleDetailsContractorsPlantPage AVD8.7 to JourneyRecovery when the vehicle has no supplier or import" in {
        val page = AddVehicleDetailsContractorsPlantPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, AddVehicleDetailsContractorsPlant("Renault Trucks", "Magnum", "midlift axle tractor"))
        navigator.nextPage(page, NormalMode, ua, NovaUserType.PrivateIndividual) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from AddVehicleDetailsContractorsPlantPage AVD8.7 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          AddVehicleDetailsContractorsPlantPage(VehicleNumber(1)),
          NormalMode,
          supplierVehicle,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleDatesPage AVD3.0 to NoVehicleDates AVD3.1 when no dates are held" in {
        val ua = userAnswers.set(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), Set(VehicleDates.NoDates)).success.value
        navigator.nextPage(VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)), NormalMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.NoVehicleDatesController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from VehicleDatesPage AVD3.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          VehicleDatesPage(SupplierNumber(1), VehicleNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from PurchaserBusinessNamePage to the purchaser details check your answers page" in {
        navigator.nextPage(
          PurchaserBusinessNamePage,
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from SupplierBusinessOrIndividualPage to the supplier business name page when Business is selected" in {
        val ua = userAnswers
          .set(SupplierBusinessOrIndividualPage(SupplierNumber(2)), BusinessOrPrivateIndividual.Business)
          .success
          .value
        navigator.nextPage(
          SupplierBusinessOrIndividualPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierBusinessNameController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
      }

      "must go from SupplierBusinessOrIndividualPage AVD-S2.0 to SupplierName AVD-S4.0 when PrivateIndividual is selected" in {
        val ua = userAnswers
          .set(SupplierBusinessOrIndividualPage(SupplierNumber(2)), BusinessOrPrivateIndividual.PrivateIndividual)
          .success
          .value
        navigator.nextPage(
          SupplierBusinessOrIndividualPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierNameController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
      }

      "must go from SupplierBusinessOrIndividualPage to the next page for the supplier it was answered for" in {
        val ua = userAnswers
          .set(SupplierBusinessOrIndividualPage(SupplierNumber(1)), BusinessOrPrivateIndividual.Business)
          .success
          .value
          .set(SupplierBusinessOrIndividualPage(SupplierNumber(3)), BusinessOrPrivateIndividual.PrivateIndividual)
          .success
          .value
        navigator.nextPage(
          SupplierBusinessOrIndividualPage(SupplierNumber(3)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierNameController.onPageLoad(testDraftId, SupplierNumber(3), NormalMode)
      }

      // AVD-S5.0 no longer exists: AVD-S4.0/AVD-S3.0 now initiate the ALF journey directly from
      // SupplierNameController/SupplierBusinessNameController rather than routing via the Navigator,
      // so these pages are never looked up here in practice - the catch-all applies.
      "must go from SupplierNamePage AVD-S4.0 to the landing page (unused - navigation handled by the controller)" in {
        navigator.nextPage(
          SupplierNamePage(SupplierNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.LandingPageController.onPageLoadForDraft(testDraftId)
      }

      "must go from SupplierBusinessNamePage to the landing page (unused - navigation handled by the controller)" in {
        navigator.nextPage(
          SupplierBusinessNamePage(SupplierNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.LandingPageController.onPageLoadForDraft(testDraftId)
      }

      "must go from SupplierBusinessNamePage AVD-S3.0 to the landing page for supplier 3 (unused - navigation handled by the controller)" in {
        navigator.nextPage(
          SupplierBusinessNamePage(SupplierNumber(3)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.LandingPageController.onPageLoadForDraft(testDraftId)
      }

      "must go from SupplierBusinessOrIndividualPage AVD-S2.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          SupplierBusinessOrIndividualPage(SupplierNumber(1)),
          NormalMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from IsPurchaserAddressInTheUkPage to the UK address journey when the purchaser address is in the UK" in {
        val ua = userAnswers.set(IsPurchaserAddressInTheUkPage, true).success.value
        navigator.nextPage(
          IsPurchaserAddressInTheUkPage,
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe routes.LandingPageController.onPageLoadForDraft(testDraftId) // TODO: assert APA2.0 route when built
      }

      "must go from IsPurchaserAddressInTheUkPage to the international address journey when the purchaser address is not in the UK" in {
        val ua = userAnswers.set(IsPurchaserAddressInTheUkPage, false).success.value
        navigator.nextPage(
          IsPurchaserAddressInTheUkPage,
          NormalMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe routes.LandingPageController.onPageLoadForDraft(testDraftId) // TODO: assert APA1.2 route when built
      }

      "must go from IsPurchaserAddressInTheUkPage to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          IsPurchaserAddressInTheUkPage,
          NormalMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }
    }

    "in Check mode" - {

      "must go from a page that doesn't exist in the edit route map to LandingPageController" in {
        case object UnknownPage extends Page
        navigator.nextPage(UnknownPage, CheckMode, userAnswers, NovaUserType.PrivateIndividual) mustBe routes.LandingPageController
          .onPageLoadForDraft(testDraftId)
      }

      "must go from VehicleFromEuPage to InitialQuestionsCheckYourAnswersController if agent" in {
        navigator.nextPage(
          VehicleFromEuPage,
          CheckMode,
          userAnswers,
          NovaUserType.Agent
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController
          .onPageLoad(testDraftId)
      }

      "must go from VehicleFromEuPage to VehicleOutsideEUController when No is selected for PrivateIndividual" in {
        val ua = userAnswers.set(VehicleFromEuPage, false).success.value
        navigator.nextPage(
          VehicleFromEuPage,
          CheckMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.VehicleOutsideEUController.onPageLoad(testDraftId)
      }

      "must go from VehicleFromEuPage to VehicleOutsideEUController when No is selected for NonVatOrganisation" in {
        val ua = userAnswers.set(VehicleFromEuPage, false).success.value
        navigator.nextPage(
          VehicleFromEuPage,
          CheckMode,
          ua,
          NovaUserType.NonVatOrganisation
        ) mustBe initialquestions.routes.VehicleOutsideEUController.onPageLoad(testDraftId)
      }

      "must go from VehicleFromEuPage to InitialQuestionsCheckYourAnswersController when Yes is selected for a deregistered VatRegisteredOrganisation" in {
        val ua = userAnswers.unsafeSet(NotDeregisteredPage, false).unsafeSet(VehicleFromEuPage, true)
        navigator.nextPage(VehicleFromEuPage, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from VehicleFromEuPage to VehicleOutsideEUController when No is selected for a deregistered VatRegisteredOrganisation" in {
        val ua = userAnswers.unsafeSet(NotDeregisteredPage, false).unsafeSet(VehicleFromEuPage, false)
        navigator.nextPage(VehicleFromEuPage, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          initialquestions.routes.VehicleOutsideEUController.onPageLoad(testDraftId)
      }

      "must go from BusinessPrivatePage to InitialQuestionsCheckYourAnswers" in {
        navigator.nextPage(
          BusinessOrPrivatePage,
          CheckMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from PurchaserOrOnBehalfPage IQ3.0 to InitialQuestionsCheckYourAnswersController when Purchaser is selected" in {
        val ua = userAnswers.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser).success.value
        navigator.nextPage(
          NotifyingAsPurchaserPage,
          CheckMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from PurchaserOrOnBehalfPage IQ3.0 to PurchaserBusinessOrIndividualController IQ3.1 in CheckMode when OnBehalfOfPurchaser is selected" in {
        val ua = userAnswers.set(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser).success.value
        navigator.nextPage(
          NotifyingAsPurchaserPage,
          CheckMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.PurchaserBusinessOrIndividualController.onPageLoad(testDraftId, CheckMode)
      }

      "must go from PurchaserOrOnBehalfPage IQ3.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          NotifyingAsPurchaserPage,
          CheckMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from PurchaserBusinessOrIndividualPage IQ3.1 to InitialQuestionsCheckYourAnswersController" in {
        navigator.nextPage(
          PurchaserBusinessOrIndividualPage,
          CheckMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from SupplierBusinessOrIndividualPage AVD-S2.0  to the supplier business name page when Business is selected" in {
        val ua = userAnswers
          .set(SupplierBusinessOrIndividualPage(SupplierNumber(2)), BusinessOrPrivateIndividual.Business)
          .success
          .value
        navigator.nextPage(
          SupplierBusinessOrIndividualPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierBusinessNameController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
      }

      "must go from SupplierBusinessOrIndividualPage AVD-S2.0 to SupplierName AVD-S4.0 when PrivateIndividual is selected" in {
        val ua = userAnswers
          .set(SupplierBusinessOrIndividualPage(SupplierNumber(2)), BusinessOrPrivateIndividual.PrivateIndividual)
          .success
          .value
        navigator.nextPage(
          SupplierBusinessOrIndividualPage(SupplierNumber(2)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierNameController.onPageLoad(testDraftId, SupplierNumber(2), NormalMode)
      }

      "must go from SupplierBusinessOrIndividualPage AVD-S2.0 to the next page for the supplier it was answered for" in {
        val ua = userAnswers
          .set(SupplierBusinessOrIndividualPage(SupplierNumber(1)), BusinessOrPrivateIndividual.Business)
          .success
          .value
          .set(SupplierBusinessOrIndividualPage(SupplierNumber(3)), BusinessOrPrivateIndividual.PrivateIndividual)
          .success
          .value
        navigator.nextPage(
          SupplierBusinessOrIndividualPage(SupplierNumber(3)),
          NormalMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierNameController.onPageLoad(testDraftId, SupplierNumber(3), NormalMode)
      }

      "must go from SupplierBusinessOrIndividualPage AVD-S2.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          SupplierBusinessOrIndividualPage(SupplierNumber(1)),
          CheckMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from SupplierNamePage AVD-S4.0 to LandingPage" in {
        navigator.nextPage(
          SupplierNamePage(SupplierNumber(1)),
          CheckMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(1))
      }

      "for the vehicle details questions" - {

        val s = SupplierNumber(1)
        val v = VehicleNumber(1)
        val i = ImportNumber(1)

        val invoiceOnly: UserAnswers = supplierVehicle
          .unsafeSet(VehicleDatesPage(s, v), Set(VehicleDates.PurchaseInvoiceDate))
          .unsafeSet(PurchaseInvoiceDatePage(s, v), LocalDate.of(2026, 3, 27))
          .unsafeSet(PurchaseInvoiceNumberPage(s, v), "INV-001")
          .unsafeSet(TotalAmountPaidPage(v), "15000")
          .unsafeSet(PaymentCurrencyPage(v), "EUR")
          .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Car)

        val availabilityOnly: UserAnswers = supplierVehicle
          .unsafeSet(VehicleDatesPage(s, v), Set(VehicleDates.FirstRegistration, VehicleDates.MadeAvailable))
          .unsafeSet(DateOfAvailabilityPage(s, v), LocalDate.of(2026, 3, 27))
          .unsafeSet(DateOfFirstRegistrationPage(v), LocalDate.of(2026, 3, 1))
          .unsafeSet(CountryOfFirstRegistrationPage(v), "FR")
          .unsafeSet(NoPurchaseInvoiceReasonPage(s, v), "No invoice was issued")
          .unsafeSet(TotalAmountPaidPage(v), "15000")
          .unsafeSet(PaymentCurrencyPage(v), "EUR")
          .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Car)

        val importComplete: UserAnswers = importVehicle
          .unsafeSet(DateOfFirstRegistrationKnownPage(v), true)
          .unsafeSet(DateOfFirstRegistrationPage(v), LocalDate.of(2026, 3, 1))
          .unsafeSet(CountryOfFirstRegistrationPage(v), "FR")
          .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Hcv)

        val supplierConfirm = vehicledetails.routes.ConfirmVehicleDetailsController.supplierOnPageLoad(testDraftId, s, v)
        val importConfirm   = vehicledetails.routes.ConfirmVehicleDetailsController.importOnPageLoad(testDraftId, i, v)

        "must go from VehicleDatesPage AVD3.0 to C-AVD1.0 when every required question is answered" in {
          navigator.nextPage(VehicleDatesPage(s, v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm
        }

        "must go from VehicleDatesPage AVD3.0 to AVD3.1 when no dates is selected" in {
          val ua = invoiceOnly.unsafeSet(VehicleDatesPage(s, v), Set(VehicleDates.NoDates))
          navigator.nextPage(VehicleDatesPage(s, v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.NoVehicleDatesController.onPageLoad(testDraftId, s, v)
        }

        "must go from VehicleDatesPage AVD3.0 to the first unanswered question in check mode when a date type is added" in {
          val ua = invoiceOnly.unsafeSet(
            VehicleDatesPage(s, v),
            Set(VehicleDates.PurchaseInvoiceDate, VehicleDates.FirstRegistration, VehicleDates.MadeAvailable)
          )
          navigator.nextPage(VehicleDatesPage(s, v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.DateOfFirstRegistrationController.supplierOnPageLoad(testDraftId, s, v, CheckMode)
        }

        "must go from VehicleDatesPage AVD3.0 to AVD5.0 in check mode when only the date the vehicle was made available is added" in {
          val ua = invoiceOnly.unsafeSet(VehicleDatesPage(s, v), Set(VehicleDates.PurchaseInvoiceDate, VehicleDates.MadeAvailable))
          navigator.nextPage(VehicleDatesPage(s, v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.DateOfAvailabilityController.onPageLoad(testDraftId, s, v, CheckMode)
        }

        "must go from VehicleDatesPage AVD3.0 to AVD5.1 in check mode when only the date the vehicle was first registered is added" in {
          val ua = invoiceOnly.unsafeSet(VehicleDatesPage(s, v), Set(VehicleDates.PurchaseInvoiceDate, VehicleDates.FirstRegistration))
          navigator.nextPage(VehicleDatesPage(s, v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.DateOfFirstRegistrationController.supplierOnPageLoad(testDraftId, s, v, CheckMode)
        }

        "must go from VehicleDatesPage AVD3.0 to AVD6.0 in check mode when the purchase invoice date is removed" in {
          val ua = invoiceOnly
            .unsafeSet(VehicleDatesPage(s, v), Set(VehicleDates.FirstRegistration, VehicleDates.MadeAvailable))
            .unsafeSet(DateOfAvailabilityPage(s, v), LocalDate.of(2026, 3, 27))
            .unsafeSet(DateOfFirstRegistrationPage(v), LocalDate.of(2026, 3, 1))
            .unsafeSet(CountryOfFirstRegistrationPage(v), "FR")
          navigator.nextPage(VehicleDatesPage(s, v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.NoPurchaseInvoiceReasonController.onPageLoad(testDraftId, s, v, CheckMode)
        }

        "must go from PurchaseInvoiceDatePage AVD4.0 to C-AVD1.0" in {
          navigator.nextPage(PurchaseInvoiceDatePage(s, v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm
        }

        "must go from PurchaseInvoiceNumberPage AVD4.1 to C-AVD1.0" in {
          navigator.nextPage(PurchaseInvoiceNumberPage(s, v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm
        }

        "must go from DateOfAvailabilityPage AVD5.0 to C-AVD1.0" in {
          navigator.nextPage(DateOfAvailabilityPage(s, v), CheckMode, availabilityOnly, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm
        }

        "must go from DateOfFirstRegistrationPage AVD5.1 to C-AVD1.0 for a supplier vehicle" in {
          navigator.nextPage(
            DateOfFirstRegistrationPage(v),
            CheckMode,
            availabilityOnly,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe supplierConfirm
        }

        "must go from CountryOfFirstRegistrationPage AVD5.2 to C-AVD1.0 for a supplier vehicle" in {
          navigator.nextPage(CountryOfFirstRegistrationPage(v), CheckMode, availabilityOnly, NovaUserType.VatRegisteredOrganisation) mustBe
            supplierConfirm
        }

        "must go from NoPurchaseInvoiceReasonPage AVD6.0 to C-AVD1.0" in {
          navigator.nextPage(NoPurchaseInvoiceReasonPage(s, v), CheckMode, availabilityOnly, NovaUserType.VatRegisteredOrganisation) mustBe
            supplierConfirm
        }

        "must go from TotalAmountPaidPage AVD7.0 to C-AVD1.0" in {
          navigator.nextPage(TotalAmountPaidPage(v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm
        }

        "must go from TotalAmountPaidPage AVD7.0 to AVD7.1 in check mode when the currency is missing" in {
          val ua = invoiceOnly.remove(PaymentCurrencyPage(v)).success.value
          navigator.nextPage(TotalAmountPaidPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.PaymentCurrencyController.supplierOnPageLoad(testDraftId, s, v, CheckMode)
        }

        "must go from PaymentCurrencyPage AVD7.1 to C-AVD1.0" in {
          navigator.nextPage(PaymentCurrencyPage(v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm
        }

        "must go from PaymentCurrencyPage AVD7.1 to AVD8.0 in check mode when the vehicle type is missing" in {
          val ua = invoiceOnly.remove(AddVehicleTypePage(v)).success.value
          navigator.nextPage(PaymentCurrencyPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.AddVehicleTypeController.supplierOnPageLoad(testDraftId, s, v, CheckMode)
        }

        "must go from AddVehicleTypePage AVD8.0 to C-AVD1.0 for a supplier vehicle" in {
          navigator.nextPage(AddVehicleTypePage(v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm
        }

        "must go from AddVehicleTypePage AVD8.0 to C-AVD1.0 for an import vehicle" in {
          navigator.nextPage(AddVehicleTypePage(v), CheckMode, importComplete, NovaUserType.VatRegisteredOrganisation) mustBe importConfirm
        }

        "must go from AddVehicleDetailsCarPage AVD8.1 to C-AVD2.0 for a supplier vehicle" in {
          val page = AddVehicleDetailsCarPage(v)
          val ua   = invoiceOnly.unsafeSet(page, AddVehicleDetailsCar("Land Rover", "Discovery 4", "3.0TD", "XS", "station wagon"))
          navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, s, v)
        }

        "must go from AddVehicleDetailsCarPage AVD8.1 to C-AVD2.0 for an import vehicle" in {
          val page = AddVehicleDetailsCarPage(v)
          val ua   = importComplete
            .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Car)
            .unsafeSet(page, AddVehicleDetailsCar("Land Rover", "Discovery 4", "3.0TD", "XS", "station wagon"))
          navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, i, v)
        }

        "must go from AddVehicleDetailsMotorCaravanPage AVD8.5 to C-AVD2.0 for a supplier vehicle" in {
          val page = AddVehicleDetailsMotorCaravanPage(v)
          val ua   = invoiceOnly.unsafeSet(page, AddVehicleDetailsMotorCaravan("Swift", "N/A", "Voyager", "685FB 4 berth", "Fiat", "2.3TD"))
          navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, s, v)
        }

        "must go from AddVehicleDetailsMotorCaravanPage AVD8.5 to C-AVD2.0 for an import vehicle" in {
          val page = AddVehicleDetailsMotorCaravanPage(v)
          val ua   = importComplete
            .unsafeSet(AddVehicleTypePage(v), AddVehicleType.MotorCaravan)
            .unsafeSet(page, AddVehicleDetailsMotorCaravan("Swift", "N/A", "Voyager", "685FB 4 berth", "Fiat", "2.3TD"))
          navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, i, v)
        }

        "must go from AddVehicleDetailsMotorCaravanPage AVD8.5 to journey recovery in check mode when there is no answer" in {
          navigator.nextPage(AddVehicleDetailsMotorCaravanPage(v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe
            routes.JourneyRecoveryController.onPageLoad()
        }

        "must go from AddVehicleDetailsAgriculturalTractorPage AVD8.6 to C-AVD2.0 for an import vehicle" in {
          val page = AddVehicleDetailsAgriculturalTractorPage(v)
          val ua   = importVehicle
            .unsafeSet(AddVehicleTypePage(v), AddVehicleType.AgriculturalTractor)
            .unsafeSet(page, AddVehicleDetailsAgriculturalTractor("John Deere", "SR", "5090M", "240.75"))
          navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, i, v)
        }

        "must go from AddVehicleDetailsCarPage AVD8.1 to journey recovery in check mode when there is no answer" in {
          navigator.nextPage(AddVehicleDetailsCarPage(v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe
            routes.JourneyRecoveryController.onPageLoad()
        }

        "must go from AddVehicleDetailsHeavyCommercialPage AVD8.3 to C-AVD2.0 for a supplier vehicle" in {
          val page = AddVehicleDetailsHeavyCommercialPage(v)
          val ua   = invoiceOnly
            .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Hcv)
            .unsafeSet(page, AddVehicleDetailsHeavyCommercial("Renault Trucks", "Magnum", "midlift axle tractor", "sleeper cab"))
          navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(testDraftId, s, v)
        }

        "must go from AddVehicleDetailsHeavyCommercialPage AVD8.3 to C-AVD2.0 for an import vehicle" in {
          val page = AddVehicleDetailsHeavyCommercialPage(v)
          val ua   = importComplete
            .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Hcv)
            .unsafeSet(page, AddVehicleDetailsHeavyCommercial("Renault Trucks", "Magnum", "midlift axle tractor", "sleeper cab"))
          navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(testDraftId, i, v)
        }

        "must go from AddVehicleDetailsHeavyCommercialPage AVD8.3 to journey recovery in check mode when there is no answer" in {
          navigator.nextPage(AddVehicleDetailsHeavyCommercialPage(v), CheckMode, invoiceOnly, NovaUserType.VatRegisteredOrganisation) mustBe
            routes.JourneyRecoveryController.onPageLoad()
        }

        "must go from DateOfFirstRegistrationPage AVD5.1 to AVD5.2 in check mode for an import vehicle without a country" in {
          val ua = importComplete.remove(CountryOfFirstRegistrationPage(v)).success.value
          navigator.nextPage(DateOfFirstRegistrationPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.CountryOfFirstRegistrationController.importOnPageLoad(testDraftId, i, v, CheckMode)
        }

        "must go from CountryOfFirstRegistrationPage AVD5.2 to C-AVD1.0 for an import vehicle" in {
          navigator.nextPage(CountryOfFirstRegistrationPage(v), CheckMode, importComplete, NovaUserType.VatRegisteredOrganisation) mustBe
            importConfirm
        }

        "must go to AVD-IE4.0 in check mode for an import vehicle when whether the date of first registration is known has not been answered" in {
          val ua = importComplete.remove(DateOfFirstRegistrationKnownPage(v)).success.value
          navigator.nextPage(AddVehicleTypePage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.DateOfFirstRegistrationKnownController.onPageLoad(testDraftId, i, v, CheckMode)
        }

        "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to C-AVD1.0 for an import vehicle when every required question is answered" in {
          navigator.nextPage(DateOfFirstRegistrationKnownPage(v), CheckMode, importComplete, NovaUserType.VatRegisteredOrganisation) mustBe
            importConfirm
        }

        "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to C-AVD1.0 when changed to No" in {
          val ua = importComplete.unsafeSet(DateOfFirstRegistrationKnownPage(v), false)
          navigator.nextPage(DateOfFirstRegistrationKnownPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            importConfirm
        }

        "must go from DateOfFirstRegistrationKnownPage AVD-IE4.0 to AVD5.1 in check mode when changed to Yes without a date" in {
          val ua = importVehicle
            .unsafeSet(DateOfFirstRegistrationKnownPage(v), true)
            .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Hcv)
          navigator.nextPage(DateOfFirstRegistrationKnownPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.DateOfFirstRegistrationController.importOnPageLoad(testDraftId, i, v, CheckMode)
        }

        "must go from AddVehicleTypePage AVD8.0 to C-AVD1.0 for an import vehicle when the date of first registration is not known" in {
          val ua = importVehicle
            .unsafeSet(DateOfFirstRegistrationKnownPage(v), false)
            .unsafeSet(AddVehicleTypePage(v), AddVehicleType.Hcv)
          navigator.nextPage(AddVehicleTypePage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe importConfirm
        }

        "must go from CountryOfFirstRegistrationPage AVD5.2 to AVD8.0 in check mode for an import vehicle without a vehicle type" in {
          val ua = importComplete.remove(AddVehicleTypePage(v)).success.value
          navigator.nextPage(CountryOfFirstRegistrationPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.AddVehicleTypeController.importOnPageLoad(testDraftId, i, v, CheckMode)
        }

        "must go to JourneyRecovery when the vehicle belongs to neither a supplier nor an import" in {
          val ua = userAnswers.unsafeSet(TotalAmountPaidPage(v), "15000")
          navigator.nextPage(TotalAmountPaidPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            routes.JourneyRecoveryController.onPageLoad()
        }
      }

      "must go from SupplierBusinessNamePage to the supplier details check your answers page" in {
        navigator.nextPage(
          SupplierBusinessNamePage(SupplierNumber(1)),
          CheckMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(testDraftId, SupplierNumber(1))
      }

      "must go from VehicleBusinessUsePage to InitialQuestionsCheckYourAnswersController" in {
        navigator.nextPage(
          VehicleBusinessUsePage,
          CheckMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from AgentVehicleBusinessUsePage AQ1.0 to InitialQuestionsCheckYourAnswers" in {
        navigator.nextPage(
          AgentClientVehicleBusinessUsePage,
          CheckMode,
          userAnswers,
          NovaUserType.Agent
        ) mustBe initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from AddYourNamePage to YourDetailsCheckYourAnswersController in CheckMode" in {
        val ua = userAnswers.set(NameDetailsPage, NameDetails("Mr", "John", "Smith")).success.value
        navigator.nextPage(
          NameDetailsPage,
          CheckMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe notifierdetails.routes.YourDetailsCheckYourAnswersController
          .onPageLoad(testDraftId)
      }

      "must go from BusinessNamePage (AYD1.4) to YourDetailsCheckYourAnswersController in CheckMode" in {
        val ua = userAnswers.set(BusinessNamePage, "Acme Trading Co Ltd").success.value
        navigator.nextPage(
          BusinessNamePage,
          CheckMode,
          ua,
          NovaUserType.NonVatOrganisation
        ) mustBe notifierdetails.routes.YourDetailsCheckYourAnswersController
          .onPageLoad(testDraftId)
      }

      "must go from PurchaserNamePage (APD1.0) to the purchaser details check your answers page (CYA4.0) in CheckMode" in {
        val ua = userAnswers.set(PurchaserNamePage, NameDetails("Mr", "John", "Smith")).success.value
        navigator.nextPage(
          PurchaserNamePage,
          CheckMode,
          ua,
          NovaUserType.PrivateIndividual
        ) mustBe purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController
          .onPageLoad(testDraftId)
      }

      "must go from EmailAddressPage to YourDetailsCheckYourAnswersController" in {
        navigator.nextPage(
          EmailAddressPage,
          CheckMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe notifierdetails.routes.YourDetailsCheckYourAnswersController
          .onPageLoad(testDraftId)
      }

      "must go from PhoneNumberPage to YourDetailsCheckYourAnswersController in CheckMode" in {
        val ua = userAnswers.set(PhoneNumberPage, ContactNumbers(Some("01632 960 001"), None)).success.value
        navigator.nextPage(
          PhoneNumberPage,
          CheckMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe notifierdetails.routes.YourDetailsCheckYourAnswersController
          .onPageLoad(testDraftId)
      }

      "must go from PurchaserBusinessNamePage to the purchaser details check your answers page" in {
        navigator.nextPage(
          PurchaserBusinessNamePage,
          CheckMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController.onPageLoad(testDraftId)
      }

      "must go from ImportEntryNumberPage AVD-IE1.0 for import 1 to AVD-IE2.1 for import 1" in {
        navigator.nextPage(
          ImportEntryNumberPage(ImportNumber(1)),
          CheckMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(testDraftId, ImportNumber(1))
      }

      "must go from ImportEntryDatePage AVD-IE2.0 for import 1 to AVD-IE2.1 for import 1" in {
        navigator.nextPage(
          ImportEntryDatePage(ImportNumber(1)),
          CheckMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(testDraftId, ImportNumber(1))
      }

      "C-AVD3.0 change links" - {

        val v                = VehicleNumber(1)
        val supplierConfirm3 = vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), v)
        val importConfirm3   = vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), v)

        val pages: Seq[(String, Page)] = Seq(
          "NotificationReferencePage AVD9.0"       -> NotificationReferencePage(v),
          "VehicleRegistrationNumberPage AVD10.2a" -> VehicleRegistrationNumberPage(v),
          "DateOfArrivalPage AVD10.3"              -> DateOfArrivalPage(v),
          "CommodityCodePage AVD10.4"              -> CommodityCodePage(v),
          "MileagePage AVD10.5"                    -> MileagePage(v),
          "LeftOrRightHandDrivePage AVD10.6"       -> LeftOrRightHandDrivePage(v),
          "TotalValueOfOptionsPage AVD10.7"        -> TotalValueOfOptionsPage(v),
          "CouldNotClaimVatPage AVD10.8"           -> CouldNotClaimVatPage(v),
          "VatMarginSchemePage AVD10.9"            -> VatMarginSchemePage(v)
        )

        pages.foreach { case (name, page) =>
          s"must go from $name to C-AVD3.0 for the vehicle's supplier" in {
            navigator.nextPage(page, CheckMode, supplierVehicle, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm3
          }

          s"must go from $name to C-AVD3.0 for the vehicle's import" in {
            navigator.nextPage(page, CheckMode, importVehicle, NovaUserType.VatRegisteredOrganisation) mustBe importConfirm3
          }

          s"must go from $name to JourneyRecovery when the vehicle has no supplier or import" in {
            navigator.nextPage(page, CheckMode, userAnswers, NovaUserType.VatRegisteredOrganisation) mustBe
              routes.JourneyRecoveryController.onPageLoad()
          }
        }

        "must go from VehicleIdentificationNumberPage AVD10.1 to AVD10.2 (supplier) when AVD10.2 has not been answered" in {
          val ua = supplierVehicle.unsafeSet(NumberOfVehiclesPage(v), NumberOfVehicles(OneMultiVehicle.One, None))
          navigator.nextPage(VehicleIdentificationNumberPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.VehicleRegistrationNumberKnownController.onPageLoad(testDraftId, SupplierNumber(1), v, CheckMode)
        }

        "must go from VehicleIdentificationNumberPage AVD10.1 to C-AVD3.0 (supplier) when the vehicle is not a single vehicle" in {
          val ua = supplierVehicle.unsafeSet(NumberOfVehiclesPage(v), NumberOfVehicles(OneMultiVehicle.More, Some(2)))
          navigator.nextPage(VehicleIdentificationNumberPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm3
        }

        "must go from VehicleIdentificationNumberPage AVD10.1 to AVD10.2 (supplier) in an amend when AVD10.2 has not been answered" in {
          val ua = supplierVehicle.unsafeSet(AmendSubmittedNotificationPage, true)
          navigator.nextPage(VehicleIdentificationNumberPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.VehicleRegistrationNumberKnownController.onPageLoad(testDraftId, SupplierNumber(1), v, CheckMode)
        }

        "must go from VehicleIdentificationNumberPage AVD10.1 to C-AVD3.0 (supplier) when AVD10.2 has been answered" in {
          val ua = supplierVehicle
            .unsafeSet(NumberOfVehiclesPage(v), NumberOfVehicles(OneMultiVehicle.One, None))
            .unsafeSet(VehicleRegistrationNumberKnownPage(v), false)
          navigator.nextPage(VehicleIdentificationNumberPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm3
        }

        "must go from VehicleIdentificationNumberPage AVD10.1 to C-AVD3.0 (import)" in {
          navigator.nextPage(
            VehicleIdentificationNumberPage(v),
            CheckMode,
            importVehicle,
            NovaUserType.VatRegisteredOrganisation
          ) mustBe importConfirm3
        }

        "must go from VehicleIdentificationNumberPage AVD10.1 to JourneyRecovery when the vehicle has no supplier or import" in {
          navigator.nextPage(VehicleIdentificationNumberPage(v), CheckMode, userAnswers, NovaUserType.VatRegisteredOrganisation) mustBe
            routes.JourneyRecoveryController.onPageLoad()
        }

        "must go from VehicleRegistrationNumberKnownPage AVD10.2 to C-AVD3.0 (supplier) when No is selected" in {
          val ua = supplierVehicle.unsafeSet(VehicleRegistrationNumberKnownPage(v), false)
          navigator.nextPage(VehicleRegistrationNumberKnownPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe supplierConfirm3
        }

        "must go from VehicleRegistrationNumberKnownPage AVD10.2 to C-AVD3.0 (import) when No is selected" in {
          val ua = importVehicle.unsafeSet(VehicleRegistrationNumberKnownPage(v), false)
          navigator.nextPage(VehicleRegistrationNumberKnownPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe importConfirm3
        }

        "must go from NumberOfVehiclesPage AVD10.0 to VehicleIdentificationNumber AVD10.1 (supplier) when one vehicle is selected" in {
          val ua = supplierVehicle.unsafeSet(NumberOfVehiclesPage(v), NumberOfVehicles(OneMultiVehicle.One, None))
          navigator.nextPage(NumberOfVehiclesPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.VehicleIdentificationNumberController.supplierOnPageLoad(testDraftId, SupplierNumber(1), v, CheckMode)
        }

        "must go from NumberOfVehiclesPage AVD10.0 to VehicleIdentificationNumber AVD10.1 (import) when one vehicle is selected" in {
          val ua = importVehicle.unsafeSet(NumberOfVehiclesPage(v), NumberOfVehicles(OneMultiVehicle.One, None))
          navigator.nextPage(NumberOfVehiclesPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.VehicleIdentificationNumberController.importOnPageLoad(testDraftId, ImportNumber(1), v, CheckMode)
        }

        "must go from TotalAmountPaidPage AVD7.0 to C-AVD3.0 for an import vehicle" in {
          val ua = importVehicle.unsafeSet(TotalAmountPaidPage(v), "15000")
          navigator.nextPage(TotalAmountPaidPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe importConfirm3
        }

        "must go from PaymentCurrencyPage AVD7.1 to C-AVD3.0 for an import vehicle" in {
          val ua = importVehicle.unsafeSet(PaymentCurrencyPage(v), "EUR")
          navigator.nextPage(PaymentCurrencyPage(v), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe importConfirm3
        }
      }

      "C-AVD4.0 change links in edit mode" - {

        val supplierNumber = SupplierNumber(1)
        val vehicleNumber  = VehicleNumber(1)

        val supplierEditMode = supplierVehicle.unsafeSet(ConfirmVehicleDetailsWithVinPage(vehicleNumber), true)

        "must go from MileagePage AVD10.5 to C-AVD4.0 in check mode when edit mode is on" in {
          navigator.nextPage(MileagePage(vehicleNumber), CheckMode, supplierEditMode, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.ConfirmVehicleDetailsWithVinController
              .supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, changed = true)
        }

        "must go from MileagePage AVD10.5 to AVD10.6 in normal mode when edit mode is on" in {
          val ua = supplierEditMode.unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.MILES, "25000"))
          navigator.nextPage(MileagePage(vehicleNumber), NormalMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.LeftOrRightHandDriveController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, NormalMode)
        }

        "must go from VatReliefPage AVD11.0 to AVD11.1 in check mode when editMode is on and Yes is selected" in {
          val ua = supplierEditMode.unsafeSet(VatReliefPage(vehicleNumber), true)
          navigator.nextPage(VatReliefPage(vehicleNumber), CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
            vehicledetails.routes.VatReliefReasonController.supplierOnPageLoad(testDraftId, supplierNumber, vehicleNumber, CheckMode)
        }
      }

      "must go from NumberOfVehiclesPage AVD10.0 to JourneyRecovery when one vehicle is selected and the vehicle has no supplier or import" in {
        val page = NumberOfVehiclesPage(VehicleNumber(1))
        val ua   = userAnswers.unsafeSet(page, NumberOfVehicles(OneMultiVehicle.One, None))
        navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from NumberOfVehiclesPage AVD10.0 to VehicleIdentificationNumbersController AMV1.0 (supplier) when more than one vehicle is selected" in {
        val page = NumberOfVehiclesPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, NumberOfVehicles(OneMultiVehicle.More, Some(5)))
        navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from NumberOfVehiclesPage AVD10.0 to VehicleIdentificationNumbersController AMV1.0 (import) when more than one vehicle is selected" in {
        val page = NumberOfVehiclesPage(VehicleNumber(1))
        val ua   = importVehicle.unsafeSet(page, NumberOfVehicles(OneMultiVehicle.More, Some(5)))
        navigator.nextPage(page, CheckMode, ua, NovaUserType.VatRegisteredOrganisation) mustBe
          vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from NumberOfVehiclesPage AVD10.0 to JourneyRecovery when no answer is found" in {
        navigator.nextPage(
          NumberOfVehiclesPage(VehicleNumber(1)),
          CheckMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VehicleRegistrationNumberKnownPage AVD10.2 to VehicleRegistrationNumberController AVD10.2a when the answer is Yes" in {
        val page = VehicleRegistrationNumberKnownPage(VehicleNumber(1))
        val ua   = supplierVehicle.unsafeSet(page, true)
        navigator.nextPage(page, CheckMode, ua, NovaUserType.PrivateIndividual) mustBe
          vehicledetails.routes.VehicleRegistrationNumberController.onPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), CheckMode)
      }

      "must go from VehicleRegistrationNumberKnownPage AVD10.2 to JourneyRecovery when there is no answer" in {
        navigator.nextPage(
          VehicleRegistrationNumberKnownPage(VehicleNumber(1)),
          CheckMode,
          userAnswers,
          NovaUserType.PrivateIndividual
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VatReliefPage AVD11.0 to C-AVD3.0 (supplier) when answer is No" in {
        val ua = supplierVehicle.unsafeSet(VatReliefPage(VehicleNumber(1)), false)
        navigator.nextPage(
          VatReliefPage(VehicleNumber(1)),
          CheckMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from VatReliefPage AVD11.0 to C-AVD3.0 (import) when answer is No" in {
        val ua = importVehicle.unsafeSet(VatReliefPage(VehicleNumber(1)), false)
        navigator.nextPage(
          VatReliefPage(VehicleNumber(1)),
          CheckMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from VatReliefPage AVD11.0 to VatReliefReasonController AVD11.1a (supplier) when answer is Yes" in {
        val ua = supplierVehicle.unsafeSet(VatReliefPage(VehicleNumber(1)), true)
        navigator.nextPage(
          VatReliefPage(VehicleNumber(1)),
          CheckMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.VatReliefReasonController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1), CheckMode)
      }

      "must go from VatReliefPage AVD11.0 to VatReliefReasonController AVD11.1b (import) when answer is Yes" in {
        val ua = importVehicle.unsafeSet(VatReliefPage(VehicleNumber(1)), true)
        navigator.nextPage(
          VatReliefPage(VehicleNumber(1)),
          CheckMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.VatReliefReasonController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1), CheckMode)
      }

      "must go from VatReliefPage AVD11.0 to JourneyRecovery when the vehicle has no supplier or import" in {
        val ua = userAnswers.unsafeSet(VatReliefPage(VehicleNumber(1)), true)
        navigator.nextPage(
          VatReliefPage(VehicleNumber(1)),
          CheckMode,
          ua,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VatReliefPage AVD11.0 to JourneyRecovery when there is no answer" in {
        navigator.nextPage(
          VatReliefPage(VehicleNumber(1)),
          CheckMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }

      "must go from VatReliefReasonPage AVD11.1 to C-AVD3.0 (supplier)" in {
        navigator.nextPage(
          VatReliefReasonPage(VehicleNumber(1)),
          CheckMode,
          supplierVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.supplierOnPageLoad(testDraftId, SupplierNumber(1), VehicleNumber(1))
      }

      "must go from VatReliefReasonPage AVD11.1 to C-AVD3.0 (import)" in {
        navigator.nextPage(
          VatReliefReasonPage(VehicleNumber(1)),
          CheckMode,
          importVehicle,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.importOnPageLoad(testDraftId, ImportNumber(1), VehicleNumber(1))
      }

      "must go from VatReliefReasonPage AVD11.1 to JourneyRecovery when the vehicle has no supplier or import" in {
        navigator.nextPage(
          VatReliefReasonPage(VehicleNumber(1)),
          CheckMode,
          userAnswers,
          NovaUserType.VatRegisteredOrganisation
        ) mustBe routes.JourneyRecoveryController.onPageLoad()
      }
    }
  }
}

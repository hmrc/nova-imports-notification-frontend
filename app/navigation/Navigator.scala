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

import controllers.*
import controllers.utils.IsOneVehicleOrAmend
import models.*
import models.VehicleIdentificationNumbersMethod.*
import pages.*
import pages.sections.initialquestions.*
import pages.sections.notifieraddress.*
import pages.sections.notifierdetails.*
import pages.sections.purchaseraddress.*
import pages.sections.purchaserdetails.*
import pages.sections.supplierdetails.*
import pages.sections.vehicledetails.*
import play.api.libs.json.Reads
import play.api.mvc.Call

import javax.inject.{Inject, Singleton}

@Singleton
class Navigator @Inject() () {

  private def initialQuestionsNormalRoutes(using draftId: DraftId): PartialFunction[Page, (UserAnswers, NovaUserType) => Call] = {
    case VehicleFromEuPage =>
      (userAnswers, userType) =>
        userType match {
          case NovaUserType.VatRegisteredOrganisation if UserContext.onDeregisteredJourney(userAnswers) =>
            vehicleFromEuToCheckAnswers(userAnswers)
          case NovaUserType.VatRegisteredOrganisation =>
            userAnswers.get(VehicleFromEuPage) match {
              case Some(_) => initialquestions.routes.VehicleBusinessUseController.onPageLoad(draftId, NormalMode)
              case _       => routes.JourneyRecoveryController.onPageLoad()
            }
          case NovaUserType.Agent if userAnswers.get(AgentSelectedClientPage).isDefined =>
            userAnswers.get(VehicleFromEuPage) match {
              case Some(_) => initialquestions.routes.AgentVehicleBusinessUseController.onPageLoad(draftId, NormalMode)
              case _       => routes.JourneyRecoveryController.onPageLoad()
            }
          case NovaUserType.Agent =>
            userAnswers.get(VehicleFromEuPage) match {
              case Some(_) => initialquestions.routes.BusinessPrivateController.onPageLoad(draftId, NormalMode)
              case _       => routes.JourneyRecoveryController.onPageLoad()
            }
          case _ =>
            userAnswers.get(VehicleFromEuPage) match {
              case Some(true)  => initialquestions.routes.BusinessPrivateController.onPageLoad(draftId, NormalMode)
              case Some(false) => initialquestions.routes.VehicleOutsideEUController.onPageLoad(draftId)
              case _           => routes.JourneyRecoveryController.onPageLoad()
            }
        }
    case VehicleBusinessUsePage =>
      (_, _) => initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(draftId)
    case AgentClientVehicleBusinessUsePage =>
      (_, _) => initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(draftId)
    case NotifyingAsPurchaserPage =>
      (userAnswers, _) =>
        userAnswers.get(NotifyingAsPurchaserPage) match {
          case Some(PurchaserOrOnBehalf.Purchaser)           => initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(draftId)
          case Some(PurchaserOrOnBehalf.OnBehalfOfPurchaser) =>
            initialquestions.routes.PurchaserBusinessOrIndividualController.onPageLoad(draftId, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case BusinessOrPrivatePage =>
      (_, _) => initialquestions.routes.PurchaserOrOnBehalfController.onPageLoad(draftId, NormalMode)
    case PurchaserBusinessOrIndividualPage =>
      (_, _) => initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(draftId)
  }

  private def initialQuestionsCheckRoutes(using draftId: DraftId): PartialFunction[Page, (UserAnswers, NovaUserType) => Call] = {
    case VehicleFromEuPage =>
      (userAnswers, userType) =>
        userType match {
          case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation =>
            vehicleFromEuToCheckAnswers(userAnswers)
          case NovaUserType.VatRegisteredOrganisation if UserContext.onDeregisteredJourney(userAnswers) =>
            vehicleFromEuToCheckAnswers(userAnswers)
          case _ => initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(draftId)
        }
    case VehicleBusinessUsePage | AgentClientVehicleBusinessUsePage | BusinessOrPrivatePage | PurchaserBusinessOrIndividualPage =>
      (_, _) => initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(draftId)
    case NotifyingAsPurchaserPage =>
      (userAnswers, _) =>
        userAnswers.get(NotifyingAsPurchaserPage) match {
          case Some(PurchaserOrOnBehalf.Purchaser)           => initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(draftId)
          case Some(PurchaserOrOnBehalf.OnBehalfOfPurchaser) =>
            initialquestions.routes.PurchaserBusinessOrIndividualController.onPageLoad(draftId, CheckMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
  }

  private def vehicleFromEuToCheckAnswers(userAnswers: UserAnswers)(using draftId: DraftId): Call =
    userAnswers.get(VehicleFromEuPage) match {
      case Some(false) => initialquestions.routes.VehicleOutsideEUController.onPageLoad(draftId)
      case Some(true)  => initialquestions.routes.InitialQuestionsCheckYourAnswersController.onPageLoad(draftId)
      case _           => routes.JourneyRecoveryController.onPageLoad()
    }

  private def normalRoutes(using draftId: DraftId): Page => (UserAnswers, NovaUserType) => Call = {
    case AboutYourDetailsPage =>
      (userAnswers, _) =>
        userAnswers.get(VehicleBusinessUsePage) match {
          case Some(true)  => notifierdetails.routes.PhoneNumberController.onPageLoad(draftId, NormalMode)
          case Some(false) => notifierdetails.routes.AddYourNameController.onPageLoad(draftId, NormalMode)
          case _           => routes.JourneyRecoveryController.onPageLoad()
        }
    case NameDetailsPage =>
      (_, _) => notifierdetails.routes.PhoneNumberController.onPageLoad(draftId, NormalMode)
    case BusinessNamePage =>
      (_, _) => notifierdetails.routes.PhoneNumberController.onPageLoad(draftId, NormalMode)
    case PurchaserNamePage =>
      (_, _) => purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController.onPageLoad(draftId)
    case PhoneNumberPage =>
      (_, _) => notifierdetails.routes.EmailAddressController.onPageLoad(draftId, NormalMode)
    case AddVehicleDetailsPage =>
      // adding by supplier is routed by the controller with the newly allocated supplierNumber set up
      (userAnswers, _) =>
        userAnswers.get(AddVehicleDetailsPage) match {
          case Some(AddVehicleDetails.BySpreadsheet) =>
            vehicledetails.routes.UploadVehicleSpreadsheetController.onPageLoad(draftId)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case AddImportVehicleDetailsPage =>
      (userAnswers, _) =>
        userAnswers.get(AddImportVehicleDetailsPage) match {
          // ByImportEntryNumber is handled in AddImportVehicleDetailsController, it needs an import number allocated
          case Some(AddImportVehicleDetails.BySpreadsheet) =>
            vehicledetails.routes.UploadVehicleSpreadsheetController.onPageLoad(draftId)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: UsePersonalDetailsAsSupplierPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(true) =>
            supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(draftId, page.supplierNumber)
          case Some(false) =>
            supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(draftId, page.supplierNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: UsePurchaserDetailsAsSupplierPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(true) =>
            supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(draftId, page.supplierNumber)
          case Some(false) =>
            supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(draftId, page.supplierNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: UseClientDetailsAsSupplierPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(true) =>
            supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(draftId, page.supplierNumber)
          case Some(false) =>
            supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(draftId, page.supplierNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case IsYourAddressInTheUkPage =>
      (userAnswers, _) =>
        userAnswers.get(IsYourAddressInTheUkPage) match {
          case Some(true)  => routes.LandingPageController.onPageLoadForDraft(draftId) // TODO: navigate to address-lookup-service - to be added later
          case Some(false) => routes.LandingPageController.onPageLoadForDraft(draftId) // TODO: navigate to AYA1.1 - to be added later
          case _           => routes.JourneyRecoveryController.onPageLoad()
        }
    case EmailAddressPage =>
      (_, _) => notifierdetails.routes.YourDetailsCheckYourAnswersController.onPageLoad(draftId)
    case PurchaserBusinessNamePage =>
      (_, _) => purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController.onPageLoad(draftId)
    case page: SupplierBusinessOrIndividualPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(BusinessOrPrivateIndividual.Business) =>
            supplierdetails.routes.SupplierBusinessNameController.onPageLoad(draftId, page.supplierNumber, NormalMode)
          case Some(BusinessOrPrivateIndividual.PrivateIndividual) =>
            supplierdetails.routes.SupplierNameController.onPageLoad(draftId, page.supplierNumber, NormalMode)
          case _ =>
            routes.JourneyRecoveryController.onPageLoad()
        }
    case IsPurchaserAddressInTheUkPage =>
      (userAnswers, _) =>
        userAnswers.get(IsPurchaserAddressInTheUkPage) match {
          case Some(true)  => routes.LandingPageController.onPageLoadForDraft(draftId) // TODO: navigate to APA2.0 when built
          case Some(false) => routes.LandingPageController.onPageLoadForDraft(draftId) // TODO: navigate to APA1.2 when built
          case _           => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: IsSupplierVatRegisteredPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(true) =>
            supplierdetails.routes.SupplierVatRegistrationDetailsController
              .onPageLoad(draftId, page.supplierNumber, NormalMode)
          case Some(false) =>
            supplierdetails.routes.SupplierDetailsCheckYourAnswersController
              .onPageLoad(draftId, page.supplierNumber)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: SupplierVatRegistrationNumberPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(vatNumberDetails) =>
            supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(draftId, page.supplierNumber)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VehicleDatesPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(dates) if dates.contains(VehicleDates.NoDates) =>
            vehicledetails.routes.NoVehicleDatesController.onPageLoad(draftId, page.supplierNumber, page.vehicleNumber)
          case Some(dates) if dates.contains(VehicleDates.FirstRegistration) =>
            vehicledetails.routes.DateOfFirstRegistrationController.supplierOnPageLoad(draftId, page.supplierNumber, page.vehicleNumber, NormalMode)
          case Some(dates) if dates.contains(VehicleDates.MadeAvailable) =>
            vehicledetails.routes.DateOfAvailabilityController.onPageLoad(draftId, page.supplierNumber, page.vehicleNumber, NormalMode)
          case Some(dates) if dates.contains(VehicleDates.PurchaseInvoiceDate) =>
            vehicledetails.routes.PurchaseInvoiceDateController.onPageLoad(draftId, page.supplierNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: PurchaseInvoiceDatePage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(_) =>
            vehicledetails.routes.PurchaseInvoiceNumberController.onPageLoad(draftId, page.supplierNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: PurchaseInvoiceNumberPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(_) =>
            vehicledetails.routes.TotalAmountPaidController.onPageLoadSupplier(draftId, page.supplierNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: DateOfAvailabilityPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(_) if purchaseInvoiceDateSelected(userAnswers, page.supplierNumber, page.vehicleNumber) =>
            vehicledetails.routes.PurchaseInvoiceDateController.onPageLoad(draftId, page.supplierNumber, page.vehicleNumber, NormalMode)
          case Some(_) =>
            vehicledetails.routes.NoPurchaseInvoiceReasonController.onPageLoad(draftId, page.supplierNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: DateOfFirstRegistrationKnownPage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleImportNumber(page.vehicleNumber)) match {
          case (Some(true), Some(importNumber)) =>
            vehicledetails.routes.DateOfFirstRegistrationController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case (Some(false), Some(importNumber)) =>
            vehicledetails.routes.AddVehicleTypeController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: DateOfFirstRegistrationPage =>
      (userAnswers, _) =>
        (
          userAnswers.get(page),
          userAnswers.vehicleSupplierNumber(page.vehicleNumber),
          userAnswers.vehicleImportNumber(page.vehicleNumber)
        ) match {
          case (Some(_), Some(supplierNumber), _) =>
            vehicledetails.routes.CountryOfFirstRegistrationController
              .supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(_), None, Some(importNumber)) =>
            vehicledetails.routes.CountryOfFirstRegistrationController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: CountryOfFirstRegistrationPage =>
      (userAnswers, _) =>
        (
          userAnswers.get(page),
          userAnswers.vehicleSupplierNumber(page.vehicleNumber),
          userAnswers.vehicleImportNumber(page.vehicleNumber)
        ) match {
          case (Some(_), Some(supplierNumber), _) if madeAvailableSelected(userAnswers, supplierNumber, page.vehicleNumber) =>
            vehicledetails.routes.DateOfAvailabilityController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(_), Some(supplierNumber), _) =>
            vehicledetails.routes.PurchaseInvoiceDateController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(_), None, Some(importNumber)) =>
            vehicledetails.routes.AddVehicleTypeController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: NoPurchaseInvoiceReasonPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(_) =>
            vehicledetails.routes.TotalAmountPaidController.onPageLoadSupplier(draftId, page.supplierNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: TotalAmountPaidPage =>
      (userAnswers, _) =>
        (
          userAnswers.get(page),
          userAnswers.vehicleSupplierNumber(page.vehicleNumber),
          userAnswers.vehicleImportNumber(page.vehicleNumber)
        ) match {
          case (Some(_), Some(supplierNumber), _) =>
            vehicledetails.routes.PaymentCurrencyController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(_), None, Some(importNumber)) =>
            vehicledetails.routes.PaymentCurrencyController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: PaymentCurrencyPage =>
      (userAnswers, _) =>
        (
          userAnswers.get(page),
          userAnswers.vehicleSupplierNumber(page.vehicleNumber),
          userAnswers.vehicleImportNumber(page.vehicleNumber)
        ) match {
          case (Some(_), Some(supplierNumber), _) =>
            vehicledetails.routes.AddVehicleTypeController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(_), None, Some(importNumber)) =>
            vehicledetails.routes.VatReliefController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: ImportEntryNumberPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(_) => vehicledetails.routes.ImportEntryDateController.onPageLoad(draftId, page.importNumber, NormalMode)
          case _       => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: ImportEntryDatePage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(_) => vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(draftId, page.importNumber)
          case _       => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: NotificationReferencePage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(_) => vehicleIdentificationNumberRoute(page.vehicleNumber, userAnswers, NormalMode)
          case _       => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: CommodityCodePage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleImportNumber(page.vehicleNumber)) match {
          case (Some(_), Some(importNumber)) =>
            vehicledetails.routes.MileageController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VehicleIdentificationNumbersPage =>
      (userAnswers, _) =>
        (
          userAnswers.get(page),
          userAnswers.vehicleSupplierNumber(page.vehicleNumber),
          userAnswers.vehicleImportNumber(page.vehicleNumber)
        ) match {
          case (Some(EnterManually), Some(supplierNumber), _) =>
            vehicledetails.routes.EnterVinNumbersController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(EnterManually), None, Some(importNumber)) =>
            vehicledetails.routes.EnterVinNumbersController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case (Some(UploadCsv), Some(supplierNumber), _) =>
            vehicledetails.routes.UploadVinNumbersController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, restart = false)
          case (Some(UploadCsv), None, Some(importNumber)) =>
            vehicledetails.routes.UploadVinNumbersController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, restart = false)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: NumberOfVehiclesPage =>
      (userAnswers, _) =>
        (
          userAnswers.get(page).map(_.oneMultiVehicle),
          userAnswers.vehicleSupplierNumber(page.vehicleNumber),
          userAnswers.vehicleImportNumber(page.vehicleNumber)
        ) match {
          case (Some(OneMultiVehicle.One), _, _)                     => vehicleIdentificationNumberRoute(page.vehicleNumber, userAnswers, NormalMode)
          case (Some(OneMultiVehicle.More), Some(supplierNumber), _) =>
            vehicledetails.routes.DateOfArrivalController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(OneMultiVehicle.More), None, Some(importNumber)) =>
            vehicledetails.routes.DateOfArrivalController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VehicleRegistrationNumberKnownPage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber)) match {
          case (Some(true), Some(supplierNumber)) =>
            vehicledetails.routes.VehicleRegistrationNumberController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(false), Some(supplierNumber)) =>
            vehicledetails.routes.DateOfArrivalController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: DateOfArrivalPage =>
      (userAnswers, _) =>
        (userAnswers.vehicleSupplierNumber(page.vehicleNumber), userAnswers.vehicleImportNumber(page.vehicleNumber)) match {
          case (Some(supplierNumber), _) =>
            vehicledetails.routes.MileageController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (_, Some(importNumber)) =>
            vehicledetails.routes.CommodityCodeController.onPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VehicleRegistrationNumberPage =>
      (userAnswers, _) =>
        userAnswers
          .vehicleSupplierNumber(page.vehicleNumber)
          .fold(routes.JourneyRecoveryController.onPageLoad())(supplierNumber =>
            vehicledetails.routes.DateOfArrivalController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          )
    case page: MileagePage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber), userAnswers.vehicleImportNumber(page.vehicleNumber)) match {
          case (Some(_), Some(supplierNumber), _) =>
            vehicledetails.routes.LeftOrRightHandDriveController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(_), None, Some(importNumber)) =>
            vehicledetails.routes.LeftOrRightHandDriveController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: LeftOrRightHandDrivePage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber), userAnswers.vehicleImportNumber(page.vehicleNumber)) match {
          case (Some(_), Some(supplierNumber), _) =>
            vehicledetails.routes.TotalValueOfOptionsController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(_), None, Some(importNumber)) =>
            vehicledetails.routes.TotalAmountPaidController.onPageLoadImport(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VehicleIdentificationNumberPage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber), userAnswers.vehicleImportNumber(page.vehicleNumber)) match {
          case (Some(_), Some(supplierNumber), _) =>
            vehicledetails.routes.VehicleRegistrationNumberKnownController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(_), None, Some(importNumber)) =>
            vehicledetails.routes.DateOfArrivalController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: TotalValueOfOptionsPage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber)) match {
          case (Some(_), Some(supplierNumber)) =>
            userAnswers.get(IsSupplierVatRegisteredPage(supplierNumber)) match {
              case Some(true) =>
                vehicledetails.routes.CouldNotClaimVatController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
              case _ =>
                vehicledetails.routes.VatReliefController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
            }

          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: CouldNotClaimVatPage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber)) match {
          case (Some(_), Some(supplierNumber)) =>
            vehicledetails.routes.VatMarginSchemeController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VatMarginSchemePage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber)) match {
          case (Some(_), Some(supplierNumber)) =>
            vehicledetails.routes.VatReliefController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VatReliefPage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber), userAnswers.vehicleImportNumber(page.vehicleNumber)) match {
          case (Some(false), _, _) =>
            confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
          case (Some(true), Some(supplierNumber), _) =>
            vehicledetails.routes.VatReliefReasonController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, NormalMode)
          case (Some(true), _, Some(importNumber)) =>
            vehicledetails.routes.VatReliefReasonController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, NormalMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VatReliefReasonPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(_) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
          case _       => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: AddVehicleTypePage =>
      (userAnswers, _) =>
        (
          userAnswers.get(page),
          userAnswers.vehicleSupplierNumber(page.vehicleNumber),
          userAnswers.vehicleImportNumber(page.vehicleNumber)
        ) match {
          case (Some(_), Some(supplierNumber), _) =>
            vehicledetails.routes.ConfirmVehicleDetailsController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber)
          case (Some(_), None, Some(importNumber)) =>
            vehicledetails.routes.ConfirmVehicleDetailsController.importOnPageLoad(draftId, importNumber, page.vehicleNumber)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: AddVehicleDetailsCarPage                 => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsLightCommercialPage     => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsHeavyCommercialPage     => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsMotorcyclePage          => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsMotorCaravanPage        => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsAgriculturalTractorPage => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsContractorsPlantPage    => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case _                                              => (_, _) => routes.LandingPageController.onPageLoadForDraft(draftId)
  }

  private def checkRouteMap(using draftId: DraftId): Page => (UserAnswers, NovaUserType) => Call = {
    case NameDetailsPage =>
      (_, _) => notifierdetails.routes.YourDetailsCheckYourAnswersController.onPageLoad(draftId)
    case BusinessNamePage =>
      (_, _) => notifierdetails.routes.YourDetailsCheckYourAnswersController.onPageLoad(draftId)
    case PurchaserNamePage =>
      (_, _) => purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController.onPageLoad(draftId)
    case PhoneNumberPage =>
      (_, _) => notifierdetails.routes.YourDetailsCheckYourAnswersController.onPageLoad(draftId)
    case EmailAddressPage =>
      (_, _) => notifierdetails.routes.YourDetailsCheckYourAnswersController.onPageLoad(draftId)
    case PurchaserBusinessNamePage =>
      (_, _) => purchaserdetails.routes.PurchaserDetailsCheckYourAnswersController.onPageLoad(draftId)
    case page: SupplierBusinessOrIndividualPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(BusinessOrPrivateIndividual.Business) =>
            supplierdetails.routes.SupplierBusinessNameController.onPageLoad(draftId, page.supplierNumber, CheckMode)
          case Some(BusinessOrPrivateIndividual.PrivateIndividual) =>
            supplierdetails.routes.SupplierNameController.onPageLoad(draftId, page.supplierNumber, CheckMode)
          case _ =>
            routes.JourneyRecoveryController.onPageLoad()
        }
    case page: IsSupplierVatRegisteredPage =>
      (userAnswers, _) =>
        userAnswers.get(page) match {
          case Some(true) =>
            supplierdetails.routes.SupplierVatRegistrationDetailsController
              .onPageLoad(draftId, page.supplierNumber, CheckMode)
          case Some(false) =>
            supplierdetails.routes.SupplierDetailsCheckYourAnswersController
              .onPageLoad(draftId, page.supplierNumber)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: SupplierQuestionPage[?]
        if page.isInstanceOf[SupplierNamePage] ||
          page.isInstanceOf[SupplierBusinessNamePage] ||
          page.isInstanceOf[SupplierVatRegistrationNumberPage] =>
      (_, _) => supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(draftId, page.supplierNumber)
    case page: NotificationReferencePage =>
      (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: NumberOfVehiclesPage =>
      (userAnswers, _) =>
        (
          userAnswers.get(page).map(_.oneMultiVehicle),
          userAnswers.vehicleSupplierNumber(page.vehicleNumber),
          userAnswers.vehicleImportNumber(page.vehicleNumber)
        ) match {
          case (Some(OneMultiVehicle.One), _, _) =>
            vehicleIdentificationNumberRoute(page.vehicleNumber, userAnswers, CheckMode)
          case (Some(OneMultiVehicle.More), _, _) =>
            confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VehicleRegistrationNumberKnownPage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber)) match {
          case (Some(true), Some(supplierNumber)) =>
            vehicledetails.routes.VehicleRegistrationNumberController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, CheckMode)
          case (Some(false), _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
          case _                => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VehicleRegistrationNumberPage   => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: DateOfArrivalPage               => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: CommodityCodePage               => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: MileagePage                     => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: LeftOrRightHandDrivePage        => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: TotalValueOfOptionsPage         => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: CouldNotClaimVatPage            => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: VatMarginSchemePage             => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: VehicleIdentificationNumberPage =>
      (userAnswers, _) =>
        userAnswers.vehicleSupplierNumber(page.vehicleNumber) match {
          case Some(supplierNumber)
              if IsOneVehicleOrAmend(userAnswers, page.vehicleNumber) &&
                userAnswers.get(VehicleRegistrationNumberKnownPage(page.vehicleNumber)).isEmpty =>
            vehicledetails.routes.VehicleRegistrationNumberKnownController.onPageLoad(draftId, supplierNumber, page.vehicleNumber, CheckMode)
          case _ => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
        }
    case page: VatReliefPage =>
      (userAnswers, _) =>
        (userAnswers.get(page), userAnswers.vehicleSupplierNumber(page.vehicleNumber), userAnswers.vehicleImportNumber(page.vehicleNumber)) match {
          case (Some(false), _, _) =>
            confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
          case (Some(true), Some(supplierNumber), _) =>
            vehicledetails.routes.VatReliefReasonController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber, CheckMode)
          case (Some(true), _, Some(importNumber)) =>
            vehicledetails.routes.VatReliefReasonController.importOnPageLoad(draftId, importNumber, page.vehicleNumber, CheckMode)
          case _ => routes.JourneyRecoveryController.onPageLoad()
        }
    case page: VatReliefReasonPage => (userAnswers, _) => confirmAdditionalVehicleDetailsRoute(userAnswers, page.vehicleNumber)
    case page: VehicleDatesPage    =>
      (userAnswers, _) =>
        if (userAnswers.get(page).exists(_.contains(VehicleDates.NoDates)))
          vehicledetails.routes.NoVehicleDatesController.onPageLoad(draftId, page.supplierNumber, page.vehicleNumber)
        else ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: PurchaseInvoiceDatePage   => (userAnswers, _) => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: PurchaseInvoiceNumberPage => (userAnswers, _) => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: DateOfAvailabilityPage    => (userAnswers, _) => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: DateOfFirstRegistrationKnownPage =>
      (userAnswers, _) => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: DateOfFirstRegistrationPage =>
      (userAnswers, _) => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: CountryOfFirstRegistrationPage =>
      (userAnswers, _) => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: NoPurchaseInvoiceReasonPage =>
      (userAnswers, _) => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: TotalAmountPaidPage      => (userAnswers, _) => paymentCheckModeRoute(userAnswers, page.vehicleNumber)
    case page: PaymentCurrencyPage      => (userAnswers, _) => paymentCheckModeRoute(userAnswers, page.vehicleNumber)
    case page: AddVehicleTypePage       => (userAnswers, _) => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, page.vehicleNumber)
    case page: AddVehicleDetailsCarPage => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsLightCommercialPage     => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsHeavyCommercialPage     => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsMotorcyclePage          => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsMotorCaravanPage        => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsAgriculturalTractorPage => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: AddVehicleDetailsContractorsPlantPage    => (userAnswers, _) => addVehicleDetailsRoute(page, userAnswers)
    case page: ImportEntryNumberPage => (_, _) => vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(draftId, page.importNumber)
    case page: ImportEntryDatePage   => (_, _) => vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(draftId, page.importNumber)
    case _                           =>
      (_, _) => routes.LandingPageController.onPageLoadForDraft(draftId)
  }

  private def confirmAdditionalVehicleDetailsRoute(userAnswers: UserAnswers, vehicleNumber: VehicleNumber)(using draftId: DraftId): Call =
    (userAnswers.vehicleSupplierNumber(vehicleNumber), userAnswers.vehicleImportNumber(vehicleNumber)) match {
      case (Some(supplierNumber), _) =>
        vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber)
      case (None, Some(importNumber)) =>
        vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.importOnPageLoad(draftId, importNumber, vehicleNumber)
      case _ => routes.JourneyRecoveryController.onPageLoad()
    }

  private def paymentCheckModeRoute(userAnswers: UserAnswers, vehicleNumber: VehicleNumber)(using draftId: DraftId): Call =
    (userAnswers.vehicleSupplierNumber(vehicleNumber), userAnswers.vehicleImportNumber(vehicleNumber)) match {
      case (None, Some(importNumber)) =>
        vehicledetails.routes.ConfirmAdditionalVehicleDetailsController.importOnPageLoad(draftId, importNumber, vehicleNumber)
      case _ => ConfirmVehicleDetailsJourney.checkModeRoute(draftId, userAnswers, vehicleNumber)
    }

  private def vehicleIdentificationNumberRoute(vehicleNumber: VehicleNumber, userAnswers: UserAnswers, mode: Mode)(using draftId: DraftId): Call =
    (userAnswers.vehicleSupplierNumber(vehicleNumber), userAnswers.vehicleImportNumber(vehicleNumber)) match {
      case (Some(supplierNumber), _) =>
        vehicledetails.routes.VehicleIdentificationNumberController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, mode)
      case (None, Some(importNumber)) =>
        vehicledetails.routes.VehicleIdentificationNumberController.importOnPageLoad(draftId, importNumber, vehicleNumber, mode)
      case _ => routes.JourneyRecoveryController.onPageLoad()
    }

  private def addVehicleDetailsRoute[A](page: AddVehicleDetailsQuestionPage[A], userAnswers: UserAnswers)(implicit
    rds: Reads[A],
    draftId: DraftId
  ): Call =
    (
      userAnswers.get(page),
      userAnswers.vehicleSupplierNumber(page.vehicleNumber),
      userAnswers.vehicleImportNumber(page.vehicleNumber)
    ) match {
      case (Some(_), Some(supplierNumber), _) =>
        vehicledetails.routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(draftId, supplierNumber, page.vehicleNumber)
      case (Some(_), None, Some(importNumber)) =>
        vehicledetails.routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(draftId, importNumber, page.vehicleNumber)
      case _ => routes.JourneyRecoveryController.onPageLoad()
    }

  // Pages inside a notification are routed to the draft whose record holds the answers
  def nextPage(page: Page, mode: Mode, userAnswers: UserAnswers, userType: NovaUserType): Call =
    userAnswers.get(DraftIdPage) match {
      case Some(draftId) =>
        given DraftId              = draftId
        val initialQuestionsRoutes = if (mode == NormalMode) initialQuestionsNormalRoutes else initialQuestionsCheckRoutes
        initialQuestionsRoutes.lift(page) match {
          case Some(route)                => route(userAnswers, userType)
          case None if mode == NormalMode => normalRoutes(page)(userAnswers, userType)
          case None                       =>
            ConfirmVehicleDetailsWithVinJourney
              .editModeRoute(draftId, userAnswers, page)
              .getOrElse(checkRouteMap(page)(userAnswers, userType))
        }
      case None => routes.JourneyRecoveryController.onPageLoad()
    }

  private def purchaseInvoiceDateSelected(userAnswers: UserAnswers, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber): Boolean =
    dateSelected(userAnswers, supplierNumber, vehicleNumber, VehicleDates.PurchaseInvoiceDate)

  private def madeAvailableSelected(userAnswers: UserAnswers, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber): Boolean =
    dateSelected(userAnswers, supplierNumber, vehicleNumber, VehicleDates.MadeAvailable)

  private def dateSelected(userAnswers: UserAnswers, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber, date: VehicleDates): Boolean =
    userAnswers.get(VehicleDatesPage(supplierNumber, vehicleNumber)).exists(_.contains(date))
}

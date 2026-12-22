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

import controllers.vehicledetails.routes
import models.{AddVehicleType, CheckMode, DraftId, OneMultiVehicle, UserAnswers, VehicleDates, VehicleNumber}
import pages.Page
import pages.sections.vehicledetails.*
import play.api.mvc.Call
import viewmodels.checkAnswers.ConfirmVehicleTypeDetailsHelper

object ConfirmVehicleDetailsWithVinJourney {

  def editModeRoute(draftId: DraftId, answers: UserAnswers, page: Page): Option[Call] =
    vehicleNumberOfPage(page)
      .filter(vehicleNumber => answers.get(ConfirmVehicleDetailsWithVinPage(vehicleNumber)).contains(true))
      .flatMap { vehicleNumber =>
        val confirmRoute                  = confirmVehicleDetailsWithVinRoute(draftId, answers, vehicleNumber)
        val firstUnansweredOrConfirmRoute = firstUnansweredRoute(draftId, answers, vehicleNumber).orElse(confirmRoute)
        val supplierVehicle               = answers.vehicleSupplierNumber(vehicleNumber).isDefined

        page match {
          // returns None for an answer with a follow-up question, Navigator will then use checkRouteMap
          case page: VehicleDatesPage if answers.get(page).exists(_.contains(VehicleDates.NoDates))                  => None
          case page: VehicleRegistrationNumberKnownPage if answers.get(page).contains(true)                          => None
          case page: VatReliefPage if answers.get(page).contains(true)                                               => None
          case page: NumberOfVehiclesPage if answers.get(page).map(_.oneMultiVehicle).contains(OneMultiVehicle.More) =>
            vehicleIdentificationNumbersRoute(draftId, answers, vehicleNumber)
          case page: NumberOfVehiclesPage
              if answers.get(page).map(_.oneMultiVehicle).contains(OneMultiVehicle.One) && supplierVehicle &&
                answers.get(VehicleRegistrationNumberKnownPage(vehicleNumber)).isEmpty =>
            answers
              .vehicleSupplierNumber(vehicleNumber)
              .map(supplierNumber => routes.VehicleRegistrationNumberKnownController.onPageLoad(draftId, supplierNumber, vehicleNumber, CheckMode))
          case _: AddVehicleTypePage if !addVehicleDetailsQuestionAnswered(answers, vehicleNumber) =>
            addVehicleDetailsQuestionRoute(draftId, answers, vehicleNumber)
          case _: AddVehicleTypePage                     => firstUnansweredOrConfirmRoute
          case _: VehicleDatesPage                       => firstUnansweredOrConfirmRoute
          case _: DateOfFirstRegistrationKnownPage       => firstUnansweredOrConfirmRoute
          case _: DateOfFirstRegistrationPage            => firstUnansweredOrConfirmRoute
          case _: CountryOfFirstRegistrationPage         => firstUnansweredOrConfirmRoute
          case _: DateOfAvailabilityPage                 => firstUnansweredOrConfirmRoute
          case _: PurchaseInvoiceDatePage                => firstUnansweredOrConfirmRoute
          case _: PurchaseInvoiceNumberPage              => firstUnansweredOrConfirmRoute
          case _: NoPurchaseInvoiceReasonPage            => firstUnansweredOrConfirmRoute
          case _: TotalAmountPaidPage if supplierVehicle => firstUnansweredOrConfirmRoute
          case _: PaymentCurrencyPage if supplierVehicle => firstUnansweredOrConfirmRoute
          case _                                         => confirmRoute
        }
      }

  private def confirmVehicleDetailsWithVinRoute(draftId: DraftId, answers: UserAnswers, vehicleNumber: VehicleNumber): Option[Call] =
    (answers.vehicleSupplierNumber(vehicleNumber), answers.vehicleImportNumber(vehicleNumber)) match {
      case (Some(supplierNumber), _) =>
        Some(routes.ConfirmVehicleDetailsWithVinController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber, changed = true))
      case (None, Some(importNumber)) =>
        Some(routes.ConfirmVehicleDetailsWithVinController.importOnPageLoad(draftId, importNumber, vehicleNumber, changed = true))
      case _ => None
    }

  private def vehicleIdentificationNumbersRoute(draftId: DraftId, answers: UserAnswers, vehicleNumber: VehicleNumber): Option[Call] =
    (answers.vehicleSupplierNumber(vehicleNumber), answers.vehicleImportNumber(vehicleNumber)) match {
      case (Some(supplierNumber), _) =>
        Some(routes.VehicleIdentificationNumbersController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber))
      case (None, Some(importNumber)) =>
        Some(routes.VehicleIdentificationNumbersController.importOnPageLoad(draftId, importNumber, vehicleNumber))
      case _ => None
    }

  private def firstUnansweredRoute(draftId: DraftId, answers: UserAnswers, vehicleNumber: VehicleNumber): Option[Call] =
    (answers.vehicleSupplierNumber(vehicleNumber), answers.vehicleImportNumber(vehicleNumber)) match {
      case (Some(supplierNumber), _) =>
        ConfirmVehicleDetailsJourney.supplierFirstUnanswered(draftId, answers, supplierNumber, vehicleNumber)
      case (None, Some(importNumber)) =>
        ConfirmVehicleDetailsJourney.importFirstUnanswered(draftId, answers, importNumber, vehicleNumber)
      case _ => None
    }

  private def addVehicleDetailsQuestionRoute(draftId: DraftId, answers: UserAnswers, vehicleNumber: VehicleNumber): Option[Call] =
    (answers.vehicleSupplierNumber(vehicleNumber), answers.vehicleImportNumber(vehicleNumber)) match {
      case (Some(supplierNumber), _) =>
        ConfirmVehicleTypeDetailsHelper.supplierChange(draftId, answers, supplierNumber, vehicleNumber)
      case (None, Some(importNumber)) =>
        ConfirmVehicleTypeDetailsHelper.importChange(draftId, answers, importNumber, vehicleNumber)
      case _ => None
    }

  private def addVehicleDetailsQuestionAnswered(answers: UserAnswers, vehicleNumber: VehicleNumber): Boolean =
    answers.get(AddVehicleTypePage(vehicleNumber)).exists {
      case AddVehicleType.Car                 => answers.get(AddVehicleDetailsCarPage(vehicleNumber)).isDefined
      case AddVehicleType.Lcv                 => answers.get(AddVehicleDetailsLightCommercialPage(vehicleNumber)).isDefined
      case AddVehicleType.Hcv                 => answers.get(AddVehicleDetailsHeavyCommercialPage(vehicleNumber)).isDefined
      case AddVehicleType.Motorcycle          => answers.get(AddVehicleDetailsMotorcyclePage(vehicleNumber)).isDefined
      case AddVehicleType.MotorCaravan        => answers.get(AddVehicleDetailsMotorCaravanPage(vehicleNumber)).isDefined
      case AddVehicleType.AgriculturalTractor => answers.get(AddVehicleDetailsAgriculturalTractorPage(vehicleNumber)).isDefined
      case AddVehicleType.ContractorsPlant    => answers.get(AddVehicleDetailsContractorsPlantPage(vehicleNumber)).isDefined
    }

  private def vehicleNumberOfPage(page: Page): Option[VehicleNumber] =
    page match {
      case page: VehicleDatesPage                   => Some(page.vehicleNumber)
      case page: DateOfFirstRegistrationKnownPage   => Some(page.vehicleNumber)
      case page: DateOfFirstRegistrationPage        => Some(page.vehicleNumber)
      case page: CountryOfFirstRegistrationPage     => Some(page.vehicleNumber)
      case page: DateOfAvailabilityPage             => Some(page.vehicleNumber)
      case page: PurchaseInvoiceDatePage            => Some(page.vehicleNumber)
      case page: PurchaseInvoiceNumberPage          => Some(page.vehicleNumber)
      case page: NoPurchaseInvoiceReasonPage        => Some(page.vehicleNumber)
      case page: TotalAmountPaidPage                => Some(page.vehicleNumber)
      case page: PaymentCurrencyPage                => Some(page.vehicleNumber)
      case page: AddVehicleTypePage                 => Some(page.vehicleNumber)
      case page: AddVehicleDetailsQuestionPage[?]   => Some(page.vehicleNumber)
      case page: NotificationReferencePage          => Some(page.vehicleNumber)
      case page: NumberOfVehiclesPage               => Some(page.vehicleNumber)
      case page: VehicleIdentificationNumberPage    => Some(page.vehicleNumber)
      case page: VehicleRegistrationNumberKnownPage => Some(page.vehicleNumber)
      case page: VehicleRegistrationNumberPage      => Some(page.vehicleNumber)
      case page: DateOfArrivalPage                  => Some(page.vehicleNumber)
      case page: CommodityCodePage                  => Some(page.vehicleNumber)
      case page: MileagePage                        => Some(page.vehicleNumber)
      case page: LeftOrRightHandDrivePage           => Some(page.vehicleNumber)
      case page: TotalValueOfOptionsPage            => Some(page.vehicleNumber)
      case page: CouldNotClaimVatPage               => Some(page.vehicleNumber)
      case page: VatMarginSchemePage                => Some(page.vehicleNumber)
      case page: VatReliefPage                      => Some(page.vehicleNumber)
      case page: VatReliefReasonPage                => Some(page.vehicleNumber)
      case _                                        => None
    }
}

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
import models.{DraftId, UserAnswers, VehicleNumber}
import pages.Page
import pages.sections.vehicledetails.*
import play.api.mvc.Call

object ConfirmVehicleDetailsWithVinJourney {

  def editModeRoute(draftId: DraftId, answers: UserAnswers, page: Page): Option[Call] =
    vehicleNumberOfPage(page)
      .filter(vehicleNumber => answers.get(ConfirmVehicleDetailsWithVinPage(vehicleNumber)).contains(true))
      .flatMap { vehicleNumber =>
        (answers.vehicleSupplierNumber(vehicleNumber), answers.vehicleImportNumber(vehicleNumber)) match {
          case (Some(supplierNumber), _) =>
            Some(routes.ConfirmVehicleDetailsWithVinController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber))
          case (None, Some(importNumber)) =>
            Some(routes.ConfirmVehicleDetailsWithVinController.importOnPageLoad(draftId, importNumber, vehicleNumber))
          case _ => None
        }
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

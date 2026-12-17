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

import controllers.BaseController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import models.requests.DataRequest
import models.{DraftId, ImportNumber, SupplierNumber, VehicleNumber}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.introduction.AmendSubmittedNotificationPage
import play.api.mvc.*
import services.{ImportService, SupplierService, VehicleService}
import views.html.AddingMultipleVehiclesErrorView

import javax.inject.Inject

class AddingMultipleVehiclesErrorController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  supplierService: SupplierService,
  importService: ImportService,
  vehicleService: VehicleService,
  view: AddingMultipleVehiclesErrorView
) extends BaseController {

  import AddingMultipleVehiclesErrorController.*

  def supplierOnPageLoad(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, supplierGuardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber)) {
      implicit request =>
        val supplierToReview = (supplierNumber +: supplierService.inOrder(request.userAnswers).map { case (number, _) => number })
          .find(number => VehiclesBoughtFromSupplierController.vehicleRows(vehicleService, request.userAnswers, number).nonEmpty)
          .getOrElse(supplierNumber)

        Ok(view(draftId, routes.VehiclesBoughtFromSupplierController.onPageLoad(draftId, supplierToReview)))
    }

  def importOnPageLoad(draftId: DraftId, importNumber: ImportNumber, vehicleNumber: VehicleNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, importGuardPredicate(importService, vehicleService, importNumber, vehicleNumber)) {
      implicit request =>
        val importToReview = (importNumber +: importService.inOrder(request.userAnswers).map { case (number, _) => number })
          .find(number => AddVehicleByImportEntryController.vehicleRows(vehicleService, request.userAnswers, number).nonEmpty)
          .getOrElse(importNumber)

        Ok(view(draftId, routes.AddVehicleByImportEntryController.onPageLoad(draftId, importToReview)))
    }
}

object AddingMultipleVehiclesErrorController {

  def supplierGuardPredicate(
    supplierService: SupplierService,
    vehicleService: VehicleService,
    supplierNumber: SupplierNumber,
    vehicleNumber: VehicleNumber
  )(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      !request.userAnswers.get(AmendSubmittedNotificationPage).contains(true) &&
      request.userAnswers.get(VehicleFromEuPage).contains(true) &&
      supplierService.numberHasValues(request.userAnswers, supplierNumber) &&
      vehicleService.belongsToSupplier(request.userAnswers, vehicleNumber, supplierNumber) &&
      vehicleService.numberHasValues(request.userAnswers, vehicleNumber) &&
      ConfirmVehicleTypeDetailsController.vehicleDetailsSection(request.userAnswers, vehicleNumber).isDefined &&
      vehicleService.moreThanOneVehicle(request.userAnswers)

  def importGuardPredicate(
    importService: ImportService,
    vehicleService: VehicleService,
    importNumber: ImportNumber,
    vehicleNumber: VehicleNumber
  )(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      !request.userAnswers.get(AmendSubmittedNotificationPage).contains(true) &&
      request.userAnswers.get(VehicleFromEuPage).contains(false) &&
      (request.userContext.isVatRegisteredOrganisation || request.userContext.isAgent) &&
      importService.numberHasValues(request.userAnswers, importNumber) &&
      vehicleService.belongsToImport(request.userAnswers, vehicleNumber, importNumber) &&
      vehicleService.numberHasValues(request.userAnswers, vehicleNumber) &&
      ConfirmVehicleTypeDetailsController.vehicleDetailsSection(request.userAnswers, vehicleNumber).isDefined &&
      vehicleService.moreThanOneVehicle(request.userAnswers)
}

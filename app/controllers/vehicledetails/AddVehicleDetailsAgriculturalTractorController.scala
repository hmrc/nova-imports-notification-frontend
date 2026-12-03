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
import forms.AddVehicleDetailsAgriculturalTractorFormProvider
import models.requests.DataRequest
import models.{AddVehicleType, DraftId, ImportNumber, Mode, NovaUserType, SupplierNumber, VehicleNumber}
import navigation.Navigator
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{AddVehicleDetailsAgriculturalTractorPage, AddVehicleTypePage}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents, Result}
import repositories.SessionRepository
import services.{ImportService, SupplierService, VehicleService}
import views.html.AddVehicleDetailsAgriculturalTractorView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class AddVehicleDetailsAgriculturalTractorController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: AddVehicleDetailsAgriculturalTractorFormProvider,
  supplierService: SupplierService,
  importService: ImportService,
  vehicleService: VehicleService,
  view: AddVehicleDetailsAgriculturalTractorView
)(implicit ec: ExecutionContext)
    extends BaseController {

  import AddVehicleDetailsAgriculturalTractorController.*

  def supplierOnPageLoad(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, supplierGuardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber)) {
      implicit request =>
        handlePageLoad(
          vehicleNumber,
          routes.AddVehicleDetailsAgriculturalTractorController.supplierOnSubmit(draftId, supplierNumber, vehicleNumber, mode)
        )
    }

  def importOnPageLoad(draftId: DraftId, importNumber: ImportNumber, vehicleNumber: VehicleNumber, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, importGuardPredicate(importService, vehicleService, importNumber, vehicleNumber)) {
      implicit request =>
        handlePageLoad(
          vehicleNumber,
          routes.AddVehicleDetailsAgriculturalTractorController.importOnSubmit(draftId, importNumber, vehicleNumber, mode)
        )
    }

  def supplierOnSubmit(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber, mode: Mode): Action[AnyContent] =
    actions
      .authAndGetDraftDataWithUserTypeGuard(draftId, supplierGuardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber))
      .async { implicit request =>
        handleSubmit(
          vehicleNumber,
          routes.AddVehicleDetailsAgriculturalTractorController.supplierOnSubmit(draftId, supplierNumber, vehicleNumber, mode),
          mode
        )
      }

  def importOnSubmit(draftId: DraftId, importNumber: ImportNumber, vehicleNumber: VehicleNumber, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, importGuardPredicate(importService, vehicleService, importNumber, vehicleNumber)).async {
      implicit request =>
        handleSubmit(
          vehicleNumber,
          routes.AddVehicleDetailsAgriculturalTractorController.importOnSubmit(draftId, importNumber, vehicleNumber, mode),
          mode
        )
    }

  private def handlePageLoad(vehicleNumber: VehicleNumber, submitCall: Call)(implicit request: DataRequest[AnyContent]): Result =
    Ok(
      view(
        formProvider().withDefault(request.userAnswers.get(AddVehicleDetailsAgriculturalTractorPage(vehicleNumber))),
        submitCall
      )
    )

  private def handleSubmit(vehicleNumber: VehicleNumber, submitCall: Call, mode: Mode)(implicit
    request: DataRequest[AnyContent]
  ): Future[Result] = {
    val page = AddVehicleDetailsAgriculturalTractorPage(vehicleNumber)
    formProvider()
      .bindFromRequest()
      .fold(
        formWithErrors => Future.successful(BadRequest(view(formWithErrors, submitCall))),
        value =>
          for {
            updatedAnswers <- Future.fromTry(request.userAnswers.set(page, value))
            _              <- sessionRepository.set(updatedAnswers)
          } yield Redirect(navigator.nextPage(page, mode, updatedAnswers, NovaUserType.fromRequest))
      )
  }
}

object AddVehicleDetailsAgriculturalTractorController {

  def supplierGuardPredicate(
    supplierService: SupplierService,
    vehicleService: VehicleService,
    supplierNumber: SupplierNumber,
    vehicleNumber: VehicleNumber
  )(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(true) &&
      supplierService.numberHasValues(request.userAnswers, supplierNumber) &&
      vehicleService.belongsToSupplier(request.userAnswers, vehicleNumber, supplierNumber) &&
      vehicleService.numberHasValues(request.userAnswers, vehicleNumber) &&
      request.userAnswers.get(AddVehicleTypePage(vehicleNumber)).contains(AddVehicleType.AgriculturalTractor)

  def importGuardPredicate(
    importService: ImportService,
    vehicleService: VehicleService,
    importNumber: ImportNumber,
    vehicleNumber: VehicleNumber
  )(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(false) &&
      importService.numberHasValues(request.userAnswers, importNumber) &&
      vehicleService.belongsToImport(request.userAnswers, vehicleNumber, importNumber) &&
      vehicleService.numberHasValues(request.userAnswers, vehicleNumber) &&
      request.userAnswers.get(AddVehicleTypePage(vehicleNumber)).contains(AddVehicleType.AgriculturalTractor)
}

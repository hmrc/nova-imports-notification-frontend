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
import controllers.utils.{IsDraftIdDefined, IsOneVehicleOrAmend}
import forms.VehicleRegistrationNumberFormProvider
import models.requests.DataRequest
import models.{DraftId, Mode, NovaUserType, SupplierNumber, VehicleNumber}
import navigation.Navigator
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{VehicleRegistrationNumberKnownPage, VehicleRegistrationNumberPage}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.{SupplierService, VehicleService}
import viewmodels.VehicleDetailsInset
import views.html.VehicleRegistrationNumberView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class VehicleRegistrationNumberController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: VehicleRegistrationNumberFormProvider,
  supplierService: SupplierService,
  vehicleService: VehicleService,
  view: VehicleRegistrationNumberView
)(implicit ec: ExecutionContext)
    extends BaseController {

  import VehicleRegistrationNumberController.*

  val form = formProvider()

  def onPageLoad(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber)) {
      implicit request =>
        Ok(
          view(
            form.withDefault(request.userAnswers.get(VehicleRegistrationNumberPage(vehicleNumber))),
            VehicleDetailsInset(request.userAnswers, vehicleNumber),
            routes.VehicleRegistrationNumberController.onSubmit(draftId, supplierNumber, vehicleNumber, mode)
          )
        )
    }

  def onSubmit(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber)).async {
      implicit request =>
        val page = VehicleRegistrationNumberPage(vehicleNumber)
        form
          .bindFromRequest()
          .fold(
            formWithErrors =>
              Future.successful(
                BadRequest(
                  view(
                    formWithErrors,
                    VehicleDetailsInset(request.userAnswers, vehicleNumber),
                    routes.VehicleRegistrationNumberController.onSubmit(draftId, supplierNumber, vehicleNumber, mode)
                  )
                )
              ),
            value =>
              for {
                updatedAnswers <- Future.fromTry(request.userAnswers.set(page, value))
                _              <- sessionRepository.set(updatedAnswers)
              } yield Redirect(navigator.nextPage(page, mode, updatedAnswers, NovaUserType.fromRequest))
          )
    }
}

object VehicleRegistrationNumberController {

  def guardPredicate(
    supplierService: SupplierService,
    vehicleService: VehicleService,
    supplierNumber: SupplierNumber,
    vehicleNumber: VehicleNumber
  )(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(true) &&
      request.userAnswers.get(VehicleRegistrationNumberKnownPage(vehicleNumber)).contains(true) &&
      supplierService.numberHasValues(request.userAnswers, supplierNumber) &&
      vehicleService.belongsToSupplier(request.userAnswers, vehicleNumber, supplierNumber) &&
      vehicleService.numberHasValues(request.userAnswers, vehicleNumber) &&
      IsOneVehicleOrAmend(request.userAnswers, vehicleNumber)
}

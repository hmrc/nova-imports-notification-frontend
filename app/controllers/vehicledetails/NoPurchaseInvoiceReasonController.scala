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
import forms.NoPurchaseInvoiceReasonFormProvider
import models.requests.DataRequest
import models.{DraftId, Mode, NovaUserType, SupplierNumber, VehicleNumber}
import navigation.Navigator
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.NoPurchaseInvoiceReasonPage
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.{SupplierService, VehicleService}
import views.html.NoPurchaseInvoiceReasonView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class NoPurchaseInvoiceReasonController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: NoPurchaseInvoiceReasonFormProvider,
  supplierService: SupplierService,
  vehicleService: VehicleService,
  view: NoPurchaseInvoiceReasonView
)(implicit ec: ExecutionContext)
    extends BaseController {

  import NoPurchaseInvoiceReasonController.*

  val form: Form[String] = formProvider()

  def onPageLoad(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber)) {
      implicit request =>
        Ok(
          view(
            draftId,
            form.withDefault(request.userAnswers.get(NoPurchaseInvoiceReasonPage(supplierNumber, vehicleNumber))),
            supplierNumber,
            vehicleNumber,
            mode
          )
        )
    }

  def onSubmit(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber)).async {
      implicit request =>
        form
          .bindFromRequest()
          .fold(
            formWithErrors => Future.successful(BadRequest(view(draftId, formWithErrors, supplierNumber, vehicleNumber, mode))),
            value =>
              for {
                updatedAnswers <- Future.fromTry(request.userAnswers.set(NoPurchaseInvoiceReasonPage(supplierNumber, vehicleNumber), value))
                _              <- sessionRepository.set(updatedAnswers)
              } yield Redirect(
                navigator.nextPage(
                  NoPurchaseInvoiceReasonPage(supplierNumber, vehicleNumber),
                  mode,
                  updatedAnswers,
                  NovaUserType.from(request.affinityGroup, request.enrolments)
                )
              )
          )
    }
}

object NoPurchaseInvoiceReasonController {

  def guardPredicate(
    supplierService: SupplierService,
    vehicleService: VehicleService,
    supplierNumber: SupplierNumber,
    vehicleNumber: VehicleNumber
  )(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(true) &&
      supplierService.numberHasValues(request.userAnswers, supplierNumber) &&
      vehicleService.belongsToSupplier(request.userAnswers, vehicleNumber, supplierNumber) &&
      vehicleService.numberHasValues(request.userAnswers, vehicleNumber)
}

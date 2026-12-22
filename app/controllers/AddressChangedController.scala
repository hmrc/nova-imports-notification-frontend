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

package controllers

import connectors.NovaImportsBackendConnector
import controllers.actions.*
import models.requests.DataRequest
import models.{AddressJourney, DraftId, SupplierNumber}
import pages.{DraftIdPage, DraftVersionIdPage}
import play.api.Logging
import play.api.libs.json.Json
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.SupplierService
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.AddressChangedView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class AddressChangedController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  actions: Actions,
  view: AddressChangedView,
  backendConnector: NovaImportsBackendConnector,
  supplierService: SupplierService
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  def onPageLoad(draftId: DraftId): Action[AnyContent]      = handlePageLoad(draftId, AddressJourney.Notifier)
  def onChangeAddress(draftId: DraftId): Action[AnyContent] = handleChangeAddress(draftId, AddressJourney.Notifier)
  def onSubmit(draftId: DraftId): Action[AnyContent]        = handleSubmit(draftId, AddressJourney.Notifier)

  def supplierOnPageLoad(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] =
    handlePageLoad(draftId, AddressJourney.Supplier(supplierNumber))

  def supplierOnChangeAddress(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] =
    handleChangeAddress(draftId, AddressJourney.Supplier(supplierNumber))

  def supplierOnSubmit(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] =
    handleSubmit(draftId, AddressJourney.Supplier(supplierNumber))

  def purchaserOnPageLoad(draftId: DraftId): Action[AnyContent]      = handlePageLoad(draftId, AddressJourney.Purchaser)
  def purchaserOnChangeAddress(draftId: DraftId): Action[AnyContent] = handleChangeAddress(draftId, AddressJourney.Purchaser)
  def purchaserOnSubmit(draftId: DraftId): Action[AnyContent]        = handleSubmit(draftId, AddressJourney.Purchaser)

  private def dataGuard(binding: AddressJourneyBinding): DataRequest[?] => Boolean =
    request => binding.guard(request) && request.userAnswers.get(binding.addressPage).isDefined

  private def handlePageLoad(draftId: DraftId, journey: AddressJourney): Action[AnyContent] = {
    val binding = AddressJourneyBinding(draftId, journey, supplierService)

    actions.authAndGetDraftDataWithUserTypeGuard(draftId, dataGuard(binding)) { implicit request =>
      request.userAnswers.get(binding.addressPage) match {
        case Some(address) =>
          Ok(view(address, binding.messageKeyPrefix, binding.changeAddressLink, binding.addressChangedSubmit))
        case None => Redirect(routes.JourneyRecoveryController.onPageLoad())
      }
    }
  }

  private def handleChangeAddress(draftId: DraftId, journey: AddressJourney): Action[AnyContent] = {
    val binding = AddressJourneyBinding(draftId, journey, supplierService)

    actions.authAndGetDraftDataWithUserTypeGuard(draftId, dataGuard(binding)).async { implicit request =>
      for {
        cleared <- Future.fromTry(request.userAnswers.remove(binding.addressPage).flatMap(_.remove(binding.journeyIdPage)))
        _       <- sessionRepository.set(cleared)
      } yield Redirect(binding.restartAt(request))
    }
  }

  private def handleSubmit(draftId: DraftId, journey: AddressJourney): Action[AnyContent] = {
    val binding = AddressJourneyBinding(draftId, journey, supplierService)

    actions.authAndGetDraftDataWithUserTypeGuard(draftId, dataGuard(binding)).async { implicit request =>
      if (!binding.saveAddressToFormP) {
        Future.successful(Redirect(binding.onComplete(request)))
      } else {
        implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)
        lazy val versionId             = request.userAnswers.get(DraftVersionIdPage).getOrElse(0L)

        (request.userAnswers.get(binding.addressPage), request.userAnswers.get(DraftIdPage)) match {
          case (Some(address), Some(draftId)) =>
            val body = binding.payload(address) + ("versionId", Json.toJson(versionId))
            backendConnector.updateDraftSection(draftId, binding.sectionId, body).flatMap {
              case Right(vId) =>
                for {
                  saved <- Future.fromTry(binding.markSaved(request.userAnswers))
                  _     <- sessionRepository.setPage(saved, DraftVersionIdPage, vId)
                } yield Redirect(binding.onComplete(request))
              case Left(error) =>
                logger.warn(s"Failed to update ${binding.sectionId} section for draftId ${draftId.value}: $error")
                Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
            }
          case _ =>
            logger.warn(s"Missing ${binding.addressPage} or DraftIdPage when submitting the address-changed page")
            Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
        }
      }
    }
  }

}

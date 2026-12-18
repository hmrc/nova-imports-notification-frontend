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

import controllers.submission.CheckNotificationDetailsController
import controllers.utils.IsDraftIdDefined
import models.DraftNotification.SectionId
import models.draftsections.{NotifierAddress, PurchaserAddress, SupplierAddress}
import models.requests.DataRequest
import models.{Address, AddressJourney, BusinessOrPrivateIndividual, CheckMode, DraftId, NormalMode, PurchaserOrOnBehalf, SupplierNumber, UserAnswers}
import pages.{QuestionPage, SavedSectionsPage}
import pages.sections.initialquestions.{NotifyingAsPurchaserPage, VehicleFromEuPage}
import pages.sections.notifieraddress.{AddressJourneyIdPage, AddressPage}
import pages.sections.purchaseraddress.{PurchaserAddressJourneyIdPage, PurchaserAddressPage}
import pages.sections.supplieraddress.{SupplierAddressJourneyIdPage, SupplierAddressPage}
import pages.sections.supplierdetails.{IsSupplierVatRegisteredPage, SupplierBusinessOrIndividualPage}
import play.api.libs.json.{JsObject, Json}
import play.api.mvc.Call
import services.SupplierService

import scala.util.Try

// common class to avoid duplication
final case class AddressJourneyBinding(
  addressPage: QuestionPage[Address],
  journeyIdPage: QuestionPage[String],
  sectionId: String,
  payload: Address => JsObject,
  guard: DataRequest[?] => Boolean,
  onComplete: DataRequest[?] => Call,
  addressChangedPage: Call,
  addressChangedSubmit: Call,
  changeAddressLink: Call,
  restartAt: DataRequest[?] => Call,
  messageKeyPrefix: String,
  saveAddressToFormP: Boolean,
  taskListSectionId: Option[String]
) {
  def markSaved(answers: UserAnswers): Try[UserAnswers] =
    taskListSectionId.fold(Try(answers))(SavedSectionsPage.add(answers, _))

  def markUnsaved(answers: UserAnswers): Try[UserAnswers] =
    taskListSectionId.fold(Try(answers))(SavedSectionsPage.remove(answers, _))
}

object AddressJourneyBinding {

  def apply(draftId: DraftId, journey: AddressJourney, supplierService: SupplierService): AddressJourneyBinding = journey match {
    case AddressJourney.Notifier         => notifier(draftId)
    case AddressJourney.Supplier(number) => supplier(draftId, number, supplierService)
    case AddressJourney.Purchaser        => purchaser(draftId)
  }

  private def notifier(draftId: DraftId): AddressJourneyBinding = AddressJourneyBinding(
    addressPage = AddressPage,
    journeyIdPage = AddressJourneyIdPage,
    sectionId = "notifier-address",
    payload = address => Json.toJson(NotifierAddress.fromAddress(address)).as[JsObject],
    guard = !_.userContext.isAgent,
    onComplete = request =>
      CheckNotificationDetailsController
        .editModeRoute(draftId, request.userAnswers)
        .getOrElse(routes.NotificationTaskListController.onPageLoad(draftId)),
    addressChangedPage = routes.AddressChangedController.onPageLoad(draftId),
    addressChangedSubmit = routes.AddressChangedController.onSubmit(draftId),
    changeAddressLink = routes.AddressChangedController.onChangeAddress(draftId),
    restartAt = _ => notifieraddress.routes.IsYourAddressInTheUkController.onPageLoad(draftId, NormalMode),
    messageKeyPrefix = "addressChanged",
    saveAddressToFormP = true,
    taskListSectionId = Some(SectionId.NotifierAddress)
  )

  private def supplier(draftId: DraftId, number: SupplierNumber, supplierService: SupplierService): AddressJourneyBinding = AddressJourneyBinding(
    addressPage = SupplierAddressPage(number),
    journeyIdPage = SupplierAddressJourneyIdPage(number),
    sectionId = s"supplier/${number.value}/details",
    payload = address => Json.toJson(SupplierAddress.fromAddress(address)).as[JsObject],
    guard = request =>
      IsDraftIdDefined(request.userAnswers) &&
        request.userAnswers.get(VehicleFromEuPage).contains(true) &&
        request.userAnswers.get(SupplierBusinessOrIndividualPage(number)).isDefined &&
        supplierService.numberHasValues(request.userAnswers, number),
    onComplete = request =>
      if (request.userAnswers.get(IsSupplierVatRegisteredPage(number)).isDefined) {
        supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(draftId, number)
      } else {
        supplierdetails.routes.IsSupplierVatRegisteredController.onPageLoad(draftId, number, NormalMode)
      },
    addressChangedPage = routes.AddressChangedController.supplierOnPageLoad(draftId, number),
    addressChangedSubmit = routes.AddressChangedController.supplierOnSubmit(draftId, number),
    changeAddressLink = routes.AddressChangedController.supplierOnChangeAddress(draftId, number),
    restartAt = request => supplierAlfRestart(draftId, number, request),
    messageKeyPrefix = "supplierAddressChanged",
    saveAddressToFormP = false,
    taskListSectionId = None
  )

  def supplierAlfRestart(draftId: DraftId, number: SupplierNumber, request: DataRequest[?]): Call =
    request.userAnswers.get(SupplierBusinessOrIndividualPage(number)) match {
      case Some(BusinessOrPrivateIndividual.Business) =>
        supplierdetails.routes.SupplierBusinessNameController.onPageLoad(draftId, number, CheckMode)
      case _ =>
        supplierdetails.routes.SupplierNameController.onPageLoad(draftId, number, CheckMode)
    }

  private def purchaser(draftId: DraftId): AddressJourneyBinding = AddressJourneyBinding(
    addressPage = PurchaserAddressPage,
    journeyIdPage = PurchaserAddressJourneyIdPage,
    sectionId = "purchaser-address",
    payload = address => Json.toJson(PurchaserAddress.fromAddress(address)).as[JsObject],
    guard = request =>
      request.userContext match {
        case ctx if ctx.isAgent => IsDraftIdDefined(request.userAnswers)
        case _                  =>
          IsDraftIdDefined(request.userAnswers) &&
          request.userAnswers.get(NotifyingAsPurchaserPage).contains(PurchaserOrOnBehalf.OnBehalfOfPurchaser)
      },
    onComplete = request =>
      CheckNotificationDetailsController
        .editModeRoute(draftId, request.userAnswers)
        .getOrElse(routes.NotificationTaskListController.onPageLoad(draftId)),
    addressChangedPage = routes.AddressChangedController.purchaserOnPageLoad(draftId),
    addressChangedSubmit = routes.AddressChangedController.purchaserOnSubmit(draftId),
    changeAddressLink = routes.AddressChangedController.purchaserOnChangeAddress(draftId),
    restartAt = _ => purchaseraddress.routes.IsPurchaserAddressInTheUkController.onPageLoad(draftId, NormalMode),
    messageKeyPrefix = "purchaserAddressChanged",
    saveAddressToFormP = true,
    taskListSectionId = Some(SectionId.PurchaserAddress)
  )
}

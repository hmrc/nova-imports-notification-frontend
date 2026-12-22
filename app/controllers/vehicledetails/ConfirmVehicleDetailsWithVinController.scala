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

import config.FrontendAppConfig
import connectors.{GetDraftNotificationError, NovaImportsBackendConnector}
import controllers.BaseController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import models.requests.DataRequest
import models.{DraftId, ImportNumber, SupplierNumber, UserAnswers, VehicleNumber}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{ConfirmVehicleDetailsWithVinPage, VehicleIdentificationNumberPage}
import pages.{DraftIdPage, DraftVersionIdPage}
import play.api.Logging
import play.api.libs.json.{JsObject, Json}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents, Result}
import repositories.SessionRepository
import services.{ImportService, SupplierService, UserDataService, VehicleService}
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryList
import viewmodels.checkAnswers.{ConfirmAdditionalVehicleDetailsHelper, ConfirmVehicleDetailsHelper, ConfirmVehicleTypeDetailsHelper}
import views.html.ConfirmVehicleDetailsWithVinView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

class ConfirmVehicleDetailsWithVinController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  backendConnector: NovaImportsBackendConnector,
  sessionRepository: SessionRepository,
  supplierService: SupplierService,
  importService: ImportService,
  vehicleService: VehicleService,
  userDataService: UserDataService,
  appConfig: FrontendAppConfig,
  view: ConfirmVehicleDetailsWithVinView
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import ConfirmVehicleDetailsWithVinController.*

  def supplierOnPageLoad(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber, changed: Boolean): Action[AnyContent] =
    actions
      .authAndGetDraftDataWithUserTypeGuard(draftId, supplierGuardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber))
      .async { implicit request =>
        handlePageLoad(
          draftId,
          vehicleNumber,
          changed,
          answers =>
            (
              ConfirmVehicleDetailsHelper
                .supplierSummaryList(draftId, answers, supplierNumber, vehicleNumber, appConfig.countries, appConfig.currencies),
              ConfirmVehicleTypeDetailsHelper.supplierSummaryList(draftId, answers, supplierNumber, vehicleNumber),
              ConfirmAdditionalVehicleDetailsHelper.supplierSummaryList(draftId, answers, supplierNumber, vehicleNumber, appConfig.currencies)
            ),
          routes.ConfirmVehicleDetailsWithVinController.supplierOnSubmit(draftId, supplierNumber, vehicleNumber)
        )
      }

  def importOnPageLoad(draftId: DraftId, importNumber: ImportNumber, vehicleNumber: VehicleNumber, changed: Boolean): Action[AnyContent] =
    actions
      .authAndGetDraftDataWithUserTypeGuard(draftId, importGuardPredicate(importService, vehicleService, importNumber, vehicleNumber))
      .async { implicit request =>
        handlePageLoad(
          draftId,
          vehicleNumber,
          changed,
          answers =>
            (
              ConfirmVehicleDetailsHelper.importSummaryList(draftId, answers, importNumber, vehicleNumber, appConfig.countries),
              ConfirmVehicleTypeDetailsHelper.importSummaryList(draftId, answers, importNumber, vehicleNumber),
              ConfirmAdditionalVehicleDetailsHelper.importSummaryList(draftId, answers, importNumber, vehicleNumber, appConfig.currencies)
            ),
          routes.ConfirmVehicleDetailsWithVinController.importOnSubmit(draftId, importNumber, vehicleNumber)
        )
      }

  def supplierOnSubmit(draftId: DraftId, supplierNumber: SupplierNumber, vehicleNumber: VehicleNumber): Action[AnyContent] =
    actions
      .authAndGetDraftDataWithUserTypeGuard(draftId, supplierGuardPredicate(supplierService, vehicleService, supplierNumber, vehicleNumber))
      .async { implicit request =>
        handleSubmit(
          s"supplier/${supplierNumber.value}/vehicle/${vehicleNumber.value}",
          vehicleNumber,
          ConfirmVehicleDetailsController.supplierVehicleTypeSection(request.userAnswers, supplierNumber, vehicleNumber),
          ConfirmAdditionalVehicleDetailsController.supplierFields(request.userAnswers, supplierNumber, vehicleNumber),
          routes.VehiclesBoughtFromSupplierController.onPageLoad(draftId, supplierNumber)
        )
      }

  def importOnSubmit(draftId: DraftId, importNumber: ImportNumber, vehicleNumber: VehicleNumber): Action[AnyContent] =
    actions
      .authAndGetDraftDataWithUserTypeGuard(draftId, importGuardPredicate(importService, vehicleService, importNumber, vehicleNumber))
      .async { implicit request =>
        handleSubmit(
          s"import/${importNumber.value}/vehicle/${vehicleNumber.value}",
          vehicleNumber,
          ConfirmVehicleDetailsController.importVehicleTypeSection(request.userAnswers, vehicleNumber),
          ConfirmAdditionalVehicleDetailsController.importFields(request.userAnswers, vehicleNumber),
          routes.AddVehicleByImportEntryController.onPageLoad(draftId, importNumber)
        )
      }

  private def handlePageLoad(
    draftId: DraftId,
    vehicleNumber: VehicleNumber,
    changed: Boolean,
    summaryLists: UserAnswers => (SummaryList, SummaryList, SummaryList),
    submitCall: Call
  )(implicit request: DataRequest[AnyContent]): Future[Result] = {
    val journeyRecovery = Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())

    // without the changed flag this is a fresh visit or a browser back, so drop any change the user did not confirm
    val answersToShow: Future[Either[GetDraftNotificationError, UserAnswers]] =
      if (changed) Future.successful(Right(request.userAnswers))
      else userDataService.reloadVehicle(draftId, vehicleNumber, request.userAnswers)

    answersToShow.flatMap {
      case Left(error) =>
        logger.warn(s"Failed to reload vehicle ${vehicleNumber.value} from FormP for draftId ${draftId.value}: $error")
        Future.successful(journeyRecovery)

      case Right(answers) =>
        answers.get(VehicleIdentificationNumberPage(vehicleNumber)) match {
          case None =>
            Future.successful(journeyRecovery)

          case Some(vin) =>
            val (vehicleDetails, vehicleTypeDetails, additionalVehicleDetails) = summaryLists(answers)
            sessionRepository
              .setPage(answers, ConfirmVehicleDetailsWithVinPage(vehicleNumber), true)
              .map(_ => Ok(view(vin, vehicleDetails, vehicleTypeDetails, additionalVehicleDetails, submitCall)))
        }
    }
  }

  private def handleSubmit(
    vehiclePath: String,
    vehicleNumber: VehicleNumber,
    vehicleTypeSection: Option[JsObject],
    additionalVehicleFields: JsObject,
    nextPage: Call
  )(implicit request: DataRequest[AnyContent]): Future[Result] = {
    val failure = Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())

    val submissionData = for {
      draftId            <- request.userAnswers.get(DraftIdPage)
      versionId          <- request.userAnswers.get(DraftVersionIdPage)
      vehicleType        <- vehicleTypeSection
      vehicleTypeDetails <- ConfirmVehicleTypeDetailsController.vehicleDetailsSection(request.userAnswers, vehicleNumber)
    } yield (draftId, versionId, vehicleType, vehicleTypeDetails)

    submissionData match {
      case None =>
        logger.warn(s"Failed to submit '$vehiclePath', draftId, versionId or vehicle answers missing")
        Future.successful(failure)

      case Some((draftId, versionId, vehicleType, vehicleTypeDetails)) =>
        (for {
          typeVersionId    <- saveSection(draftId, s"$vehiclePath/type", vehicleType, versionId)
          detailsVersionId <- saveSection(draftId, s"$vehiclePath/details", vehicleTypeDetails, typeVersionId)
          newVersionId     <- saveSection(draftId, s"$vehiclePath/additional-information", additionalVehicleFields, detailsVersionId)
          editModeOff      <- Future.fromTry(request.userAnswers.remove(ConfirmVehicleDetailsWithVinPage(vehicleNumber)))
          _                <- sessionRepository.setPage(editModeOff, DraftVersionIdPage, newVersionId)
        } yield Redirect(nextPage)).recover { case NonFatal(_) => failure }
    }
  }

  private def saveSection(draftId: DraftId, sectionId: String, data: JsObject, versionId: Long)(implicit
    request: DataRequest[AnyContent]
  ): Future[Long] =
    backendConnector.updateDraftSection(draftId, sectionId, data + ("versionId" -> Json.toJson(versionId))).flatMap {
      case Right(newVersionId) => Future.successful(newVersionId)
      case Left(error)         =>
        logger.warn(s"Failed to update '$sectionId' for draftId ${draftId.value}: $error")
        Future.failed(new RuntimeException(s"Failed to update '$sectionId'"))
    }
}

object ConfirmVehicleDetailsWithVinController {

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
      request.userAnswers.get(VehicleIdentificationNumberPage(vehicleNumber)).isDefined

  def importGuardPredicate(
    importService: ImportService,
    vehicleService: VehicleService,
    importNumber: ImportNumber,
    vehicleNumber: VehicleNumber
  )(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(false) &&
      (request.userContext.isVatRegisteredOrganisation || request.userContext.isAgent) &&
      importService.numberHasValues(request.userAnswers, importNumber) &&
      vehicleService.belongsToImport(request.userAnswers, vehicleNumber, importNumber) &&
      vehicleService.numberHasValues(request.userAnswers, vehicleNumber) &&
      request.userAnswers.get(VehicleIdentificationNumberPage(vehicleNumber)).isDefined
}

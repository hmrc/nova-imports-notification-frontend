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

import javax.inject.Inject
import connectors.NovaImportsBackendConnector
import controllers.BaseController
import controllers.actions.*
import controllers.routes
import controllers.utils.IsDraftIdDefined
import models.draftsections.ImportDetails
import models.requests.DataRequest
import models.{DraftId, ImportNumber, UserAnswers}
import pages.*
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{ImportEditModePage, ImportEntryDatePage, ImportEntryNumberPage}
import play.api.libs.json.{JsObject, Json}
import play.api.Logging
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.ImportService
import views.html.ConfirmImportEntryDetailsView

import java.time.format.DateTimeFormatter
import scala.concurrent.{ExecutionContext, Future}

class ConfirmImportEntryDetailsController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  backendConnector: NovaImportsBackendConnector,
  sessionRepository: SessionRepository,
  importService: ImportService,
  view: ConfirmImportEntryDetailsView
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import ConfirmImportEntryDetailsController.*

  def onPageLoad(draftId: DraftId, importNumber: ImportNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(importService, importNumber)) { implicit request =>
      Ok(view(draftId, request.userAnswers, importNumber))
    }

  def onSubmit(draftId: DraftId, importNumber: ImportNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(importService, importNumber)).async { implicit request =>
      val sectionId = s"import/${importNumber.value}/details"

      val submissionData = for {
        draftId     <- request.userAnswers.get(DraftIdPage)
        versionId   <- request.userAnswers.get(DraftVersionIdPage)
        sectionData <- buildSectionData(request.userAnswers, importNumber)
      } yield (draftId, versionId, sectionData)

      submissionData match {
        case None =>
          logger.warn(s"Failed to submit '$sectionId' — draftId, versionId or section data missing")
          Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))

        case Some((draftId, versionId, sectionData)) =>
          val sectionJsonBody = sectionData + ("versionId" -> Json.toJson(versionId))
          backendConnector.updateDraftSection(draftId, sectionId, sectionJsonBody).flatMap {
            case Right(newVersionId) =>
              for {
                editModeOff <- Future.fromTry(request.userAnswers.remove(ImportEditModePage(importNumber)))
                _           <- sessionRepository.setPage(editModeOff, DraftVersionIdPage, newVersionId)
              } yield Redirect(nextPage(draftId, importNumber, request.userAnswers))
            case Left(error) =>
              logger.warn(s"Failed to update '$sectionId' section for draftId ${draftId.value}: $error")
              Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))
          }
      }
    }
}

object ConfirmImportEntryDetailsController {

  private val formPDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")

  def nextPage(draftId: DraftId, importNumber: ImportNumber, answers: UserAnswers): play.api.mvc.Call =
    if (answers.get(ImportEditModePage(importNumber)).contains(true))
      controllers.submission.routes.CheckNotificationDetailsController.onPageLoad(draftId)
    else controllers.vehicledetails.routes.AddVehicleByImportEntryController.onPageLoad(draftId, importNumber)

  def guardPredicate(importService: ImportService, importNumber: ImportNumber)(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(false) &&
      (request.userContext.isVatRegisteredOrganisation || request.userContext.isAgent) &&
      importService.numberHasValues(request.userAnswers, importNumber) &&
      request.userAnswers.get(ImportEntryNumberPage(importNumber)).isDefined &&
      request.userAnswers.get(ImportEntryDatePage(importNumber)).isDefined

  def buildSectionData(answers: UserAnswers, importNumber: ImportNumber): Option[JsObject] =
    for {
      importEntryNumber <- answers.get(ImportEntryNumberPage(importNumber))
      importEntryDate   <- answers.get(ImportEntryDatePage(importNumber))
    } yield Json.toJson(ImportDetails(importEntryNumber, formPDateFormat.format(importEntryDate))).as[JsObject]
}

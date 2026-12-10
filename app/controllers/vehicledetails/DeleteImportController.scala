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

import connectors.{NovaImportsBackendConnector, UpdateSectionError}
import controllers.BaseController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import forms.DeleteImportFormProvider
import models.requests.DataRequest
import models.{DraftId, ImportNumber, NormalMode, UserAnswers}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.vehicledetails.{ImportEntryDatePage, ImportEntryNumberPage}
import pages.{DraftIdPage, DraftVersionIdPage}
import play.api.Logging
import play.api.data.Form
import play.api.i18n.Messages
import play.api.mvc.*
import repositories.SessionRepository
import services.{ImportService, VehicleService}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.DeleteImportView

import java.time.format.DateTimeFormatter
import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class DeleteImportController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  backendConnector: NovaImportsBackendConnector,
  sessionRepository: SessionRepository,
  formProvider: DeleteImportFormProvider,
  importService: ImportService,
  vehicleService: VehicleService,
  view: DeleteImportView
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import DeleteImportController.*

  val form: Form[Boolean] = formProvider()

  def onPageLoad(draftId: DraftId, importNumber: ImportNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(importService, importNumber)).async { implicit request =>
      implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)
      val importDetailsSeq           = importDetails(request.userAnswers, importNumber, importService, vehicleService)
      Future.successful(Ok(view(form, importDetailsSeq, routes.DeleteImportController.onSubmit(draftId, importNumber))))
    }

  def onSubmit(draftId: DraftId, importNumber: ImportNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(importService, importNumber)).async { implicit request =>
      form
        .bindFromRequest()
        .fold(
          formWithErrors =>
            val importDetailsSeq = importDetails(request.userAnswers, importNumber, importService, vehicleService)
            Future.successful(BadRequest(view(formWithErrors, importDetailsSeq, routes.DeleteImportController.onSubmit(draftId, importNumber))))
          ,
          {
            case true  => deleteImport(importNumber, routes.AddImportVehicleDetailsController.onPageLoad(draftId, NormalMode))
            case false => Future.successful(Redirect(routes.AddImportVehicleDetailsController.onPageLoad(draftId, NormalMode)))
          }
        )
    }

  private def deleteImport(importNumber: ImportNumber, vehiclesList: Call)(implicit
    request: DataRequest[AnyContent]
  ): Future[Result] = {

    val failure    = Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())
    val sectionIds = gatherImportSectionIdsToRemove(request.userAnswers, importNumber, vehicleService)

    (request.userAnswers.get(DraftIdPage), request.userAnswers.get(DraftVersionIdPage)) match {
      case (Some(draftId), Some(versionId)) =>
        backendConnector.deleteDraftSections(draftId, sectionIds, versionId).flatMap {
          case Right(newVersionId) =>
            removeImportFromSession(request.userAnswers, newVersionId, importNumber, vehiclesList)
          case Left(UpdateSectionError.Forbidden) =>
            logger.warn("Failed to delete import entry: Forbidden")
            Future.successful(Redirect(controllers.routes.UnauthorisedController.onPageLoad()))
          case Left(error) =>
            error match {
              case UpdateSectionError.NotFound =>
                removeImportFromSession(request.userAnswers, versionId, importNumber, vehiclesList)
              case UpdateSectionError.UpstreamError(status, _) =>
                logger.warn(s"Failed to delete import entry: ${s"upstream status $status"}")
                Future.successful(failure)
              case other =>
                logger.warn(s"Failed to delete import entry: ${other.toString}")
                Future.successful(failure)
            }
        }
      case _ =>
        logger.warn("Failed to delete import entry, draftId or versionId missing")
        Future.successful(failure)
    }

  }

  private def removeImportFromSession(userAnswers: UserAnswers, newVersionId: Long, importNumber: ImportNumber, redirectPageCall: Call) = {
    for {
      answers <- sessionRepository.setPage(userAnswers, DraftVersionIdPage, newVersionId)
      _       <- importService.deleteValues(answers, importNumber)
    } yield Redirect(redirectPageCall)
  }

}

object DeleteImportController {

  def guardPredicate(importService: ImportService, importNumber: ImportNumber)(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(false) &&
      (request.userContext.isVatRegisteredOrganisation || request.userContext.isAgent) &&
      importService.numberHasValues(request.userAnswers, importNumber)

  private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")

  def importDetails(answers: UserAnswers, importNumber: ImportNumber, importService: ImportService, vehicleService: VehicleService)(implicit
    request: DataRequest[AnyContent],
    ec: ExecutionContext,
    hc: HeaderCarrier,
    messages: Messages
  ): Seq[(String, String)] = {
    val notProvidedString = messages("useClientDetailsAsSupplier.notProvided")

    val importEntryNumber = answers.get(ImportEntryNumberPage(importNumber)).getOrElse(notProvidedString)
    val importEntryDate   = answers.get(ImportEntryDatePage(importNumber)).map(date => date.format(dateFormat)).getOrElse(notProvidedString)

    val vehicleCountForImport = vehicleService
      .inOrder(request.userAnswers)
      .count { (vehicleNumber, _) =>
        vehicleService.belongsToImport(request.userAnswers, vehicleNumber, importNumber)
      }
      .toString

    Seq(
      "deleteImport.inset.importEntryNumber" -> importEntryNumber,
      "deleteImport.inset.importEntryDate"   -> importEntryDate,
      "deleteImport.inset.vehicleCount"      -> vehicleCountForImport
    )
  }

  def gatherImportSectionIdsToRemove(answers: UserAnswers, importNumber: ImportNumber, vehicleService: VehicleService): Seq[String] = {
    val vehicleNumbers = vehicleService.inOrder(answers).collect {
      case (vehicleNumber, _) if vehicleService.belongsToImport(answers, vehicleNumber, importNumber) => vehicleNumber
    }
    val vehicleSectionIds = vehicleNumbers.flatMap { vehicleNumber =>
      val vehiclePrefix = s"import/${importNumber.value}/vehicle/${vehicleNumber.value}"
      Seq("type", "details", "multiple-vins", "multiple-vehicles", "additional-information").map(section => s"$vehiclePrefix/$section")
    }

    val sectionPrefix = s"import/${importNumber.value}"
    vehicleSectionIds ++ Seq("details").map(section => s"$sectionPrefix/$section")
  }

}

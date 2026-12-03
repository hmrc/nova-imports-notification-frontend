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
import forms.DeleteSupplierFormProvider
import models.requests.DataRequest
import models.{DraftId, SupplierNumber, UserAnswers}
import pages.{DraftIdPage, DraftVersionIdPage}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.supplierdetails.SupplierVatRegistrationNumberPage
import play.api.Logging
import play.api.data.Form
import play.api.i18n.Messages
import play.api.mvc.*
import repositories.SessionRepository
import services.{SupplierService, VehicleService}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.DeleteSupplierView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class DeleteSupplierController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  backendConnector: NovaImportsBackendConnector,
  sessionRepository: SessionRepository,
  formProvider: DeleteSupplierFormProvider,
  supplierService: SupplierService,
  vehicleService: VehicleService,
  view: DeleteSupplierView
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import DeleteSupplierController.*

  val form: Form[Boolean] = formProvider()

  def onPageLoad(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, supplierNumber)).async { implicit request =>
      implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)
      supplierDetails(request.userAnswers, supplierNumber, supplierService, vehicleService).map { supplierDetailsSeq =>
        Ok(view(form, supplierDetailsSeq, routes.DeleteSupplierController.onSubmit(draftId, supplierNumber)))
      }
    }

  def onSubmit(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, supplierNumber)).async { implicit request =>
      form
        .bindFromRequest()
        .fold(
          formWithErrors =>
            supplierDetails(request.userAnswers, supplierNumber, supplierService, vehicleService).map { supplierDetailsSeq =>
              BadRequest(
                view(formWithErrors, supplierDetailsSeq, routes.DeleteSupplierController.onSubmit(draftId, supplierNumber))
              )
            },
          {
            case true  => deleteSupplier(supplierNumber, routes.AddVehicleDetailsController.onPageLoad(draftId))
            case false => Future.successful(Redirect(routes.AddVehicleDetailsController.onPageLoad(draftId)))
          }
        )
    }

  private def deleteSupplier(supplierNumber: SupplierNumber, vehiclesList: Call)(implicit
    request: DataRequest[AnyContent]
  ): Future[Result] = {

    val failure    = Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())
    val sectionIds = gatherSupplierSectionIdsToRemove(request.userAnswers, supplierNumber, vehicleService)

    (request.userAnswers.get(DraftIdPage), request.userAnswers.get(DraftVersionIdPage)) match {
      case (Some(draftId), Some(versionId)) =>
        backendConnector.deleteDraftSections(draftId, sectionIds, versionId).flatMap {
          case Right(newVersionId) =>
            removeSupplierFromSession(request.userAnswers, newVersionId, supplierNumber, vehiclesList)
          case Left(UpdateSectionError.Forbidden) =>
            logger.warn("Failed to delete supplier: Forbidden")
            Future.successful(Redirect(controllers.routes.UnauthorisedController.onPageLoad()))
          case Left(error) =>
            error match {
              case UpdateSectionError.NotFound =>
                removeSupplierFromSession(request.userAnswers, versionId, supplierNumber, vehiclesList)
              case UpdateSectionError.UpstreamError(status, _) =>
                logger.warn(s"Failed to delete supplier: ${s"upstream status $status"}")
                Future.successful(failure)
              case other =>
                logger.warn(s"Failed to delete supplier: ${other.toString}")
                Future.successful(failure)
            }
        }
      case _ =>
        logger.warn("Failed to delete supplier, draftId or versionId missing")
        Future.successful(failure)
    }

  }

  private def removeSupplierFromSession(userAnswers: UserAnswers, newVersionId: Long, supplierNumber: SupplierNumber, redirectPageCall: Call) = {
    for {
      answers <- sessionRepository.setPage(userAnswers, DraftVersionIdPage, newVersionId)
      _       <- supplierService.deleteValues(answers, supplierNumber)
    } yield Redirect(redirectPageCall)
  }

}

object DeleteSupplierController {

  def guardPredicate(
    supplierService: SupplierService,
    supplierNumber: SupplierNumber
  )(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(true) &&
      supplierService.numberHasValues(request.userAnswers, supplierNumber)

  def supplierDetails(answers: UserAnswers, supplierNumber: SupplierNumber, supplierService: SupplierService, vehicleService: VehicleService)(implicit
    request: DataRequest[AnyContent],
    ec: ExecutionContext,
    hc: HeaderCarrier,
    messages: Messages
  ): Future[Seq[(String, String)]] = {
    val notProvidedString = messages("useClientDetailsAsSupplier.notProvided")

    val supplierVatNumber = answers.get(SupplierVatRegistrationNumberPage(supplierNumber)).map(_.vatNumber).getOrElse(notProvidedString)

    val vehicleCountForSupplier = vehicleService
      .inOrder(request.userAnswers)
      .count { (vehicleNumber, _) =>
        vehicleService.belongsToSupplier(request.userAnswers, vehicleNumber, supplierNumber)
      }
      .toString

    supplierService
      .supplierName(request.userAnswers, request.userContext, supplierNumber)
      .map(_.getOrElse(notProvidedString))
      .recover { case _ => notProvidedString }
      .map { name =>
        Seq(
          "deleteSupplier.inset.supplierName" -> name,
          "deleteSupplier.inset.vat"          -> supplierVatNumber,
          "deleteSupplier.int.vehicleCount"   -> vehicleCountForSupplier
        )
      }
  }

  def gatherSupplierSectionIdsToRemove(answers: UserAnswers, supplierNumber: SupplierNumber, vehicleService: VehicleService): Seq[String] = {
    val vehicleNumbers = vehicleService.inOrder(answers).collect {
      case (vehicleNumber, _) if vehicleService.belongsToSupplier(answers, vehicleNumber, supplierNumber) => vehicleNumber
    }
    val vehicleSectionIds = vehicleNumbers.flatMap { vehicleNumber =>
      val vehiclePrefix = s"supplier/${supplierNumber.value}/vehicle/${vehicleNumber.value}"
      Seq("type", "details", "multiple-vins", "multiple-vehicles", "additional-information").map(section => s"$vehiclePrefix/$section")
    }

    val sectionPrefix = s"supplier/${supplierNumber.value}"
    vehicleSectionIds ++ Seq("self-supply", "details").map(section => s"$sectionPrefix/$section")
  }

}

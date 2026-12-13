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

package controllers.supplierdetails

import connectors.NovaImportsBackendConnector
import controllers.BaseController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import controllers.utils.SupplierAlfUtil.initialiseAlfJourney
import models.BusinessOrPrivateIndividual.{Business, PrivateIndividual}
import models.draftsections.{SupplierDetails, SupplierSelfSupplyDetails}
import models.requests.DataRequest
import models.{Address, BusinessOrPrivateIndividual, DraftId, NameDetails, SupplierNumber, TraderInformation, UserAnswers, VatNumberDetails}
import pages.*
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.supplieraddress.SupplierAddressPage
import pages.sections.supplierdetails.*
import play.api.Logging
import play.api.libs.json.{JsObject, Json}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.{AddressLookupService, SupplierService}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.SupplierDetailsCheckYourAnswersView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

class SupplierDetailsCheckYourAnswersController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  backendConnector: NovaImportsBackendConnector,
  sessionRepository: SessionRepository,
  view: SupplierDetailsCheckYourAnswersView,
  supplierService: SupplierService,
  addressLookupService: AddressLookupService
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import SupplierDetailsCheckYourAnswersController.*

  def onPageLoad(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] = {
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, supplierNumber)).async { implicit request =>
      implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

      val details = request.userContext.selectedClient.map(_.vrn) match {
        case Some(clientVrn) if usingClientDetails(request.userAnswers, supplierNumber) => clientTraderInformation(clientVrn)
        case _ if request.userContext.usesTraderDetails                                 => traderInformation
        case _                                                                          => Future.successful(None)
      }

      details.map(traderInfoOpt => Ok(view(draftId, request.userContext, request.userAnswers, supplierNumber, traderInfoOpt)))
    }
  }

  def onChangeAddress(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, supplierNumber)).async { implicit request =>
      initialiseAlfJourney(backendConnector, addressLookupService, sessionRepository, draftId, supplierNumber, request.userAnswers)
    }

  def onSubmit(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(supplierService, supplierNumber)).async { implicit request =>
      implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

      val submissionIDs = for {
        draftId   <- request.userAnswers.get(DraftIdPage)
        versionId <- request.userAnswers.get(DraftVersionIdPage)
      } yield (draftId, versionId)

      def failureRecovery = {
        Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
      }

      def navigateToNextPage(newVersionId: Long) =
        for {
          editModeOff <- Future.fromTry(request.userAnswers.remove(SupplierEditModePage(supplierNumber)))
          _           <- sessionRepository.setPage(editModeOff, DraftVersionIdPage, newVersionId)
        } yield Redirect(nextPage(draftId, supplierNumber, request.userAnswers))

      submissionIDs match {
        case None =>
          logger.warn(
            s"Failed to submit 'supplier/${supplierNumber.value.toString}/self-supply' of type SupplierSelfSupply — draftId, versionId or section data missing"
          )
          failureRecovery

        case Some((draftId, versionId)) =>
          // Save SupplierSelfSupply
          val selfSupply                  = isSelfSupply(request.userAnswers, supplierNumber)
          val selfSupplySectionData       = buildSelfSupplySectionData(selfSupply)
          val selfSupplierSectionJsonBody = selfSupplySectionData + ("versionId" -> Json.toJson(versionId))
          backendConnector
            .updateDraftSection(draftId, s"supplier/${supplierNumber.value.toString}/self-supply", selfSupplierSectionJsonBody)
            .flatMap {
              case Right(selfSupplierNewVersionId) =>

                sessionRepository.setPage(request.userAnswers, DraftVersionIdPage, selfSupplierNewVersionId).flatMap { _ =>
                  if (selfSupply) {
                    navigateToNextPage(selfSupplierNewVersionId)
                  } else {
                    // Save SupplierDetails if the self supply is false
                    buildSupplierDetailsSectionData(request.userAnswers, supplierNumber) match {
                      case Some(supplierDetailsSectionData) =>
                        val supplierDetailsSectionJsonBody = supplierDetailsSectionData + ("versionId" -> Json.toJson(selfSupplierNewVersionId))
                        backendConnector
                          .updateDraftSection(draftId, s"supplier/${supplierNumber.value.toString}/details", supplierDetailsSectionJsonBody)
                          .flatMap {
                            case Right(supplierDetailsNewVersionId) =>
                              navigateToNextPage(supplierDetailsNewVersionId)
                            case Left(error) =>
                              logger.warn(
                                s"Failed to update 'supplier/${supplierNumber.value.toString}/details' of type SupplierDetails for draftId ${draftId.value}: $error"
                              )
                              failureRecovery
                          }
                      case None =>
                        failureRecovery
                    }
                  }
                }

              case Left(error) =>
                logger.warn(
                  s"Failed to update 'supplier/${supplierNumber.value.toString}/self-supply' section of type SupplierSelfSupply for draftId ${draftId.value}: $error"
                )
                failureRecovery
            }
      }
    }

  private def usingClientDetails(answers: UserAnswers, supplierNumber: SupplierNumber): Boolean =
    answers.get(UseClientDetailsAsSupplierPage(supplierNumber)).contains(true)

  private def clientTraderInformation(clientVrn: String)(implicit hc: HeaderCarrier): Future[Option[TraderInformation]] =
    backendConnector
      .getClientTraderInformation(clientVrn)
      .map {
        case Right(traderInformation) => Some(traderInformation)
        case Left(error)              =>
          logger.warn(s"Failed to fetch client trader information for the supplier check your answers: $error")
          None
      }
      .recover { case NonFatal(e) =>
        logger.warn("Failed to fetch client trader information for the supplier check your answers", e)
        None
      }

  private def traderInformation(implicit hc: HeaderCarrier): Future[Option[TraderInformation]] =
    backendConnector
      .getTraderInformation()
      .map {
        case Right(traderInformation) => Some(traderInformation)
        case Left(error)              =>
          logger.warn(s"Failed to fetch trader information for the supplier details: $error")
          None
      }
      .recover { case NonFatal(e) =>
        logger.warn("Failed to fetch trader information for the supplier details", e)
        None
      }
}

object SupplierDetailsCheckYourAnswersController {

  def nextPage(draftId: DraftId, supplierNumber: SupplierNumber, answers: UserAnswers): play.api.mvc.Call =
    if (answers.get(SupplierEditModePage(supplierNumber)).contains(true))
      controllers.submission.routes.CheckNotificationDetailsController.onPageLoad(draftId)
    else controllers.vehicledetails.routes.VehiclesBoughtFromSupplierController.onPageLoad(draftId, supplierNumber)

  def guardPredicate(supplierService: SupplierService, supplierNumber: SupplierNumber)(request: DataRequest[?]): Boolean = {
    val answers = request.userAnswers

    val avdQuestionAnswered =
      answers.get(UsePersonalDetailsAsSupplierPage(supplierNumber)).isDefined
        || answers.get(UsePurchaserDetailsAsSupplierPage(supplierNumber)).isDefined
        || answers.get(UseClientDetailsAsSupplierPage(supplierNumber)).isDefined

    val supplierDetailsQuestionsAnswered =
      if (
        answers.get(UsePersonalDetailsAsSupplierPage(supplierNumber)).contains(false)
        || answers.get(UsePurchaserDetailsAsSupplierPage(supplierNumber)).contains(false)
        || answers.get(UseClientDetailsAsSupplierPage(supplierNumber)).contains(false)
      ) {
        supplierDetailsDefined(answers, supplierNumber)
      } else {
        true
      }

    IsDraftIdDefined(answers)
    && supplierDetailsQuestionsAnswered
    && avdQuestionAnswered
    && request.userAnswers.get(VehicleFromEuPage).contains(true)
    && supplierService.numberHasValues(request.userAnswers, supplierNumber)
  }

  private def supplierDetailsDefined(answers: UserAnswers, supplierNumber: SupplierNumber): Boolean = {
    answers.get(SupplierBusinessOrIndividualPage(supplierNumber)).isDefined
    && (answers.get(SupplierBusinessOrIndividualPage(supplierNumber)).contains(PrivateIndividual)
      || answers.get(SupplierBusinessNamePage(supplierNumber)).isDefined)
    && (answers.get(SupplierBusinessOrIndividualPage(supplierNumber)).contains(Business)
      || answers.get(SupplierNamePage(supplierNumber)).isDefined)
    && answers.get(SupplierAddressPage(supplierNumber)).isDefined
    && answers.get(IsSupplierVatRegisteredPage(supplierNumber)).isDefined
    && (answers.get(IsSupplierVatRegisteredPage(supplierNumber)).contains(false)
      || answers.get(SupplierVatRegistrationNumberPage(supplierNumber)).isDefined)
  }

  private def isSelfSupply(answers: UserAnswers, supplierNumber: SupplierNumber): Boolean = {
    def isTrue(page: QuestionPage[Boolean]): Boolean = answers.get(page).contains(true)

    isTrue(UsePersonalDetailsAsSupplierPage(supplierNumber))
    || isTrue(UsePurchaserDetailsAsSupplierPage(supplierNumber))
    || isTrue(UseClientDetailsAsSupplierPage(supplierNumber))
  }

  private def buildSelfSupplySectionData(selfSupply: Boolean): JsObject = {
    Json
      .toJson(
        SupplierSelfSupplyDetails(
          selfSupply
        )
      )
      .as[JsObject]
  }

  private def buildSupplierDetailsSectionData(answers: UserAnswers, supplierNumber: SupplierNumber): Option[JsObject] = {
    for {
      supplierBusinessOrIndividual <- answers.get(SupplierBusinessOrIndividualPage(supplierNumber))
      supplierBusinessName         <- answers.get(SupplierBusinessNamePage(supplierNumber)).orElse(Some(""))
      supplierName                 <- answers.get(SupplierNamePage(supplierNumber)).orElse(Some(NameDetails("", "", "")))
      supplierAddress              <- answers.get(SupplierAddressPage(supplierNumber))
      isSupplierVatRegistered      <- answers.get(IsSupplierVatRegisteredPage(supplierNumber))
      supplierVatRegistrationNumber = answers.get(SupplierVatRegistrationNumberPage(supplierNumber))
    } yield {

      def buildSectionData(businessName: Option[String], name: Option[NameDetails], vatRegDetails: Option[VatNumberDetails]) = {
        Json
          .toJson(
            SupplierDetails(
              supplierBusinessIndividual = supplierBusinessOrIndividual,
              supplierBusinessName = businessName,
              supplierTitle = name.map(_.title),
              supplierFirstName = name.map(_.firstName),
              supplierLastName = name.map(_.lastName),
              addressLine1 = supplierAddress.lines.lift(0).getOrElse(""),
              addressLine2 = supplierAddress.lines.lift(1).getOrElse(""),
              addressLine3 = supplierAddress.lines.lift(2),
              addressLine4 = supplierAddress.lines.lift(3),
              addressLine5 = supplierAddress.lines.lift(4),
              postcode = supplierAddress.postcode.getOrElse(""),
              country = supplierAddress.country.code,
              countryName = supplierAddress.country.name,
              isSupplierVatReg = isSupplierVatRegistered,
              euStateVatReg = vatRegDetails.map(_.countryCode).getOrElse(""),
              vatRegistrationNumber = vatRegDetails.map(_.vatNumber).getOrElse("")
            )
          )
          .as[JsObject]
      }

      supplierBusinessOrIndividual match {
        case BusinessOrPrivateIndividual.Business =>
          isSupplierVatRegistered match {
            case vatRegistered: true =>
              buildSectionData(Some(supplierBusinessName), None, supplierVatRegistrationNumber)
            case false =>
              buildSectionData(Some(supplierBusinessName), None, supplierVatRegistrationNumber)
          }
        case BusinessOrPrivateIndividual.PrivateIndividual =>
          isSupplierVatRegistered match {
            case vatRegistered: true =>
              buildSectionData(None, Some(supplierName), supplierVatRegistrationNumber)
            case false =>
              buildSectionData(None, Some(supplierName), supplierVatRegistrationNumber)
          }
      }
    }
  }

}

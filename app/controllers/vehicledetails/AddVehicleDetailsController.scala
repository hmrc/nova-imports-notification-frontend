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
import connectors.NovaImportsBackendConnector
import controllers.BaseController
import controllers.actions.*
import controllers.supplierdetails
import controllers.utils.IsDraftIdDefined
import forms.{AddVehicleDetailsFormProvider, AddVehicleDetailsWithSuppliersFormProvider, AddVehicleDetailsWithSuppliersYesNoFormProvider}
import models.requests.DataRequest

import javax.inject.Inject
import models.{AddVehicleDetails, AddVehicleDetailsWithSuppliers, Address, DraftId, NormalMode, NovaUserType, PurchaserOrOnBehalf, SupplierNumber, SupplierSummary, TraderInformation, UserAnswers}
import navigation.Navigator
import pages.QuestionPage
import pages.sections.initialquestions.{NotifyingAsPurchaserPage, VehicleFromEuPage}
import pages.sections.notifieraddress.AddressPage
import pages.sections.purchaseraddress.PurchaserAddressPage
import pages.sections.supplieraddress.SupplierAddressPage
import pages.sections.supplierdetails.{SupplierVatRegistrationNumberPage, UseClientDetailsAsSupplierPage, UsePersonalDetailsAsSupplierPage, UsePurchaserDetailsAsSupplierPage}
import pages.sections.vehicledetails.AddVehicleDetailsPage
import play.api.Logging
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result, Results}
import play.twirl.api.Html
import repositories.SessionRepository
import services.{SupplierService, UserDataService, VehicleService}
import viewmodels.{PageOf, Pager}
import views.html.{AddVehicleDetailsBySupplierOnlyView, AddVehicleDetailsBySupplierOnlyWithSuppliersView, AddVehicleDetailsView, AddVehicleDetailsWithSuppliersView}

import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal

class AddVehicleDetailsController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: AddVehicleDetailsFormProvider,
  withSuppliersFormProvider: AddVehicleDetailsWithSuppliersFormProvider,
  withSuppliersYesNoFormProvider: AddVehicleDetailsWithSuppliersYesNoFormProvider,
  supplierService: SupplierService,
  vehicleService: VehicleService,
  userDataService: UserDataService,
  backendConnector: NovaImportsBackendConnector,
  view: AddVehicleDetailsView,
  bySupplierOnlyView: AddVehicleDetailsBySupplierOnlyView,
  withSuppliersView: AddVehicleDetailsWithSuppliersView,
  withSuppliersBySupplierOnlyView: AddVehicleDetailsBySupplierOnlyWithSuppliersView,
  appConfig: FrontendAppConfig
)(implicit ec: ExecutionContext)
    extends BaseController
    with Logging {

  import AddVehicleDetailsController.*

  val form: Form[AddVehicleDetails]                           = formProvider()
  val withSuppliersForm: Form[AddVehicleDetailsWithSuppliers] = withSuppliersFormProvider()
  val withSuppliersYesNoForm: Form[Boolean]                   = withSuppliersYesNoFormProvider()

  def onPageLoad(draftId: DraftId, page: Int): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      if (hasSuppliers(request.userAnswers))
        userDataService.clearAndReloadDraftNotification(request.userId, draftId, request.userContext).flatMap {
          case Left(error) =>
            logger.warn(s"Failed to retrieve draft notification for draftId ${draftId.value}: $error")
            Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))

          case Right(answers) => renderPage(draftId, answers, page)
        }
      else renderPage(draftId, request.userAnswers, page)
    }

  def onSubmit(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      if (hasSuppliers(request.userAnswers))
        onSubmitWithSuppliers(draftId)
      else if (isAgentOrVatRegOrg)
        form
          .bindFromRequest()
          .fold(
            formWithErrors => Future.successful(BadRequest(view(draftId, formWithErrors, appConfig.multipleVehiclesSpreadsheetsUrl))),
            {
              // choosing to add by supplier sets up a new supplier collection in the session ready for next question
              case AddVehicleDetails.BySupplier => addSupplierAndRedirect(draftId)
              case value                        =>
                for {
                  updatedAnswers <- Future.fromTry(request.userAnswers.set(AddVehicleDetailsPage, value))
                  _              <- sessionRepository.set(updatedAnswers)
                } yield Redirect(
                  navigator.nextPage(AddVehicleDetailsPage, NormalMode, updatedAnswers, NovaUserType.from(request.affinityGroup, request.enrolments))
                )
            }
          )
      else
        addSupplierAndRedirect(draftId)
    }

  private def renderPage(draftId: DraftId, answers: UserAnswers, page: Int)(implicit request: DataRequest[?]): Future[Result] = {
    lazy val supplierNumbers = supplierNumbersForPage(answers, page)

    if (hasSuppliers(answers) && supplierNumbers.items.isEmpty)
      Future.successful(Redirect(routes.AddVehicleDetailsController.onPageLoad(draftId, supplierNumbers.totalPages)))
    else if (hasSuppliers(answers))
      // AVD13.0
      renderWithSuppliers(draftId, answers, supplierNumbers, withSuppliersForm, withSuppliersYesNoForm).map(Ok(_))
    else if (isAgentOrVatRegOrg)
      // AVD1.0
      Future.successful(
        Ok(view(draftId, form.withDefault(answers.get(AddVehicleDetailsPage)), appConfig.multipleVehiclesSpreadsheetsUrl))
      )
    else
      Future.successful(Ok(bySupplierOnlyView(draftId)))
  }

  private def onSubmitWithSuppliers(draftId: DraftId)(implicit request: DataRequest[?]): Future[Result] =
    if (vehicleService.limitReached(request.userAnswers))
      Future.successful(Redirect(controllers.routes.NotificationTaskListController.onPageLoad(draftId)))
    else if (isAgentOrVatRegOrg)
      withSuppliersForm
        .bindFromRequest()
        .fold(
          formWithErrors =>
            renderWithSuppliers(draftId, request.userAnswers, supplierNumbersForPage(request.userAnswers, 1), formWithErrors, withSuppliersYesNoForm)
              .map(BadRequest(_)),
          {
            case AddVehicleDetailsWithSuppliers.BySupplier    => addAnotherSupplierAndRedirect(draftId)
            case AddVehicleDetailsWithSuppliers.BySpreadsheet =>
              Future.successful(Redirect(routes.UploadVehicleSpreadsheetConfirmController.onPageLoad(draftId)))
            case AddVehicleDetailsWithSuppliers.NoMoreVehicles =>
              Future.successful(Redirect(controllers.routes.NotificationTaskListController.onPageLoad(draftId)))
          }
        )
    else
      withSuppliersYesNoForm
        .bindFromRequest()
        .fold(
          formWithErrors =>
            renderWithSuppliers(draftId, request.userAnswers, supplierNumbersForPage(request.userAnswers, 1), withSuppliersForm, formWithErrors)
              .map(BadRequest(_)),
          {
            case true  => addAnotherSupplierAndRedirect(draftId)
            case false => Future.successful(Redirect(controllers.routes.NotificationTaskListController.onPageLoad(draftId)))
          }
        )

  private def isAgentOrVatRegOrg(implicit request: DataRequest[?]): Boolean =
    (request.userContext.isVatRegisteredOrganisation && !request.userContext.isDeregisteredOrganisation) || request.userContext.isAgentWithClient

  private def hasSuppliers(answers: UserAnswers): Boolean =
    supplierService.inOrder(answers).nonEmpty

  private def addSupplierAndRedirect(draftId: DraftId)(implicit request: DataRequest[?]): Future[Result] =
    for {
      updatedAnswers <- Future.fromTry(request.userAnswers.set(AddVehicleDetailsPage, AddVehicleDetails.BySupplier))
      supplierNumber <- supplierService.add(updatedAnswers)
    } yield redirectToSupplierDetails(draftId, supplierNumber, updatedAnswers)

  // sets false to the new supplier's AVD-S1.x page and goes to AVD-S2.0 if AVD-S1.x already answered yes by another supplier, else goes to AVD-S1.x
  private def addAnotherSupplierAndRedirect(draftId: DraftId)(implicit request: DataRequest[?]): Future[Result] =
    for {
      updatedAnswers <- Future.fromTry(request.userAnswers.set(AddVehicleDetailsPage, AddVehicleDetails.BySupplier))
      supplierNumber <- supplierService.add(updatedAnswers)
      result         <-
        if (detailsUsedAsSupplier(updatedAnswers))
          for {
            answeredNo <- Future.fromTry(updatedAnswers.set(selfSupplyPageForUser(supplierNumber, updatedAnswers), false))
            _          <- sessionRepository.set(answeredNo)
          } yield Redirect(supplierdetails.routes.SupplierBusinessOrIndividualController.onPageLoad(draftId, supplierNumber, NormalMode))
        else
          Future.successful(redirectToSupplierDetails(draftId, supplierNumber, updatedAnswers))
    } yield result

  private def detailsUsedAsSupplier(answers: UserAnswers): Boolean =
    supplierService.inOrder(answers).exists { case (supplierNumber, _) =>
      Seq(
        UsePersonalDetailsAsSupplierPage(supplierNumber),
        UsePurchaserDetailsAsSupplierPage(supplierNumber),
        UseClientDetailsAsSupplierPage(supplierNumber)
      ).exists(page => answers.get(page).contains(true))
    }

  private def supplierNumbersForPage(answers: UserAnswers, page: Int): PageOf[SupplierNumber] =
    Pager.page(supplierService.inOrder(answers).map { case (supplierNumber, _) => supplierNumber }, page)

  private def renderWithSuppliers(
    draftId: DraftId,
    answers: UserAnswers,
    supplierNumbers: PageOf[SupplierNumber],
    withSuppliersFormToRender: Form[AddVehicleDetailsWithSuppliers],
    yesNoFormToRender: Form[Boolean]
  )(implicit request: DataRequest[?]): Future[Html] =
    buildSupplierSummaries(answers, supplierNumbers.items).map { summaries =>
      val suppliers           = supplierNumbers.copy(items = summaries)
      val urlForPage          = (pageNumber: Int) => routes.AddVehicleDetailsController.onPageLoad(draftId, pageNumber).url
      val vehicleLimitReached = vehicleService.limitReached(answers)

      if (isAgentOrVatRegOrg) withSuppliersView(draftId, withSuppliersFormToRender, suppliers, urlForPage, vehicleLimitReached)
      else withSuppliersBySupplierOnlyView(draftId, yesNoFormToRender, suppliers, urlForPage, vehicleLimitReached)
    }

  private def buildSupplierSummaries(answers: UserAnswers, supplierNumbers: Seq[SupplierNumber])(implicit
    request: DataRequest[?]
  ): Future[Seq[SupplierSummary]] = {
    lazy val traderDetails = traderInformation
    lazy val clientDetails = request.userContext.selectedClient.fold(Future.successful(Option.empty[TraderInformation])) { client =>
      clientTraderInformation(client.vrn)
    }

    Future.sequence(supplierNumbers.map { supplierNumber =>
      for {
        name         <- supplierService.supplierName(answers, request.userContext, supplierNumber)
        addressLines <- supplierAddressLines(answers, supplierNumber, traderDetails, clientDetails)
      } yield SupplierSummary(
        supplierNumber = supplierNumber,
        name = name,
        vatRegistrationNumber = answers.get(SupplierVatRegistrationNumberPage(supplierNumber)).map(_.vatNumber),
        addressLines = addressLines,
        numberOfVehicles = vehicleService.countForSupplier(answers, supplierNumber)
      )
    })
  }

  private def supplierAddressLines(
    answers: UserAnswers,
    supplierNumber: SupplierNumber,
    traderDetails: => Future[Option[TraderInformation]],
    clientDetails: => Future[Option[TraderInformation]]
  )(implicit request: DataRequest[?]): Future[Seq[String]] = {
    val notifierAddress = addressLines(answers.get(AddressPage))

    Seq(
      UseClientDetailsAsSupplierPage(supplierNumber),
      UsePersonalDetailsAsSupplierPage(supplierNumber),
      UsePurchaserDetailsAsSupplierPage(supplierNumber)
    ).find(page => answers.get(page).contains(true)) match {
      case Some(_: UseClientDetailsAsSupplierPage) => clientDetails.map(_.map(_.addressLines).getOrElse(Seq.empty))
      case Some(_: UsePersonalDetailsAsSupplierPage) if request.userContext.usesTraderDetails =>
        traderDetails.map(_.map(_.addressLines).getOrElse(notifierAddress))
      case Some(_: UsePersonalDetailsAsSupplierPage)  => Future.successful(notifierAddress)
      case Some(_: UsePurchaserDetailsAsSupplierPage) => Future.successful(addressLines(answers.get(PurchaserAddressPage)))
      case _                                          => Future.successful(addressLines(answers.get(SupplierAddressPage(supplierNumber))))
    }
  }

  private def traderInformation(implicit request: DataRequest[?]): Future[Option[TraderInformation]] =
    backendConnector
      .getTraderInformation()
      .map {
        case Right(traderInformation) => Some(traderInformation)
        case Left(error)              =>
          logger.warn(s"Failed to fetch trader information for the supplier list: $error")
          None
      }
      .recover { case NonFatal(e) =>
        logger.warn("Failed to fetch trader information for the supplier list", e)
        None
      }

  private def clientTraderInformation(clientVrn: String)(implicit request: DataRequest[?]): Future[Option[TraderInformation]] =
    backendConnector
      .getClientTraderInformation(clientVrn)
      .map {
        case Right(traderInformation) => Some(traderInformation)
        case Left(error)              =>
          logger.warn(s"Failed to fetch client trader information for the supplier list: $error")
          None
      }
      .recover { case NonFatal(e) =>
        logger.warn("Failed to fetch client trader information for the supplier list", e)
        None
      }
}

object AddVehicleDetailsController {

  def guardPredicate(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(true)

  // agents with a client supply the client's details; non-VAT-registered users who bought on behalf of the
  // purchaser (or an agent without a selected client) supply the purchaser's; everyone else supplies their own
  def redirectToSupplierDetails(draftId: DraftId, supplierNumber: SupplierNumber, updatedAnswers: UserAnswers)(implicit
    request: DataRequest[?]
  ): Result =
    if (request.userContext.isAgentWithClient)
      Results.Redirect(supplierdetails.routes.UseClientDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode))
    else if (
      !request.userContext.isVatRegisteredOrganisation &&
      (updatedAnswers.get(NotifyingAsPurchaserPage).contains(PurchaserOrOnBehalf.OnBehalfOfPurchaser) ||
        request.userContext.isAgentWithoutClient)
    )
      Results.Redirect(supplierdetails.routes.UsePurchaserDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode))
    else
      Results.Redirect(supplierdetails.routes.UsePersonalDetailsAsSupplierController.onPageLoad(draftId, supplierNumber, NormalMode))

  def addressLines(address: Option[Address]): Seq[String] =
    address.toSeq.flatMap { found =>
      val countryLine = if (found.country.code == "GB") None else found.country.name
      (found.lines ++ found.postcode.toSeq ++ countryLine).filter(_.nonEmpty)
    }

  def selfSupplyPageForUser(supplierNumber: SupplierNumber, updatedAnswers: UserAnswers)(implicit
    request: DataRequest[?]
  ): QuestionPage[Boolean] =
    if (request.userContext.isAgentWithClient)
      UseClientDetailsAsSupplierPage(supplierNumber)
    else if (
      !request.userContext.isVatRegisteredOrganisation &&
      (updatedAnswers.get(NotifyingAsPurchaserPage).contains(PurchaserOrOnBehalf.OnBehalfOfPurchaser) ||
        request.userContext.isAgentWithoutClient)
    )
      UsePurchaserDetailsAsSupplierPage(supplierNumber)
    else
      UsePersonalDetailsAsSupplierPage(supplierNumber)
}

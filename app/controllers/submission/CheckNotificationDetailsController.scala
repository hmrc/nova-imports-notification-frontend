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

package controllers.submission

import controllers.BaseController
import controllers.NotificationTaskListController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import models.requests.DataRequest
import models.{DraftId, ImportNumber, ImportSummary, SupplierNumber, SupplierSummary, UserAnswers}
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.submission.CheckNotificationDetailsPage
import pages.sections.supplierdetails.{SupplierEditModePage, SupplierVatRegistrationNumberPage}
import pages.sections.vehicledetails.{ImportEditModePage, ImportEntryDatePage, ImportEntryNumberPage}
import play.api.mvc.{Action, AnyContent, Call, MessagesControllerComponents, Result}
import queries.{AllImportsQuery, AllSuppliersQuery, Settable}
import repositories.SessionRepository
import services.{ImportService, SupplierService, UserDataService, VehicleService}
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryList
import viewmodels.Pager
import viewmodels.checkAnswers.{PurchaserAddressCheckYourAnswersHelper, PurchaserDetailsCheckYourAnswersHelper, YourAddressCheckYourAnswersHelper, YourDetailsCheckYourAnswersHelper}
import viewmodels.govuk.summarylist.*
import views.html.{CheckNotificationDetailsImportView, CheckNotificationDetailsSupplierView}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Try

class CheckNotificationDetailsController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  sessionRepository: SessionRepository,
  userDataService: UserDataService,
  supplierService: SupplierService,
  importService: ImportService,
  vehicleService: VehicleService,
  supplierView: CheckNotificationDetailsSupplierView,
  importView: CheckNotificationDetailsImportView
)(implicit ec: ExecutionContext)
    extends BaseController {

  import CheckNotificationDetailsController.*

  def onPageLoad(draftId: DraftId, page: Int): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(userDataService)).async { implicit request =>
      if (request.userAnswers.get(VehicleFromEuPage).contains(true)) renderSuppliers(draftId, page)
      else renderImports(draftId, page)
    }

  def onSubmit(draftId: DraftId): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(userDataService)).async { implicit request =>
      for {
        editModeOff <- Future.fromTry(removeImportAndSupplierEditMode(request.userAnswers).flatMap(_.remove(CheckNotificationDetailsPage)))
        _           <- sessionRepository.set(editModeOff)
      } yield Redirect(controllers.routes.LandingPageController.onPageLoadForDraft(draftId)) // TODO: navigate to NS2.0 when built
    }

  def onChangeSupplier(draftId: DraftId, supplierNumber: SupplierNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(userDataService)).async { implicit request =>
      sessionRepository
        .setPage(request.userAnswers, SupplierEditModePage(supplierNumber), true)
        .map(_ => Redirect(controllers.supplierdetails.routes.SupplierDetailsCheckYourAnswersController.onPageLoad(draftId, supplierNumber)))
    }

  def onChangeImport(draftId: DraftId, importNumber: ImportNumber): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(userDataService)).async { implicit request =>
      sessionRepository
        .setPage(request.userAnswers, ImportEditModePage(importNumber), true)
        .map(_ => Redirect(controllers.vehicledetails.routes.ConfirmImportEntryDetailsController.onPageLoad(draftId, importNumber)))
    }

  private def renderSuppliers(draftId: DraftId, page: Int)(implicit request: DataRequest[?]): Future[Result] = {
    val supplierNumbers = Pager.page(supplierService.inOrder(request.userAnswers).map { case (supplierNumber, _) => supplierNumber }, page)

    if (supplierNumbers.total > 0 && supplierNumbers.items.isEmpty)
      Future.successful(Redirect(routes.CheckNotificationDetailsController.onPageLoad(draftId, supplierNumbers.totalPages)))
    else
      for {
        editModeOn <- Future.fromTry(removeImportAndSupplierEditMode(request.userAnswers).flatMap(_.set(CheckNotificationDetailsPage, true)))
        _          <- sessionRepository.set(editModeOn)
        summaries  <- buildSupplierSummaries(supplierNumbers.items)
      } yield Ok(supplierView(draftId, aboutYou(draftId), aboutThePurchaser(draftId), supplierNumbers.copy(items = summaries), urlForPage(draftId)))
  }

  private def renderImports(draftId: DraftId, page: Int)(implicit request: DataRequest[?]): Future[Result] = {
    val imports = Pager.page(buildImportSummaries(importService.inOrder(request.userAnswers).map { case (importNumber, _) => importNumber }), page)

    if (imports.total > 0 && imports.items.isEmpty)
      Future.successful(Redirect(routes.CheckNotificationDetailsController.onPageLoad(draftId, imports.totalPages)))
    else
      for {
        editModeOn <- Future.fromTry(removeImportAndSupplierEditMode(request.userAnswers).flatMap(_.set(CheckNotificationDetailsPage, true)))
        _          <- sessionRepository.set(editModeOn)
      } yield Ok(importView(draftId, aboutYou(draftId), aboutThePurchaser(draftId), imports, urlForPage(draftId)))
  }

  private def aboutYou(draftId: DraftId)(implicit request: DataRequest[?]): SummaryList =
    SummaryListViewModel(rows =
      YourDetailsCheckYourAnswersHelper.buildSummaryList(draftId, request.userContext, request.userAnswers).rows ++
        YourAddressCheckYourAnswersHelper.buildSummaryList(draftId, request.userAnswers).rows
    )

  private def aboutThePurchaser(draftId: DraftId)(implicit request: DataRequest[?]): Option[SummaryList] =
    Option.when(NotificationTaskListController.showAboutThePurchaser(request.userContext, request.userAnswers))(
      SummaryListViewModel(rows =
        PurchaserDetailsCheckYourAnswersHelper.buildSummaryList(draftId, request.userContext, request.userAnswers).rows ++
          PurchaserAddressCheckYourAnswersHelper.buildSummaryList(draftId, request.userAnswers).rows
      )
    )

  private def urlForPage(draftId: DraftId): Int => String =
    pageNumber => routes.CheckNotificationDetailsController.onPageLoad(draftId, pageNumber).url

  private def buildSupplierSummaries(supplierNumbers: Seq[SupplierNumber])(implicit request: DataRequest[?]): Future[Seq[SupplierSummary]] =
    Future.sequence(supplierNumbers.map { supplierNumber =>
      supplierService.supplierName(request.userAnswers, request.userContext, supplierNumber).map { name =>
        SupplierSummary(
          supplierNumber = supplierNumber,
          name = name,
          vatRegistrationNumber = request.userAnswers.get(SupplierVatRegistrationNumberPage(supplierNumber)).map(_.vatNumber),
          addressLines = Nil,
          numberOfVehicles = vehicleService.countForSupplier(request.userAnswers, supplierNumber)
        )
      }
    })

  private def buildImportSummaries(importNumbers: Seq[ImportNumber])(implicit request: DataRequest[?]): Seq[ImportSummary] =
    importNumbers.flatMap { importNumber =>
      for {
        importEntryNumber <- request.userAnswers.get(ImportEntryNumberPage(importNumber))
        importEntryDate   <- request.userAnswers.get(ImportEntryDatePage(importNumber))
      } yield ImportSummary(
        importNumber = importNumber,
        importEntryNumber = importEntryNumber,
        importEntryDate = importEntryDate,
        numberOfVehicles = vehicleService.countForImport(request.userAnswers, importNumber)
      )
    }
}

object CheckNotificationDetailsController {

  def guardPredicate(userDataService: UserDataService)(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      NotificationTaskListController.allSectionsCompleted(
        userDataService.determineAndUpdateStatus(request.userAnswers, request.userContext),
        request.userContext,
        request.userAnswers
      )

  def editModeRoute(draftId: DraftId, answers: UserAnswers): Option[Call] =
    Option.when(answers.get(CheckNotificationDetailsPage).contains(true))(routes.CheckNotificationDetailsController.onPageLoad(draftId))

  def removeImportAndSupplierEditMode(answers: UserAnswers): Try[UserAnswers] = {
    val importNumbers   = answers.get(AllImportsQuery).getOrElse(Map.empty).keys.flatMap(_.toIntOption).map(ImportNumber(_))
    val supplierNumbers = answers.get(AllSuppliersQuery).getOrElse(Map.empty).keys.flatMap(_.toIntOption).map(SupplierNumber(_))
    val editModePages: Iterable[Settable[Boolean]] = importNumbers.map(ImportEditModePage(_)) ++ supplierNumbers.map(SupplierEditModePage(_))

    editModePages.foldLeft(Try(answers))((updated, page) => updated.flatMap(_.remove(page)))
  }
}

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
import pages.NotificationTaskListPage
import pages.sections.initialquestions.VehicleFromEuPage
import pages.sections.submission.CheckNotificationDetailsPage
import pages.sections.supplierdetails.{SupplierEditModePage, SupplierVatRegistrationNumberPage}
import pages.sections.vehicledetails.{ImportEditModePage, ImportEntryDatePage, ImportEntryNumberPage}
import play.api.Logging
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
    extends BaseController
    with Logging {

  import CheckNotificationDetailsController.*

  def onPageLoad(draftId: DraftId, page: Int): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate(userDataService)).async { implicit request =>
      userDataService.clearAndReloadDraftNotification(request.userId, draftId, request.userContext).flatMap {
        case Left(error) =>
          logger.warn(s"Failed to retrieve draft notification for draftId ${draftId.value}: $error")
          Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))

        case Right(answers) =>
          if (answers.get(VehicleFromEuPage).contains(true)) renderSuppliers(draftId, answers, page)
          else renderImports(draftId, answers, page)
      }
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

  private def renderSuppliers(draftId: DraftId, answers: UserAnswers, page: Int)(implicit request: DataRequest[?]): Future[Result] = {
    val supplierNumbers = Pager.page(supplierService.inOrder(answers).map { case (supplierNumber, _) => supplierNumber }, page)

    if (supplierNumbers.total > 0 && supplierNumbers.items.isEmpty)
      Future.successful(Redirect(routes.CheckNotificationDetailsController.onPageLoad(draftId, supplierNumbers.totalPages)))
    else
      for {
        editModeOn <- Future.fromTry(
                        removeImportAndSupplierEditMode(answers)
                          .flatMap(_.set(CheckNotificationDetailsPage, true))
                          .flatMap(_.set(NotificationTaskListPage, true))
                      )
        _         <- sessionRepository.set(editModeOn)
        summaries <- buildSupplierSummaries(answers, supplierNumbers.items)
      } yield Ok(
        supplierView(
          draftId,
          aboutYou(draftId, answers),
          aboutThePurchaser(draftId, answers),
          supplierNumbers.copy(items = summaries),
          urlForPage(draftId)
        )
      )
  }

  private def renderImports(draftId: DraftId, answers: UserAnswers, page: Int)(implicit request: DataRequest[?]): Future[Result] = {
    val imports = Pager.page(buildImportSummaries(answers, importService.inOrder(answers).map { case (importNumber, _) => importNumber }), page)

    if (imports.total > 0 && imports.items.isEmpty)
      Future.successful(Redirect(routes.CheckNotificationDetailsController.onPageLoad(draftId, imports.totalPages)))
    else
      for {
        editModeOn <- Future.fromTry(
                        removeImportAndSupplierEditMode(answers)
                          .flatMap(_.set(CheckNotificationDetailsPage, true))
                          .flatMap(_.set(NotificationTaskListPage, true))
                      )
        _ <- sessionRepository.set(editModeOn)
      } yield Ok(importView(draftId, aboutYou(draftId, answers), aboutThePurchaser(draftId, answers), imports, urlForPage(draftId)))
  }

  private def aboutYou(draftId: DraftId, answers: UserAnswers)(implicit request: DataRequest[?]): SummaryList =
    SummaryListViewModel(rows =
      YourDetailsCheckYourAnswersHelper.buildSummaryList(draftId, request.userContext, answers).rows ++
        YourAddressCheckYourAnswersHelper.buildSummaryList(draftId, answers).rows
    )

  private def aboutThePurchaser(draftId: DraftId, answers: UserAnswers)(implicit request: DataRequest[?]): Option[SummaryList] =
    Option.when(NotificationTaskListController.showAboutThePurchaser(request.userContext, answers))(
      SummaryListViewModel(rows =
        PurchaserDetailsCheckYourAnswersHelper.buildSummaryList(draftId, request.userContext, answers).rows ++
          PurchaserAddressCheckYourAnswersHelper.buildSummaryList(draftId, answers).rows
      )
    )

  private def urlForPage(draftId: DraftId): Int => String =
    pageNumber => routes.CheckNotificationDetailsController.onPageLoad(draftId, pageNumber).url

  private def buildSupplierSummaries(answers: UserAnswers, supplierNumbers: Seq[SupplierNumber])(implicit
    request: DataRequest[?]
  ): Future[Seq[SupplierSummary]] =
    Future.sequence(supplierNumbers.map { supplierNumber =>
      supplierService.supplierName(answers, request.userContext, supplierNumber).map { name =>
        SupplierSummary(
          supplierNumber = supplierNumber,
          name = name,
          vatRegistrationNumber = answers.get(SupplierVatRegistrationNumberPage(supplierNumber)).map(_.vatNumber),
          addressLines = Nil,
          numberOfVehicles = vehicleService.countForSupplier(answers, supplierNumber)
        )
      }
    })

  private def buildImportSummaries(answers: UserAnswers, importNumbers: Seq[ImportNumber]): Seq[ImportSummary] =
    importNumbers.flatMap { importNumber =>
      for {
        importEntryNumber <- answers.get(ImportEntryNumberPage(importNumber))
        importEntryDate   <- answers.get(ImportEntryDatePage(importNumber))
      } yield ImportSummary(
        importNumber = importNumber,
        importEntryNumber = importEntryNumber,
        importEntryDate = importEntryDate,
        numberOfVehicles = vehicleService.countForImport(answers, importNumber)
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

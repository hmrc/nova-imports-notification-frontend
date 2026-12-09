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
import controllers.BaseController
import controllers.actions.*
import controllers.utils.IsDraftIdDefined
import forms.{AddImportVehicleDetailsFormProvider, AddImportVehicleDetailsWithImportsFormProvider, AddImportVehicleDetailsWithImportsYesNoFormProvider}
import models.AddImportVehicleDetails.ByImportEntryNumber
import models.requests.DataRequest

import javax.inject.Inject
import models.{AddImportVehicleDetails, AddImportVehicleDetailsWithImports, DraftId, ImportSummary, Mode, NormalMode, NovaUserType}
import navigation.Navigator
import pages.sections.vehicledetails.{AddImportVehicleDetailsPage, ImportEntryDatePage, ImportEntryNumberPage}
import pages.sections.initialquestions.VehicleFromEuPage
import play.api.data.Form
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import play.twirl.api.Html
import repositories.SessionRepository
import services.{ImportService, VehicleService}
import viewmodels.{PageOf, Pager}
import views.html.{AddImportVehicleDetailsNoSpreadsheetView, AddImportVehicleDetailsNoSpreadsheetWithImportsView, AddImportVehicleDetailsView, AddImportVehicleDetailsWithImportsView}

import scala.concurrent.{ExecutionContext, Future}

class AddImportVehicleDetailsController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  sessionRepository: SessionRepository,
  navigator: Navigator,
  actions: Actions,
  formProvider: AddImportVehicleDetailsFormProvider,
  withImportsFormProvider: AddImportVehicleDetailsWithImportsFormProvider,
  withImportsYesNoFormProvider: AddImportVehicleDetailsWithImportsYesNoFormProvider,
  view: AddImportVehicleDetailsView,
  viewNoSpreadsheet: AddImportVehicleDetailsNoSpreadsheetView,
  withImportsView: AddImportVehicleDetailsWithImportsView,
  withImportsNoSpreadsheetView: AddImportVehicleDetailsNoSpreadsheetWithImportsView,
  importService: ImportService,
  vehicleService: VehicleService,
  appConfig: FrontendAppConfig
)(implicit ec: ExecutionContext)
    extends BaseController {

  import AddImportVehicleDetailsController.*

  val form: Form[AddImportVehicleDetails]                       = formProvider()
  val withImportsForm: Form[AddImportVehicleDetailsWithImports] = withImportsFormProvider()
  val withImportsYesNoForm: Form[Boolean]                       = withImportsYesNoFormProvider()

  def onPageLoad(draftId: DraftId, mode: Mode, page: Int): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate) { implicit request =>
      lazy val imports = importsForPage(page)

      if (hasImports && imports.items.isEmpty)
        Redirect(routes.AddImportVehicleDetailsController.onPageLoad(draftId, mode, imports.totalPages))
      else if (hasImports)
        Ok(renderWithImports(draftId, mode, imports, withImportsForm, withImportsYesNoForm))
      else if (request.userContext.isAgentWithoutClient)
        Ok(viewNoSpreadsheet(draftId, form.withDefault(Some(ByImportEntryNumber)), mode))
      else
        Ok(view(draftId, form.withDefault(request.userAnswers.get(AddImportVehicleDetailsPage)), mode, appConfig.multipleVehiclesSpreadsheetsUrl))
    }

  def onSubmit(draftId: DraftId, mode: Mode): Action[AnyContent] =
    actions.authAndGetDraftDataWithUserTypeGuard(draftId, guardPredicate).async { implicit request =>
      if (hasImports)
        onSubmitWithImports(draftId, mode)
      else if (request.userContext.isAgentWithoutClient) {
        addImportAndRedirect(draftId)
      } else {
        form
          .bindFromRequest()
          .fold(
            formWithErrors => Future.successful(BadRequest(view(draftId, formWithErrors, mode, appConfig.multipleVehiclesSpreadsheetsUrl))),
            {
              // choosing to add by import entry number sets up a new import collection in the session,
              // bypasses the Navigator, which cannot allocate the import number
              case AddImportVehicleDetails.ByImportEntryNumber => addImportAndRedirect(draftId)
              case value                                       =>
                for {
                  updatedAnswers <- Future.fromTry(request.userAnswers.set(AddImportVehicleDetailsPage, value))
                  _              <- sessionRepository.set(updatedAnswers)
                } yield Redirect(
                  navigator.nextPage(AddImportVehicleDetailsPage, mode, updatedAnswers, NovaUserType.from(request.affinityGroup, request.enrolments))
                )
            }
          )
      }
    }

  private def onSubmitWithImports(draftId: DraftId, mode: Mode)(implicit request: DataRequest[?]): Future[Result] =
    if (vehicleService.limitReached(request.userAnswers))
      Future.successful(Redirect(controllers.routes.NotificationTaskListController.onPageLoad(draftId)))
    else if (request.userContext.isAgentWithoutClient)
      withImportsYesNoForm
        .bindFromRequest()
        .fold(
          formWithErrors => Future.successful(BadRequest(renderWithImports(draftId, mode, importsForPage(1), withImportsForm, formWithErrors))),
          {
            case true  => addImportAndRedirect(draftId)
            case false => Future.successful(Redirect(controllers.routes.NotificationTaskListController.onPageLoad(draftId)))
          }
        )
    else
      withImportsForm
        .bindFromRequest()
        .fold(
          formWithErrors => Future.successful(BadRequest(renderWithImports(draftId, mode, importsForPage(1), formWithErrors, withImportsYesNoForm))),
          {
            case AddImportVehicleDetailsWithImports.ByImportEntryNumber => addImportAndRedirect(draftId)
            case AddImportVehicleDetailsWithImports.BySpreadsheet       =>
              Future.successful(Redirect(routes.UploadVehicleSpreadsheetConfirmController.onPageLoad(draftId)))
            case AddImportVehicleDetailsWithImports.NoMoreVehicles =>
              Future.successful(Redirect(controllers.routes.NotificationTaskListController.onPageLoad(draftId)))
          }
        )

  private def hasImports(implicit request: DataRequest[?]): Boolean =
    importSummaries.nonEmpty

  private def importsForPage(page: Int)(implicit request: DataRequest[?]): PageOf[ImportSummary] =
    Pager.page(importSummaries, page)

  private def importSummaries(implicit request: DataRequest[?]): Seq[ImportSummary] = {
    val answers = request.userAnswers

    importService.inOrder(answers).flatMap { case (importNumber, _) =>
      for {
        importEntryNumber <- answers.get(ImportEntryNumberPage(importNumber))
        importEntryDate   <- answers.get(ImportEntryDatePage(importNumber))
      } yield ImportSummary(importNumber, importEntryNumber, importEntryDate, vehicleService.countForImport(answers, importNumber))
    }
  }

  private def renderWithImports(
    draftId: DraftId,
    mode: Mode,
    imports: PageOf[ImportSummary],
    withImportsFormToRender: Form[AddImportVehicleDetailsWithImports],
    yesNoFormToRender: Form[Boolean]
  )(implicit request: DataRequest[?]): Html = {
    val urlForPage          = (pageNumber: Int) => routes.AddImportVehicleDetailsController.onPageLoad(draftId, mode, pageNumber).url
    val vehicleLimitReached = vehicleService.limitReached(request.userAnswers)

    if (request.userContext.isAgentWithoutClient)
      withImportsNoSpreadsheetView(draftId, yesNoFormToRender, imports, urlForPage, vehicleLimitReached, mode)
    else
      withImportsView(draftId, withImportsFormToRender, imports, urlForPage, vehicleLimitReached, mode)
  }

  private def addImportAndRedirect(draftId: DraftId)(implicit request: DataRequest[?]): Future[Result] =
    for {
      updatedAnswers <- Future.fromTry(request.userAnswers.set(AddImportVehicleDetailsPage, AddImportVehicleDetails.ByImportEntryNumber))
      importNumber   <- importService.add(updatedAnswers)
    } yield Redirect(routes.ImportEntryNumberController.onPageLoad(draftId, importNumber, NormalMode))
}

object AddImportVehicleDetailsController {

  // AVD1.1 - Vehicles brought from outside the UK/EU (import journey).
  // Access requires IQ1.0 = No and a VAT-registered organisation or an agent (user types 3/4/5/6).
  // Private individuals and non-VAT organisations (types 1/2) are rejected here; OGD agents (types 7/8,
  // HMRC-NOVRN-AGNT) are rejected earlier by StandardIdentifierAction.
  def guardPredicate(request: DataRequest[?]): Boolean =
    IsDraftIdDefined(request.userAnswers) &&
      request.userAnswers.get(VehicleFromEuPage).contains(false) &&
      isVatOrganisationOrAgent(request)

  private def isVatOrganisationOrAgent(request: DataRequest[?]): Boolean =
    request.userContext.userType == NovaUserType.VatRegisteredOrganisation || request.userContext.isAgent
}

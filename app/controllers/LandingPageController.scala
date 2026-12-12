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

import controllers.actions.Actions
import controllers.utils.ClientContext
import models.{AgentClients, ClientRef, DraftId, NotificationSummary, NovaUserType, UserAnswers, UserContext}
import pages.AgentSelectedClientPage
import play.api.Logging
import play.api.i18n.I18nSupport
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import repositories.SessionRepository
import services.NotificationSummaryService
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import uk.gov.hmrc.play.http.HeaderCarrierConverter
import views.html.{LandingPageAgentView, LandingPageAgentWithClientView, LandingPageOrganisationView, LandingPagePrivateView}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class LandingPageController @Inject() (
  val controllerComponents: MessagesControllerComponents,
  actions: Actions,
  notificationSummaryService: NotificationSummaryService,
  privateView: LandingPagePrivateView,
  organisationView: LandingPageOrganisationView,
  agentView: LandingPageAgentView,
  agentWithClientView: LandingPageAgentWithClientView,
  sessionRepository: SessionRepository
)(implicit ec: ExecutionContext)
    extends FrontendBaseController
    with I18nSupport
    with Logging {

  def onPageLoad(client: Option[ClientRef]): Action[AnyContent] = actions.authAndGetOptionalUserData().async { implicit request =>
    implicit val hc: HeaderCarrier = HeaderCarrierConverter.fromRequestAndSession(request, request.session)

    val answers  = request.userAnswers.getOrElse(UserAnswers(request.userId))
    val selected = client.flatMap(AgentClients.find(answers, _))
    val context  = UserContext.forClient(request.affinityGroup, request.enrolments, answers, selected)

    (client, selected) match {
      case (Some(_), None) => Future.successful(Redirect(routes.LandingPageController.onPageLoad()))
      case _               => render(context, answers, client)
    }
  }

  def onPageLoadForDraft(draftId: DraftId): Action[AnyContent] = actions.authAndGetDraftData(draftId).async { implicit request =>
    ClientContext.landingPage(sessionRepository, request.userId, request.userAnswers.get(AgentSelectedClientPage)).map(Redirect(_))
  }

  private def render(context: UserContext, answers: UserAnswers, client: Option[ClientRef])(implicit
    request: play.api.mvc.Request[?],
    hc: HeaderCarrier
  ): Future[play.api.mvc.Result] =
    context.userType match {
      case NovaUserType.PrivateIndividual | NovaUserType.NonVatOrganisation =>
        notificationSummaryService.getSummaryAndStoreDeregisteredStatus(answers, None).map {
          case Right((summary: NotificationSummary.IndividualOrOrganisation, _)) =>
            Ok(privateView(traderName = summary.traderName, hasDraftNotifications = summary.hasDraftNotifications))
          case Right(_) =>
            Ok(privateView(traderName = None, hasDraftNotifications = false))
          case Left(error) =>
            logger.warn(s"failed to fetch notification summary; defaulting hasDraftNotifications=false: $error")
            Ok(privateView(traderName = None, hasDraftNotifications = false))
        }

      case NovaUserType.VatRegisteredOrganisation =>
        notificationSummaryService.getSummaryAndStoreDeregisteredStatus(answers, None).map {
          case Right((summary: NotificationSummary.IndividualOrOrganisation, _)) =>
            Ok(organisationView(summary.traderName, summary.vrn.getOrElse(""), summary.hasDraftNotifications, summary.isDeregistered))
          case Right((other, _)) =>
            logger.warn(s"unexpected notification summary shape for VAT-registered Organisation: $other")
            Redirect(routes.JourneyRecoveryController.onPageLoad())
          case Left(error) =>
            logger.warn(s"failed to fetch notification summary for VAT-registered Organisation: $error")
            Redirect(routes.JourneyRecoveryController.onPageLoad())
        }

      case NovaUserType.Agent =>
        (context.selectedClient, client) match {
          case (Some(selected), Some(clientRef)) =>
            notificationSummaryService.getSummaryAndStoreDeregisteredStatus(answers, Some(selected.vrn)).map {
              case Right((summary: NotificationSummary.AgentWithClient, _)) =>
                Ok(
                  agentWithClientView(
                    clientRef = clientRef,
                    agentName = summary.agentName,
                    clientName = summary.clientTraderName.orElse(selected.name),
                    clientVrn = summary.clientVrn,
                    hasDraftNotifications = summary.clientHasDraftNotifications
                  )
                )
              case Right((other, _)) =>
                logger.warn(s"unexpected notification summary shape for Agent with selected client; defaulting hasDraftNotifications=false: $other")
                Ok(
                  agentWithClientView(
                    clientRef = clientRef,
                    agentName = None,
                    clientName = selected.name,
                    clientVrn = selected.vrn,
                    hasDraftNotifications = false
                  )
                )
              case Left(error) =>
                logger.warn(s"failed to fetch notification summary for Agent with selected client; defaulting hasDraftNotifications=false: $error")
                Ok(
                  agentWithClientView(
                    clientRef = clientRef,
                    agentName = None,
                    clientName = selected.name,
                    clientVrn = selected.vrn,
                    hasDraftNotifications = false
                  )
                )
            }

          case _ =>
            notificationSummaryService.getSummaryAndStoreDeregisteredStatus(answers, None).map {
              case Right((summary: NotificationSummary.AgentWithoutClient, _)) =>
                Ok(agentView(traderName = summary.agentName, hasDraftNotifications = summary.hasDraftNotifications))
              case Right(_) =>
                Ok(agentView(traderName = None, hasDraftNotifications = false))
              case Left(error) =>
                logger.warn(s"failed to fetch notification summary; defaulting hasDraftNotifications=false: $error")
                Ok(agentView(traderName = None, hasDraftNotifications = false))
            }
        }
    }
}

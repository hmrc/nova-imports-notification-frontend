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

package connectors

import com.google.inject.Inject
import config.FrontendAppConfig
import models.responses.{ClientListRefresh, CreateDraftResponse, CreateUploadTrackingResponse, DeleteFileUploadResponse, GetFileUploadSummaryResponse, UploadResultResponse, ValidateVinsResponse}
import models.{ClientList, ClientListQuery, ClientListStatus, DraftId, DraftNotification, DraftNotifications, EuMemberStates, NotificationSummary, TraderInformation}
import play.api.libs.json.{JsObject, JsSuccess, Json}
import play.api.libs.ws.writeableOf_JsValue
import uk.gov.hmrc.http.HttpReads.Implicits.*
import uk.gov.hmrc.http.client.HttpClientV2
import uk.gov.hmrc.http.{HeaderCarrier, HttpResponse, StringContextOps}

import scala.concurrent.{ExecutionContext, Future}

sealed trait CreateDraftError
object CreateDraftError {
  case object ClientNotFound extends CreateDraftError
  final case class UpstreamError(status: Int, message: String) extends CreateDraftError
}

sealed trait GetNotificationSummaryError
object GetNotificationSummaryError {
  case object ClientNotFound extends GetNotificationSummaryError
  final case class UpstreamError(status: Int, message: String) extends GetNotificationSummaryError
}

sealed trait UpdateSectionError
object UpdateSectionError {
  case object Forbidden extends UpdateSectionError
  case object NotFound extends UpdateSectionError
  final case class UpstreamError(status: Int, message: String) extends UpdateSectionError
}

sealed trait GetDraftNotificationError
object GetDraftNotificationError {
  case object Forbidden extends GetDraftNotificationError
  case object NotFound extends GetDraftNotificationError
  final case class UpstreamError(status: Int, message: String) extends GetDraftNotificationError
}
sealed trait DeleteDraftNotificationError
object DeleteDraftNotificationError {
  case object Forbidden extends DeleteDraftNotificationError
  case object NotFound extends DeleteDraftNotificationError
  final case class UpstreamError(status: Int, message: String) extends DeleteDraftNotificationError
}
sealed trait SubmitDraftNotificationError
object SubmitDraftNotificationError {
  case object BadRequest extends SubmitDraftNotificationError
  case object Forbidden extends SubmitDraftNotificationError
  case object NotFound extends SubmitDraftNotificationError
  case object Conflict extends SubmitDraftNotificationError
  final case class UpstreamError(status: Int, message: String) extends SubmitDraftNotificationError
}

sealed trait CreateUploadTrackingError
object CreateUploadTrackingError {
  case object Forbidden extends CreateUploadTrackingError
  case object NotFound extends CreateUploadTrackingError
  final case class UpstreamError(status: Int, message: String) extends CreateUploadTrackingError
}

sealed trait GetUploadResultError
object GetUploadResultError {
  case object Forbidden extends GetUploadResultError
  case object NotFound extends GetUploadResultError
  final case class UpstreamError(status: Int, message: String) extends GetUploadResultError
}

sealed trait GetFileUploadSummaryError
object GetFileUploadSummaryError {
  case object Forbidden extends GetFileUploadSummaryError
  case object NotFound extends GetFileUploadSummaryError
  final case class UpstreamError(status: Int, message: String) extends GetFileUploadSummaryError
}

sealed trait DeleteFileUploadError
object DeleteFileUploadError {
  case object Forbidden extends DeleteFileUploadError
  case object NotFound extends DeleteFileUploadError
  final case class UpstreamError(status: Int, message: String) extends DeleteFileUploadError
}

sealed trait CreateVinUploadTrackingError
object CreateVinUploadTrackingError {
  case object Forbidden extends CreateVinUploadTrackingError
  case object NotFound extends CreateVinUploadTrackingError
  final case class UpstreamError(status: Int, message: String) extends CreateVinUploadTrackingError
}

sealed trait DeleteVinUploadError
object DeleteVinUploadError {
  case object Forbidden extends DeleteVinUploadError
  case object NotFound extends DeleteVinUploadError
  final case class UpstreamError(status: Int, message: String) extends DeleteVinUploadError
}

sealed trait ValidateVinsError
object ValidateVinsError {
  case object Forbidden extends ValidateVinsError
  case object NotFound extends ValidateVinsError
  final case class UpstreamError(status: Int, message: String) extends ValidateVinsError
}

sealed trait GetTraderInformationError
object GetTraderInformationError {
  case object NotFound extends GetTraderInformationError
  final case class UpstreamError(status: Int, message: String) extends GetTraderInformationError
}

sealed trait GetEuMemberStatesError
object GetEuMemberStatesError {
  case object Forbidden extends GetEuMemberStatesError
  case object NotFound extends GetEuMemberStatesError
  final case class UpstreamError(status: Int, message: String) extends GetEuMemberStatesError
}

sealed trait GetClientListStatusError
object GetClientListStatusError {
  final case class UpstreamError(status: Int, message: String) extends GetClientListStatusError
}

sealed trait RefreshClientListError
object RefreshClientListError {
  final case class UpstreamError(status: Int, message: String) extends RefreshClientListError
}

sealed trait GetClientListError
object GetClientListError {
  final case class UpstreamError(status: Int, message: String) extends GetClientListError
}

sealed trait RemoveClientError
object RemoveClientError {
  final case class UpstreamError(status: Int, message: String) extends RemoveClientError
}

sealed trait GetDraftNotificationsError
object GetDraftNotificationsError {
  final case class UpstreamError(status: Int, message: String) extends GetDraftNotificationsError
}

trait NovaImportsBackendConnector {

  def createDraft(clientVrn: Option[String])(implicit hc: HeaderCarrier): Future[Either[CreateDraftError, CreateDraftResponse]]

  def getNotificationSummary(clientVrn: Option[String] = None)(implicit
    hc: HeaderCarrier
  ): Future[Either[GetNotificationSummaryError, NotificationSummary]]

  def updateDraftSection(draftId: DraftId, sectionId: String, body: JsObject)(implicit hc: HeaderCarrier): Future[Either[UpdateSectionError, Long]]

  def replaceVehicleSections(draftId: DraftId, sections: Map[String, JsObject], versionId: Long)(implicit
    hc: HeaderCarrier
  ): Future[Either[UpdateSectionError, Long]]

  def deleteDraftSections(draftId: DraftId, sectionIds: Seq[String], versionId: Long)(implicit
    hc: HeaderCarrier
  ): Future[Either[UpdateSectionError, Long]]

  def getDraftNotification(draftId: DraftId)(implicit hc: HeaderCarrier): Future[Either[GetDraftNotificationError, DraftNotification]]

  def deleteDraftNotification(draftId: DraftId, clientVrn: Option[String])(implicit
    hc: HeaderCarrier
  ): Future[Either[DeleteDraftNotificationError, Boolean]]

  def submitDraftNotification(draftId: DraftId, languageCode: String, clientVrn: Option[String])(implicit
    hc: HeaderCarrier
  ): Future[Either[SubmitDraftNotificationError, Boolean]]

  def getTraderInformation()(implicit hc: HeaderCarrier): Future[Either[GetTraderInformationError, TraderInformation]]

  def getClientTraderInformation(clientVrn: String)(implicit hc: HeaderCarrier): Future[Either[GetTraderInformationError, TraderInformation]]

  def getEuMemberStates()(implicit hc: HeaderCarrier): Future[Either[GetEuMemberStatesError, EuMemberStates]]

  def createUploadTracking(draftId: DraftId, isAmendment: Option[Boolean], successRedirect: String, errorRedirect: String)(implicit
    hc: HeaderCarrier
  ): Future[Either[CreateUploadTrackingError, CreateUploadTrackingResponse]]

  def getUploadResult(draftId: DraftId)(implicit hc: HeaderCarrier): Future[Either[GetUploadResultError, UploadResultResponse]]

  def getFileUploadSummary(draftId: DraftId)(implicit
    hc: HeaderCarrier
  ): Future[Either[GetFileUploadSummaryError, GetFileUploadSummaryResponse]]

  def deleteFileUpload(draftId: DraftId)(implicit hc: HeaderCarrier): Future[Either[DeleteFileUploadError, DeleteFileUploadResponse]]

  def createVinUploadTracking(draftId: DraftId, isAmendment: Option[Boolean], successRedirect: String, errorRedirect: String)(implicit
    hc: HeaderCarrier
  ): Future[Either[CreateVinUploadTrackingError, CreateUploadTrackingResponse]]

  def deleteVinUpload(draftId: DraftId)(implicit hc: HeaderCarrier): Future[Either[DeleteVinUploadError, DeleteFileUploadResponse]]

  def validateVins(draftId: DraftId, rawVinInput: String, expectedCount: Int)(implicit
    hc: HeaderCarrier
  ): Future[Either[ValidateVinsError, ValidateVinsResponse]]

  def getClientListStatus()(implicit hc: HeaderCarrier): Future[Either[GetClientListStatusError, ClientListStatus]]

  def refreshClientList()(implicit hc: HeaderCarrier): Future[Either[RefreshClientListError, ClientListRefresh]]

  def getClientList(query: ClientListQuery)(implicit hc: HeaderCarrier): Future[Either[GetClientListError, ClientList]]

  def removeClient(clientVrn: String)(implicit hc: HeaderCarrier): Future[Either[RemoveClientError, Unit]]

  def getDraftNotifications(clientVrn: Option[String], page: Int, pageSize: Int)(implicit
    hc: HeaderCarrier
  ): Future[Either[GetDraftNotificationsError, DraftNotifications]]
}

class NovaImportsBackendConnectorImpl @Inject() (
  httpClient: HttpClientV2,
  appConfig: FrontendAppConfig
)(implicit ec: ExecutionContext)
    extends NovaImportsBackendConnector {

  private def serviceUrl(path: String): String =
    s"${appConfig.novaImportsBackendBaseUrl}/nova-imports$path"

  override def createDraft(clientVrn: Option[String])(implicit hc: HeaderCarrier): Future[Either[CreateDraftError, CreateDraftResponse]] = {
    import CreateDraftError.*

    val request  = httpClient.post(url"${serviceUrl("/draft-notifications")}")
    val withBody = clientVrn match {
      case Some(vrn) => request.withBody(Json.obj("clientVrn" -> vrn))
      case None      => request
    }

    withBody.execute[HttpResponse].map { response =>
      response.status match {
        case 201 =>
          Json.parse(response.body).validate[CreateDraftResponse] match {
            case JsSuccess(resp, _) => Right(resp)
            case err                => Left(UpstreamError(201, s"Malformed create draft response: $err"))
          }
        case 403 => Left(ClientNotFound)
        case s   => Left(UpstreamError(s, response.body))
      }
    }
  }

  override def getNotificationSummary(
    clientVrn: Option[String]
  )(implicit hc: HeaderCarrier): Future[Either[GetNotificationSummaryError, NotificationSummary]] = {
    import GetNotificationSummaryError.*

    val request  = httpClient.get(url"${serviceUrl("/notification-summary")}")
    val withBody = clientVrn match {
      case Some(vrn) => request.withBody(Json.obj("clientVrn" -> vrn))
      case None      => request
    }

    withBody
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[NotificationSummary]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed notification summary: $err")))
          case 403 => Left(ClientNotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def updateDraftSection(draftId: DraftId, sectionId: String, body: JsObject)(implicit
    hc: HeaderCarrier
  ): Future[Either[UpdateSectionError, Long]] = {
    import UpdateSectionError.*

    httpClient
      .put(url"${serviceUrl(s"/draft-notifications/${draftId.value}/sections")}/$sectionId")
      .withBody(body)
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 => Right((response.json \ "versionId").as[Long])
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def replaceVehicleSections(draftId: DraftId, sections: Map[String, JsObject], versionId: Long)(implicit
    hc: HeaderCarrier
  ): Future[Either[UpdateSectionError, Long]] = {
    import UpdateSectionError.*

    httpClient
      .put(url"${serviceUrl(s"/draft-notifications/${draftId.value}/vehicle-sections")}")
      .withBody(Json.obj("versionId" -> versionId, "sections" -> sections))
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 => Right((response.json \ "versionId").as[Long])
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def deleteDraftSections(draftId: DraftId, sectionIds: Seq[String], versionId: Long)(implicit
    hc: HeaderCarrier
  ): Future[Either[UpdateSectionError, Long]] = {
    import UpdateSectionError.*

    httpClient
      .delete(url"${serviceUrl(s"/draft-notifications/${draftId.value}/sections")}")
      .withBody(Json.obj("versionId" -> versionId, "sectionIds" -> sectionIds))
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 => Right((response.json \ "versionId").as[Long])
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def getTraderInformation()(implicit hc: HeaderCarrier): Future[Either[GetTraderInformationError, TraderInformation]] = {
    import GetTraderInformationError.*

    httpClient
      .get(url"${serviceUrl("/trader-information")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[TraderInformation]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed trader information: $err")))
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def getClientTraderInformation(clientVrn: String)(implicit
    hc: HeaderCarrier
  ): Future[Either[GetTraderInformationError, TraderInformation]] = {
    import GetTraderInformationError.*

    httpClient
      .get(url"${serviceUrl("/client-trader-information")}")
      .withBody(Json.obj("clientVrn" -> clientVrn))
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[TraderInformation]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed client trader information: $err")))
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def getDraftNotification(draftId: DraftId)(implicit
    hc: HeaderCarrier
  ): Future[Either[GetDraftNotificationError, DraftNotification]] = {
    import GetDraftNotificationError.*

    httpClient
      .get(url"${serviceUrl(s"/draft-notifications/${draftId.value}")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[DraftNotification]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed draft notification: $err")))
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def deleteDraftNotification(draftId: DraftId, clientVrn: Option[String])(implicit
    hc: HeaderCarrier
  ): Future[Either[DeleteDraftNotificationError, Boolean]] = {
    import DeleteDraftNotificationError.*

    val maybeClientVrn: String = clientVrn.map(vrn => s"?clientVrn=$vrn").getOrElse("")

    httpClient
      .delete(url"${serviceUrl(s"/draft-notifications/${draftId.value}$maybeClientVrn")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 204 =>
            Right(true)
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def submitDraftNotification(draftId: DraftId, languageCode: String, clientVrn: Option[String])(implicit
    hc: HeaderCarrier
  ): Future[Either[SubmitDraftNotificationError, Boolean]] = {
    import SubmitDraftNotificationError.*

    val maybeClientVrn: String = clientVrn.map(vrn => s"?clientVrn=$vrn").getOrElse("")

    httpClient
      .post(url"${serviceUrl(s"/draft-notifications/${draftId.value}/submit$maybeClientVrn")}")
      .withBody(Json.obj("language" -> languageCode))
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            Right(true)
          case 400 => Left(BadRequest)
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case 409 => Left(Conflict)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def getEuMemberStates()(implicit hc: HeaderCarrier): Future[Either[GetEuMemberStatesError, EuMemberStates]] = {
    import GetEuMemberStatesError.*

    httpClient
      .get(url"${serviceUrl(s"/eu-member-states")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[EuMemberStates]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed EU member states response: $err")))
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def createUploadTracking(draftId: DraftId, isAmendment: Option[Boolean], successRedirect: String, errorRedirect: String)(implicit
    hc: HeaderCarrier
  ): Future[Either[CreateUploadTrackingError, CreateUploadTrackingResponse]] = {
    val encodedSuccessRedirect = java.net.URLEncoder.encode(successRedirect, "UTF-8")
    val encodedErrorRedirect   = java.net.URLEncoder.encode(errorRedirect, "UTF-8")

    httpClient
      .post(
        url"${serviceUrl(
            s"/draft-notifications/${draftId.value}/create-upload-tracking?isAmendment=${isAmendment.getOrElse(false)}&successRedirect=$encodedSuccessRedirect&errorRedirect=$encodedErrorRedirect"
          )}"
      )
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 201 =>
            response.json
              .validate[CreateUploadTrackingResponse]
              .map(Right(_))
              .recoverTotal(err => Left(CreateUploadTrackingError.UpstreamError(201, s"Malformed create upload tracking response: $err")))
          case 403 => Left(CreateUploadTrackingError.Forbidden)
          case 404 => Left(CreateUploadTrackingError.NotFound)
          case s   => Left(CreateUploadTrackingError.UpstreamError(s, response.body))
        }
      }
  }

  override def getUploadResult(draftId: DraftId)(implicit hc: HeaderCarrier): Future[Either[GetUploadResultError, UploadResultResponse]] = {
    import GetUploadResultError.*

    httpClient
      .get(url"${serviceUrl(s"/draft-notifications/${draftId.value}/upload-result")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[UploadResultResponse]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed upload result response: $err")))
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def getFileUploadSummary(
    draftId: DraftId
  )(implicit hc: HeaderCarrier): Future[Either[GetFileUploadSummaryError, GetFileUploadSummaryResponse]] = {
    import GetFileUploadSummaryError.*

    httpClient
      .get(url"${serviceUrl(s"/draft-notifications/${draftId.value}/upload-results")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[GetFileUploadSummaryResponse]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed upload summary response: $err")))
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def deleteFileUpload(draftId: DraftId)(implicit hc: HeaderCarrier): Future[Either[DeleteFileUploadError, DeleteFileUploadResponse]] = {
    import DeleteFileUploadError.*

    httpClient
      .delete(url"${serviceUrl(s"/draft-notifications/${draftId.value}/upload-results")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[DeleteFileUploadResponse]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed delete file upload response: $err")))
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def createVinUploadTracking(draftId: DraftId, isAmendment: Option[Boolean], successRedirect: String, errorRedirect: String)(implicit
    hc: HeaderCarrier
  ): Future[Either[CreateVinUploadTrackingError, CreateUploadTrackingResponse]] = {
    val encodedSuccessRedirect = java.net.URLEncoder.encode(successRedirect, "UTF-8")
    val encodedErrorRedirect   = java.net.URLEncoder.encode(errorRedirect, "UTF-8")

    httpClient
      .post(
        url"${serviceUrl(
            s"/draft-notifications/${draftId.value}/vin-upload-tracking?isAmendment=${isAmendment.getOrElse(false)}&successRedirect=$encodedSuccessRedirect&errorRedirect=$encodedErrorRedirect"
          )}"
      )
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 201 =>
            response.json
              .validate[CreateUploadTrackingResponse]
              .map(Right(_))
              .recoverTotal(err => Left(CreateVinUploadTrackingError.UpstreamError(201, s"Malformed create VIN upload tracking response: $err")))
          case 403 => Left(CreateVinUploadTrackingError.Forbidden)
          case 404 => Left(CreateVinUploadTrackingError.NotFound)
          case s   => Left(CreateVinUploadTrackingError.UpstreamError(s, response.body))
        }
      }
  }

  override def deleteVinUpload(draftId: DraftId)(implicit hc: HeaderCarrier): Future[Either[DeleteVinUploadError, DeleteFileUploadResponse]] = {
    import DeleteVinUploadError.*

    httpClient
      .delete(url"${serviceUrl(s"/draft-notifications/${draftId.value}/vin-upload-results")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[DeleteFileUploadResponse]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed delete VIN upload response: $err")))
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def validateVins(draftId: DraftId, rawVinInput: String, expectedCount: Int)(implicit
    hc: HeaderCarrier
  ): Future[Either[ValidateVinsError, ValidateVinsResponse]] = {
    import ValidateVinsError.*

    httpClient
      .post(url"${serviceUrl(s"/draft-notifications/${draftId.value}/validate-vins")}")
      .withBody(Json.obj("rawVinInput" -> rawVinInput, "expectedCount" -> expectedCount))
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[ValidateVinsResponse]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed validate VINs response: $err")))
          case 403 => Left(Forbidden)
          case 404 => Left(NotFound)
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def getClientListStatus()(implicit hc: HeaderCarrier): Future[Either[GetClientListStatusError, ClientListStatus]] = {
    import GetClientListStatusError.*

    httpClient
      .get(url"${serviceUrl("/client-list-status")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            (response.json \ "status")
              .validate[ClientListStatus]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed client list status: $err")))
          case s => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def refreshClientList()(implicit hc: HeaderCarrier): Future[Either[RefreshClientListError, ClientListRefresh]] = {
    import RefreshClientListError.*

    httpClient
      .post(url"${serviceUrl("/client/refresh")}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[ClientListRefresh]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed client list refresh response: $err")))
          case s => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def getClientList(query: ClientListQuery)(implicit hc: HeaderCarrier): Future[Either[GetClientListError, ClientList]] = {
    import GetClientListError.*

    httpClient
      .get(url"${serviceUrl("/clients")}?vrn=${query.vrn}&name=${query.name}&start=${query.start}&count=${query.count}")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[ClientList]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed client list: $err")))
          case s => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def removeClient(clientVrn: String)(implicit hc: HeaderCarrier): Future[Either[RemoveClientError, Unit]] = {
    import RemoveClientError.*

    httpClient
      .delete(url"${serviceUrl("/clients")}/$clientVrn")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 202 => Right(())
          case s   => Left(UpstreamError(s, response.body))
        }
      }
  }

  override def getDraftNotifications(clientVrn: Option[String], page: Int, pageSize: Int)(implicit
    hc: HeaderCarrier
  ): Future[Either[GetDraftNotificationsError, DraftNotifications]] = {
    import GetDraftNotificationsError.*

    httpClient
      .get(url"${serviceUrl("/draft-notifications")}?clientVrn=$clientVrn&page=$page&pageSize=$pageSize")
      .execute[HttpResponse]
      .map { response =>
        response.status match {
          case 200 =>
            response.json
              .validate[DraftNotifications]
              .map(Right(_))
              .recoverTotal(err => Left(UpstreamError(200, s"Malformed draft notifications: $err")))
          case s => Left(UpstreamError(s, response.body))
        }
      }
  }
}

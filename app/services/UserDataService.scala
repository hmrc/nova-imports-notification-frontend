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

package services

import com.google.inject.{ImplementedBy, Inject, Singleton}
import connectors.{GetDraftNotificationError, NovaImportsBackendConnector}
import models.*
import models.DraftNotification.SectionId
import models.draftsections.*
import pages.sections.introduction.*
import pages.sections.initialquestions.*
import pages.sections.notifieraddress.*
import play.api.libs.json.*
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier
import services.UserDataService.*
import pages.{AgentSelectedClientPage, DraftVersionIdPage, NotifierDetailsSavedPage, VehiclesSectionStatusPage}
import pages.sections.notifierdetails.{BusinessNamePage, EmailAddressPage, NameDetailsPage, PhoneNumberPage}
import pages.sections.purchaserdetails.{PurchaserBusinessNamePage, PurchaserNamePage}
import pages.sections.purchaseraddress.{IsPurchaserAddressInTheUkPage, PurchaserAddressPage}
import pages.sections.supplieraddress.SupplierAddressPage
import pages.sections.vehicledetails.{CommodityCodePage, CouldNotClaimVatPage, DateOfArrivalPage, LeftOrRightHandDrivePage, MileagePage, NotificationReferencePage, NumberOfVehiclesPage, PaymentCurrencyPage, TotalAmountPaidPage, TotalValueOfOptionsPage, VatMarginSchemePage, VehicleIdentificationNumberPage, VehicleRegistrationNumberKnownPage, VehicleRegistrationNumberPage}
import pages.sections.supplierdetails.{IsSupplierVatRegisteredPage, SupplierBusinessNamePage, SupplierBusinessOrIndividualPage, SupplierNamePage, SupplierVatRegistrationNumberPage, UseClientDetailsAsSupplierPage, UsePersonalDetailsAsSupplierPage, UsePurchaserDetailsAsSupplierPage}

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Try

@ImplementedBy(classOf[UserDataServiceImpl])
trait UserDataService {

  def retrieveAndStoreDraftNotification(draftId: DraftId, userAnswers: UserAnswers, userContext: UserContext)(implicit
    hc: HeaderCarrier
  ): Future[Either[GetDraftNotificationError, UserAnswers]]

  // Same as retrieveAndStoreDraftNotification, for a caller that has already fetched the draft (continue saved notification)
  def storeDraftNotification(draft: DraftNotification, userAnswers: UserAnswers, userContext: UserContext)(implicit
    hc: HeaderCarrier
  ): Future[UserAnswers]

  def determineAndUpdateStatus(userAnswers: UserAnswers, userContext: UserContext): Map[String, SectionStatus]
}

@Singleton
class UserDataServiceImpl @Inject() (
  repository: SessionRepository,
  backendConnector: NovaImportsBackendConnector
)(implicit ec: ExecutionContext)
    extends UserDataService {

  def retrieveAndStoreDraftNotification(draftId: DraftId, userAnswers: UserAnswers, userContext: UserContext)(implicit
    hc: HeaderCarrier
  ): Future[Either[GetDraftNotificationError, UserAnswers]] =
    backendConnector.getDraftNotification(draftId).flatMap {
      case Left(e)      => Future.successful(Left(e))
      case Right(draft) => storeDraftNotification(draft, userAnswers, userContext).map(Right(_))
    }

  def storeDraftNotification(draft: DraftNotification, userAnswers: UserAnswers, userContext: UserContext)(implicit
    hc: HeaderCarrier
  ): Future[UserAnswers] =
    // TODO: update NumberOfVehiclesPage from the SupplierVehicleMultipleVins/ImportVehicleMultipleVins
    for {
      u0 <- storeIntroductionPages(draft, userAnswers, repository)
      u1 <- storeInitialQuestionsPages(draft, u0, repository, userContext)
      u2 <- storeNotifierDetailsPages(draft, u1, repository)
      u3 <- storeNotifierAddressPages(draft, u2, repository)
      u4 <- storePurchaserDetailsPages(draft, u3, repository)
      u5 <- storePurchaserAddressPages(draft, u4, repository)
      u6 <- storeSupplierSelfSupplyPages(draft, u5, repository, userContext)
      u7 <- storeSupplierDetailsPages(draft, u6, repository)
      u8 <- u7.get(BusinessOrPrivatePage)
              .fold(Future.successful(u7))(businessOrPrivate => repository.setPage(u7, BusinessOrPrivatePage, businessOrPrivate))
      u9  <- storeVehiclesSectionStatusPage(draft, u8, repository)
      u10 <- repository.setPage(u9, NotifierDetailsSavedPage, draft.sections.get(SectionId.NotifierDetails).flatMap(_.data).isDefined)
      u11 <- storeVehicleAdditionalInformationPages(draft, u10, repository)
      u12 <- storeDraftVersionId(draft, u11, repository)
    } yield u12

  def determineAndUpdateStatus(userAnswers: UserAnswers, userContext: UserContext): Map[String, SectionStatus] =
    userContext.userType match {
      case NovaUserType.VatRegisteredOrganisation                                   => orgWithEnrolments(userAnswers)
      case NovaUserType.Agent if userAnswers.get(AgentSelectedClientPage).isDefined => agentWithSelectedClient(userAnswers, userContext)
      case NovaUserType.Agent if userContext.agentHasVatAgentEnrolment              => agentWithoutClient(userAnswers)
      case NovaUserType.Agent                                                       => nonVatAgentWithoutClient(userAnswers)
      case _                                                                        => privateIndividual(userAnswers)
    }
}

object UserDataService {

  def storeDraftVersionId(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] =
    draft.versionId.fold(Future.successful(answers))(sessionRepository.setPage(answers, DraftVersionIdPage, _))

  def storeIntroductionPages(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] =
    draft.sections
      .get(SectionId.Introduction)
      .flatMap(_.data)
      .flatMap(_.asOpt[Introduction]) match {
      case None        => Future.successful(answers)
      case Some(intro) =>
        for {
          a1 <- sessionRepository.setPage(answers, IntroductionAcknowledgePage, intro.acknowledged)
          a2 <- sessionRepository.setPage(a1, AmendSubmittedNotificationPage, intro.amendSubmittedNotification)
          a3 <- sessionRepository.setPage(a2, AgentActingOnBehalfOfClientPage, intro.agentActingOnBehalfOfClient)
          a4 <- sessionRepository.setPage(a3, NotDeregisteredPage, intro.notDeregistered)
        } yield a4
    }

  def storeInitialQuestionsPages(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository, userContext: UserContext)(
    implicit ec: ExecutionContext
  ): Future[UserAnswers] =
    draft.sections
      .get(SectionId.InitialQuestions)
      .flatMap(_.data)
      .flatMap(_.asOpt[InitialQuestions]) match {
      case None     => Future.successful(answers)
      case Some(iq) =>
        for {
          a1 <- sessionRepository.setPage(answers, VehicleFromEuPage, iq.bringingVehicleNI)
          a2 <- iq.areYouBusinessPrivate.fold(Future.successful(a1))(v => sessionRepository.setPage(a1, BusinessOrPrivatePage, v))
          a3 <- iq.notifyingAsPurchaser.fold(Future.successful(a2))(v => sessionRepository.setPage(a2, NotifyingAsPurchaserPage, v))
          a4 <- iq.purchaserBusinessPrivate.fold(Future.successful(a3))(v => sessionRepository.setPage(a3, PurchaserBusinessOrIndividualPage, v))
          a5 <- {
            if userContext.agentHasVatAgentEnrolment then
              iq.bringingVehicleBusiness.fold(Future.successful(a4))(v => sessionRepository.setPage(a4, AgentClientVehicleBusinessUsePage, v))
            else if userContext.isVatRegisteredOrganisation then
              iq.bringingVehicleBusiness.fold(Future.successful(a4))(v => sessionRepository.setPage(a4, VehicleBusinessUsePage, v))
            else Future.successful(a4)
          }
        } yield a5
    }

  def storeNotifierDetailsPages(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] =
    draft.sections.get(SectionId.NotifierDetails).flatMap(_.data) match {
      case None       => Future.successful(answers)
      case Some(data) =>
        data.asOpt[NotifierDetailsIndividual] match {
          case Some(nd) =>
            for {
              a1 <- sessionRepository.setPage(answers, NameDetailsPage, NameDetails(nd.title, nd.firstName, nd.lastName))
              a2 <- sessionRepository.setPage(a1, EmailAddressPage, nd.emailAddress)
              a3 <- sessionRepository.setPage(a2, PhoneNumberPage, ContactNumbers(nd.telephoneNumber, nd.mobileTelephone))
            } yield a3
          case None =>
            data.asOpt[NotifierDetailsOrganisation] match {
              case Some(nd) =>
                for {
                  a1 <- sessionRepository.setPage(answers, EmailAddressPage, nd.emailAddress)
                  a2 <- sessionRepository.setPage(a1, PhoneNumberPage, ContactNumbers(nd.telephoneNumber, nd.mobileTelephone))
                  a3 <- nd.businessName.fold(Future.successful(a2))(sessionRepository.setPage(a2, BusinessNamePage, _))
                } yield a3
              case None =>
                Future.successful(answers)
            }
        }
    }

  def storeNotifierAddressPages(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] =
    draft.sections.get(SectionId.NotifierAddress).flatMap(_.data).flatMap(_.asOpt[NotifierAddress]) match {
      case Some(a) =>
        val address = Address(
          lines = Seq(Option(a.line1), Option(a.line2), a.line3, a.line4).flatten,
          postcode = a.postCode,
          country = a.country
        )
        sessionRepository.setPage(answers, AddressPage, address)
      case None => Future.successful(answers)
    }

  def storePurchaserDetailsPages(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] =
    draft.sections.get(SectionId.PurchaserDetails).flatMap(_.data) match {
      case None       => Future.successful(answers)
      case Some(data) =>
        data.asOpt[PurchaserDetailsIndividual] match {
          case Some(pd) =>
            sessionRepository.setPage(answers, PurchaserNamePage, NameDetails(pd.title, pd.firstName, pd.lastName))
          case None =>
            data.asOpt[PurchaserDetailsBusiness] match {
              case Some(pd) =>
                sessionRepository.setPage(answers, PurchaserBusinessNamePage, pd.businessName)
              case None =>
                Future.successful(answers)
            }
        }
    }

  def storePurchaserAddressPages(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] =
    draft.sections.get(SectionId.PurchaserAddress).flatMap(_.data).flatMap(_.asOpt[PurchaserAddress]) match {
      case Some(a) =>
        val address = Address(
          lines = Seq(Option(a.line1), Option(a.line2), a.line3, a.line4).flatten,
          postcode = a.postCode,
          country = a.country
        )
        sessionRepository.setPage(answers, PurchaserAddressPage, address)
      case None => Future.successful(answers)
    }

  private val SupplierSelfSupplySectionRe = raw"supplier/(\d+)/self-supply".r

  def storeSupplierSelfSupplyPages(
    draft: DraftNotification,
    answers: UserAnswers,
    sessionRepository: SessionRepository,
    userContext: UserContext
  )(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] = {
    val selfSupplyAnswers = draft.sections.toSeq.collect { case (SupplierSelfSupplySectionRe(supplierNumber), section) =>
      section.data.flatMap(data => (data \ "areYouSelfSupplying").asOpt[Boolean]).map(SupplierNumber(supplierNumber.toInt) -> _)
    }.flatten

    val notifyingAsSelf = answers.get(NotifyingAsPurchaserPage).contains(PurchaserOrOnBehalf.Purchaser)

    selfSupplyAnswers.foldLeft(Future.successful(answers)) { case (answersF, (supplierNumber, value)) =>
      answersF.flatMap { a =>
        if userContext.isAgentWithClient then sessionRepository.setPage(a, UseClientDetailsAsSupplierPage(supplierNumber), value)
        else if notifyingAsSelf then sessionRepository.setPage(a, UsePersonalDetailsAsSupplierPage(supplierNumber), value)
        else sessionRepository.setPage(a, UsePurchaserDetailsAsSupplierPage(supplierNumber), value)
      }
    }
  }

  private val SupplierDetailsSectionRe = raw"supplier/(\d+)/details".r

  def storeSupplierDetailsPages(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] = {
    val supplierDetails = draft.sections.toSeq.collect { case (SupplierDetailsSectionRe(supplierNumber), section) =>
      section.data.flatMap(_.asOpt[SupplierDetails]).map(SupplierNumber(supplierNumber.toInt) -> _)
    }.flatten

    supplierDetails.foldLeft(Future.successful(answers)) { case (answersF, (supplierNumber, d)) =>
      answersF.flatMap { a =>
        val address = Address(
          lines = Seq(Option(d.addressLine1), Option(d.addressLine2), d.addressLine3, d.addressLine4, d.addressLine5).flatten,
          postcode = Option(d.postcode).filter(_.nonEmpty),
          country = Country(d.country, d.countryName)
        )
        for {
          a1 <- sessionRepository.setPage(a, SupplierBusinessOrIndividualPage(supplierNumber), d.supplierBusinessIndividual)
          a2 <- sessionRepository.setPage(a1, SupplierAddressPage(supplierNumber), address)
          a3 <- sessionRepository.setPage(a2, IsSupplierVatRegisteredPage(supplierNumber), d.isSupplierVatReg)
          a4 <- d.supplierBusinessName.fold(Future.successful(a3))(sessionRepository.setPage(a3, SupplierBusinessNamePage(supplierNumber), _))
          a5 <- (d.supplierTitle, d.supplierFirstName, d.supplierLastName) match {
                  case (Some(title), Some(firstName), Some(lastName)) =>
                    sessionRepository.setPage(a4, SupplierNamePage(supplierNumber), NameDetails(title, firstName, lastName))
                  case _ => Future.successful(a4)
                }
          a6 <- (Option(d.euStateVatReg).filter(_.nonEmpty), Option(d.vatRegistrationNumber).filter(_.nonEmpty)) match {
                  case (Some(countryCode), Some(vatNumber)) =>
                    sessionRepository.setPage(a5, SupplierVatRegistrationNumberPage(supplierNumber), VatNumberDetails(countryCode, vatNumber))
                  case _ => Future.successful(a5)
                }
        } yield a6
      }
    }
  }

  private val VehicleAdditionalInformationRe = raw"(supplier|import)/(\d+)/vehicle/(\d+)/additional-information".r

  def storeVehicleAdditionalInformationPages(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] = {
    val sections = draft.sections.toSeq.collect { case (VehicleAdditionalInformationRe(journey, groupNumber, vehicleNumber), section) =>
      section.data.map((journey, groupNumber.toInt, VehicleNumber(vehicleNumber.toInt), _))
    }.flatten

    val updated = sections.foldLeft(answers) { case (a, (journey, groupNumber, vehicleNumber, data)) =>
      val belongsToGroup = journey match {
        case "supplier" => a.vehicleSupplierNumber(vehicleNumber).contains(SupplierNumber(groupNumber))
        case _          => a.vehicleImportNumber(vehicleNumber).contains(ImportNumber(groupNumber))
      }
      if (belongsToGroup) additionalInformationAnswers(a, vehicleNumber, data) else a
    }

    if (updated == answers) Future.successful(answers)
    else sessionRepository.set(updated).map(_ => updated)
  }

  private val FormPDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")

  private def parseFormPDate(value: String): Option[LocalDate] = Try(LocalDate.parse(value, FormPDateFormat)).toOption

  private def additionalInformationAnswers(answers: UserAnswers, vehicleNumber: VehicleNumber, data: JsObject): UserAnswers = {
    def text(key: String): Option[String] = (data \ key).asOpt[String].filter(_.nonEmpty)

    val oneVehicle = text("oneOrMultipleVehicls").contains("One")
    val mileage    = for {
      value <- text("mileage")
      unit  <- text("mileageUnits").flatMap(u => MileageUnit.values.find(_.jsonValue == u))
    } yield Mileage(unit, value)

    def boolean(key: String): Option[Boolean] = (data \ key).asOpt[Boolean]
    val registration                          = text("currentRegistrationNumber")

    def setIfDefined[A: Writes](a: UserAnswers, page: queries.Settable[A], value: Option[A]): UserAnswers =
      value.flatMap(v => a.set(page, v).toOption).getOrElse(a)

    Seq[UserAnswers => UserAnswers](
      setIfDefined(_, NumberOfVehiclesPage(vehicleNumber), Option.when(oneVehicle)(NumberOfVehicles(OneMultiVehicle.One, None))),
      setIfDefined(_, VehicleIdentificationNumberPage(vehicleNumber), text("vehicleIdNumber").filter(_ => oneVehicle)),
      setIfDefined(_, NotificationReferencePage(vehicleNumber), text("notificationReference")),
      setIfDefined(_, VehicleRegistrationNumberKnownPage(vehicleNumber), registration.map(_ => true)),
      setIfDefined(_, VehicleRegistrationNumberPage(vehicleNumber), registration),
      setIfDefined(_, DateOfArrivalPage(vehicleNumber), text("dateArrivedInUk").flatMap(parseFormPDate)),
      setIfDefined(_, CommodityCodePage(vehicleNumber), text("commodityCode")),
      setIfDefined(_, MileagePage(vehicleNumber), mileage),
      setIfDefined(
        _,
        LeftOrRightHandDrivePage(vehicleNumber),
        text("leftOrRightHand").flatMap(v => LeftOrRightHandDrive.values.find(_.jsonValue == v))
      ),
      setIfDefined(_, TotalValueOfOptionsPage(vehicleNumber), text("totalValueOfOptions")),
      setIfDefined(_, CouldNotClaimVatPage(vehicleNumber), boolean("businessUnableToReclaimVat")),
      setIfDefined(_, VatMarginSchemePage(vehicleNumber), boolean("vehicleSoldUnderMarginScheme")),
      setIfDefined(_, TotalAmountPaidPage(vehicleNumber), text("pricePaidForVehicleEntry")),
      setIfDefined(_, PaymentCurrencyPage(vehicleNumber), text("currencyUsed"))
    ).foldLeft(answers)((a, f) => f(a))
  }

  private val VehicleGroupRe             = raw"(?:supplier|import)/(\d+)/vehicle/(\d+)/(type|details|additional-information)".r
  private val requiredVehicleSubSections = Set("type", "details", "additional-information")

  def storeVehiclesSectionStatusPage(draft: DraftNotification, answers: UserAnswers, sessionRepository: SessionRepository)(implicit
    ec: ExecutionContext
  ): Future[UserAnswers] = {
    val matchedSubSectionsByGroup = draft.sections.keys
      .collect { case VehicleGroupRe(groupNumber, vehicleNumber, subSection) => (groupNumber, vehicleNumber) -> subSection }
      .toSeq
      .groupMap(_._1)(_._2)
      .view
      .mapValues(_.toSet)

    val status =
      if (matchedSubSectionsByGroup.isEmpty) SectionStatus.NotYetSaved
      else if (matchedSubSectionsByGroup.values.exists(requiredVehicleSubSections.subsetOf)) SectionStatus.Completed
      else SectionStatus.Incomplete

    sessionRepository.setPage(answers, VehiclesSectionStatusPage, status)
  }

  def orgWithEnrolments(answers: UserAnswers): Map[String, SectionStatus] = {
    /* Introduction */
    val acknowledged               = answers.get(IntroductionAcknowledgePage)
    val amendSubmittedNotification = answers.get(AmendSubmittedNotificationPage)

    /* Initial Questions */
    val vehicleFromEu      = answers.get(VehicleFromEuPage)
    val vehicleBusinessUse = answers.get(VehicleBusinessUsePage)

    /* Notifier Details */
    val nameDetails         = answers.get(NameDetailsPage)
    val phoneNumber         = answers.get(PhoneNumberPage)
    val nameDetailsRequired = if (vehicleBusinessUse.contains(false)) nameDetails.isDefined else true

    /* Notifier Address */
    val address = answers.get(AddressPage)

    val introStatus = (acknowledged, amendSubmittedNotification.isDefined) match {
      case (Some(true), true) => SectionStatus.Completed
      case (None, false)      => SectionStatus.NotYetSaved
      case _                  => SectionStatus.Incomplete
    }

    val initialQsStatus = (vehicleFromEu.isDefined, vehicleBusinessUse.isDefined) match {
      case (true, true)   => SectionStatus.Completed
      case (false, false) => SectionStatus.NotYetSaved
      case _              => SectionStatus.Incomplete
    }

    val notifierDetailsStatus = (nameDetailsRequired, phoneNumber.isDefined) match {
      case (true, true)   => SectionStatus.Completed
      case (false, false) => SectionStatus.NotYetSaved
      case _              => SectionStatus.Incomplete
    }

    val notifierAddressStatus =
      if address.isDefined then SectionStatus.Completed
      else SectionStatus.Incomplete

    Map(
      SectionId.Introduction     -> introStatus,
      SectionId.InitialQuestions -> initialQsStatus,
      SectionId.NotifierDetails  -> notifierDetailsStatus,
      SectionId.NotifierAddress  -> notifierAddressStatus,
      SectionId.Vehicles         -> answers.get(VehiclesSectionStatusPage).getOrElse(SectionStatus.NotYetSaved),
      SectionId.Declaration      -> SectionStatus.NotYetSaved
    )
  }

  def agentWithSelectedClient(answers: UserAnswers, userContext: UserContext): Map[String, SectionStatus] = {
    /* Introduction */
    val acknowledged               = answers.get(IntroductionAcknowledgePage)
    val amendSubmittedNotification = answers.get(AmendSubmittedNotificationPage)

    /* Initial Questions */
    val vehicleFromEu                 = answers.get(VehicleFromEuPage)
    val agentClientVehicleBusinessUse = answers.get(AgentClientVehicleBusinessUsePage)

    val introStatus = (acknowledged, amendSubmittedNotification.isDefined) match {
      case (Some(true), true) => SectionStatus.Completed
      case (None, false)      => SectionStatus.NotYetSaved
      case _                  => SectionStatus.Incomplete
    }

    val initialQsStatus = (vehicleFromEu.isDefined, agentClientVehicleBusinessUse.isDefined) match {
      case (true, true)   => SectionStatus.Completed
      case (false, false) => SectionStatus.NotYetSaved
      case _              => SectionStatus.Incomplete
    }

    /* Notifier Details */
    val nameDetails             = answers.get(NameDetailsPage)
    val phoneNumber             = answers.get(PhoneNumberPage)
    val emailAddress            = answers.get(EmailAddressPage)
    val expectsName             = !userContext.isAgentWithClientNoEnrolments && agentClientVehicleBusinessUse.contains(false)
    val notifierDetailsAllUnset = nameDetails.isEmpty && phoneNumber.isEmpty && emailAddress.isEmpty

    val notifierDetailsStatus =
      if answers
          .get(NotifierDetailsSavedPage)
          .contains(true) && phoneNumber.isDefined && emailAddress.isDefined && (nameDetails.isDefined == expectsName)
      then SectionStatus.Completed
      else if notifierDetailsAllUnset then SectionStatus.NotYetSaved
      else SectionStatus.Incomplete

    Map(
      SectionId.Introduction     -> introStatus,
      SectionId.InitialQuestions -> initialQsStatus,
      SectionId.NotifierDetails  -> notifierDetailsStatus,
      SectionId.NotifierAddress  -> SectionStatus.NotYetSaved,
      SectionId.Vehicles         -> answers.get(VehiclesSectionStatusPage).getOrElse(SectionStatus.NotYetSaved),
      SectionId.Declaration      -> SectionStatus.NotYetSaved
    )
  }

  def privateIndividual(answers: UserAnswers): Map[String, SectionStatus] = {
    /* Notifier Details */
    val nameDetails             = answers.get(NameDetailsPage)
    val phoneNumber             = answers.get(PhoneNumberPage)
    val emailAddress            = answers.get(EmailAddressPage)
    val businessName            = answers.get(BusinessNamePage)
    val expectsName             = answers.get(BusinessOrPrivatePage).contains(BusinessOrPrivateIndividual.PrivateIndividual)
    val expectsBusinessName     = answers.get(BusinessOrPrivatePage).contains(BusinessOrPrivateIndividual.Business)
    val notifierDetailsAllUnset = nameDetails.isEmpty && phoneNumber.isEmpty && emailAddress.isEmpty && businessName.isEmpty

    val notifierDetailsStatus =
      if phoneNumber.isDefined && emailAddress.isDefined && (nameDetails.isDefined == expectsName) && (businessName.isDefined == expectsBusinessName)
      then SectionStatus.Completed
      else if notifierDetailsAllUnset then SectionStatus.NotYetSaved
      else SectionStatus.Incomplete

    val notifierAddressStatus =
      if answers.get(AddressPage).isDefined then SectionStatus.Completed
      else SectionStatus.Incomplete

    Map(
      SectionId.Introduction     -> introStatus(answers),
      SectionId.InitialQuestions -> standardInitialQsStatus(answers),
      SectionId.NotifierDetails  -> notifierDetailsStatus,
      SectionId.NotifierAddress  -> notifierAddressStatus,
      SectionId.PurchaserDetails -> purchaserDetailsStatus(answers),
      SectionId.PurchaserAddress -> purchaserAddressStatus(answers),
      SectionId.Vehicles         -> answers.get(VehiclesSectionStatusPage).getOrElse(SectionStatus.NotYetSaved),
      SectionId.Declaration      -> SectionStatus.NotYetSaved
    )
  }

  def agentWithoutClient(answers: UserAnswers): Map[String, SectionStatus] = {
    val phoneNumber  = answers.get(PhoneNumberPage)
    val emailAddress = answers.get(EmailAddressPage)

    val notifierDetailsStatus = (phoneNumber.isDefined, emailAddress.isDefined) match {
      case (true, true)   => SectionStatus.Completed
      case (false, false) => SectionStatus.NotYetSaved
      case _              => SectionStatus.Incomplete
    }

    Map(
      SectionId.Introduction     -> introStatus(answers),
      SectionId.InitialQuestions -> standardInitialQsStatus(answers),
      SectionId.NotifierDetails  -> notifierDetailsStatus,
      SectionId.NotifierAddress  -> SectionStatus.NotYetSaved,
      SectionId.PurchaserDetails -> purchaserDetailsStatus(answers),
      SectionId.PurchaserAddress -> purchaserAddressStatus(answers),
      SectionId.Vehicles         -> answers.get(VehiclesSectionStatusPage).getOrElse(SectionStatus.NotYetSaved),
      SectionId.Declaration      -> SectionStatus.NotYetSaved
    )
  }

  def nonVatAgentWithoutClient(answers: UserAnswers): Map[String, SectionStatus] = {
    val nameDetails             = answers.get(NameDetailsPage)
    val phoneNumber             = answers.get(PhoneNumberPage)
    val emailAddress            = answers.get(EmailAddressPage)
    val expectsName             = answers.get(BusinessOrPrivatePage).contains(BusinessOrPrivateIndividual.PrivateIndividual)
    val notifierDetailsAllUnset = nameDetails.isEmpty && phoneNumber.isEmpty && emailAddress.isEmpty

    val notifierDetailsStatus =
      if phoneNumber.isDefined && emailAddress.isDefined && (nameDetails.isDefined == expectsName) then SectionStatus.Completed
      else if notifierDetailsAllUnset then SectionStatus.NotYetSaved
      else SectionStatus.Incomplete

    Map(
      SectionId.Introduction     -> introStatus(answers),
      SectionId.InitialQuestions -> standardInitialQsStatus(answers),
      SectionId.NotifierDetails  -> notifierDetailsStatus,
      SectionId.NotifierAddress  -> SectionStatus.NotYetSaved,
      SectionId.PurchaserDetails -> purchaserDetailsStatus(answers),
      SectionId.PurchaserAddress -> purchaserAddressStatus(answers),
      SectionId.Vehicles         -> answers.get(VehiclesSectionStatusPage).getOrElse(SectionStatus.NotYetSaved),
      SectionId.Declaration      -> SectionStatus.NotYetSaved
    )
  }

  private def introStatus(answers: UserAnswers): SectionStatus =
    (answers.get(IntroductionAcknowledgePage), answers.get(AmendSubmittedNotificationPage).isDefined) match {
      case (Some(true), true) => SectionStatus.Completed
      case (None, false)      => SectionStatus.NotYetSaved
      case _                  => SectionStatus.Incomplete
    }

  private def standardInitialQsStatus(answers: UserAnswers): SectionStatus =
    (
      answers.get(VehicleFromEuPage),
      answers.get(BusinessOrPrivatePage),
      answers.get(NotifyingAsPurchaserPage),
      answers.get(PurchaserBusinessOrIndividualPage).isDefined
    ) match {
      case (Some(true), Some(_), Some(PurchaserOrOnBehalf.Purchaser), _)              => SectionStatus.Completed
      case (Some(true), Some(_), Some(PurchaserOrOnBehalf.OnBehalfOfPurchaser), true) => SectionStatus.Completed
      case (None, None, None, false)                                                  => SectionStatus.NotYetSaved
      case _                                                                          => SectionStatus.Incomplete
    }

  private def purchaserDetailsStatus(answers: UserAnswers): SectionStatus =
    if answers.get(PurchaserNamePage).isDefined || answers.get(PurchaserBusinessNamePage).isDefined then SectionStatus.Completed
    else SectionStatus.NotYetSaved

  private def purchaserAddressStatus(answers: UserAnswers): SectionStatus =
    if answers.get(PurchaserAddressPage).isDefined then SectionStatus.Completed
    else if answers.get(IsPurchaserAddressInTheUkPage).isDefined then SectionStatus.Incomplete
    else SectionStatus.NotYetSaved

}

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

import base.SpecBase
import com.google.inject.name.Names
import connectors.{GetDraftNotificationError, GetFileUploadSummaryError, GetNotificationSummaryError, NovaImportsBackendConnector}
import controllers.actions.*
import models.NormalMode
import models.{Address, AgentSelectedClient, BusinessOrPrivateIndividual, ContactNumbers, Country, DraftId, DraftNotification, DraftNotificationSection, ImportNumber, NameDetails, NotificationSummary, NovaUserType, PurchaserBusinessOrIndividual, PurchaserOrOnBehalf, SectionStatus, SupplierNumber, UserAnswers, UserContext}
import models.responses.GetFileUploadSummaryResponse
import org.jsoup.Jsoup
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.{AgentSelectedClientPage, DraftIdPage, NotificationTaskListPage, SavedSectionsPage, VehiclesSectionStatusPage}
import pages.sections.initialquestions.{AgentClientVehicleBusinessUsePage, BusinessOrPrivatePage, NotifyingAsPurchaserPage, PurchaserBusinessOrIndividualPage, VehicleBusinessUsePage, VehicleFromEuPage}
import pages.sections.introduction.NotDeregisteredPage
import pages.sections.notifierdetails.{EmailAddressPage, NameDetailsPage, PhoneNumberPage}
import pages.sections.notifieraddress.AddressPage
import pages.sections.purchaseraddress.PurchaserAddressPage
import pages.sections.submission.CheckNotificationDetailsPage
import pages.sections.supplierdetails.SupplierEditModePage
import pages.sections.vehicledetails.ImportEditModePage
import play.api.Application
import play.api.inject.bind
import play.api.libs.json.{JsObject, Json}
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.AnyContentAsEmpty
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier

import scala.concurrent.Future

class NotificationTaskListControllerSpec extends SpecBase with MockitoSugar {

  private lazy val notificationTaskListRoute =
    routes.NotificationTaskListController.onPageLoad(testDraftId).url

  private val baseAnswers =
    emptyUserAnswers.set(DraftIdPage, testDraftId).success.value

  private val answersBusinessUse =
    baseAnswers.set(VehicleBusinessUsePage, true).success.value

  private val answersPrivateUse =
    baseAnswers.set(VehicleBusinessUsePage, false).success.value

  private val deregisteredOrgAnswers = baseAnswers
    .unsafeSet(NotDeregisteredPage, false)
    .unsafeSet(VehicleFromEuPage, true)

  private val individualAsPurchaserPrivate = baseAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

  private val individualAsPurchaserBusiness = baseAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

  private val individualOnBehalfPrivatePurchaser = baseAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
    .unsafeSet(PurchaserBusinessOrIndividualPage, PurchaserBusinessOrIndividual.NonVatRegisteredPrivateIndividual)

  private val individualOnBehalfBusinessPurchaser = baseAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
    .unsafeSet(PurchaserBusinessOrIndividualPage, PurchaserBusinessOrIndividual.NonVatRegisteredBusiness)

  private val agentAsPurchaser = baseAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

  private val agentAsPurchaserBusiness = baseAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
    .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

  private val agentWithSelectedClient = baseAnswers
    .unsafeSet(VehicleFromEuPage, true)
    .unsafeSet(AgentSelectedClientPage, AgentSelectedClient(vrn = "123456789", name = Some("Client Ltd")))

  private val agentWithClientBusinessUse = agentWithSelectedClient.unsafeSet(AgentClientVehicleBusinessUsePage, true)

  private val agentWithClientPrivateUse = agentWithSelectedClient.unsafeSet(AgentClientVehicleBusinessUsePage, false)

  private val agentWithClientSummary = NotificationSummary.AgentWithClient(
    agentName = Some("Sarah Philips"),
    clientTraderName = Some("BMD Logistics"),
    clientVrn = "123456789",
    clientHasDraftNotifications = false,
    clientIsDeregistered = false
  )

  private def yourDetailsLinkHref(body: String): String =
    Jsoup.parse(body).select("a:contains(Add your details)").attr("href")

  private def yourDetailsStatus(body: String): String =
    Jsoup.parse(body).select("#about-you-1-status").text

  private def vehiclesLinkHref(body: String): String =
    Jsoup.parse(body).select("a:contains(Add vehicle details)").attr("href")

  private def userContextFor(userType: NovaUserType, selectedClient: Option[AgentSelectedClient] = None): UserContext =
    UserContext(
      userType = userType,
      selectedClient = selectedClient,
      notDeregistered = true,
      isAgentWithClientNoEnrolments = false,
      agentHasVatAgentEnrolment = false,
      isForBusinessUse = false
    )

  private val vehiclesSection = Map(DraftNotification.SectionId.Vehicles -> SectionStatus.NotYetSaved)

  private def avd10Url = vehicledetails.routes.AddVehicleDetailsController.onPageLoad(testDraftId).url
  private def avd11Url = vehicledetails.routes.AddImportVehicleDetailsController.onPageLoad(testDraftId, NormalMode).url

  private val orgSummary = NotificationSummary.IndividualOrOrganisation(
    traderName = Some("Harbourview Limited"),
    vrn = Some("123456789"),
    hasDraftNotifications = true,
    isDeregistered = false
  )

  private val deregisteredOrgSummary = orgSummary.copy(isDeregistered = true)

  private val agentSummary = NotificationSummary.AgentWithoutClient(
    agentName = Some("ABC Consultancy"),
    hasDraftNotifications = false
  )

  private val emptySection: DraftNotificationSection =
    DraftNotificationSection(None)

  private val incompleteDraft = DraftNotification(
    draftId = testDraftId.value,
    createdDate = "2026-03-01",
    lastUpdatedDate = Some("2026-03-20"),
    sections = Map(
      "introduction"       -> emptySection,
      "initialQuestions"   -> emptySection,
      "notifierDetails"    -> emptySection,
      "notifierAddress"    -> emptySection,
      "supplierSelfSupply" -> emptySection,
      "vehicles"           -> emptySection,
      "declaration"        -> emptySection
    )
  )

  private def draftWithSavedNotifierDetails(data: JsObject): DraftNotification =
    incompleteDraft.copy(sections = incompleteDraft.sections + ("notifierDetails" -> DraftNotificationSection(Some(data))))

  private val savedContactDetails: JsObject =
    Json.obj("emailAddress" -> "agent@example.com", "telephoneNumber" -> "01234567890")

  private val savedContactDetailsWithName: JsObject =
    savedContactDetails ++ Json.obj("title" -> "Ms", "firstName" -> "Sarah", "lastName" -> "Philips")

  private def stubConnector(
    summary: Either[GetNotificationSummaryError, NotificationSummary] = Right(orgSummary),
    draft: Either[GetDraftNotificationError, DraftNotification] = Right(incompleteDraft),
    uploadSummary: Either[GetFileUploadSummaryError, GetFileUploadSummaryResponse] = Left(GetFileUploadSummaryError.NotFound)
  ): NovaImportsBackendConnector = {
    val m = mock[NovaImportsBackendConnector]

    when(m.getNotificationSummary(any[Option[String]])(any[HeaderCarrier]))
      .thenReturn(Future.successful(summary))

    when(m.getDraftNotification(any[DraftId])(any[HeaderCarrier]))
      .thenReturn(Future.successful(draft))

    when(m.getFileUploadSummary(any[DraftId])(any[HeaderCarrier]))
      .thenReturn(Future.successful(uploadSummary))

    m
  }

  private def stubSessionRepository(): SessionRepository = {
    val sessionRepo = mock[SessionRepository]
    when(sessionRepo.setPage(any(), any(), any())(any())).thenAnswer { (invocation: org.mockito.invocation.InvocationOnMock) =>
      val answers = invocation.getArgument[UserAnswers](0)
      val page    = invocation.getArgument[queries.Settable[Any]](1)
      val value   = invocation.getArgument[Any](2)
      val writes  = invocation.getArgument[play.api.libs.json.Writes[Any]](3)
      Future.successful(answers.set(page, value)(writes).get)
    }
    when(sessionRepo.set(any())).thenReturn(Future.successful(true))
    sessionRepo
  }

  private def applicationWith(
    identifierAction: Class[? <: IdentifierAction],
    userAnswers: Option[UserAnswers],
    connector: NovaImportsBackendConnector = stubConnector(),
    sessionRepo: SessionRepository = stubSessionRepository()
  ): Application =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRequiredAction].to[DataRequiredActionImpl],
        bind[IdentifierAction].to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("standard")).to(identifierAction),
        bind[IdentifierAction].qualifiedWith(Names.named("vatTrader")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("novaAgent")).to[FakeIdentifierAction],
        bind[IdentifierAction].qualifiedWith(Names.named("ogd")).to[FakeIdentifierAction],
        bind[DraftDataRetrieval].toInstance(new FakeDraftDataRetrieval(userAnswers)),
        bind[NovaImportsBackendConnector].toInstance(connector),
        bind[SessionRepository].toInstance(sessionRepo)
      )
      .build()

  "NotificationTaskListController" - {

    "onPageLoad" - {

      "must return OK and render the task list with the trader name and VRN caption from the summary" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Create a vehicle notification")
          body must include("Harbourview Limited")
          body must include("VAT registration number: GB123456789")
          body must include("About you")
          body must include("Add your details")
          body must include("About the vehicles")
          body must include("Add vehicle details")
          body must include("Declaration")
          body must include("Read declaration")
          body must include("Cannot start yet")
          body must include("Return to home")
          body must include("Delete notification")
        }
      }

      "must persist NotificationTaskListPage = true in the session" in {
        val sessionRepo = stubSessionRepository()
        val captor      = ArgumentCaptor.forClass(classOf[UserAnswers])

        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse), sessionRepo = sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          status(route(application, request).value) mustEqual OK

          verify(sessionRepo).set(captor.capture())
          captor.getValue.get(NotificationTaskListPage) mustBe Some(true)
        }
      }

      "must remove NS1.0 edit mode from the session when it is on" in {
        val sessionRepo = stubSessionRepository()
        val captor      = ArgumentCaptor.forClass(classOf[UserAnswers])

        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(
              answersBusinessUse
                .unsafeSet(CheckNotificationDetailsPage, true)
                .unsafeSet(SupplierEditModePage(SupplierNumber(1)), true)
                .unsafeSet(ImportEditModePage(ImportNumber(1)), true)
            ),
            sessionRepo = sessionRepo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, routes.NotificationTaskListController.onPageLoad(testDraftId, draftLoaded = true).url)

          status(route(application, request).value) mustEqual OK

          verify(sessionRepo).set(captor.capture())
          captor.getValue.get(CheckNotificationDetailsPage) mustBe None
          captor.getValue.get(SupplierEditModePage(SupplierNumber(1))) mustBe None
          captor.getValue.get(ImportEditModePage(ImportNumber(1))) mustBe None
        }
      }

      "must not call getDraftNotification when draftLoaded param is true" in {
        val connector                  = stubConnector()
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse), connector)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, routes.NotificationTaskListController.onPageLoad(testDraftId, draftLoaded = true).url)

          status(route(application, request).value) mustEqual OK
          verify(connector, never()).getDraftNotification(any[DraftId])(any[HeaderCarrier])
        }
      }

      "must save the deregistered status from the summary into the session" in {
        val sessionRepo                = stubSessionRepository()
        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(answersBusinessUse),
            stubConnector(summary = Right(deregisteredOrgSummary)),
            sessionRepo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          status(route(application, request).value) mustEqual OK
          verify(sessionRepo).setPage(any(), eqTo(NotDeregisteredPage), eqTo(false))(any())
        }
      }

      "must hide the 'Add your address' row when OQ1.0 was answered Yes" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must not include "Add your address"
        }
      }

      "must show the 'Add your address' row when OQ1.0 was answered No, linking to AYA1.0" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersPrivateUse))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Add your address")
          body must include(notifieraddress.routes.IsYourAddressInTheUkController.onPageLoad(testDraftId, NormalMode).url)
        }
      }

      "must link the 'Add your address' row to CYA3.0 once the address has been saved and is complete" in {
        val answersWithAddress = answersPrivateUse
          .unsafeSet(AddressPage, Address(Seq("12 High Street", "Reading"), Some("RE12 9GC"), Country("GB", "United Kingdom")))
          .unsafeSet(SavedSectionsPage, Set(DraftNotification.SectionId.NotifierAddress))

        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersWithAddress))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Add your address")
          body must include(notifieraddress.routes.YourAddressCheckYourAnswersController.onPageLoad(testDraftId).url)
        }
      }

      "must link the 'Add purchaser address' row to CYA5.0 once the purchaser's address has been saved and is complete" in {
        val answersWithAddress = individualOnBehalfPrivatePurchaser
          .unsafeSet(PurchaserAddressPage, Address(Seq("12 High Street", "Reading"), Some("RE12 9GC"), Country("GB", "United Kingdom")))
          .unsafeSet(SavedSectionsPage, Set(DraftNotification.SectionId.PurchaserAddress))

        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], Some(answersWithAddress))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Add purchaser address")
          body must include(purchaseraddress.routes.PurchaserAddressCheckYourAnswersController.onPageLoad(testDraftId).url)
        }
      }

      "must link 'Add your details' to AYD1.0 and 'Return to home' to the landing page" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(notifierdetails.routes.AboutYourDetailsController.onPageLoad(testDraftId).url)
          body must include(routes.LandingPageController.onPageLoadForDraft(testDraftId).url)
        }
      }

      "must render OK for a deregistered VAT-registered organisation that answered Yes to IQ1.0, linking 'Add your details' to AYD1.1" in {
        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(deregisteredOrgAnswers),
            stubConnector(summary = Right(deregisteredOrgSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          yourDetailsLinkHref(body) mustEqual notifierdetails.routes.AddYourNameController.onPageLoad(testDraftId, NormalMode).url
          vehiclesLinkHref(body) mustEqual avd10Url
        }
      }

      "must render OK for a deregistered VAT-registered organisation's import notification saved before deregistration, linking 'Add your details' to AYD1.0" in {
        val answers = answersPrivateUse
          .unsafeSet(NotDeregisteredPage, false)
          .unsafeSet(VehicleFromEuPage, false)

        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(answers),
            stubConnector(summary = Right(deregisteredOrgSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          yourDetailsLinkHref(body) mustEqual notifierdetails.routes.AboutYourDetailsController.onPageLoad(testDraftId).url
        }
      }

      "must link 'Delete notification' to DN2.0 page" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(notification.routes.DeleteCurrentNotificationController.onPageLoad(testDraftId).url)
        }
      }

      "must render a Completed tag for any section whose status is completed" in {
        val answersWithPhone = answersBusinessUse
          .unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))
          .unsafeSet(SavedSectionsPage, Set(DraftNotification.SectionId.NotifierDetails))

        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersWithPhone))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Completed")
        }
      }

      "must not link Read declaration when your details are answered but not saved yet" in {
        val answers = answersBusinessUse
          .unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))
          .unsafeSet(VehiclesSectionStatusPage, SectionStatus.Completed)

        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answers))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, routes.NotificationTaskListController.onPageLoad(testDraftId, draftLoaded = true).url)

          val result = route(application, request).value
          val page   = Jsoup.parse(contentAsString(result))

          status(result) mustEqual OK
          page.select("a:contains(Read declaration)").isEmpty mustBe true
          page.select("#about-you-1-status").text mustEqual "Incomplete"
        }
      }

      "must link Read declaration to NS1.0 when every section is completed" in {
        val answers = answersBusinessUse
          .unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))
          .unsafeSet(SavedSectionsPage, Set(DraftNotification.SectionId.NotifierDetails))
          .unsafeSet(VehiclesSectionStatusPage, SectionStatus.Completed)

        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answers))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, routes.NotificationTaskListController.onPageLoad(testDraftId, draftLoaded = true).url)

          val result = route(application, request).value

          status(result) mustEqual OK
          Jsoup.parse(contentAsString(result)).select("a:contains(Read declaration)").attr("href") mustEqual
            submission.routes.CheckNotificationDetailsController.onPageLoad(testDraftId).url
        }
      }

      "for a VAT-registered organisation that answered No to IQ1.0 links Add vehicle details to AVD1.1" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse.unsafeSet(VehicleFromEuPage, false)))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          vehiclesLinkHref(contentAsString(result)) mustEqual avd11Url
        }
      }

      "for a VAT-registered organisation that answered Yes to IQ1.0 links Add vehicle details to AVD1.0" in {
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse.unsafeSet(VehicleFromEuPage, true)))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          vehiclesLinkHref(contentAsString(result)) mustEqual avd10Url
        }
      }

      "for a PrivateIndividual links Add vehicle details to AVD1.0" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], Some(individualAsPurchaserPrivate))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          vehiclesLinkHref(contentAsString(result)) mustEqual avd10Url
        }
      }

      "for a VAT-registered organisation with an existing, not-yet-saved vehicle spreadsheet upload, links Add vehicle details to UVS2.0 instead of AVD1.0" in {
        val connector                  = stubConnector(uploadSummary = Right(GetFileUploadSummaryResponse("VALIDATED", None, Some("vehicles.xlsx"))))
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse.unsafeSet(VehicleFromEuPage, true)), connector)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          vehiclesLinkHref(contentAsString(result)) mustEqual vehicledetails.routes.VehicleSpreadsheetUploadController.onPageLoad(testDraftId).url
        }
      }

      "for a VAT-registered organisation with an existing upload, links Add vehicle details to UVS2.0 even on the import (AVD1.1) journey" in {
        val connector = stubConnector(uploadSummary = Right(GetFileUploadSummaryResponse("VALIDATION_FAILED", None, Some("vehicles.xlsx"))))
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(answersBusinessUse.unsafeSet(VehicleFromEuPage, false)), connector)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          vehiclesLinkHref(contentAsString(result)) mustEqual vehicledetails.routes.VehicleSpreadsheetUploadController.onPageLoad(testDraftId).url
        }
      }

      "must never check for an existing upload for a PrivateIndividual, who can never use the spreadsheet option" in {
        val connector                  = stubConnector()
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], Some(individualAsPurchaserPrivate), connector)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          status(route(application, request).value) mustEqual OK
          verify(connector, never).getFileUploadSummary(any[DraftId])(any[HeaderCarrier])
        }
      }

      "for a PrivateIndividual notifying as a private-individual purchaser must render OK with the trader name, the Add your address row, and no purchaser section, linking Add your details to the name page" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], Some(individualAsPurchaserPrivate))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Harbourview Limited")
          body must include("Add your address")
          body must not include "About the purchaser"
          body must include(notifierdetails.routes.AddYourNameController.onPageLoad(testDraftId, NormalMode).url)
        }
      }

      "for a NonVatOrganisation must render OK with the trader name and the Add your address row" in {
        given application: Application =
          applicationWith(classOf[FakeOrganisationIdentifierAction], Some(individualAsPurchaserPrivate))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("Harbourview Limited")
          body must include("Add your address")
        }
      }

      "for a business notifier links Add your details to the business name page" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], Some(individualAsPurchaserBusiness))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(notifierdetails.routes.BusinessNameController.onPageLoad(testDraftId, NormalMode).url)
        }
      }

      "for a PrivateIndividual notifying on behalf of a private-individual purchaser must show the purchaser section, linking Add purchaser details to the purchaser name page" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], Some(individualOnBehalfPrivatePurchaser))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("About the purchaser")
          body must include("Add purchaser details")
          body must include("Add purchaser address")
          body must include(purchaserdetails.routes.PurchaserNameController.onPageLoad(testDraftId, NormalMode).url)
          body must include(purchaseraddress.routes.IsPurchaserAddressInTheUkController.onPageLoad(testDraftId, NormalMode).url)
        }
      }

      "for a PrivateIndividual notifying on behalf of a business purchaser links Add purchaser details to the purchaser business name page" in {
        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], Some(individualOnBehalfBusinessPurchaser))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(purchaserdetails.routes.PurchaserBusinessNameController.onPageLoad(testDraftId, NormalMode).url)
        }
      }

      "for a VAT agent (HMCE-VAT-AGNT) without a client must render OK with the agent name, no Add your address row, the purchaser section, and link Add your details to the contact numbers page" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], Some(agentAsPurchaser), stubConnector(summary = Right(agentSummary)))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include("ABC Consultancy")
          body must not include "Add your address"
          body must include("About the purchaser")
          body must include(notifierdetails.routes.PhoneNumberController.onPageLoad(testDraftId, NormalMode).url)
        }
      }

      "for a non-VAT agent without a client who answered private individual links Add your details to the add-your-name page" in {
        given application: Application =
          applicationWith(classOf[FakeAgentNoEnrolmentsIdentifierAction], Some(agentAsPurchaser), stubConnector(summary = Right(agentSummary)))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(notifierdetails.routes.AddYourNameController.onPageLoad(testDraftId, NormalMode).url)
        }
      }

      "for an agent without a client who answered No to IQ1.0 must render OK" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentNoEnrolmentsIdentifierAction],
            Some(agentAsPurchaser.unsafeSet(VehicleFromEuPage, false)),
            stubConnector(summary = Right(agentSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
        }
      }

      "for an agent with a selected client who answered IQ1.0 and AQ1.0 must render OK without About the purchaser" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            Some(agentWithSelectedClient.unsafeSet(AgentClientVehicleBusinessUsePage, true)),
            stubConnector(summary = Right(agentSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          contentAsString(result) must not include "About the purchaser"
        }
      }

      "for an agent with a selected client must render the agent name caption and the client summary card, fetching the summary for the client VRN" in {
        val connector                  = stubConnector(summary = Right(agentWithClientSummary))
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], Some(agentWithClientBusinessUse), connector)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val doc    = Jsoup.parse(contentAsString(result))

          status(result) mustEqual OK
          doc.select("span.govuk-caption-l").text mustEqual "Sarah Philips"
          doc.select("h1").text mustEqual "Create a vehicle notification"
          doc.select("h2.govuk-summary-card__title").text mustEqual "Notifying on behalf of BMD Logistics"
          doc.select(".govuk-summary-card .govuk-summary-list__key").text mustEqual "VAT registration number"
          doc.select(".govuk-summary-card .govuk-summary-list__value").text mustEqual "GB123456789"
          doc.select("a:contains(Add your address)").size mustEqual 0
          doc.select("h2:contains(About the purchaser)").size mustEqual 0
          verify(connector).getNotificationSummary(eqTo(Some("123456789")))(any[HeaderCarrier])
        }
      }

      "for an agent with a selected client must fall back to the selected client's name when the summary has no client trader name" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            Some(agentWithClientBusinessUse),
            stubConnector(summary = Right(agentWithClientSummary.copy(clientTraderName = None)))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          Jsoup.parse(contentAsString(result)).select("h2.govuk-summary-card__title").text mustEqual "Notifying on behalf of Client Ltd"
        }
      }

      "for a type 6 agent with a selected client who answered Yes to AQ1.0 links Add your details to AYD1.2" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            Some(agentWithClientBusinessUse),
            stubConnector(summary = Right(agentWithClientSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          yourDetailsLinkHref(contentAsString(result)) mustEqual notifierdetails.routes.PhoneNumberController.onPageLoad(testDraftId, NormalMode).url
        }
      }

      "for a type 3 agent with a selected client links Add your details to AYD1.2 whatever the answer to AQ1.0" in {
        Seq(
          agentWithClientBusinessUse,
          agentWithClientPrivateUse,
          agentWithClientPrivateUse.unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        ).foreach { answers =>
          given application: Application =
            applicationWith(classOf[FakeAgentNoEnrolmentsIdentifierAction], Some(answers), stubConnector(summary = Right(agentWithClientSummary)))

          running(application) {
            given request: FakeRequest[AnyContentAsEmpty.type] =
              FakeRequest(GET, notificationTaskListRoute)

            val result = route(application, request).value

            status(result) mustEqual OK
            yourDetailsLinkHref(contentAsString(result)) mustEqual notifierdetails.routes.PhoneNumberController
              .onPageLoad(testDraftId, NormalMode)
              .url
          }
        }
      }
      "for an agent with a selected client who answered Yes to IQ1.0 links Add vehicle details to AVD1.0" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            Some(agentWithClientBusinessUse),
            stubConnector(summary = Right(agentWithClientSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          vehiclesLinkHref(contentAsString(result)) mustEqual avd10Url
        }
      }

      "for an agent with a selected client who answered No to IQ1.0 links Add vehicle details to AVD1.1" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            Some(agentWithClientBusinessUse.unsafeSet(VehicleFromEuPage, false)),
            stubConnector(summary = Right(agentWithClientSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          vehiclesLinkHref(contentAsString(result)) mustEqual avd11Url
        }
      }

      "for an agent with a selected client must mark Add your details as Incomplete before any details are added" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            Some(agentWithClientBusinessUse),
            stubConnector(summary = Right(agentWithClientSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          yourDetailsStatus(contentAsString(result)) mustEqual "Incomplete"
        }
      }

      "for an agent with a selected client must mark Add your details as Incomplete when only the phone number has been added" in {
        val answers = agentWithClientBusinessUse.unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))

        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], Some(answers), stubConnector(summary = Right(agentWithClientSummary)))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          yourDetailsStatus(contentAsString(result)) mustEqual "Incomplete"
        }
      }

      "for an agent with a selected client must keep Add your details Incomplete when every answer is given but CYA2.0 has not been saved" in {
        val answers = agentWithClientBusinessUse
          .unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))
          .unsafeSet(EmailAddressPage, "agent@example.com")

        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], Some(answers), stubConnector(summary = Right(agentWithClientSummary)))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          yourDetailsStatus(body) mustEqual "Incomplete"
          yourDetailsLinkHref(body) mustEqual notifierdetails.routes.PhoneNumberController.onPageLoad(testDraftId, NormalMode).url
        }
      }

      "for an agent with a selected client who answered Yes to AQ1.0 must mark Add your details as Completed and link it to CYA2.0 once phone and email are saved" in {
        val answers = agentWithClientBusinessUse
          .unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))
          .unsafeSet(EmailAddressPage, "agent@example.com")

        given application: Application =
          applicationWith(
            classOf[FakeAgentIdentifierAction],
            Some(answers),
            stubConnector(summary = Right(agentWithClientSummary), draft = Right(draftWithSavedNotifierDetails(savedContactDetails)))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          yourDetailsStatus(body) mustEqual "Completed"
          yourDetailsLinkHref(body) mustEqual notifierdetails.routes.YourDetailsCheckYourAnswersController.onPageLoad(testDraftId).url
        }
      }

      "for a type 3 agent with a selected client who answered No to AQ1.0 must mark Add your details as Completed once phone and email are saved, without a name" in {
        val answers = agentWithClientPrivateUse
          .unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))
          .unsafeSet(EmailAddressPage, "agent@example.com")

        given application: Application =
          applicationWith(
            classOf[FakeAgentNoEnrolmentsIdentifierAction],
            Some(answers),
            stubConnector(summary = Right(agentWithClientSummary), draft = Right(draftWithSavedNotifierDetails(savedContactDetails)))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual OK
          yourDetailsStatus(contentAsString(result)) mustEqual "Completed"
        }
      }

      "for a type 6 agent with a selected client who answered No to AQ1.0 must only mark Add your details as Completed once the name is also saved" in {
        val withoutName = agentWithClientPrivateUse
          .unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))
          .unsafeSet(EmailAddressPage, "agent@example.com")
        val withName = withoutName.unsafeSet(NameDetailsPage, NameDetails("Ms", "Sarah", "Philips"))

        Seq(
          (withoutName, savedContactDetails, "Incomplete"),
          (withName, savedContactDetailsWithName, "Completed")
        ).foreach { case (answers, saved, expected) =>
          given application: Application =
            applicationWith(
              classOf[FakeAgentIdentifierAction],
              Some(answers),
              stubConnector(summary = Right(agentWithClientSummary), draft = Right(draftWithSavedNotifierDetails(saved)))
            )

          running(application) {
            given request: FakeRequest[AnyContentAsEmpty.type] =
              FakeRequest(GET, notificationTaskListRoute)

            val result = route(application, request).value

            status(result) mustEqual OK
            yourDetailsStatus(contentAsString(result)) mustEqual expected
          }
        }
      }

      "must redirect to Unauthorised for an agent with a selected client who has not answered IQ1.0" in {
        val sessionRepo = stubSessionRepository()
        val answers     = baseAnswers
          .unsafeSet(AgentSelectedClientPage, AgentSelectedClient(vrn = "123456789", name = Some("Client Ltd")))
          .unsafeSet(AgentClientVehicleBusinessUsePage, true)

        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], Some(answers), sessionRepo = sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "for a PrivateIndividual who answered No to IQ1.0 must redirect to Unauthorised" in {
        val sessionRepo                = stubSessionRepository()
        given application: Application =
          applicationWith(
            classOf[FakeIdentifierAction],
            Some(individualAsPurchaserPrivate.unsafeSet(VehicleFromEuPage, false)),
            sessionRepo = sessionRepo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "for a non-VAT agent without a client who answered business links Add your details to the contact numbers page" in {
        given application: Application =
          applicationWith(
            classOf[FakeAgentNoEnrolmentsIdentifierAction],
            Some(agentAsPurchaserBusiness),
            stubConnector(summary = Right(agentSummary))
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(notifierdetails.routes.PhoneNumberController.onPageLoad(testDraftId, NormalMode).url)
          body must not include notifierdetails.routes.BusinessNameController.onPageLoad(testDraftId, NormalMode).url
          body must not include notifierdetails.routes.AddYourNameController.onPageLoad(testDraftId, NormalMode).url
        }
      }

      "for an Agent without a client who notifies as the purchaser links Add purchaser details to the purchaser name page" in {
        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], Some(agentAsPurchaser), stubConnector(summary = Right(agentSummary)))

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value
          val body   = contentAsString(result)

          status(result) mustEqual OK
          body must include(purchaserdetails.routes.PurchaserNameController.onPageLoad(testDraftId, NormalMode).url)
        }
      }

      "must redirect to Unauthorised for a PrivateIndividual whose draft id is missing" in {
        val noDraftId = emptyUserAnswers
          .unsafeSet(VehicleFromEuPage, true)
          .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
          .unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
        val sessionRepo = stubSessionRepository()

        given application: Application =
          applicationWith(classOf[FakeIdentifierAction], Some(noDraftId), sessionRepo = sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Unauthorised for an OGD agent rejected at the identifier layer" in {
        val sessionRepo                = stubSessionRepository()
        given application: Application =
          applicationWith(classOf[UnauthorisedIdentifierAction], Some(answersBusinessUse), sessionRepo = sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Unauthorised when no user answers exist" in {
        val sessionRepo                = stubSessionRepository()
        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], None, sessionRepo = sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Unauthorised when a VAT-registered organisation has not answered the vehicle business-use question" in {
        val onlyDraftId =
          emptyUserAnswers.set(DraftIdPage, testDraftId).success.value
        val sessionRepo = stubSessionRepository()

        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(onlyDraftId), sessionRepo = sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Unauthorised for an agent with a selected client who has not answered AQ1.0" in {
        val sessionRepo = stubSessionRepository()

        given application: Application =
          applicationWith(classOf[FakeAgentIdentifierAction], Some(agentWithSelectedClient), sessionRepo = sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Unauthorised when the draft id is missing" in {
        val onlyBusinessUse =
          emptyUserAnswers.set(VehicleBusinessUsePage, true).success.value
        val sessionRepo = stubSessionRepository()

        given application: Application =
          applicationWith(classOf[FakeVatTraderIdentifierAction], Some(onlyBusinessUse), sessionRepo = sessionRepo)

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.UnauthorisedController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Journey Recovery when the summary fetch fails" in {
        val sessionRepo                = stubSessionRepository()
        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(answersBusinessUse),
            stubConnector(summary = Left(GetNotificationSummaryError.UpstreamError(500, "boom"))),
            sessionRepo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Journey Recovery when the summary is for an agent with a selected client" in {
        val agentWithClientSummary = NotificationSummary.AgentWithClient(
          agentName = Some("ABC Consultancy"),
          clientTraderName = Some("Client Ltd"),
          clientVrn = "123456789",
          clientHasDraftNotifications = false,
          clientIsDeregistered = false
        )
        val sessionRepo = stubSessionRepository()

        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(answersBusinessUse),
            stubConnector(summary = Right(agentWithClientSummary)),
            sessionRepo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Journey Recovery when the draft fetch returns Forbidden" in {
        val sessionRepo                = stubSessionRepository()
        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(answersBusinessUse),
            stubConnector(draft = Left(GetDraftNotificationError.Forbidden)),
            sessionRepo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Journey Recovery when the draft fetch returns NotFound" in {
        val sessionRepo                = stubSessionRepository()
        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(answersBusinessUse),
            stubConnector(draft = Left(GetDraftNotificationError.NotFound)),
            sessionRepo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] =
            FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }

      "must redirect to Journey Recovery when the draft fetch returns an UpstreamError" in {
        val sessionRepo                = stubSessionRepository()
        given application: Application =
          applicationWith(
            classOf[FakeVatTraderIdentifierAction],
            Some(answersBusinessUse),
            stubConnector(draft = Left(GetDraftNotificationError.UpstreamError(500, "boom"))),
            sessionRepo
          )

        running(application) {
          given request: FakeRequest[AnyContentAsEmpty.type] = FakeRequest(GET, notificationTaskListRoute)

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
          verify(sessionRepo, never).set(any())
        }
      }
    }

    "determineSectionLink" - {

      val answeredNo  = baseAnswers.unsafeSet(VehicleFromEuPage, false)
      val answeredYes = baseAnswers.unsafeSet(VehicleFromEuPage, true)
      val client      = Some(AgentSelectedClient(vrn = "123456789", name = Some("Client Ltd")))

      "must link Add vehicle details to AVD1.1 for a VAT-registered organisation that answered No to IQ1.0" in {
        NotificationTaskListController
          .determineSectionLink(testDraftId, vehiclesSection, answeredNo, userContextFor(NovaUserType.VatRegisteredOrganisation))
          .apply(DraftNotification.SectionId.Vehicles) mustEqual avd11Url
      }

      "must link Add vehicle details to AVD1.1 for an agent without a client that answered No to IQ1.0" in {
        NotificationTaskListController
          .determineSectionLink(testDraftId, vehiclesSection, answeredNo, userContextFor(NovaUserType.Agent))
          .apply(DraftNotification.SectionId.Vehicles) mustEqual avd11Url
      }

      "must link Add vehicle details to AVD1.1 for an agent with a client that answered No to IQ1.0" in {
        NotificationTaskListController
          .determineSectionLink(testDraftId, vehiclesSection, answeredNo, userContextFor(NovaUserType.Agent, client))
          .apply(DraftNotification.SectionId.Vehicles) mustEqual avd11Url
      }

      "must link Add vehicle details to AVD1.0 for an agent that answered Yes to IQ1.0" in {
        NotificationTaskListController
          .determineSectionLink(testDraftId, vehiclesSection, answeredYes, userContextFor(NovaUserType.Agent))
          .apply(DraftNotification.SectionId.Vehicles) mustEqual avd10Url
      }

      "must link Add vehicle details to AVD1.0 for a VAT-registered organisation that has not answered IQ1.0" in {
        NotificationTaskListController
          .determineSectionLink(testDraftId, vehiclesSection, baseAnswers, userContextFor(NovaUserType.VatRegisteredOrganisation))
          .apply(DraftNotification.SectionId.Vehicles) mustEqual avd10Url
      }

      "must link Add your details to AYD1.1 for a deregistered VAT-registered organisation" in {
        val notifierDetailsSection = Map(DraftNotification.SectionId.NotifierDetails -> SectionStatus.NotYetSaved)

        NotificationTaskListController
          .determineSectionLink(
            testDraftId,
            notifierDetailsSection,
            answeredYes,
            userContextFor(NovaUserType.VatRegisteredOrganisation).copy(notDeregistered = false, onDeregisteredJourney = true)
          )
          .apply(DraftNotification.SectionId.NotifierDetails) mustEqual
          notifierdetails.routes.AddYourNameController.onPageLoad(testDraftId, NormalMode).url
      }

      "must link Add vehicle details to AVD1.0 for private individuals and non-VAT organisations" in {
        Seq(NovaUserType.PrivateIndividual, NovaUserType.NonVatOrganisation).foreach { userType =>
          NotificationTaskListController
            .determineSectionLink(testDraftId, vehiclesSection, answeredNo, userContextFor(userType))
            .apply(DraftNotification.SectionId.Vehicles) mustEqual avd10Url
        }
      }
    }

    "allSectionsCompleted" - {

      val completed = SectionStatus.Completed

      "must link Read declaration to NS1.0 for VAT-reg org that answered Yes to OQ1.0 when Add your details and Add vehicle details are completed" in {
        NotificationTaskListController.allSectionsCompleted(
          Map(DraftNotification.SectionId.NotifierDetails -> completed, DraftNotification.SectionId.Vehicles -> completed),
          userContextFor(NovaUserType.VatRegisteredOrganisation),
          answersBusinessUse
        ) mustBe true
      }

      "must not link Read declaration to NS1.0 for a VAT-reg org when Add vehicle details is not completed" in {
        NotificationTaskListController.allSectionsCompleted(
          Map(DraftNotification.SectionId.NotifierDetails -> completed, DraftNotification.SectionId.Vehicles -> SectionStatus.Incomplete),
          userContextFor(NovaUserType.VatRegisteredOrganisation),
          answersBusinessUse
        ) mustBe false
      }

      "must not link Read declaration to NS1.0 for a private individual when Add your address is not completed" in {
        NotificationTaskListController.allSectionsCompleted(
          Map(
            DraftNotification.SectionId.NotifierDetails -> completed,
            DraftNotification.SectionId.NotifierAddress -> SectionStatus.Incomplete,
            DraftNotification.SectionId.Vehicles        -> completed
          ),
          userContextFor(NovaUserType.PrivateIndividual),
          baseAnswers.unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)
        ) mustBe false
      }

      "must not link Read declaration to NS1.0 for an agent without a client when Add purchaser address is not completed" in {
        NotificationTaskListController.allSectionsCompleted(
          Map(
            DraftNotification.SectionId.NotifierDetails  -> completed,
            DraftNotification.SectionId.PurchaserDetails -> completed,
            DraftNotification.SectionId.PurchaserAddress -> SectionStatus.NotYetSaved,
            DraftNotification.SectionId.Vehicles         -> completed
          ),
          userContextFor(NovaUserType.Agent),
          baseAnswers
        ) mustBe false
      }

      "must link Read declaration to NS1.0 for a private individual notifying on behalf of a purchaser when every section is completed" in {
        NotificationTaskListController.allSectionsCompleted(
          Map(
            DraftNotification.SectionId.NotifierDetails  -> completed,
            DraftNotification.SectionId.NotifierAddress  -> completed,
            DraftNotification.SectionId.PurchaserDetails -> completed,
            DraftNotification.SectionId.PurchaserAddress -> completed,
            DraftNotification.SectionId.Vehicles         -> completed
          ),
          userContextFor(NovaUserType.PrivateIndividual),
          baseAnswers.unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)
        ) mustBe true
      }
    }
  }
}

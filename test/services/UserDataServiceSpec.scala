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

import base.SpecBase
import connectors.{GetDraftNotificationError, NovaImportsBackendConnector}
import models.DraftNotification.SectionId
import models.{AddVehicleDetailsAgriculturalTractor, AddVehicleDetailsCar, AddVehicleDetailsContractorsPlant, AddVehicleDetailsHeavyCommercial, AddVehicleDetailsMotorCaravan, AddVehicleDetailsMotorcycle, AddVehicleType, Address, AgentSelectedClient, BusinessOrPrivateIndividual, ContactNumbers, Country, DraftId, DraftNotification, DraftNotificationSection, ImportNumber, LeftOrRightHandDrive, LightCommercialVehicleDetails, Mileage, MileageUnit, NameDetails, NovaUserType, NumberOfVehicles, OneMultiVehicle, PurchaserOrOnBehalf, SectionStatus, SupplierNumber, UserAnswers, UserContext, VatNumberDetails, VatReliefReason, VehicleDates, VehicleNumber}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatest.EitherValues
import org.scalatest.concurrent.ScalaFutures
import org.scalatestplus.mockito.MockitoSugar
import pages.{AgentSelectedClientPage, DraftIdPage, DraftVersionIdPage, SavedSectionsPage, VehiclesSectionStatusPage}
import pages.sections.initialquestions.{BusinessOrPrivatePage, NotifyingAsPurchaserPage, VehicleBusinessUsePage}
import pages.sections.notifierdetails.{BusinessNamePage, EmailAddressPage, NameDetailsPage, PhoneNumberPage}
import pages.sections.notifieraddress.AddressPage
import pages.sections.purchaseraddress.{IsPurchaserAddressInTheUkPage, PurchaserAddressPage}
import pages.sections.purchaserdetails.{PurchaserBusinessNamePage, PurchaserNamePage}
import pages.sections.supplieraddress.SupplierAddressPage
import pages.sections.supplierdetails.{IsSupplierVatRegisteredPage, SupplierBusinessNamePage, SupplierBusinessOrIndividualPage, SupplierNamePage, SupplierVatRegistrationNumberPage, UseClientDetailsAsSupplierPage, UsePersonalDetailsAsSupplierPage, UsePurchaserDetailsAsSupplierPage}
import play.api.libs.json.{JsObject, Json, Writes}
import queries.{AllSuppliersQuery, AllVehiclesQuery}
import pages.sections.vehicledetails.*
import repositories.SessionRepository
import uk.gov.hmrc.http.HeaderCarrier

import java.time.LocalDate
import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.Future

class UserDataServiceSpec extends SpecBase with MockitoSugar with ScalaFutures with EitherValues {

  // Applies the set for real so we can assert the rehydrated pages, without needing Mongo.
  private def stubSessionRepository(): SessionRepository = {
    val repo = mock[SessionRepository]
    when(repo.setPage(any(), any(), any())(any())).thenAnswer { (invocation: org.mockito.invocation.InvocationOnMock) =>
      val answers = invocation.getArgument[UserAnswers](0)
      val page    = invocation.getArgument[queries.Settable[Any]](1)
      val value   = invocation.getArgument[Any](2)
      val writes  = invocation.getArgument[Writes[Any]](3)
      Future.successful(answers.set(page, value)(writes).get)
    }
    when(repo.set(any())).thenReturn(Future.successful(true))
    when(repo.startDraft(any[String], any[UserAnswers], any[DraftId]))
      .thenAnswer(inv => Future.successful(inv.getArgument[UserAnswers](1)))
    repo
  }

  private def draftWith(sections: Map[String, DraftNotificationSection]): DraftNotification =
    DraftNotification(draftId = "1", createdDate = "2026-01-01", lastUpdatedDate = None, sections = sections)

  private def draftWithPurchaser(section: Option[JsObject]): DraftNotification =
    draftWith(Map("purchaserDetails" -> DraftNotificationSection(section)))

  "UserDataService.storeDraftVersionId" - {

    "must store the draft's versionId" in {
      val draft  = draftWith(Map.empty).copy(versionId = Some(7L))
      val result = UserDataService.storeDraftVersionId(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(DraftVersionIdPage) mustBe Some(7L)
    }

    "must replace a stale versionId already in the session" in {
      val draft  = draftWith(Map.empty).copy(versionId = Some(9L))
      val stale  = emptyUserAnswers.set(DraftVersionIdPage, 3L).get
      val result = UserDataService.storeDraftVersionId(draft, stale, stubSessionRepository()).futureValue

      result.get(DraftVersionIdPage) mustBe Some(9L)
    }

    "must leave the session unchanged when the draft has no versionId" in {
      val stale  = emptyUserAnswers.set(DraftVersionIdPage, 3L).get
      val result = UserDataService.storeDraftVersionId(draftWith(Map.empty), stale, stubSessionRepository()).futureValue

      result.get(DraftVersionIdPage) mustBe Some(3L)
    }
  }

  "UserDataService.storePurchaserDetailsPages" - {

    "must rehydrate PurchaserNamePage from an individual purchaser section" in {
      val draft  = draftWithPurchaser(Some(Json.obj("title" -> "Mr", "firstName" -> "John", "lastName" -> "Smith")))
      val result = UserDataService.storePurchaserDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(PurchaserNamePage) mustBe Some(NameDetails("Mr", "John", "Smith"))
      result.get(PurchaserBusinessNamePage) mustBe None
    }

    "must rehydrate PurchaserBusinessNamePage from a business purchaser section" in {
      val draft  = draftWithPurchaser(Some(Json.obj("businessName" -> "Acme Trading Ltd")))
      val result = UserDataService.storePurchaserDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(PurchaserBusinessNamePage) mustBe Some("Acme Trading Ltd")
      result.get(PurchaserNamePage) mustBe None
    }

    "must leave answers unchanged when the purchaser section has no data" in {
      val result =
        UserDataService.storePurchaserDetailsPages(draftWithPurchaser(None), emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(PurchaserNamePage) mustBe None
      result.get(PurchaserBusinessNamePage) mustBe None
    }

    "must leave answers unchanged when the draft has no purchaser section" in {
      val result =
        UserDataService.storePurchaserDetailsPages(draftWith(Map.empty), emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(PurchaserNamePage) mustBe None
      result.get(PurchaserBusinessNamePage) mustBe None
    }
  }

  "UserDataService.storePurchaserAddressPages" - {

    def draftWithPurchaserAddress(section: Option[JsObject]): DraftNotification =
      draftWith(Map(SectionId.PurchaserAddress -> DraftNotificationSection(section)))

    "must rehydrate PurchaserAddressPage from a purchaser address section" in {
      val section = Json.obj(
        "line1"    -> "1 High Street",
        "line2"    -> "Town",
        "postCode" -> "XX11 1XX",
        "country"  -> Json.obj("code" -> "GB", "name" -> "United Kingdom")
      )
      val draft  = draftWithPurchaserAddress(Some(section))
      val result = UserDataService.storePurchaserAddressPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(PurchaserAddressPage) mustBe Some(
        Address(lines = List("1 High Street", "Town"), postcode = Some("XX11 1XX"), country = Country("GB", "United Kingdom"))
      )
    }

    "must leave answers unchanged when the draft has no purchaser address section" in {
      val result =
        UserDataService.storePurchaserAddressPages(draftWith(Map.empty), emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(PurchaserAddressPage) mustBe None
    }
  }

  "UserDataService.storeSupplierDetailsPages" - {

    def supplierDetailsSection(businessName: String): JsObject =
      Json.obj(
        "supplierBusinessIndividual" -> "business",
        "supplierBusinessName"       -> businessName,
        "addressLine1"               -> "1 High Street",
        "addressLine2"               -> "Town",
        "addressLine3"               -> "County",
        "addressLine4"               -> "Region",
        "postcode"                   -> "XX11 1XX",
        "country"                    -> "GB",
        "countryName"                -> "United Kingdom",
        "isSupplierVatReg"           -> true,
        "euStateVatReg"              -> "GB",
        "vatRegistrationNumber"      -> "123456789"
      )

    "must rehydrate every supplier details page from a supplier details section" in {
      val draft =
        draftWith(Map("supplier/1/details" -> DraftNotificationSection(Some(supplierDetailsSection("Test Trading Ltd")))))
      val result = UserDataService.storeSupplierDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(SupplierBusinessOrIndividualPage(SupplierNumber(1))) mustBe Some(BusinessOrPrivateIndividual.Business)
      result.get(SupplierBusinessNamePage(SupplierNumber(1))) mustBe Some("Test Trading Ltd")
      result.get(SupplierAddressPage(SupplierNumber(1))) mustBe Some(
        Address(lines = List("1 High Street", "Town", "County", "Region"), postcode = Some("XX11 1XX"), country = Country("GB", "United Kingdom"))
      )
      result.get(IsSupplierVatRegisteredPage(SupplierNumber(1))) mustBe Some(true)
      result.get(SupplierVatRegistrationNumberPage(SupplierNumber(1))) mustBe Some(VatNumberDetails("GB", "123456789"))
      result.get(SupplierNamePage(SupplierNumber(1))) mustBe None
    }

    "must rehydrate the supplier name for a private individual supplier and leave the business name unset" in {
      val section = Json.obj(
        "supplierBusinessIndividual" -> "individual",
        "supplierTitle"              -> "Mr",
        "supplierFirstName"          -> "FirstName",
        "supplierLastName"           -> "LastName",
        "addressLine1"               -> "1 High Street",
        "addressLine2"               -> "Town",
        "country"                    -> "FR",
        "isSupplierVatReg"           -> false
      )
      val draft  = draftWith(Map("supplier/1/details" -> DraftNotificationSection(Some(section))))
      val result = UserDataService.storeSupplierDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(SupplierNamePage(SupplierNumber(1))) mustBe Some(NameDetails("Mr", "FirstName", "LastName"))
      result.get(SupplierBusinessNamePage(SupplierNumber(1))) mustBe None
      result.get(IsSupplierVatRegisteredPage(SupplierNumber(1))) mustBe Some(false)
      result.get(SupplierVatRegistrationNumberPage(SupplierNumber(1))) mustBe None
      result.get(SupplierAddressPage(SupplierNumber(1))) mustBe Some(
        Address(lines = List("1 High Street", "Town"), postcode = None, country = Country("FR", None))
      )
    }

    "must rehydrate every supplier the draft holds" in {
      val draft = draftWith(
        Map(
          "supplier/1/details" -> DraftNotificationSection(Some(supplierDetailsSection("Test 1 Trading Ltd"))),
          "supplier/2/details" -> DraftNotificationSection(Some(supplierDetailsSection("Test 2 Motors Ltd")))
        )
      )
      val result = UserDataService.storeSupplierDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(SupplierBusinessNamePage(SupplierNumber(1))) mustBe Some("Test 1 Trading Ltd")
      result.get(SupplierBusinessNamePage(SupplierNumber(2))) mustBe Some("Test 2 Motors Ltd")
    }

    "must leave answers unchanged when the draft has no supplier details section" in {
      val result =
        UserDataService.storeSupplierDetailsPages(draftWith(Map.empty), emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(SupplierBusinessOrIndividualPage(SupplierNumber(1))) mustBe None
      result.get(SupplierAddressPage(SupplierNumber(1))) mustBe None
    }
  }

  "UserDataService.storeImportDetailsPages" - {

    def importDetailsSection(importEntryNumber: String): JsObject =
      Json.obj(
        "importEntryNumber" -> importEntryNumber,
        "importEntryDate"   -> "27/03/2026"
      )

    "must rehydrate the import entry number and date from an import details section" in {
      val draft  = draftWith(Map("import/1/details" -> DraftNotificationSection(Some(importDetailsSection("12GB3456ACD789EF21")))))
      val result = UserDataService.storeImportDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(ImportEntryNumberPage(ImportNumber(1))) mustBe Some("12GB3456ACD789EF21")
      result.get(ImportEntryDatePage(ImportNumber(1))) mustBe Some(LocalDate.of(2026, 3, 27))
    }

    "must rehydrate every import the draft holds" in {
      val draft = draftWith(
        Map(
          "import/1/details" -> DraftNotificationSection(Some(importDetailsSection("12GB3456ACD789EF21"))),
          "import/2/details" -> DraftNotificationSection(Some(importDetailsSection("12GB3456ACD789EF22")))
        )
      )
      val result = UserDataService.storeImportDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(ImportEntryNumberPage(ImportNumber(1))) mustBe Some("12GB3456ACD789EF21")
      result.get(ImportEntryNumberPage(ImportNumber(2))) mustBe Some("12GB3456ACD789EF22")
    }

    "must leave answers unchanged when the draft has no import details section" in {
      val result =
        UserDataService.storeImportDetailsPages(draftWith(Map.empty), emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(ImportEntryNumberPage(ImportNumber(1))) mustBe None
      result.get(ImportEntryDatePage(ImportNumber(1))) mustBe None
    }
  }

  "UserDataService.storeVehicleTypeAndDetailsPages" - {

    val supplierNumber = SupplierNumber(1)
    val importNumber   = ImportNumber(1)
    val vehicleNumber  = VehicleNumber(1)

    val supplierTypeSection = Json.obj(
      "vehicleType"                -> "CAR",
      "doYouHaveAPurchaseInvoice"  -> true,
      "dateRoadUseKnown"           -> true,
      "currencyUsed"               -> "EUR",
      "purchaseInvoiceNumber"      -> "INV-001",
      "purchaseInvoiceDate"        -> "27/03/2026",
      "pricePaidForVehicle"        -> "45000",
      "dateOfFirstRegistration"    -> "01/03/2026",
      "countryOfFirstRegistration" -> "FR"
    )

    val carDetailsSection = Json.obj(
      "make"       -> "Make",
      "model"      -> "Model",
      "derivative" -> "Derivative",
      "trim"       -> "Trim",
      "bodyType"   -> "BodyType"
    )

    def draftWithSupplierVehicle(typeSection: JsObject, detailsSection: JsObject): DraftNotification =
      draftWith(
        Map(
          "supplier/1/vehicle/1/type"    -> DraftNotificationSection(Some(typeSection)),
          "supplier/1/vehicle/1/details" -> DraftNotificationSection(Some(detailsSection))
        )
      )

    def storedVehicle(vehicleType: String, detailsSection: JsObject): UserAnswers =
      UserDataService
        .storeVehicleTypeAndDetailsPages(
          draftWithSupplierVehicle(supplierTypeSection ++ Json.obj("vehicleType" -> vehicleType), detailsSection),
          emptyUserAnswers,
          stubSessionRepository()
        )
        .futureValue

    "must add vehicle 1 to supplier 1 and rehydrate the answers from its type section" in {
      val result = UserDataService
        .storeVehicleTypeAndDetailsPages(draftWithSupplierVehicle(supplierTypeSection, carDetailsSection), emptyUserAnswers, stubSessionRepository())
        .futureValue

      result.vehicleSupplierNumber(vehicleNumber) mustBe Some(supplierNumber)
      result.get(AddVehicleTypePage(vehicleNumber)) mustBe Some(AddVehicleType.Car)
      result.get(VehicleDatesPage(supplierNumber, vehicleNumber)) mustBe Some(Set(VehicleDates.FirstRegistration, VehicleDates.PurchaseInvoiceDate))
      result.get(PurchaseInvoiceDatePage(supplierNumber, vehicleNumber)) mustBe Some(LocalDate.of(2026, 3, 27))
      result.get(PurchaseInvoiceNumberPage(supplierNumber, vehicleNumber)) mustBe Some("INV-001")
      result.get(TotalAmountPaidPage(vehicleNumber)) mustBe Some("45000")
      result.get(PaymentCurrencyPage(vehicleNumber)) mustBe Some("EUR")
      result.get(DateOfFirstRegistrationPage(vehicleNumber)) mustBe Some(LocalDate.of(2026, 3, 1))
      result.get(CountryOfFirstRegistrationPage(vehicleNumber)) mustBe Some("FR")
    }

    "must rehydrate the date made available and the reason for no purchase invoice" in {
      val typeSection = Json.obj(
        "vehicleType"                -> "CAR",
        "doYouHaveAPurchaseInvoice"  -> false,
        "dateRoadUseKnown"           -> false,
        "dateMadeAvailableYou"       -> "27/03/2026",
        "noPurchaseInvoiceReasonMax" -> "No invoice was issued"
      )
      val result = UserDataService
        .storeVehicleTypeAndDetailsPages(draftWithSupplierVehicle(typeSection, carDetailsSection), emptyUserAnswers, stubSessionRepository())
        .futureValue

      result.get(VehicleDatesPage(supplierNumber, vehicleNumber)) mustBe Some(Set(VehicleDates.MadeAvailable))
      result.get(DateOfAvailabilityPage(supplierNumber, vehicleNumber)) mustBe Some(LocalDate.of(2026, 3, 27))
      result.get(NoPurchaseInvoiceReasonPage(supplierNumber, vehicleNumber)) mustBe Some("No invoice was issued")
      result.get(PurchaseInvoiceDatePage(supplierNumber, vehicleNumber)) mustBe None
    }

    "must add vehicle 1 to import 1 and rehydrate the answers from its type section" in {
      val typeSection = Json.obj(
        "vehicleType"                -> "CAR",
        "dateRoadUseKnown"           -> true,
        "dateOfFirstRegistration"    -> "01/03/2026",
        "countryOfFirstRegistration" -> "FR"
      )
      val draft = draftWith(
        Map(
          "import/1/vehicle/1/type"    -> DraftNotificationSection(Some(typeSection)),
          "import/1/vehicle/1/details" -> DraftNotificationSection(Some(carDetailsSection))
        )
      )
      val result = UserDataService.storeVehicleTypeAndDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.vehicleImportNumber(vehicleNumber) mustBe Some(importNumber)
      result.get(AddVehicleTypePage(vehicleNumber)) mustBe Some(AddVehicleType.Car)
      result.get(DateOfFirstRegistrationKnownPage(vehicleNumber)) mustBe Some(true)
      result.get(DateOfFirstRegistrationPage(vehicleNumber)) mustBe Some(LocalDate.of(2026, 3, 1))
      result.get(CountryOfFirstRegistrationPage(vehicleNumber)) mustBe Some("FR")
      result.get(AddVehicleDetailsCarPage(vehicleNumber)) mustBe Some(AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "BodyType"))
    }

    "must rehydrate the car details" in {
      storedVehicle("CAR", carDetailsSection).get(AddVehicleDetailsCarPage(vehicleNumber)) mustBe
        Some(AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "BodyType"))
    }

    "must rehydrate the light commercial vehicle details" in {
      val details = Json.obj("make" -> "Make", "model" -> "Model", "derivative" -> "Derivative", "trim" -> "Trim", "lcvBodyType" -> "BodyType")

      storedVehicle("LCV", details).get(AddVehicleDetailsLightCommercialPage(vehicleNumber)) mustBe
        Some(LightCommercialVehicleDetails("Make", "Model", "Derivative", "Trim", "BodyType"))
    }

    "must rehydrate the heavy commercial vehicle details" in {
      val details = Json.obj("make" -> "Make", "model" -> "Model", "hcvType" -> "HcvType", "cabType" -> "CabType")

      storedVehicle("HCV", details).get(AddVehicleDetailsHeavyCommercialPage(vehicleNumber)) mustBe
        Some(AddVehicleDetailsHeavyCommercial("Make", "Model", "HcvType", "CabType"))
    }

    "must rehydrate the motorcycle details" in {
      val details = Json.obj(
        "make"              -> "Make",
        "model"             -> "Model",
        "derivative"        -> "Derivative",
        "motorcycleVersion" -> "Version",
        "motorcycleType"    -> "Type",
        "motorcycleStyle"   -> "Style",
        "transmission"      -> "Transmission",
        "fuelType"          -> "FuelType",
        "engineSize"        -> "EngineSize"
      )

      storedVehicle("MOTORCYCLE", details).get(AddVehicleDetailsMotorcyclePage(vehicleNumber)) mustBe
        Some(AddVehicleDetailsMotorcycle("Make", "Model", "Derivative", "Version", "Type", "Style", "Transmission", "FuelType", "EngineSize"))
    }

    "must rehydrate the motor caravan details" in {
      val details = Json.obj(
        "caravanMake"       -> "Make",
        "caravanBody"       -> "BodyType",
        "modelNameNumber"   -> "Model",
        "caravanVersion"    -> "Version",
        "makeOfBaseVehicle" -> "BaseVehicleMake",
        "derivative"        -> "Derivative"
      )

      storedVehicle("MOTOR_CARAVAN", details).get(AddVehicleDetailsMotorCaravanPage(vehicleNumber)) mustBe
        Some(
          AddVehicleDetailsMotorCaravan(
            make = "Make",
            bodyType = "BodyType",
            model = "Model",
            version = "Version",
            makeOfBaseVehicle = "BaseVehicleMake",
            derivative = "Derivative"
          )
        )
    }

    "must rehydrate the agricultural tractor details" in {
      val details = Json.obj("make" -> "Make", "seriesModel" -> "Model", "versionDerivative" -> "Derivative", "brakeHorsePower" -> "100")

      storedVehicle("AGRICULTURAL_TRACTOR", details).get(AddVehicleDetailsAgriculturalTractorPage(vehicleNumber)) mustBe
        Some(AddVehicleDetailsAgriculturalTractor("Make", "Model", "Derivative", "100"))
    }

    "must rehydrate the contractors plant details" in {
      val details = Json.obj("make" -> "Make", "seriesModel" -> "Model", "versionDerivative" -> "Derivative")

      storedVehicle("CONTRACTORS_PLANT", details).get(AddVehicleDetailsContractorsPlantPage(vehicleNumber)) mustBe
        Some(AddVehicleDetailsContractorsPlant("Make", "Model", "Derivative"))
    }

    "must rehydrate every vehicle the draft holds" in {
      val draft = draftWith(
        Map(
          "supplier/1/vehicle/1/type"    -> DraftNotificationSection(Some(supplierTypeSection)),
          "supplier/1/vehicle/1/details" -> DraftNotificationSection(Some(carDetailsSection)),
          "supplier/2/vehicle/2/type"    -> DraftNotificationSection(Some(supplierTypeSection)),
          "supplier/2/vehicle/2/details" -> DraftNotificationSection(Some(carDetailsSection))
        )
      )
      val result = UserDataService.storeVehicleTypeAndDetailsPages(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.vehicleSupplierNumber(VehicleNumber(1)) mustBe Some(SupplierNumber(1))
      result.vehicleSupplierNumber(VehicleNumber(2)) mustBe Some(SupplierNumber(2))
      result.get(AddVehicleDetailsCarPage(VehicleNumber(1))) mustBe defined
      result.get(AddVehicleDetailsCarPage(VehicleNumber(2))) mustBe defined
    }

    "must keep the answers already in the session for that vehicle" in {
      val answers = emptyUserAnswers
        .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
        .unsafeSet(VehicleIdentificationNumberPage(vehicleNumber), "1ABCD2E03FG456789")
      val result = UserDataService
        .storeVehicleTypeAndDetailsPages(draftWithSupplierVehicle(supplierTypeSection, carDetailsSection), answers, stubSessionRepository())
        .futureValue

      result.get(VehicleIdentificationNumberPage(vehicleNumber)) mustBe Some("1ABCD2E03FG456789")
      result.get(AddVehicleTypePage(vehicleNumber)) mustBe Some(AddVehicleType.Car)
    }

    "must leave answers unchanged when the draft has no vehicle sections" in {
      val result =
        UserDataService.storeVehicleTypeAndDetailsPages(draftWith(Map.empty), emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(AllVehiclesQuery) mustBe None
    }
  }

  private def contextFor(selectedClient: Option[AgentSelectedClient] = None, userType: NovaUserType = NovaUserType.PrivateIndividual): UserContext =
    UserContext(
      userType = userType,
      selectedClient = selectedClient,
      notDeregistered = true,
      isAgentWithClientNoEnrolments = false,
      agentHasVatAgentEnrolment = false,
      isForBusinessUse = false
    )

  "UserDataService.storeSupplierSelfSupplyPages" - {

    "must restore an agent's self-supply answer against the client question" in {
      val draft =
        draftWith(Map("supplier/1/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> true)))))

      val result = UserDataService
        .storeSupplierSelfSupplyPages(
          draft,
          emptyUserAnswers,
          stubSessionRepository(),
          contextFor(Some(AgentSelectedClient("100000001", Some("ABC Ltd"))), NovaUserType.Agent)
        )
        .futureValue

      result.get(UseClientDetailsAsSupplierPage(SupplierNumber(1))) mustBe Some(true)
      result.get(UsePurchaserDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
    }

    val selfNotifyingAnswers: UserAnswers =
      emptyUserAnswers.unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.Purchaser)

    val onBehalfOfPurchaserAnswers: UserAnswers =
      emptyUserAnswers.unsafeSet(NotifyingAsPurchaserPage, PurchaserOrOnBehalf.OnBehalfOfPurchaser)

    "must rehydrate UsePersonalDetailsAsSupplierPage for a single supplier when notifying as the purchaser" in {
      val draft =
        draftWith(Map("supplier/1/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> true)))))
      val result = UserDataService.storeSupplierSelfSupplyPages(draft, selfNotifyingAnswers, stubSessionRepository(), contextFor()).futureValue

      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe Some(true)
      result.get(UsePurchaserDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
    }

    "must rehydrate UsePersonalDetailsAsSupplierPage for every supplier the draft holds when notifying as the purchaser" in {
      val draft = draftWith(
        Map(
          "supplier/1/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> true))),
          "supplier/2/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> false)))
        )
      )
      val result = UserDataService.storeSupplierSelfSupplyPages(draft, selfNotifyingAnswers, stubSessionRepository(), contextFor()).futureValue

      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe Some(true)
      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(2))) mustBe Some(false)
    }

    "must rehydrate UsePurchaserDetailsAsSupplierPage for a single supplier when notifying on behalf of the purchaser" in {
      val draft =
        draftWith(Map("supplier/1/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> true)))))
      val result = UserDataService.storeSupplierSelfSupplyPages(draft, onBehalfOfPurchaserAnswers, stubSessionRepository(), contextFor()).futureValue

      result.get(UsePurchaserDetailsAsSupplierPage(SupplierNumber(1))) mustBe Some(true)
      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
    }

    "must rehydrate UsePurchaserDetailsAsSupplierPage for every supplier the draft holds when notifying on behalf of the purchaser" in {
      val draft = draftWith(
        Map(
          "supplier/1/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> true))),
          "supplier/2/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> false)))
        )
      )
      val result = UserDataService.storeSupplierSelfSupplyPages(draft, onBehalfOfPurchaserAnswers, stubSessionRepository(), contextFor()).futureValue

      result.get(UsePurchaserDetailsAsSupplierPage(SupplierNumber(1))) mustBe Some(true)
      result.get(UsePurchaserDetailsAsSupplierPage(SupplierNumber(2))) mustBe Some(false)
    }

    "must rehydrate UsePurchaserDetailsAsSupplierPage when NotifyingAsPurchaserPage has not been answered (agent without a client)" in {
      val draft =
        draftWith(Map("supplier/1/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> true)))))
      val result = UserDataService.storeSupplierSelfSupplyPages(draft, emptyUserAnswers, stubSessionRepository(), contextFor()).futureValue

      result.get(UsePurchaserDetailsAsSupplierPage(SupplierNumber(1))) mustBe Some(true)
      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
    }

    "must rehydrate UsePersonalDetailsAsSupplierPage (notifier details) for a VAT-reg org when self-supplying" in {
      val draft =
        draftWith(Map("supplier/1/self-supply" -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> true)))))
      val result = UserDataService
        .storeSupplierSelfSupplyPages(draft, emptyUserAnswers, stubSessionRepository(), contextFor(userType = NovaUserType.VatRegisteredOrganisation))
        .futureValue

      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe Some(true)
      result.get(UsePurchaserDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
    }

    "must ignore the fixed SectionId.SupplierSelfSupply key, which never appears in a real draft" in {
      val draft  = draftWith(Map(SectionId.SupplierSelfSupply -> DraftNotificationSection(Some(Json.obj("areYouSelfSupplying" -> true)))))
      val result = UserDataService.storeSupplierSelfSupplyPages(draft, selfNotifyingAnswers, stubSessionRepository(), contextFor()).futureValue

      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
    }

    "must leave answers unchanged when the section has no data" in {
      val draft  = draftWith(Map("supplier/1/self-supply" -> DraftNotificationSection(None)))
      val result = UserDataService.storeSupplierSelfSupplyPages(draft, selfNotifyingAnswers, stubSessionRepository(), contextFor()).futureValue

      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
    }

    "must leave answers unchanged when the draft has no supplier sections" in {
      val result =
        UserDataService.storeSupplierSelfSupplyPages(draftWith(Map.empty), selfNotifyingAnswers, stubSessionRepository(), contextFor()).futureValue

      result.get(UsePersonalDetailsAsSupplierPage(SupplierNumber(1))) mustBe None
    }
  }

  "UserDataService.storeVehiclesSectionStatusPage" - {

    "must mark NotYetSaved when the draft has no vehicle-related sections at all" in {
      val result =
        UserDataService.storeVehiclesSectionStatusPage(draftWith(Map.empty), emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.NotYetSaved)
    }

    "must mark Completed once a single supplier/vehicle group has all three formDataIds" in {
      val draft = draftWith(
        Map(
          "supplier/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Completed)
    }

    "must mark Completed once a single import/vehicle group has all three formDataIds" in {
      val draft = draftWith(
        Map(
          "import/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "import/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "import/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Completed)
    }

    "must mark Incomplete when a vehicle group exists but is missing one of the three formDataIds" in {
      val draft = draftWith(
        Map(
          "supplier/1/vehicle/1/type"    -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/details" -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Incomplete)
    }

    "must mark Incomplete when one vehicle is complete but another has only been saved on C-AVD1.0" in {
      val draft = draftWith(
        Map(
          "supplier/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/2/details"                -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Incomplete)
    }

    "must mark Incomplete when a new supplier has been saved without any vehicles" in {
      val draft = draftWith(
        Map(
          "supplier/1/details"                          -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj())),
          "supplier/2/details"                          -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Incomplete)
    }

    "must mark Incomplete when a new self-supplying supplier has been saved without any vehicles" in {
      val draft = draftWith(
        Map(
          "supplier/1/details"                          -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj())),
          "supplier/2/self-supply"                      -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Incomplete)
    }

    "must mark Incomplete when a new import has been saved without any vehicles" in {
      val draft = draftWith(
        Map(
          "import/1/details"                          -> DraftNotificationSection(Some(Json.obj())),
          "import/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "import/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "import/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj())),
          "import/2/details"                          -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Incomplete)
    }

    "must mark Incomplete when only a supplier has been saved" in {
      val draft = draftWith(
        Map(
          "supplier/1/details"     -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/self-supply" -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Incomplete)
    }

    "must mark Completed when every supplier has complete vehicles" in {
      val draft = draftWith(
        Map(
          "supplier/1/details"                          -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj())),
          "supplier/2/details"                          -> DraftNotificationSection(Some(Json.obj())),
          "supplier/2/vehicle/2/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "supplier/2/vehicle/2/details"                -> DraftNotificationSection(Some(Json.obj())),
          "supplier/2/vehicle/2/additional-information" -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Completed)
    }

    "must ignore deleted vehicle sections that have no data" in {
      val draft = draftWith(
        Map(
          "supplier/1/details"                          -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/2/type"                   -> DraftNotificationSection(None),
          "supplier/1/vehicle/2/details"                -> DraftNotificationSection(None)
        )
      )
      val result = UserDataService.storeVehiclesSectionStatusPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Completed)
    }
  }

  "UserDataService.storeSavedSectionsPage" - {

    "must store the task list sections that have data in the draft" in {
      val draft = draftWith(
        Map(
          SectionId.NotifierDetails  -> DraftNotificationSection(Some(Json.obj())),
          SectionId.NotifierAddress  -> DraftNotificationSection(None),
          SectionId.InitialQuestions -> DraftNotificationSection(Some(Json.obj()))
        )
      )
      val result = UserDataService.storeSavedSectionsPage(draft, emptyUserAnswers, stubSessionRepository()).futureValue

      result.get(SavedSectionsPage) mustBe Some(Set(SectionId.NotifierDetails))
    }

    "must keep the sections already saved in this session" in {
      val draft   = draftWith(Map(SectionId.NotifierDetails -> DraftNotificationSection(Some(Json.obj()))))
      val answers = emptyUserAnswers.unsafeSet(SavedSectionsPage, Set(SectionId.PurchaserAddress))
      val result  = UserDataService.storeSavedSectionsPage(draft, answers, stubSessionRepository()).futureValue

      result.get(SavedSectionsPage) mustBe Some(Set(SectionId.PurchaserAddress, SectionId.NotifierDetails))
    }
  }

  "UserDataService.determineAndUpdateStatus" - {

    val service = new UserDataServiceImpl(stubSessionRepository(), mock[NovaImportsBackendConnector])

    val userContext = UserContext(
      userType = NovaUserType.PrivateIndividual,
      selectedClient = None,
      notDeregistered = true,
      isAgentWithClientNoEnrolments = false,
      agentHasVatAgentEnrolment = false,
      isForBusinessUse = false
    )

    val answeredDetails = emptyUserAnswers
      .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
      .unsafeSet(NameDetailsPage, NameDetails("Mr", "John", "Smith"))
      .unsafeSet(PhoneNumberPage, ContactNumbers(Some("01234567890"), None))
      .unsafeSet(EmailAddressPage, "john@example.com")

    "must mark your details Incomplete when they are answered but not saved yet" in {
      service.determineAndUpdateStatus(answeredDetails, userContext)(SectionId.NotifierDetails) mustBe SectionStatus.Incomplete
    }

    "must mark your details Completed once they have been saved" in {
      val answers = answeredDetails.unsafeSet(SavedSectionsPage, Set(SectionId.NotifierDetails))
      service.determineAndUpdateStatus(answers, userContext)(SectionId.NotifierDetails) mustBe SectionStatus.Completed
    }

    "must mark the purchaser sections Incomplete when they are answered but not saved yet" in {
      val answers = emptyUserAnswers
        .unsafeSet(PurchaserNamePage, NameDetails("Mr", "John", "Smith"))
        .unsafeSet(PurchaserAddressPage, Address(lines = List("12 High Street"), postcode = None, country = Country("GB", "United Kingdom")))
      val statuses = service.determineAndUpdateStatus(answers, userContext)

      statuses(SectionId.PurchaserDetails) mustBe SectionStatus.Incomplete
      statuses(SectionId.PurchaserAddress) mustBe SectionStatus.Incomplete
    }

    "must leave the vehicles status as stored" in {
      val answers = emptyUserAnswers.unsafeSet(VehiclesSectionStatusPage, SectionStatus.Completed)
      service.determineAndUpdateStatus(answers, userContext)(SectionId.Vehicles) mustBe SectionStatus.Completed
    }
  }

  private val contactNumbers = ContactNumbers(Some("01234567890"), None)
  private val gb             = Country("GB", "United Kingdom")
  private val sampleAddress  = Address(lines = List("12 High Street", "Reading"), postcode = Some("RE12 9GC"), country = gb)

  "UserDataService.privateIndividual" - {

    "must mark the purchaser details section Completed when a purchaser name is present" in {
      val answers = emptyUserAnswers.unsafeSet(PurchaserNamePage, NameDetails("Mr", "John", "Smith"))
      UserDataService.privateIndividual(answers)(SectionId.PurchaserDetails) mustBe SectionStatus.Completed
    }

    "must mark the purchaser details section Completed when a purchaser business name is present" in {
      val answers = emptyUserAnswers.unsafeSet(PurchaserBusinessNamePage, "Acme Trading Ltd")
      UserDataService.privateIndividual(answers)(SectionId.PurchaserDetails) mustBe SectionStatus.Completed
    }

    "must mark the purchaser details section NotYetSaved when no purchaser name is present" in {
      UserDataService.privateIndividual(emptyUserAnswers)(SectionId.PurchaserDetails) mustBe SectionStatus.NotYetSaved
    }

    "must mark the purchaser address section Completed when a purchaser address is stored" in {
      val answers = emptyUserAnswers
        .unsafeSet(IsPurchaserAddressInTheUkPage, true)
        .unsafeSet(PurchaserAddressPage, sampleAddress)
      UserDataService.privateIndividual(answers)(SectionId.PurchaserAddress) mustBe SectionStatus.Completed
    }

    "must mark the purchaser address section Incomplete when the in-UK question is answered but no address is stored yet" in {
      val answers = emptyUserAnswers.unsafeSet(IsPurchaserAddressInTheUkPage, true)
      UserDataService.privateIndividual(answers)(SectionId.PurchaserAddress) mustBe SectionStatus.Incomplete
    }

    "must mark the purchaser address section NotYetSaved when the in-UK question is unanswered" in {
      UserDataService.privateIndividual(emptyUserAnswers)(SectionId.PurchaserAddress) mustBe SectionStatus.NotYetSaved
    }

    "must mark the notifier address section Completed when an address is stored" in {
      val answers = emptyUserAnswers.unsafeSet(AddressPage, sampleAddress)
      UserDataService.privateIndividual(answers)(SectionId.NotifierAddress) mustBe SectionStatus.Completed
    }

    "must mark the notifier address section Incomplete when no address is stored" in {
      UserDataService.privateIndividual(emptyUserAnswers)(SectionId.NotifierAddress) mustBe SectionStatus.Incomplete
    }

    "must mark the notifier details section Completed for a private individual with name, phone and email" in {
      val answers = emptyUserAnswers
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .unsafeSet(NameDetailsPage, NameDetails("Mr", "John", "Smith"))
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "john@example.com")
      UserDataService.privateIndividual(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Completed
    }

    "must mark the notifier details section Incomplete for a business user with phone and email but no business name" in {
      val answers = emptyUserAnswers
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "acme@example.com")
      UserDataService.privateIndividual(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Incomplete
    }

    "must mark the notifier details section Completed for a business user with a business name, phone and email" in {
      val answers = emptyUserAnswers
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
        .unsafeSet(BusinessNamePage, "Acme Trading Ltd")
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "acme@example.com")
      UserDataService.privateIndividual(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Completed
    }

    "must mark the notifier details section Incomplete for a private individual with phone and email but no name" in {
      val answers = emptyUserAnswers
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "jane@example.com")
      UserDataService.privateIndividual(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Incomplete
    }

    "must mark the notifier details section NotYetSaved when name, phone and email are all absent" in {
      UserDataService.privateIndividual(emptyUserAnswers)(SectionId.NotifierDetails) mustBe SectionStatus.NotYetSaved
    }

    "must mark the notifier details section Incomplete when only some details are present" in {
      val answers = emptyUserAnswers.unsafeSet(PhoneNumberPage, contactNumbers)
      UserDataService.privateIndividual(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Incomplete
    }

    "must read the Vehicles section status from VehiclesSectionStatusPage, defaulting to NotYetSaved when absent" in {
      UserDataService.privateIndividual(emptyUserAnswers)(SectionId.Vehicles) mustBe SectionStatus.NotYetSaved

      val answers = emptyUserAnswers.unsafeSet(VehiclesSectionStatusPage, SectionStatus.Completed)
      UserDataService.privateIndividual(answers)(SectionId.Vehicles) mustBe SectionStatus.Completed
    }
  }

  "UserDataService.agentWithoutClient" - {

    "must mark the notifier details section Completed with only phone and email (no name required)" in {
      val answers = emptyUserAnswers
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "agent@example.com")
      UserDataService.agentWithoutClient(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Completed
    }

    "must mark the notifier details section NotYetSaved when both phone and email are absent" in {
      UserDataService.agentWithoutClient(emptyUserAnswers)(SectionId.NotifierDetails) mustBe SectionStatus.NotYetSaved
    }

    "must mark the notifier details section Incomplete when only phone is present" in {
      val answers = emptyUserAnswers.unsafeSet(PhoneNumberPage, contactNumbers)
      UserDataService.agentWithoutClient(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Incomplete
    }

    "must mark the notifier address section NotYetSaved" in {
      val answers = emptyUserAnswers.unsafeSet(AddressPage, sampleAddress)
      UserDataService.agentWithoutClient(answers)(SectionId.NotifierAddress) mustBe SectionStatus.NotYetSaved
    }

    "must include the purchaser details section, Completed when a purchaser name is present" in {
      val answers = emptyUserAnswers.unsafeSet(PurchaserNamePage, NameDetails("Mr", "John", "Smith"))
      UserDataService.agentWithoutClient(answers)(SectionId.PurchaserDetails) mustBe SectionStatus.Completed
    }

    "must include the purchaser address section, NotYetSaved when unanswered" in {
      UserDataService.agentWithoutClient(emptyUserAnswers)(SectionId.PurchaserAddress) mustBe SectionStatus.NotYetSaved
    }

    "must read the Vehicles section status from VehiclesSectionStatusPage" in {
      val answers = emptyUserAnswers.unsafeSet(VehiclesSectionStatusPage, SectionStatus.Incomplete)
      UserDataService.agentWithoutClient(answers)(SectionId.Vehicles) mustBe SectionStatus.Incomplete
    }
  }

  "UserDataService.nonVatAgentWithoutClient" - {

    "for a private individual answer, NotifierDetails is Completed only when phone, email and name are present" in {
      val answers = emptyUserAnswers
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "agent@example.com")
        .unsafeSet(NameDetailsPage, NameDetails("Mr", "John", "Smith"))
      UserDataService.nonVatAgentWithoutClient(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Completed
    }

    "for a private individual answer, NotifierDetails is Incomplete when the name is missing" in {
      val answers = emptyUserAnswers
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "agent@example.com")
      UserDataService.nonVatAgentWithoutClient(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Incomplete
    }

    "for a business answer, NotifierDetails is Completed with phone and email and no name" in {
      val answers = emptyUserAnswers
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "agent@example.com")
      UserDataService.nonVatAgentWithoutClient(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Completed
    }

    "for a business answer, NotifierDetails is Incomplete when a stray name is present" in {
      val answers = emptyUserAnswers
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)
        .unsafeSet(PhoneNumberPage, contactNumbers)
        .unsafeSet(EmailAddressPage, "agent@example.com")
        .unsafeSet(NameDetailsPage, NameDetails("Mr", "John", "Smith"))
      UserDataService.nonVatAgentWithoutClient(answers)(SectionId.NotifierDetails) mustBe SectionStatus.Incomplete
    }

    "NotifierDetails is NotYetSaved when notifier answers are all unset" in {
      UserDataService.nonVatAgentWithoutClient(emptyUserAnswers)(SectionId.NotifierDetails) mustBe SectionStatus.NotYetSaved
    }

    "NotifierAddress is NotYetSaved for a non-VAT agent" in {
      val answers = emptyUserAnswers.unsafeSet(AddressPage, sampleAddress)
      UserDataService.nonVatAgentWithoutClient(answers)(SectionId.NotifierAddress) mustBe SectionStatus.NotYetSaved
    }
  }

  "UserDataService.storeInitialQuestionsPages" - {

    val vatOrgContext = UserContext(
      userType = NovaUserType.VatRegisteredOrganisation,
      selectedClient = None,
      notDeregistered = true,
      isAgentWithClientNoEnrolments = false,
      agentHasVatAgentEnrolment = false,
      isForBusinessUse = false
    )

    def draftWithInitialQuestions(section: JsObject): DraftNotification =
      draftWith(Map(SectionId.InitialQuestions -> DraftNotificationSection(Some(section))))

    "must restore VehicleBusinessUsePage as false for a VAT-registered organisation whose saved answer was private use" in {
      val section = Json.obj(
        "bringingVehicleNI"             -> true,
        "bringingVehicleBusiness"       -> false,
        "bringingVehicleBusinessNeeded" -> true,
        "registered"                    -> true
      )

      val result = UserDataService
        .storeInitialQuestionsPages(draftWithInitialQuestions(section), emptyUserAnswers, stubSessionRepository(), vatOrgContext)
        .futureValue

      result.get(VehicleBusinessUsePage) mustBe Some(false)
    }

    "must restore VehicleBusinessUsePage as true for a VAT-registered organisation whose saved answer was business use" in {
      val section = Json.obj(
        "bringingVehicleNI"             -> true,
        "bringingVehicleBusiness"       -> true,
        "bringingVehicleBusinessNeeded" -> true,
        "registered"                    -> true
      )

      val result = UserDataService
        .storeInitialQuestionsPages(draftWithInitialQuestions(section), emptyUserAnswers, stubSessionRepository(), vatOrgContext)
        .futureValue

      result.get(VehicleBusinessUsePage) mustBe Some(true)
    }

    "must not derive VehicleBusinessUsePage from bringingVehicleBusinessNeeded alone - that flag only says the question was needed, not what the answer was" in {
      val section = Json.obj(
        "bringingVehicleNI"             -> true,
        "bringingVehicleBusinessNeeded" -> true,
        "registered"                    -> true
      )

      val result = UserDataService
        .storeInitialQuestionsPages(draftWithInitialQuestions(section), emptyUserAnswers, stubSessionRepository(), vatOrgContext)
        .futureValue

      result.get(VehicleBusinessUsePage) mustBe None
    }
  }

  "UserDataService.storeVehicleAdditionalInformationPages" - {

    val v = VehicleNumber(1)

    def repositoryAcceptingSet(): SessionRepository = {
      val repo = mock[SessionRepository]
      when(repo.set(any())).thenReturn(Future.successful(true))
      repo
    }

    val supplierVehicleAnswers = emptyUserAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1)))
    val importVehicleAnswers   = emptyUserAnswers.unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("importNumber" -> 1)))

    val oneVehicleSection = Json.obj(
      "oneOrMultipleVehicls"     -> "One",
      "vehicleIdNumber"          -> "1ABCD2E03FG456789",
      "confirmVehicleIdNumber"   -> "1ABCD2E03FG456789",
      "notificationReference"    -> "NOVA26E123456",
      "mileage"                  -> "25000",
      "mileageUnits"             -> "MILES",
      "pricePaidForVehicleEntry" -> "15000",
      "currencyUsed"             -> "EUR"
    )

    "must restore the C-AVD3.0 answers for a supplier vehicle that is in the session" in {
      val draft  = draftWith(Map("supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(oneVehicleSection))))
      val result = UserDataService.storeVehicleAdditionalInformationPages(draft, supplierVehicleAnswers, repositoryAcceptingSet()).futureValue

      result.get(NumberOfVehiclesPage(v)) mustBe Some(NumberOfVehicles(OneMultiVehicle.One, None))
      result.get(VehicleIdentificationNumberPage(v)) mustBe Some("1ABCD2E03FG456789")
      result.get(NotificationReferencePage(v)) mustBe Some("NOVA26E123456")
      result.get(MileagePage(v)) mustBe Some(Mileage(MileageUnit.MILES, "25000"))
      result.get(TotalAmountPaidPage(v)) mustBe Some("15000")
      result.get(PaymentCurrencyPage(v)) mustBe Some("EUR")
    }

    "must restore the AVD10.2a, AVD10.3 and AVD10.6 to AVD10.9 answers" in {
      val section = oneVehicleSection ++ Json.obj(
        "currentRegistrationNumber"    -> "AB12 CDE",
        "dateArrivedInUk"              -> "27/03/2026",
        "leftOrRightHand"              -> "LHD",
        "totalValueOfOptions"          -> "1200",
        "businessUnableToReclaimVat"   -> true,
        "vehicleSoldUnderMarginScheme" -> false
      )
      val draft  = draftWith(Map("supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(section))))
      val result = UserDataService.storeVehicleAdditionalInformationPages(draft, supplierVehicleAnswers, repositoryAcceptingSet()).futureValue

      result.get(VehicleRegistrationNumberKnownPage(v)) mustBe Some(true)
      result.get(VehicleRegistrationNumberPage(v)) mustBe Some("AB12 CDE")
      result.get(DateOfArrivalPage(v)) mustBe Some(LocalDate.of(2026, 3, 27))
      result.get(LeftOrRightHandDrivePage(v)) mustBe Some(LeftOrRightHandDrive.LHD)
      result.get(TotalValueOfOptionsPage(v)) mustBe Some("1200")
      result.get(CouldNotClaimVatPage(v)) mustBe Some(true)
      result.get(VatMarginSchemePage(v)) mustBe Some(false)
    }

    "must restore the commodity code for an import vehicle and ignore an unreadable arrival date" in {
      val section = oneVehicleSection ++ Json.obj("commodityCode" -> "8703123456", "dateArrivedInUk" -> "2026-03-27")
      val draft   = draftWith(Map("import/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(section))))
      val result  = UserDataService.storeVehicleAdditionalInformationPages(draft, importVehicleAnswers, repositoryAcceptingSet()).futureValue

      result.get(CommodityCodePage(v)) mustBe Some("8703123456")
      result.get(DateOfArrivalPage(v)) mustBe None
    }

    "must restore the answers for an import vehicle that is in the session" in {
      val draft  = draftWith(Map("import/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(oneVehicleSection))))
      val result = UserDataService.storeVehicleAdditionalInformationPages(draft, importVehicleAnswers, repositoryAcceptingSet()).futureValue

      result.get(MileagePage(v)) mustBe Some(Mileage(MileageUnit.MILES, "25000"))
    }

    "must restore the VIN and more than one vehicle with no count for a multiplied vehicle" in {
      val section =
        Json.obj("oneOrMultipleVehicls" -> "Multiple", "vehicleIdNumber" -> "VIN00000000000001", "mileage" -> "10", "mileageUnits" -> "KM")
      val draft  = draftWith(Map("supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(section))))
      val result = UserDataService.storeVehicleAdditionalInformationPages(draft, supplierVehicleAnswers, repositoryAcceptingSet()).futureValue

      result.get(NumberOfVehiclesPage(v)) mustBe Some(NumberOfVehicles(OneMultiVehicle.More, None))
      result.get(VehicleIdentificationNumberPage(v)) mustBe Some("VIN00000000000001")
      result.get(MileagePage(v)) mustBe Some(Mileage(MileageUnit.KM, "10"))
    }

    "must restore AVD10.0 as more than one vehicle with the count of 10 when the vehicle has a count saved" in {
      val section = Json.obj("oneOrMultipleVehicls" -> "Multiple", "vehicleIdNumber" -> "VIN00000000000001")
      val draft   = draftWith(
        Map(
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(section)),
          "supplier/1/vehicle/1/multiple-vehicles"      -> DraftNotificationSection(Some(Json.obj("numberOfVehiclesToMultiply" -> 10)))
        )
      )
      val result = UserDataService.storeVehicleAdditionalInformationPages(draft, supplierVehicleAnswers, repositoryAcceptingSet()).futureValue

      result.get(NumberOfVehiclesPage(v)) mustBe Some(NumberOfVehicles(OneMultiVehicle.More, Some(10)))
      result.get(VehicleIdentificationNumberPage(v)) mustBe Some("VIN00000000000001")
    }

    "must restore the VIN for a vehicle saved from a spreadsheet" in {
      val section = Json.obj(
        "vehicleIdNumber"        -> "1ABCD2E03FG456789",
        "confirmVehicleIdNumber" -> "1ABCD2E03FG456789"
      )
      val draft  = draftWith(Map("supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(section))))
      val result = UserDataService.storeVehicleAdditionalInformationPages(draft, supplierVehicleAnswers, repositoryAcceptingSet()).futureValue

      result.get(VehicleIdentificationNumberPage(v)) mustBe Some("1ABCD2E03FG456789")
    }

    "must restore the VAT relief answer and reason" in {
      val section = oneVehicleSection ++ Json.obj("areYouClaimingRelief" -> true, "reasonForClaimingRelief" -> "RETURNED_GOODS_RELIEF")
      val draft   = draftWith(Map("supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(section))))
      val result  = UserDataService.storeVehicleAdditionalInformationPages(draft, supplierVehicleAnswers, repositoryAcceptingSet()).futureValue

      result.get(VatReliefPage(v)) mustBe Some(true)
      result.get(VatReliefReasonPage(v)) mustBe Some(VatReliefReason.ReturnedGoodsRelief)
    }

    "must leave the session untouched when the vehicle is not in the session for that supplier or import" in {
      val repo  = mock[SessionRepository]
      val draft = draftWith(
        Map(
          "supplier/2/vehicle/1/additional-information" -> DraftNotificationSection(Some(oneVehicleSection)),
          "import/1/vehicle/1/additional-information"   -> DraftNotificationSection(Some(oneVehicleSection))
        )
      )
      val result = UserDataService.storeVehicleAdditionalInformationPages(draft, supplierVehicleAnswers, repo).futureValue

      result mustBe supplierVehicleAnswers
      org.mockito.Mockito.verify(repo, org.mockito.Mockito.never()).set(any())
    }
  }

  "UserDataService.retrieveAndStoreDraftNotification" - {

    implicit val hc: HeaderCarrier = HeaderCarrier()

    val testUserContext = UserContext(
      userType = NovaUserType.PrivateIndividual,
      selectedClient = None,
      notDeregistered = true,
      isAgentWithClientNoEnrolments = false,
      agentHasVatAgentEnrolment = false,
      isForBusinessUse = false
    )

    def serviceReturning(draft: DraftNotification): UserDataService = {
      val connector = mock[NovaImportsBackendConnector]
      when(connector.getDraftNotification(any())(using any[HeaderCarrier])).thenReturn(Future.successful(Right(draft)))
      new UserDataServiceImpl(stubSessionRepository(), connector)
    }

    def draftWithNotifier(section: JsObject): DraftNotification =
      draftWith(Map(SectionId.NotifierDetails -> DraftNotificationSection(Some(section))))

    val individualNotifier =
      Json.obj(
        "title"           -> "Mr",
        "firstName"       -> "John",
        "lastName"        -> "Smith",
        "emailAddress"    -> "john@example.com",
        "telephoneNumber" -> "01234567890"
      )

    val organisationNotifier =
      Json.obj(
        "emailAddress"    -> "acme@example.com",
        "telephoneNumber" -> "01234567890",
        "businessName"    -> "Acme Trading Ltd"
      )

    "must drop the stale notifier name re-hydrated from the draft when the user is now a business" in {
      val answers = emptyUserAnswers
        .unsafeSet(DraftIdPage, DraftId("1"))
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)

      val result = serviceReturning(draftWithNotifier(individualNotifier))
        .retrieveAndStoreDraftNotification(DraftId("1"), answers, testUserContext)
        .futureValue
        .value

      result.get(NameDetailsPage) mustBe None
      result.get(EmailAddressPage) mustBe Some("john@example.com")
      result.get(PhoneNumberPage) mustBe Some(contactNumbers)
    }

    "must drop a stale business name when the user is now a private individual" in {
      val answers = emptyUserAnswers
        .unsafeSet(DraftIdPage, DraftId("1"))
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)
        .unsafeSet(BusinessNamePage, "Old Business Ltd")

      val result =
        serviceReturning(draftWithNotifier(organisationNotifier))
          .retrieveAndStoreDraftNotification(DraftId("1"), answers, testUserContext)
          .futureValue
          .value

      result.get(BusinessNamePage) mustBe None
      result.get(EmailAddressPage) mustBe Some("acme@example.com")
      result.get(PhoneNumberPage) mustBe Some(contactNumbers)
    }

    "must write the business name from the draft to BusinessNamePage for a business" in {
      val answers = emptyUserAnswers
        .unsafeSet(DraftIdPage, DraftId("1"))
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.Business)

      val result = serviceReturning(draftWithNotifier(organisationNotifier ++ Json.obj("businessName" -> "Company 1 Ltd")))
        .retrieveAndStoreDraftNotification(DraftId("1"), answers, testUserContext)
        .futureValue
        .value

      result.get(BusinessNamePage) mustBe Some("Company 1 Ltd")
    }

    "must write supplier 1 and skip supplier 2 when all supplier 2 sections have no data" in {
      val supplier1Details = Json.obj(
        "supplierBusinessIndividual" -> "business",
        "supplierBusinessName"       -> "Supplier Company 1 Ltd",
        "addressLine1"               -> "1 High Street",
        "addressLine2"               -> "Town",
        "country"                    -> "FR",
        "isSupplierVatReg"           -> false
      )
      val draft = draftWith(
        Map(
          "supplier/1/details"     -> DraftNotificationSection(Some(supplier1Details)),
          "supplier/2/details"     -> DraftNotificationSection(None),
          "supplier/2/self-supply" -> DraftNotificationSection(None)
        )
      )

      val result = serviceReturning(draft)
        .retrieveAndStoreDraftNotification(DraftId("1"), emptyUserAnswers.unsafeSet(DraftIdPage, DraftId("1")), testUserContext)
        .futureValue
        .value

      result.get(AllSuppliersQuery).map(_.keySet) mustBe Some(Set("1"))
    }

    "must keep the notifier name when it is consistent with the initial questions" in {
      val answers = emptyUserAnswers
        .unsafeSet(DraftIdPage, DraftId("1"))
        .unsafeSet(BusinessOrPrivatePage, BusinessOrPrivateIndividual.PrivateIndividual)

      val result = serviceReturning(draftWithNotifier(individualNotifier))
        .retrieveAndStoreDraftNotification(DraftId("1"), answers, testUserContext)
        .futureValue
        .value

      result.get(NameDetailsPage) mustBe Some(NameDetails("Mr", "John", "Smith"))
    }

    "must not fail when the user has no business-or-private answer" in {
      val answers = emptyUserAnswers
        .unsafeSet(DraftIdPage, DraftId("1"))
        .unsafeSet(VehicleBusinessUsePage, true)

      val result =
        serviceReturning(draftWithNotifier(organisationNotifier))
          .retrieveAndStoreDraftNotification(DraftId("1"), answers, testUserContext)
          .futureValue
          .value

      result.get(VehicleBusinessUsePage) mustBe Some(true)
      result.get(EmailAddressPage) mustBe Some("acme@example.com")
    }

    "must derive the Vehicles section status from the draft's vehicle sections as part of the full pipeline" in {
      val answers = emptyUserAnswers.unsafeSet(DraftIdPage, DraftId("1"))
      val draft   = draftWith(
        Map(
          SectionId.NotifierDetails                     -> DraftNotificationSection(Some(individualNotifier)),
          "supplier/1/vehicle/1/type"                   -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/details"                -> DraftNotificationSection(Some(Json.obj())),
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(Some(Json.obj()))
        )
      )

      val result = serviceReturning(draft)
        .retrieveAndStoreDraftNotification(DraftId("1"), answers, testUserContext)
        .futureValue
        .value

      result.get(VehiclesSectionStatusPage) mustBe Some(SectionStatus.Completed)
    }

    "must load a spreadsheet vehicle into the session with its VIN as part of the full pipeline" in {
      val answers = emptyUserAnswers.unsafeSet(DraftIdPage, DraftId("1"))
      val draft   = draftWith(
        Map(
          "supplier/1/vehicle/1/type" -> DraftNotificationSection(
            Some(Json.obj("vehicleType" -> "CAR", "doYouHaveAPurchaseInvoice" -> true, "dateRoadUseKnown" -> false))
          ),
          "supplier/1/vehicle/1/details" -> DraftNotificationSection(
            Some(Json.obj("make" -> "Make", "model" -> "Model", "derivative" -> "Derivative", "trim" -> "Trim", "bodyType" -> "BodyType"))
          ),
          "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(
            Some(Json.obj("vehicleIdNumber" -> "1ABCD2E03FG456789", "confirmVehicleIdNumber" -> "1ABCD2E03FG456789"))
          )
        )
      )

      val result = serviceReturning(draft)
        .retrieveAndStoreDraftNotification(DraftId("1"), answers, testUserContext)
        .futureValue
        .value

      result.vehicleSupplierNumber(VehicleNumber(1)) mustBe Some(SupplierNumber(1))
      result.get(AddVehicleDetailsCarPage(VehicleNumber(1))) mustBe Some(AddVehicleDetailsCar("Make", "Model", "Derivative", "Trim", "BodyType"))
      result.get(VehicleIdentificationNumberPage(VehicleNumber(1))) mustBe Some("1ABCD2E03FG456789")
    }
  }

  "UserDataService.clearAndReloadDraftNotification" - {

    implicit val hc: HeaderCarrier = HeaderCarrier()

    val testUserContext = UserContext(
      userType = NovaUserType.PrivateIndividual,
      selectedClient = None,
      notDeregistered = true,
      isAgentWithClientNoEnrolments = false,
      agentHasVatAgentEnrolment = false,
      isForBusinessUse = false
    )

    val supplier1Details = Json.obj(
      "supplierBusinessIndividual" -> "business",
      "supplierBusinessName"       -> "Supplier Company 1 Ltd",
      "addressLine1"               -> "1 Street",
      "addressLine2"               -> "Town",
      "country"                    -> "FR",
      "isSupplierVatReg"           -> false
    )

    val draft = draftWith(Map("supplier/1/details" -> DraftNotificationSection(Some(supplier1Details))))

    def serviceReturning(repo: SessionRepository, draftResult: Either[GetDraftNotificationError, DraftNotification]): UserDataService = {
      val connector = mock[NovaImportsBackendConnector]
      when(connector.getDraftNotification(any())(using any[HeaderCarrier])).thenReturn(Future.successful(draftResult))
      new UserDataServiceImpl(repo, connector)
    }

    def startedDraft(repo: SessionRepository): UserAnswers = {
      val captor = ArgumentCaptor.forClass(classOf[UserAnswers])
      verify(repo).startDraft(eqTo("id"), captor.capture(), eqTo(DraftId("1")))
      captor.getValue
    }

    "must replace the session with the draft's answers" in {
      val repo = stubSessionRepository()

      val result = serviceReturning(repo, Right(draft))
        .clearAndReloadDraftNotification("id", DraftId("1"), testUserContext)
        .futureValue
        .value

      startedDraft(repo).data mustBe Json.obj()
      result.get(AllSuppliersQuery).map(_.keySet) mustBe Some(Set("1"))
    }

    "must keep the agent's selected client" in {
      val repo            = stubSessionRepository()
      val client          = AgentSelectedClient("123456789", Some("Company 1 Ltd"))
      val agentWithClient = testUserContext.copy(userType = NovaUserType.Agent, selectedClient = Some(client))

      serviceReturning(repo, Right(draft)).clearAndReloadDraftNotification("id", DraftId("1"), agentWithClient).futureValue

      val started = startedDraft(repo)
      started.data.keys mustBe Set(AgentSelectedClientPage.toString)
      started.get(AgentSelectedClientPage) mustBe Some(client)
    }

    "must return the error and leave the session unchanged when the draft is not found" in {
      val repo = stubSessionRepository()

      val result = serviceReturning(repo, Left(GetDraftNotificationError.NotFound))
        .clearAndReloadDraftNotification("id", DraftId("1"), testUserContext)
        .futureValue

      result.left.value mustBe GetDraftNotificationError.NotFound
      verify(repo, never()).startDraft(any[String], any[UserAnswers], any[DraftId])
    }
  }

  "UserDataService.reloadVehicle" - {

    implicit val hc: HeaderCarrier = HeaderCarrier()

    val supplierNumber = SupplierNumber(1)
    val vehicleNumber  = VehicleNumber(1)
    val vin            = "1ABCD2E03FG456789"

    val savedVehicle = Map(
      "supplier/1/vehicle/1/type" -> DraftNotificationSection(
        Some(Json.obj("vehicleType" -> "CAR", "doYouHaveAPurchaseInvoice" -> false, "dateRoadUseKnown" -> false))
      ),
      "supplier/1/vehicle/1/details" -> DraftNotificationSection(
        Some(Json.obj("make" -> "Ford", "model" -> "Focus", "derivative" -> "1.0", "trim" -> "ST", "bodyType" -> "Hatchback"))
      ),
      "supplier/1/vehicle/1/additional-information" -> DraftNotificationSection(
        Some(Json.obj("vehicleIdNumber" -> vin, "mileage" -> "25000", "mileageUnits" -> "MILES"))
      )
    )

    val motorcycle = AddVehicleDetailsMotorcycle("Honda", "GL1200", "1200i", "Gold Wing", "Tourer", "Touring", "Manual", "Petrol", "1200")

    val unconfirmed = emptyUserAnswers
      .unsafeSet(DraftVersionIdPage, 3L)
      .unsafeSet(AllVehiclesQuery, Map("1" -> Json.obj("supplierNumber" -> 1), "2" -> Json.obj("supplierNumber" -> 1)))
      .unsafeSet(AddVehicleTypePage(vehicleNumber), AddVehicleType.Motorcycle)
      .unsafeSet(AddVehicleDetailsMotorcyclePage(vehicleNumber), motorcycle)
      .unsafeSet(VehicleIdentificationNumberPage(vehicleNumber), vin)
      .unsafeSet(MileagePage(vehicleNumber), Mileage(MileageUnit.MILES, "99999"))
      .unsafeSet(VehicleIdentificationNumberPage(VehicleNumber(2)), "2ABCD2E03FG456789")

    def serviceReturning(repo: SessionRepository, draftResult: Either[GetDraftNotificationError, DraftNotification]): UserDataService = {
      val connector = mock[NovaImportsBackendConnector]
      when(connector.getDraftNotification(any())(using any[HeaderCarrier])).thenReturn(Future.successful(draftResult))
      new UserDataServiceImpl(repo, connector)
    }

    "must replace the vehicle's answers with FormP's, dropping pages FormP does not have" in {
      val draft  = draftWith(savedVehicle).copy(versionId = Some(5L))
      val repo   = stubSessionRepository()
      val result = serviceReturning(repo, Right(draft)).reloadVehicle(DraftId("1"), vehicleNumber, unconfirmed).futureValue.value

      result.get(AddVehicleTypePage(vehicleNumber)) mustBe Some(AddVehicleType.Car)
      result.get(AddVehicleDetailsCarPage(vehicleNumber)) mustBe Some(AddVehicleDetailsCar("Ford", "Focus", "1.0", "ST", "Hatchback"))
      result.get(AddVehicleDetailsMotorcyclePage(vehicleNumber)) mustBe None
      result.get(MileagePage(vehicleNumber)) mustBe Some(Mileage(MileageUnit.MILES, "25000"))
      result.get(VehicleIdentificationNumberPage(vehicleNumber)) mustBe Some(vin)
      result.vehicleSupplierNumber(vehicleNumber) mustBe Some(supplierNumber)
      result.get(DraftVersionIdPage) mustBe Some(5L)
      verify(repo).set(result)
    }

    "must leave other vehicles unchanged" in {
      val result = serviceReturning(stubSessionRepository(), Right(draftWith(savedVehicle)))
        .reloadVehicle(DraftId("1"), vehicleNumber, unconfirmed)
        .futureValue
        .value

      result.get(VehicleIdentificationNumberPage(VehicleNumber(2))) mustBe Some("2ABCD2E03FG456789")
    }

    "must leave the session unchanged when FormP has no type section for the vehicle" in {
      val repo   = stubSessionRepository()
      val draft  = draftWith(savedVehicle.map { case (id, section) => id.replace("vehicle/1/", "vehicle/2/") -> section })
      val result = serviceReturning(repo, Right(draft)).reloadVehicle(DraftId("1"), vehicleNumber, unconfirmed).futureValue.value

      result mustBe unconfirmed
      verify(repo, never()).set(any())
    }

    "must return the error and leave the session unchanged when the draft is not found" in {
      val repo   = stubSessionRepository()
      val result = serviceReturning(repo, Left(GetDraftNotificationError.NotFound))
        .reloadVehicle(DraftId("1"), vehicleNumber, unconfirmed)
        .futureValue

      result.left.value mustBe GetDraftNotificationError.NotFound
      verify(repo, never()).set(any())
    }
  }
}

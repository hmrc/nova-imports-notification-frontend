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

package models.responses

import base.SpecBase
import org.scalatest.BeforeAndAfterAll
import play.api.Application
import play.api.i18n.{Lang, Messages, MessagesApi}

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

class ValidationErrorSpec extends SpecBase with BeforeAndAfterAll {

  val app: Application = applicationBuilder().build()

  private val messagesApi: MessagesApi = app.injector.instanceOf[MessagesApi]
  private val en: Messages             = messages(app)
  private val cy: Messages             = messagesApi.preferred(Seq(Lang("cy")))

  private val spreadsheetErrorKeys: Set[String] = messagesApi.messages("en").keySet.filter(_.startsWith("spreadsheetErrors."))

  private def welshCopy(keys: Iterable[String]): Map[String, String] = keys.map(key => key -> cy(key, "30")).toMap

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  "ValidationError.label" - {

    "must strip the row index and map a known field key to its question text" in {
      ValidationError("item[0]", "error").label(using en) mustBe "Item number"
      ValidationError("make[0]", "error").label(using en) mustBe "Make"
      ValidationError("make[12]", "error").label(using en) mustBe "Make"
      ValidationError("vin[3]", "error").label(using en) mustBe "Vehicle identification number (VIN)"
      ValidationError("supplierBusinessPrivate[0]", "error").label(using en) mustBe "Is the supplier a business or private individual?"
      ValidationError("addressLine1[0]", "error").label(using en) mustBe "Address line 1"
      ValidationError("importEntryNumber[0]", "error").label(using en) mustBe "Import entry number"
      ValidationError("lcvBodyType[0]", "error").label(using en) mustBe "Light commercial vehicle body type"
      ValidationError("bodyType[0]", "error").label(using en) mustBe "Body type"
    }

    "must label heavyCommercialVehicleType and cabType errors with the spreadsheet field names" in {
      ValidationError("heavyCommercialVehicleType[0]", "error").label(using en) mustBe "Heavy commercial vehicle type"
      ValidationError("cabType[0]", "error").label(using en) mustBe "Cab type"
    }

    "must label seriesModel and versionDerivative errors as Series model and Version derivative" in {
      ValidationError("seriesModel[0]", "error").label(using en) mustBe "Series model"
      ValidationError("versionDerivative[0]", "error").label(using en) mustBe "Version derivative"
    }

    "must label a spreadsheetType error as Spreadsheet type" in {
      ValidationError("spreadsheetType", "error").label(using en) mustBe "Spreadsheet type"
    }

    "must label fields in Welsh" in {
      ValidationError("make[0]", "error").label(using cy) mustBe "Gwneuthuriad"
      ValidationError("spreadsheetType", "error").label(using cy) mustBe "Math o daenlen"
      ValidationError("item[0]", "error").label(using cy) mustBe "Rhif yr eitem"
      ValidationError("caravanBody[0]", "error").label(using cy) mustBe "Corff y garafán fodur"
    }

    "must fall back to the field key with the index stripped when the key is not recognised" in {
      ValidationError("somethingUnexpected[0]", "error").label(using en) mustBe "somethingUnexpected"
      ValidationError("somethingUnexpected[0]", "error").label(using cy) mustBe "somethingUnexpected"
    }

    "must fall back to the raw field key when it has no row index" in {
      ValidationError("file", "error").label(using en) mustBe "file"
      ValidationError("file", "error").label(using cy) mustBe "file"
    }
  }

  "spreadsheetErrors messages" - {

    "must map validation error keys to their English copy" in {
      val expectedCopy = List(
        "spreadsheetErrors.common.vin.error.required"               -> "Enter the vehicle identification number",
        "spreadsheetErrors.acquisition.addressLine1.error.required" -> "Enter address line 1, typically the building and street",
        "spreadsheetErrors.acquisition.reasonForClaimingRelief.error.invalid" -> "Enter either modified_for_disabled_passenger or subject_to_relief_for_charity",
        "spreadsheetErrors.import.importEntryNumber.error.required" -> "Enter the import entry number",
        "spreadsheetErrors.import.reasonForClaimingRelief.error.invalid" -> "The reason must be one of: Modified_for_disabled_passenger, subject_to_relief_for_charity, returned_goods_relief, inherited_goods or transfer_of_residence",
        "spreadsheetErrors.car.make.error.required" -> "Enter the make, for example Land Rover",
        "spreadsheetErrors.car.make.error.invalid" -> "The make must not include special characters such as #, $, ^, `, {, |, }, ~, or accented letters such as è",
        "spreadsheetErrors.lightCommercial.make.error.required"            -> "Enter the make, for example Ford",
        "spreadsheetErrors.heavyCommercial.cabType.error.required"         -> "Enter the cab type, sleeper cab",
        "spreadsheetErrors.agriculturalTractor.seriesModel.error.required" -> "Enter the series model, for example 242B",
        "spreadsheetErrors.agriculturalTractor.seriesModel.error.length"   -> "The series model must be 50 characters or less",
        "spreadsheetErrors.agriculturalTractor.seriesModel.error.invalid" -> "The series model must not include special characters such as #, $, ^, `, {, |, }, ~, or accented letters such as è",
        "spreadsheetErrors.motorCaravan.caravanVersion.error.required" -> "Enter the motor caravan version, for example Voyager 685FB 4 berth",
        "spreadsheetErrors.motorcycle.style.error.required"            -> "Enter the style of motorcycle, for example a tourer",
        "spreadsheetErrors.constructionVehicle.make.error.required"    -> "Enter the make, for example Caterpillar (CAT)",
        "spreadsheetErrors.template.error.invalid" -> "The spreadsheet you are attempting to attach is not based on the template required. Please amend your entry.",
        "spreadsheetErrors.spreadsheetType.error.acquisition" -> "You must download and use the spreadsheet for vehicles bought from the EU into Northern Ireland",
        "spreadsheetErrors.spreadsheetType.error.import" -> "You must download and use the spreadsheet for vehicles bought from outside the UK into Great Britain, or from outside the EU into Northern Ireland"
      )

      expectedCopy.map { case (key, _) => key -> en(key) } mustBe expectedCopy
    }

    "must substitute the motor caravan body length argument" in {
      en("spreadsheetErrors.motorCaravan.caravanBody.error.length", "30") mustBe "The motor caravan body must be 30 characters or less"
      en("spreadsheetErrors.motorCaravan.caravanBody.error.length", "100") mustBe "The motor caravan body must be 100 characters or less"
    }

    "must define every spreadsheetErrors key in Welsh" in {
      spreadsheetErrorKeys -- messagesApi.messages("cy").keySet mustBe empty
      spreadsheetErrorKeys must not be empty
    }

    "must render every spreadsheetErrors key in English and Welsh without MessageFormat syntax" in {
      val unsafeRenderings = for {
        languageMessages <- List(en, cy)
        key              <- spreadsheetErrorKeys.toList.sorted
        rendered = languageMessages(key, "30")
        if rendered == key || rendered.contains("''") || rendered.contains("'{'") || rendered.contains("'}'")
      } yield (languageMessages.lang.code, key, rendered)

      unsafeRenderings mustBe empty
    }
  }

  "Welsh copy" - {

    "must define the Welsh copy for fields on both acquisition and import spreadsheets" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.common.item.error.invalid" -> "Mae rhif yr eitem wedi cael ei newid. Defnyddiwch y rhif gwreiddiol o’r templed taenlen",
        "spreadsheetErrors.common.notificationReference.error.required" -> "Nodwch gyfeirnod yr hysbysiad",
        "spreadsheetErrors.common.notificationReference.error.invalid" -> "Mae’n rhaid i gyfeirnod yr hysbysiad fod yn 13 o gymeriadau, gan ddechrau gyda NOVA, ac yna 2 ddigid ar gyfer y flwyddyn, y llythyren E a 6 rhif. Er enghraifft, NOVA26E123456",
        "spreadsheetErrors.common.vin.error.required" -> "Nodwch rif adnabod y cerbyd",
        "spreadsheetErrors.common.vin.error.invalid" -> "Mae’n rhaid i rif adnabod y cerbyd fod yn 17 o gymeriadau neu lai gan ddefnyddio 0 (zero) ar gyfer O neu Q, a defnyddio I ar gyfer 1 (un). Er enghraifft, 1ABCD2E03FG456789",
        "spreadsheetErrors.common.dateArrivedInUk.error.required" -> "Nodwch y dyddiad y cyrhaeddodd y cerbyd y DU",
        "spreadsheetErrors.common.dateArrivedInUk.error.invalid" -> "Nodwch y dyddiad y cyrhaeddodd y cerbyd y DU yn y fformat cywir. Mae’n rhaid i’r dyddiad fod heddiw neu yn y gorffennol",
        "spreadsheetErrors.common.mileage.error.required" -> "Nodwch y pellter teithio, er enghraifft 10000",
        "spreadsheetErrors.common.mileage.error.invalid" -> "Nodwch y pellter teithio gan ddefnyddio rhifau yn unig. Mae’n rhaid i hyn fod yn 6 o gymeriadau neu lai.",
        "spreadsheetErrors.common.mileageUnits.error.required"         -> "Nodwch uned y pellter teithio",
        "spreadsheetErrors.common.mileageUnits.error.invalid"          -> "Nodwch uned y pellter teithio yn y fformat cywir",
        "spreadsheetErrors.common.leftOrRightHandDrive.error.required" -> "Nodwch a yw’r cerbyd yn LHD neu’n RHD",
        "spreadsheetErrors.common.leftOrRightHandDrive.error.invalid"  -> "Nodwch LHD neu RHD",
        "spreadsheetErrors.common.pricePaid.error.required" -> "Nodwch y cyfanswm a dalwyd am y cerbyd, er enghraifft 1200. Os cafodd y cerbyd ei etifeddu neu ei roi fel rhodd, nodwch 0 (sero)",
        "spreadsheetErrors.common.pricePaid.error.invalid" -> "Nodwch y cyfanswm a dalwyd am y cerbyd gan ddefnyddio rhifau cyfan yn unig. Mae’n rhaid i hyn fod yn 14 o gymeriadau neu lai",
        "spreadsheetErrors.common.knownDateFirstRegistered.error.required" -> "Nodwch a ydych yn gwybod ar ba ddyddiad y cofrestrwyd y cerbyd gyntaf ar gyfer ei ddefnyddio ar y ffordd.",
        "spreadsheetErrors.common.knownDateFirstRegistered.error.invalid" -> "Nodwch Y neu y am ‘Iawn’, neu N neu n am ‘Na’.",
        "spreadsheetErrors.common.countryOfFirstRegistration.error.invalid" -> "Nodwch god y wlad, sy’n 2 lythyren, lle y cafodd y cerbyd ei gofrestru am y tro cyntaf. Er enghraifft, nodwch CN ar gyfer Tsieina",
        "spreadsheetErrors.common.dateOfFirstRegistration.error.invalid" -> "Nodwch y dyddiad y cafodd y cerbyd ei gofrestru am y tro cyntaf yn y fformat cywir. Mae’n rhaid i’r dyddiad fod heddiw neu yn y gorffennol",
        "spreadsheetErrors.common.claimingVatRelief.error.required"      -> "Nodwch a ydych yn hawlio rhyddhad am y cerbyd",
        "spreadsheetErrors.common.claimingVatRelief.error.invalid"       -> "Nodwch Y neu y am ‘Iawn’, neu N neu n am ‘Na’.",
        "spreadsheetErrors.common.reasonForClaimingRelief.error.invalid" -> "Enter the reason for claiming VAT relief for the vehicle",
        "spreadsheetErrors.acquisition.currency.error.required"          -> "Nodwch yr arian cyfred a ddefnyddiwyd i dalu am y cerbyd",
        "spreadsheetErrors.acquisition.currency.error.invalid" -> "Nodwch god yr arian cyfred, sy’n 3 llythyren, a ddefnyddiwyd i dalu am y cerbyd. Er enghraifft, nodwch USD ar gyfer doler yr Unol Daleithiau",
        "spreadsheetErrors.import.currency.error.required" -> "Nodwch yr arian cyfred a ddefnyddiwyd i dalu am y cerbyd",
        "spreadsheetErrors.import.currency.error.invalid" -> "Nodwch god yr arian cyfred, sy’n 3 llythyren, a ddefnyddiwyd i dalu am y cerbyd. Er enghraifft, nodwch USD ar gyfer doler yr Unol Daleithiau",
        "spreadsheetErrors.spreadsheetType.error.acquisition" -> "Mae’n rhaid i chi lawrlwytho a defnyddio’r daenlen ar gyfer cerbydau a brynwyd yn yr UE ac sy’n cael eu symud i Ogledd Iwerddon",
        "spreadsheetErrors.spreadsheetType.error.import" -> "Mae’n rhaid i chi lawrlwytho a defnyddio’r daenlen ar gyfer cerbydau a brynwyd o’r tu allan i’r DU ac sy’n cael eu symud i Brydain Fawr, neu gerbydau a brynwyd o’r tu allan i’r UE ac sy’n cael eu symud i Ogledd Iwerddon",
        "spreadsheetErrors.field.item"                  -> "Rhif yr eitem",
        "spreadsheetErrors.field.notificationReference" -> "Cyfeirnod yr hysbysiad",
        "spreadsheetErrors.field.vin"                   -> "Rhif Adnabod y Cerbyd (VIN)",
        "spreadsheetErrors.field.dateArrivedInUk"       -> "Dyddiad cyrraedd y DU",
        "spreadsheetErrors.field.mileage"               -> "Pellter teithio",
        "spreadsheetErrors.field.mileageUnits"          -> "Uned y pellter teithio",
        "spreadsheetErrors.field.leftOrRightHandDrive"  -> "A yw’r cerbyd â’r llyw ar y chwith (LHD) neu a yw’n gerbyd â’r llyw ar y dde (RHD)?",
        "spreadsheetErrors.field.pricePaid"             -> "Y pris a dalwyd am y cerbyd (gan gynnwys pob opsiwn)",
        "spreadsheetErrors.field.knownDateFirstRegistered" -> "A ydych yn gwybod ar ba ddyddiad y cofrestrwyd y cerbyd gyntaf ar gyfer ei ddefnyddio ar y ffordd?",
        "spreadsheetErrors.field.countryOfFirstRegistration" -> "Y wlad lle cofrestrwyd y cerbyd am y tro cyntaf",
        "spreadsheetErrors.field.dateOfFirstRegistration"    -> "Dyddiad cofrestru am y tro cyntaf",
        "spreadsheetErrors.field.claimingVatRelief"          -> "A ydych yn hawlio rhyddhad?",
        "spreadsheetErrors.field.reasonForClaimingRelief"    -> "Y rheswm dros hawlio rhyddhad",
        "spreadsheetErrors.field.currency"                   -> "Yr arian cyfred a ddefnyddiwyd",
        "spreadsheetErrors.field.spreadsheetType"            -> "Math o daenlen",
        "spreadsheetErrors.field.make"                       -> "Gwneuthuriad",
        "spreadsheetErrors.field.model"                      -> "Model",
        "spreadsheetErrors.field.derivative"                 -> "Deilliad",
        "spreadsheetErrors.field.trim"                       -> "Addurn",
        "spreadsheetErrors.field.seriesModel"                -> "Cyfres y model",
        "spreadsheetErrors.field.versionDerivative"          -> "Fersiwn y deilliad"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for acquisition-only fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.acquisition.supplierBusinessPrivate.error.required" -> "Nodwch a yw’r cyflenwr yn fusnes neu’n unigolyn preifat",
        "spreadsheetErrors.acquisition.supplierBusinessPrivate.error.invalid"  -> "Nodwch ‘business’ neu ‘private’",
        "spreadsheetErrors.acquisition.supplierBusinessName.error.required"    -> "Nodwch enw busnes y cyflenwr",
        "spreadsheetErrors.acquisition.supplierBusinessName.error.invalid" -> "Ni all enw busnes y cyflenwr gynnwys cymeriadau arbennig megis #, $, ^, ~, {, |, }, [, ]. Mae’n rhaid i hyn fod yn 160 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.supplierTitle.error.invalid" -> "Mae’n rhaid i deitl y cyflenwr gynnwys y llythrennau a i z, a chymeriadau arbennig megis cysylltnodau, bylchau, a chollnodau yn unig. Mae’n rhaid i hyn fod yn 20 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.supplierFirstName.error.invalid" -> "Mae’n rhaid i enw cyntaf y cyflenwr gynnwys y llythrennau a i z, y rhifau 0 i 9, a chymeriadau arbennig megis cysylltnodau, atalnodau llawn, bylchau, a chollnodau yn unig. Mae’n rhaid i hyn fod yn 100 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.supplierLastName.error.invalid" -> "Mae’n rhaid i enw olaf y cyflenwr gynnwys y llythrennau a i z, y rhifau 0 i 9, a chymeriadau arbennig megis cysylltnodau, atalnodau llawn, bylchau, a chollnodau yn unig. Mae’n rhaid i hyn fod yn 100 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.postcode.error.invalid" -> "Nodwch y cod post gan ddefnyddio’r llythrennau a i z, y rhifau 0 i 9, a chymeriadau arbennig megis bylchau a chysylltnodau yn unig. Mae’n rhaid i hyn fod yn 10 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.country.error.invalid" -> "Nodwch god y wlad, sy’n 2 lythyren, yn y cyfeiriad. Er enghraifft, nodwch DE ar gyfer Yr Almaen",
        "spreadsheetErrors.acquisition.supplierVatRegistered.error.required" -> "Nodwch y wlad lle mae’r cyflenwr wedi’i gofrestru ar gyfer TAW",
        "spreadsheetErrors.acquisition.supplierVatRegistered.error.invalid"  -> "Nodwch Y neu y am ‘Iawn’, neu N neu n am ‘Na’.",
        "spreadsheetErrors.acquisition.euMemberState.error.invalid" -> "Nodwch god y wlad, sy’n 2 lythyren ar gyfer y wlad yn yr UE lle mae’r cyflenwr wedi cofrestru ar gyfer TAW. Er enghraifft, nodwch DE ar gyfer Yr Almaen",
        "spreadsheetErrors.acquisition.supplierVatNumber.error.invalid" -> "Nodwch rif cofrestru TAW y cwmni gan ddefnyddio’r llythrennau a i z a’r rhifau 0 i 9 yn unig. Mae’n rhaid i hwn fod rhwng 2 a 12 o gymeriadau, yn dibynnu ar y wlad lle mae’r cyflenwr wedi’i gofrestru ar gyfer TAW",
        "spreadsheetErrors.acquisition.dateMadeAvailable.error.invalid" -> "Nodwch y dyddiad pan oedd y car ar gael i chi am y tro cyntaf yn y fformat cywir",
        "spreadsheetErrors.acquisition.purchaseInvoice.error.required" -> "Nodwch a oes gennych anfoneb brynu ar gyfer y cerbyd hwn",
        "spreadsheetErrors.acquisition.purchaseInvoice.error.invalid"  -> "Nodwch Y neu y am ‘Iawn’, neu N neu n am ‘Na’.",
        "spreadsheetErrors.acquisition.noPurchaseInvoiceReason.error.invalid" -> "Ni all y rheswm hwn gynnwys cymeriadau arbennig megis #, $, ^, `, {, |, }, ~, neu unrhyw lythrennau acennog megis ô. Mae’n rhaid i hyn fod yn 160 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.purchaseInvoiceDate.error.required"   -> "Nodwch ddyddiad yr anfoneb brynu ar gyfer y cerbyd hwn",
        "spreadsheetErrors.acquisition.purchaseInvoiceDate.error.invalid"    -> "Nodwch ddyddiad yr anfoneb brynu yn y fformat cywir",
        "spreadsheetErrors.acquisition.purchaseInvoiceNumber.error.required" -> "Nodwch rif yr anfoneb brynu ar gyfer y cerbyd hwn",
        "spreadsheetErrors.acquisition.purchaseInvoiceNumber.error.invalid" -> "Nodwch rif yr anfoneb brynu gan ddefnyddio’r llythrennau a i z, y rhifau 0-9, a chymeriadau arbennig megis cysylltnodau, comas, collnodau, /. Mae’n rhaid i hyn fod yn 20 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.currentRegistrationNumber.error.invalid" -> "Nodwch rif cofrestru presennol y cerbyd, megis ABC12DE, BC12 DEF neu 12-AB-34. Mae’n rhaid i hyn fod yn 12 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.totalValueOfOptions.error.required" -> "Nodwch gyfanswm gwerth yr opsiynau ar gyfer y cerbyd, er enghraifft 12000. Os nad oes ychwanegiadau dewisol, nodwch 0 (sero)",
        "spreadsheetErrors.acquisition.totalValueOfOptions.error.invalid" -> "Nodwch gyfanswm yr opsiynau ar gyfer y cerbyd gan ddefnyddio rhifau cyfan yn unig. Mae’n rhaid i hyn fod yn 14 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.obtainedFromUnableToReclaimVat.error.required" -> "Nodwch a gafwyd y cerbyd gan fusnes nad oedd modd iddo hawlio’r TAW mewnbwn yn ôl ar y pryniant",
        "spreadsheetErrors.acquisition.obtainedFromUnableToReclaimVat.error.invalid" -> "Nodwch Y neu y am ‘Iawn’, neu N neu n am ‘Na’.",
        "spreadsheetErrors.acquisition.soldUnderMarginScheme.error.required" -> "Nodwch a werthwyd y cerbyd i chi gan fasnachwr sydd wedi cofrestru ar gyfer TAW o dan y Cynllun Gorswm TAW",
        "spreadsheetErrors.acquisition.soldUnderMarginScheme.error.invalid" -> "Nodwch Y neu y am ‘Iawn’, neu N neu n am ‘Na’.",
        "spreadsheetErrors.acquisition.reasonForClaimingRelief.error.invalid" -> "Nodwch naill ai ‘modified_for_disabled_passenger’ neu ‘subject_to_relief_for_charity’",
        "spreadsheetErrors.acquisition.addressLine1.error.required" -> "Nodwch linell 1 y cyfeiriad (enw’r adeilad a’r stryd gan amlaf)",
        "spreadsheetErrors.acquisition.addressLine1.error.invalid" -> "Nodwch linell 1 y cyfeiriad gan ddefnyddio’r llythrennau a i z, y rhifau 0 i 9, a chymeriadau arbennig megis cysylltnodau, atalnodau llawn, comas, bylchau, collnodau, /, & yn unig. Mae’n rhaid i hyn fod yn 34 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.addressLine2.error.required" -> "Nodwch linell 2 y cyfeiriad",
        "spreadsheetErrors.acquisition.addressLine2.error.invalid" -> "Nodwch linell 2 y cyfeiriad gan ddefnyddio’r llythrennau a i z, y rhifau 0 i 9, a chymeriadau arbennig megis cysylltnodau, atalnodau llawn, comas, bylchau, collnodau, /, & yn unig. Mae’n rhaid i hyn fod yn 34 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.addressLine3.error.invalid" -> "Nodwch linell 3 y cyfeiriad gan ddefnyddio’r llythrennau a i z, y rhifau 0 i 9, a chymeriadau arbennig megis cysylltnodau, atalnodau llawn, comas, bylchau, collnodau, /, & yn unig. Mae’n rhaid i hyn fod yn 34 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.addressLine4.error.invalid" -> "Nodwch linell 4 y cyfeiriad gan ddefnyddio’r llythrennau a i z, y rhifau 0 i 9, a chymeriadau arbennig megis cysylltnodau, atalnodau llawn, comas, bylchau, collnodau, /, & yn unig. Mae’n rhaid i hyn fod yn 34 o gymeriadau neu lai",
        "spreadsheetErrors.acquisition.addressLine5.error.invalid" -> "Nodwch linell 5 y cyfeiriad gan ddefnyddio’r llythrennau a i z, y rhifau 0 i 9, a chymeriadau arbennig megis cysylltnodau, atalnodau llawn, comas, bylchau, collnodau, /, & yn unig. Mae’n rhaid i hyn fod yn 34 o gymeriadau neu lai",
        "spreadsheetErrors.field.supplierBusinessPrivate"   -> "A yw’r cyflenwr yn fusnes neu’n unigolyn preifat?",
        "spreadsheetErrors.field.supplierBusinessName"      -> "Enw busnes y cyflenwr",
        "spreadsheetErrors.field.supplierTitle"             -> "Teitl y cyflenwr",
        "spreadsheetErrors.field.supplierFirstName"         -> "Enw cyntaf y cyflenwr",
        "spreadsheetErrors.field.supplierLastName"          -> "Enw olaf y cyflenwr",
        "spreadsheetErrors.field.postcode"                  -> "Cod post",
        "spreadsheetErrors.field.country"                   -> "Gwlad",
        "spreadsheetErrors.field.supplierVatRegistered"     -> "A yw’r cyflenwr wedi cofrestru ar gyfer TAW?",
        "spreadsheetErrors.field.euMemberState"             -> "Aelod-wladwriaeth yr UE lle mae’r cyflenwr wedi cofrestru ar gyfer TAW",
        "spreadsheetErrors.field.supplierVatNumber"         -> "Rhif cofrestru TAW",
        "spreadsheetErrors.field.dateMadeAvailable"         -> "Y dyddiad pan oedd y cerbyd ar gael am y tro cyntaf",
        "spreadsheetErrors.field.purchaseInvoice"           -> "A oes gennych anfoneb brynu ar gyfer y cerbyd hwn?",
        "spreadsheetErrors.field.noPurchaseInvoiceReason"   -> "Os nad oes gennych anfoneb brynu, rhowch reswm",
        "spreadsheetErrors.field.purchaseInvoiceDate"       -> "Dyddiad yr anfoneb brynu",
        "spreadsheetErrors.field.purchaseInvoiceNumber"     -> "Rhif yr anfoneb brynu",
        "spreadsheetErrors.field.currentRegistrationNumber" -> "Rhif cofrestru presennol y cerbyd",
        "spreadsheetErrors.field.totalValueOfOptions"       -> "Cyfanswm gwerth yr opsiynau",
        "spreadsheetErrors.field.obtainedFromUnableToReclaimVat" -> "A gafwyd y cerbyd gan fusnes nad oedd modd iddo hawlio’r TAW mewnbwn yn ôl ar y pryniant?",
        "spreadsheetErrors.field.soldUnderMarginScheme" -> "A werthwyd y cerbyd i chi gan fasnachwr sydd wedi cofrestru ar gyfer TAW o dan y Cynllun Gorswm?",
        "spreadsheetErrors.field.addressLine1" -> "Cyfeiriad – llinell 1",
        "spreadsheetErrors.field.addressLine2" -> "Cyfeiriad – llinell 2",
        "spreadsheetErrors.field.addressLine3" -> "Cyfeiriad – llinell 3",
        "spreadsheetErrors.field.addressLine4" -> "Cyfeiriad – llinell 4",
        "spreadsheetErrors.field.addressLine5" -> "Cyfeiriad – llinell 5"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for import-only fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.import.importEntryNumber.error.required" -> "Nodwch y rhif cofnod mewnforio",
        "spreadsheetErrors.import.importEntryNumber.error.invalid" -> "Mae’n rhaid i’r rhif cofnod mewnforio ddechrau gyda 2 ddigid i nodi’r flwyddyn, wedi’i ddilyn gan GB neu XI ac 14 o gymeriadau. Er enghraifft, 12GB3456ACD789EF21 neu 12XI3456ACD789EF21. Gall hefyd fod yn y fformat 123-456789A",
        "spreadsheetErrors.import.importEntryDate.error.required" -> "Nodwch ddyddiad y rhif cofnod mewnforio. Gellir dod o hyd i hwn yn 8 digid olaf y rhif cofnod mewnforio",
        "spreadsheetErrors.import.importEntryDate.error.invalid" -> "Nodwch ddyddiad y rhif cofnod mewnforio yn y fformat cywir. Mae’n rhaid i’r dyddiad fod heddiw neu yn y gorffennol",
        "spreadsheetErrors.import.commodityCode.error.required" -> "Nodwch y cod nwyddau, er enghraifft 2134 neu 8703123456",
        "spreadsheetErrors.import.commodityCode.error.invalid" -> "Nodwch y cod nwyddau gan ddefnyddio rhifau yn unig. Mae’n rhaid i hwn fod rhwng 4 ac 10 o gymeriadau",
        "spreadsheetErrors.import.reasonForClaimingRelief.error.invalid" -> "Mae’n rhaid i’ch rheswm fod yn un o’r canlynol: ‘Modified_for_disabled_passenger’, ‘subject_to_relief_for_charity’, ‘returned_goods_relief’, ‘inherited_goods’ neu ‘transfer_of_residence’",
        "spreadsheetErrors.field.importEntryNumber" -> "Rhif cofnod mewnforio",
        "spreadsheetErrors.field.importEntryDate"   -> "Newid dyddiad y rhif cofnod mewnforio",
        "spreadsheetErrors.field.commodityCode"     -> "Cod nwyddau"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for car fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.car.make.error.required" -> "Nodwch y gwneuthuriad, er enghraifft Land Rover",
        "spreadsheetErrors.car.make.error.length"   -> "Mae’n rhaid i’r gwneuthuriad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.car.make.error.invalid" -> "Ni all y gwneuthuriad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.car.model.error.required" -> "Nodwch y model, er enghraifft Discovery 4",
        "spreadsheetErrors.car.model.error.length"   -> "Mae’n rhaid i’r model fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.car.model.error.invalid" -> "Ni all y model gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.car.derivative.error.required" -> "Nodwch y deilliad, er enghraifft 3.0TD",
        "spreadsheetErrors.car.derivative.error.length"   -> "Mae’n rhaid i’r deilliad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.car.derivative.error.invalid" -> "Ni all y deilliad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.car.trim.error.required" -> "Nodwch yr addurn, er enghraifft XS",
        "spreadsheetErrors.car.trim.error.length"   -> "Mae’n rhaid i’r addurn fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.car.trim.error.invalid" -> "Ni all yr addurn gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.car.bodyType.error.required" -> "Nodwch y math o gorff, er enghraifft wagen orsaf",
        "spreadsheetErrors.car.bodyType.error.length"   -> "Mae’n rhaid i’r math o gorff fod yn 20 o gymeriadau neu lai",
        "spreadsheetErrors.car.bodyType.error.invalid" -> "Ni all y math o gorff gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.field.bodyType" -> "Math o gorff"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for light commercial vehicle fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.lightCommercial.make.error.required" -> "Nodwch y gwneuthuriad, er enghraifft Ford",
        "spreadsheetErrors.lightCommercial.make.error.length"   -> "Mae’n rhaid i’r gwneuthuriad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.lightCommercial.make.error.invalid" -> "Ni all y gwneuthuriad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.lightCommercial.model.error.required" -> "Nodwch y model, er enghraifft Tourneo Custom",
        "spreadsheetErrors.lightCommercial.model.error.length"   -> "Mae’n rhaid i’r model fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.lightCommercial.model.error.invalid" -> "Ni all y model gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.lightCommercial.derivative.error.required" -> "Nodwch y deilliad, er enghraifft 2.2TDCi",
        "spreadsheetErrors.lightCommercial.derivative.error.length"   -> "Mae’n rhaid i’r deilliad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.lightCommercial.derivative.error.invalid" -> "Ni all y deilliad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.lightCommercial.trim.error.required" -> "Nodwch yr addurn, er enghraifft 300 LWB Trend",
        "spreadsheetErrors.lightCommercial.trim.error.length"   -> "Mae’n rhaid i’r addurn fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.lightCommercial.trim.error.invalid" -> "Ni all yr addurn gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.lightCommercial.bodyType.error.required" -> "Nodwch y math o gorff masnachol ysgafn, er enghraifft Panel Van",
        "spreadsheetErrors.lightCommercial.bodyType.error.length" -> "Mae’n rhaid i’r math o gorff masnachol ysgafn fod yn 100 o gymeriadau neu lai",
        "spreadsheetErrors.lightCommercial.bodyType.error.invalid" -> "Ni all y math o gorff masnachol ysgafn gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.field.lcvBodyType" -> "Cerbyd â chorff masnachol ysgafn"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for heavy commercial vehicle fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.heavyCommercial.make.error.required" -> "Nodwch y gwneuthuriad, er enghraifft Renault Trucks",
        "spreadsheetErrors.heavyCommercial.make.error.length"   -> "Mae’n rhaid i’r gwneuthuriad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.heavyCommercial.make.error.invalid" -> "Ni all y gwneuthuriad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.heavyCommercial.model.error.required" -> "Nodwch y model, er enghraifft Magnum",
        "spreadsheetErrors.heavyCommercial.model.error.length"   -> "Mae’n rhaid i’r model fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.heavyCommercial.model.error.invalid" -> "Ni all y model gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.heavyCommercial.heavyCommercialVehicleType.error.required" -> "Nodwch y math o gorff masnachol trwm, er enghraifft tractor ag echel ‘midlifft’",
        "spreadsheetErrors.heavyCommercial.heavyCommercialVehicleType.error.length" -> "Mae’n rhaid i’r math o gorff masnachol trwm fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.heavyCommercial.heavyCommercialVehicleType.error.invalid" -> "Ni all y math o gorff masnachol trwm gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.heavyCommercial.cabType.error.required" -> "Nodwch y math o gab, er enghraifft cab cysgu",
        "spreadsheetErrors.heavyCommercial.cabType.error.length"   -> "Mae’n rhaid i’r math o gab fod yn 100 o gymeriadau neu lai",
        "spreadsheetErrors.heavyCommercial.cabType.error.invalid" -> "Ni all y math o gab gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.field.heavyCommercialVehicleType" -> "Cerbyd â chorff masnachol trwm",
        "spreadsheetErrors.field.cabType"                    -> "Math o gab"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for motorcycle fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.motorcycle.make.error.required" -> "Nodwch y gwneuthuriad, er enghraifft Honda",
        "spreadsheetErrors.motorcycle.make.error.length"   -> "Mae’n rhaid i’r gwneuthuriad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorcycle.make.error.invalid" -> "Ni all y gwneuthuriad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.motorcycle.model.error.required" -> "Nodwch y model, er enghraifft GL1200",
        "spreadsheetErrors.motorcycle.model.error.length"   -> "Mae’n rhaid i’r model fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorcycle.model.error.invalid" -> "Ni all y model gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.motorcycle.derivative.error.required" -> "Nodwch y deilliad, er enghraifft 1200i",
        "spreadsheetErrors.motorcycle.derivative.error.length"   -> "Mae’n rhaid i’r deilliad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorcycle.derivative.error.invalid" -> "Ni all y deilliad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.motorcycle.version.error.required" -> "Nodwch y fersiwn, er enghraifft Gold Wing Deluxe",
        "spreadsheetErrors.motorcycle.version.error.length"   -> "Mae’n rhaid i’r fersiwn fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorcycle.version.error.invalid" -> "Ni all y fersiwn gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.motorcycle.motorcycleType.error.required" -> "Nodwch y math o feic modur, er enghraifft beic modur y ffordd",
        "spreadsheetErrors.motorcycle.motorcycleType.error.length"   -> "Mae’n rhaid i’r math o feic modur fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorcycle.motorcycleType.error.invalid" -> "Ni all y math o feic modur gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.motorcycle.style.error.required" -> "Nodwch steil o feic modur, er enghraifft, carafán deithiol (‘tourer’)",
        "spreadsheetErrors.motorcycle.style.error.length"   -> "Mae’n rhaid i’r steil o feic modur fod yn 20 o gymeriadau neu lai",
        "spreadsheetErrors.motorcycle.style.error.invalid" -> "Ni all y steil o feic modur gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.motorcycle.transmissionType.error.required" -> "Nodwch y math o gêr, er enghraifft â llaw, awtomatig neu led-awtomatig",
        "spreadsheetErrors.motorcycle.transmissionType.error.length"   -> "Mae’n rhaid i’r math o gêr fod yn 30 o gymeriadau neu lai",
        "spreadsheetErrors.motorcycle.transmissionType.error.invalid" -> "Ni all y math o gêr gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.motorcycle.fuelType.error.required" -> "Nodwch y math o danwydd, er enghraifft trydan, hybrid neu betrol",
        "spreadsheetErrors.motorcycle.fuelType.error.length"   -> "Mae’n rhaid i’r math o danwydd fod yn 10 o gymeriadau neu lai",
        "spreadsheetErrors.motorcycle.fuelType.error.invalid" -> "Ni all y math o danwydd gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.motorcycle.engineSize.error.required" -> "Nodwch faint yr injan, er enghraifft 1000 neu 1000.12",
        "spreadsheetErrors.motorcycle.engineSize.error.invalid" -> "Nodwch faint yr injan mewn rhifau cyfan yn unig, neu rifau â 2 le degol. Mae’n rhaid i hyn fod yn 5 o gymeriadau neu lai cyn unrhyw bwynt degol.",
        "spreadsheetErrors.field.version"          -> "Fersiwn",
        "spreadsheetErrors.field.motorcycleType"   -> "Math o feic modur",
        "spreadsheetErrors.field.style"            -> "Steil o feic modur",
        "spreadsheetErrors.field.transmissionType" -> "Math o gêr",
        "spreadsheetErrors.field.fuelType"         -> "Math o danwydd",
        "spreadsheetErrors.field.engineSize"       -> "Maint yr injan"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for motor caravan fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.motorCaravan.caravanMake.error.required" -> "Nodwch wneuthuriad y garafán fodur, er enghraifft ‘Swift’",
        "spreadsheetErrors.motorCaravan.caravanMake.error.length"   -> "Mae’n rhaid i wneuthuriad y garafán fodur fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorCaravan.caravanMake.error.invalid" -> "Ni all gwneuthuriad y garafán fodur gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.motorCaravan.modelNameNumber.error.required" -> "Nodwch enw neu rif y model, er enghraifft ‘voyager’ neu ‘685 series’",
        "spreadsheetErrors.motorCaravan.modelNameNumber.error.length"   -> "Mae’n rhaid i enw neu rif y model fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorCaravan.modelNameNumber.error.invalid" -> "Ni all enw neu rif y model gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.motorCaravan.caravanVersion.error.required" -> "Nodwch fersiwn y garafán fodur, er enghraifft Voyager 685FB 4 berth",
        "spreadsheetErrors.motorCaravan.caravanVersion.error.length"   -> "Mae’n rhaid i fersiwn y garafán fodur fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorCaravan.caravanVersion.error.invalid" -> "Ni all fersiwn y garafán fodur gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.motorCaravan.caravanBody.error.required" -> "Nodwch beth yw corff y garafán fodur, er enghraifft ‘coachbuilt’",
        "spreadsheetErrors.motorCaravan.caravanBody.error.length"   -> "Mae’n rhaid i gorff y garafán fodur fod yn 30 o gymeriadau neu lai",
        "spreadsheetErrors.motorCaravan.caravanBody.error.invalid" -> "Ni all corff y garafán fodur gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.motorCaravan.makeOfBaseVehicle.error.required" -> "Nodwch wneuthuriad y cerbyd sylfaenol, er enghraifft ‘Fiat’",
        "spreadsheetErrors.motorCaravan.makeOfBaseVehicle.error.length" -> "Mae’n rhaid i wneuthuriad y cerbyd sylfaenol fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorCaravan.makeOfBaseVehicle.error.invalid" -> "Ni all gwneuthuriad y cerbyd sylfaenol gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.motorCaravan.derivative.error.required" -> "Nodwch y deilliad, er enghraifft 2.3TD",
        "spreadsheetErrors.motorCaravan.derivative.error.length"   -> "Mae’n rhaid i’r deilliad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.motorCaravan.derivative.error.invalid" -> "Ni all y deilliad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.field.caravanMake"       -> "Gwneuthuriad y garafán fodur",
        "spreadsheetErrors.field.modelNameNumber"   -> "Enw neu rif y model",
        "spreadsheetErrors.field.caravanVersion"    -> "Fersiwn y garafán fodur",
        "spreadsheetErrors.field.caravanBody"       -> "Corff y garafán fodur",
        "spreadsheetErrors.field.makeOfBaseVehicle" -> "Gwneuthuriad y cerbyd sylfaenol"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for agricultural tractor fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.agriculturalTractor.make.error.required" -> "Nodwch y gwneuthuriad, er enghraifft John Deere",
        "spreadsheetErrors.agriculturalTractor.make.error.length"   -> "Mae’n rhaid i’r gwneuthuriad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.agriculturalTractor.make.error.invalid" -> "Ni all y gwneuthuriad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.agriculturalTractor.seriesModel.error.required" -> "Nodwch gyfres y model, er enghraifft 242B",
        "spreadsheetErrors.agriculturalTractor.seriesModel.error.length"   -> "Mae’n rhaid i gyfres y model fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.agriculturalTractor.seriesModel.error.invalid" -> "Ni all cyfres y model gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.agriculturalTractor.versionDerivative.error.required" -> "Nodwch fersiwn y deilliad, enghraifft 5090M",
        "spreadsheetErrors.agriculturalTractor.versionDerivative.error.length"   -> "Mae’n rhaid i fersiwn y deilliad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.agriculturalTractor.versionDerivative.error.invalid" -> "Ni all fersiwn y deilliad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô",
        "spreadsheetErrors.agriculturalTractor.brakeHorsepower.error.required" -> "Nodwch y marchnerth brêc, er enghraifft 90 neu 240.75",
        "spreadsheetErrors.agriculturalTractor.brakeHorsepower.error.invalid" -> "Nodwch y marchnerth brêc mewn rhifau cyfan yn unig, neu rifau â 2 le degol. Mae’n rhaid i hyn fod yn 4 o gymeriadau neu lai cyn unrhyw bwynt degol.",
        "spreadsheetErrors.field.brakeHorsepower" -> "Marchnerth brêc (‘brake horsepower’)"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }

    "must define the Welsh copy for construction vehicle fields" in {
      val expectedWelsh = Map(
        "spreadsheetErrors.constructionVehicle.make.error.required" -> "Nodwch y gwneuthuriad, er enghraifft Caterpillar (CAT)",
        "spreadsheetErrors.constructionVehicle.make.error.length"   -> "Mae’n rhaid i’r gwneuthuriad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.constructionVehicle.make.error.invalid" -> "Ni all y gwneuthuriad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.constructionVehicle.seriesModel.error.required" -> "Nodwch gyfres y model, er enghraifft 242B",
        "spreadsheetErrors.constructionVehicle.seriesModel.error.length"   -> "Mae’n rhaid i gyfres y model fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.constructionVehicle.seriesModel.error.invalid" -> "Ni all cyfres y model gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel è",
        "spreadsheetErrors.constructionVehicle.versionDerivative.error.required" -> "Nodwch fersiwn y deilliad, enghraifft Series 3",
        "spreadsheetErrors.constructionVehicle.versionDerivative.error.length"   -> "Mae’n rhaid i fersiwn y deilliad fod yn 50 o gymeriadau neu lai",
        "spreadsheetErrors.constructionVehicle.versionDerivative.error.invalid" -> "Ni all fersiwn y deilliad gynnwys cymeriadau arbennig fel #, $, ^, `, {, |, }, ~, na unrhyw lythrennau acennog fel ô"
      )

      welshCopy(expectedWelsh.keys) mustBe expectedWelsh
    }
  }
}

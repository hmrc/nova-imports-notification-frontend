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

import play.api.i18n.Messages
import play.api.libs.json.*

final case class ValidationError(field: String, error: String, itemNumber: Option[Int] = None, args: List[String] = Nil) {
  def label(implicit messages: Messages): String = {
    val base = ValidationError.indexSuffix.replaceFirstIn(field, "")
    val key  = s"spreadsheetErrors.field.$base"
    if (messages.isDefinedAt(key)) messages(key) else base
  }
}

object ValidationError {
  implicit val reads: Reads[ValidationError] = Reads { json =>
    for {
      field      <- (json \ "field").validate[String]
      error      <- (json \ "error").validate[String]
      itemNumber <- (json \ "itemNumber").validateOpt[Int]
      args       <- (json \ "args").validateOpt[List[String]].map(_.getOrElse(Nil))
    } yield ValidationError(field, error, itemNumber, args)
  }

  private val indexSuffix = "\\[\\d+\\]$".r
}

final case class VehicleSummary(itemNumber: Option[Int], vin: Option[String], make: Option[String], model: Option[String])

object VehicleSummary {
  implicit val format: OFormat[VehicleSummary] = Json.format[VehicleSummary]
}

final case class UploadResultResponse(
  fileStatus: String,
  validationType: Option[String],
  vehicles: Seq[VehicleSummary],
  euVehicles: Seq[SpreadsheetEuVehicle],
  nonEuVehicles: Seq[SpreadsheetNonEuVehicle],
  agriculturalTractorEuVehicles: Seq[SpreadsheetAgriculturalTractorEuVehicle],
  agriculturalTractorNonEuVehicles: Seq[SpreadsheetAgriculturalTractorNonEuVehicle],
  motorCaravansEuVehicles: Seq[SpreadsheetMotorCaravansEuVehicle],
  motorCaravansNonEuVehicles: Seq[SpreadsheetMotorCaravansNonEuVehicle],
  heavyCommercialEuVehicles: List[SpreadsheetHeavyCommercialEuVehicle],
  heavyCommercialNonEuVehicles: List[SpreadsheetHeavyCommercialNonEuVehicle],
  motorcyclesEuVehicles: Seq[SpreadsheetMotorcyclesEuVehicle],
  motorcyclesNonEuVehicles: Seq[SpreadsheetMotorcyclesNonEuVehicle],
  constructionVehiclesEuVehicles: Seq[SpreadsheetConstructionVehiclesEuVehicle],
  constructionVehiclesNonEuVehicles: Seq[SpreadsheetConstructionVehiclesNonEuVehicle],
  errors: Seq[ValidationError],
  rawVinContent: Option[String] = None,
  kind: String = "SPREADSHEET"
)

object UploadResultResponse {

  private val euValidationTypes    = Set("CarsEu", "LightCommercialVehiclesEu")
  private val nonEuValidationTypes = Set("CarsNonEu", "LightCommercialVehiclesNonEu")

  implicit val reads: Reads[UploadResultResponse] = Reads { json =>
    for {
      fileStatus        <- (json \ "fileStatus").validate[String]
      validationType    <- (json \ "validationType").validateOpt[String]
      rawVehicleSummary <- (json \ "data" \ "vehicles").validateOpt[Seq[VehicleSummary]].map(_.getOrElse(Seq.empty))
      errors            <- (json \ "errors").validateOpt[Seq[ValidationError]].map(_.getOrElse(Seq.empty))
      rawVinContent     <- (json \ "rawVinContent").validateOpt[String]
      kind              <- (json \ "kind").validateOpt[String].map(_.getOrElse("SPREADSHEET"))
    } yield {
      val rawVehicles = (json \ "data" \ "vehicles").asOpt[Seq[JsValue]].getOrElse(Seq.empty)

      val euVehicles =
        if (validationType.exists(euValidationTypes.contains)) rawVehicles.flatMap(_.validate[SpreadsheetEuVehicle].asOpt)
        else Seq.empty

      val nonEuVehicles =
        if (validationType.exists(nonEuValidationTypes.contains)) rawVehicles.flatMap(_.validate[SpreadsheetNonEuVehicle].asOpt)
        else Seq.empty

      val agriculturalTractorEuVehicles =
        if (validationType.contains("AgriculturalTractorsEu")) rawVehicles.flatMap(_.validate[SpreadsheetAgriculturalTractorEuVehicle].asOpt)
        else Seq.empty

      val agriculturalTractorNonEuVehicles =
        if (validationType.contains("AgriculturalTractorsNonEu")) rawVehicles.flatMap(_.validate[SpreadsheetAgriculturalTractorNonEuVehicle].asOpt)
        else Seq.empty

      val motorCaravansEuVehicles =
        if (validationType.contains("MotorCaravansEu")) rawVehicles.flatMap(_.validate[SpreadsheetMotorCaravansEuVehicle].asOpt)
        else Seq.empty

      val motorCaravansNonEuVehicles =
        if (validationType.contains("MotorCaravansNonEu")) rawVehicles.flatMap(_.validate[SpreadsheetMotorCaravansNonEuVehicle].asOpt)
        else Seq.empty

      val heavyCommercialEuVehicles =
        if (validationType.contains("HeavyCommercialVehiclesEu")) rawVehicles.flatMap(_.validate[SpreadsheetHeavyCommercialEuVehicle].asOpt).toList
        else List.empty

      val heavyCommercialNonEuVehicles =
        if (validationType.contains("HeavyCommercialVehiclesNonEu"))
          rawVehicles.flatMap(_.validate[SpreadsheetHeavyCommercialNonEuVehicle].asOpt).toList
        else List.empty

      val motorcyclesEuVehicles =
        if (validationType.contains("MotorcyclesEu")) rawVehicles.flatMap(_.validate[SpreadsheetMotorcyclesEuVehicle].asOpt)
        else Seq.empty

      val motorcyclesNonEuVehicles =
        if (validationType.contains("MotorcyclesNonEu")) rawVehicles.flatMap(_.validate[SpreadsheetMotorcyclesNonEuVehicle].asOpt)
        else Seq.empty

      val constructionVehiclesEuVehicles =
        if (validationType.contains("ConstructionVehiclesEu"))
          rawVehicles.flatMap(_.validate[SpreadsheetConstructionVehiclesEuVehicle].asOpt)
        else Seq.empty

      val constructionVehiclesNonEuVehicles =
        if (validationType.contains("ConstructionVehiclesNonEu"))
          rawVehicles.flatMap(_.validate[SpreadsheetConstructionVehiclesNonEuVehicle].asOpt)
        else Seq.empty

      // the raw "vehicles" summary only ever carries the "make"/"model" JSON keys, which Cars/LightCommercial
      // rows happen to use directly - other categories name these fields differently (e.g. Motor Caravans'
      // caravanMake/modelNameNumber), so the summary is instead built from the already-typed, per-category
      // list above and mapped onto the same two display columns
      val vehicles: Seq[VehicleSummary] = validationType match {
        case Some(t) if euValidationTypes.contains(t)    => euVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.model))
        case Some(t) if nonEuValidationTypes.contains(t) => nonEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.model))
        case Some("AgriculturalTractorsEu")              =>
          agriculturalTractorEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.seriesModel))
        case Some("AgriculturalTractorsNonEu") =>
          agriculturalTractorNonEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.seriesModel))
        case Some("MotorCaravansEu") =>
          motorCaravansEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.caravanMake, v.modelNameNumber))
        case Some("MotorCaravansNonEu") =>
          motorCaravansNonEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.caravanMake, v.modelNameNumber))
        case Some("HeavyCommercialVehiclesEu") =>
          heavyCommercialEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.model))
        case Some("HeavyCommercialVehiclesNonEu") =>
          heavyCommercialNonEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.model))
        case Some("MotorcyclesEu") =>
          motorcyclesEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.model))
        case Some("MotorcyclesNonEu") =>
          motorcyclesNonEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.model))
        case Some("ConstructionVehiclesEu") =>
          constructionVehiclesEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.seriesModel))
        case Some("ConstructionVehiclesNonEu") =>
          constructionVehiclesNonEuVehicles.map(v => VehicleSummary(v.itemNumber, v.vin, v.make, v.seriesModel))
        case _ => rawVehicleSummary
      }

      UploadResultResponse(
        fileStatus,
        validationType,
        vehicles,
        euVehicles,
        nonEuVehicles,
        agriculturalTractorEuVehicles,
        agriculturalTractorNonEuVehicles,
        motorCaravansEuVehicles,
        motorCaravansNonEuVehicles,
        heavyCommercialEuVehicles,
        heavyCommercialNonEuVehicles,
        motorcyclesEuVehicles,
        motorcyclesNonEuVehicles,
        constructionVehiclesEuVehicles,
        constructionVehiclesNonEuVehicles,
        errors,
        rawVinContent,
        kind
      )
    }
  }
}

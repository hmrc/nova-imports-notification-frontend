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

package pages.sections.vehicledetails

import models.{NumberOfVehicles, OneMultiVehicle, UserAnswers, VehicleNumber}
import pages.QuestionPage
import play.api.libs.json.JsPath

import scala.util.Try

final case class NumberOfVehiclesPage(vehicleNumber: VehicleNumber) extends QuestionPage[NumberOfVehicles] {

  override def path: JsPath = JsPath \ "vehicles" \ vehicleNumber.value.toString \ "details" \ toString

  override def toString: String = "numberOfVehicles"

  override def cleanup(value: Option[NumberOfVehicles], userAnswers: UserAnswers): Try[UserAnswers] =
    value match {
      case Some(number) if number.oneMultiVehicle == OneMultiVehicle.More =>
        userAnswers
          .remove(VehicleIdentificationNumberPage(vehicleNumber))
          .flatMap(_.remove(VehicleRegistrationNumberKnownPage(vehicleNumber)))
          .flatMap(_.remove(VehicleRegistrationNumberPage(vehicleNumber)))
      case _ => super.cleanup(value, userAnswers)
    }
}

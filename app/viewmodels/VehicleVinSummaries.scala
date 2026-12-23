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

package viewmodels

import controllers.vehicledetails.routes
import models.{DraftId, UserAnswers, VehicleNumber, VehicleVinSummary}
import navigation.ConfirmVehicleDetailsJourney
import pages.sections.vehicledetails.{AddVehicleTypePage, VehicleIdentificationNumberPage}
import play.api.i18n.Messages
import play.api.mvc.Call
import viewmodels.checkAnswers.AddVehicleTypeSummary

object VehicleVinSummaries {

  def apply(draftId: DraftId, answers: UserAnswers, vehicleNumbers: Seq[VehicleNumber])(implicit messages: Messages): Seq[VehicleVinSummary] =
    vehicleNumbers.map { vehicleNumber =>
      val description = VehicleDetailsInset
        .details(answers, vehicleNumber)
        .map(_.mkString(" "))
        .orElse(answers.get(AddVehicleTypePage(vehicleNumber)).map(t => messages(AddVehicleTypeSummary.label(t))))
        .getOrElse("")

      answers.get(VehicleIdentificationNumberPage(vehicleNumber)) match {
        case Some(vin) => VehicleVinSummary(vehicleNumber, Some(vin), description)
        case None      => VehicleVinSummary(vehicleNumber, None, description, Some(continueRoute(draftId, answers, vehicleNumber)))
      }
    }

  // goes back through the confirm pages so whatever is in the session gets saved before carrying on
  private def continueRoute(draftId: DraftId, answers: UserAnswers, vehicleNumber: VehicleNumber): Call =
    (
      VehicleDetailsInset.details(answers, vehicleNumber),
      answers.vehicleSupplierNumber(vehicleNumber),
      answers.vehicleImportNumber(vehicleNumber)
    ) match {
      case (Some(_), Some(supplierNumber), _) =>
        routes.ConfirmVehicleTypeDetailsController.supplierOnPageLoad(draftId, supplierNumber, vehicleNumber)
      case (Some(_), None, Some(importNumber)) =>
        routes.ConfirmVehicleTypeDetailsController.importOnPageLoad(draftId, importNumber, vehicleNumber)
      case _ =>
        ConfirmVehicleDetailsJourney.checkModeRoute(draftId, answers, vehicleNumber)
    }
}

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

package views

import base.SpecBase
import forms.DeleteSupplierFormProvider
import org.jsoup.Jsoup
import org.scalatest.BeforeAndAfterAll
import org.scalatest.matchers.must.Matchers
import play.api.Application
import play.api.data.Form
import play.api.i18n.Messages
import play.api.mvc.{Call, Request}
import play.api.test.FakeRequest
import views.html.DeleteSupplierView

import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

class DeleteSupplierViewSpec extends SpecBase with Matchers with BeforeAndAfterAll {

  val app: Application             = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()
  implicit val request: Request[?] = FakeRequest()
  implicit val msgs: Messages      = messages(app)

  val view: DeleteSupplierView = app.injector.instanceOf[DeleteSupplierView]

  override def afterAll(): Unit = {
    Await.result(app.stop(), 10.seconds)
    super.afterAll()
  }

  val form       = new DeleteSupplierFormProvider()()
  val submitCall = Call("POST", "/nova-imports/supplier/1/delete")

  private val vehicleDetails = Seq(
    "deleteSupplier.inset.supplierName" -> "Supplier Name",
    "deleteSupplier.inset.vat"          -> "VAT123",
    "deleteSupplier.int.vehicleCount"   -> "5"
  )

  private def render(details: Seq[(String, String)] = vehicleDetails, boundForm: Form[Boolean] = form) =
    Jsoup.parse(view(boundForm, details, submitCall).toString)

  "DeleteSupplierView" - {

    "must render the caption and Delete supplier as a h1" in {
      val doc = render()

      doc.select(".govuk-caption-l").text mustEqual "Add vehicle details"
      doc.select("h1").text mustEqual "Delete supplier"
    }

    "must render the Supplier Name, VAT and Vehicle Count in the inset text" in {
      render().select(".govuk-inset-text").text mustEqual
        "Supplier name: Supplier Name VAT registration number: VAT123 Number of vehicles: 5"
    }

    "must escape the supplier details" in {
      render(Seq("deleteSupplier.inset.supplierName" -> "<script>")).select(".govuk-inset-text strong").first.text mustEqual "<script>"
    }

    "must not render the inset text when there are no supplier details" in {
      render(Seq.empty).select(".govuk-inset-text").isEmpty mustBe true
    }

    "must render the question as the legend with yes and no options" in {
      val doc = render()

      doc.select("legend").get(1).text mustEqual "Are you sure you want to delete this supplier?"
      doc.select("input[type=radio]").eachAttr("value") must contain theSameElementsInOrderAs Seq("true", "false")
    }

    "must post to the submit call" in {
      render().select("form").attr("action") mustEqual submitCall.url
    }

    "must render the error message when nothing is selected" in {
      render(boundForm = form.bind(Map("value" -> ""))).select(".govuk-error-message").text must include(
        "Select yes if you want to delete this supplier"
      )
    }
  }
}

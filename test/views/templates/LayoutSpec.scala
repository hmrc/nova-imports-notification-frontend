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

package views.templates

import base.SpecBase
import org.jsoup.Jsoup
import play.api.test.FakeRequest
import play.twirl.api.Html
import views.html.templates.Layout

class LayoutSpec extends SpecBase {

  private val application = applicationBuilder(userAnswers = None).build()
  private val layout      = application.injector.instanceOf[Layout]

  private def timeoutDialog(timeout: Boolean) =
    Jsoup
      .parse(layout(pageTitle = "Title", timeout = timeout)(Html(""))(FakeRequest(), messages(application)).body)
      .select("meta[name=hmrc-timeout-dialog]")

  "Layout timeout dialog" - {

    "must sign the user out to the inactivity sign out route when the session times out" in {
      timeoutDialog(timeout = true).attr("data-timeout-url") mustEqual
        controllers.auth.routes.AuthController.signOutOnTimeout().url
    }

    "must keep the dialog's Sign out button going to the sign out survey" in {
      timeoutDialog(timeout = true).attr("data-sign-out-url") mustEqual
        controllers.auth.routes.AuthController.signOut().url
    }

    "must not render the timeout dialog when timeout is disabled" in {
      timeoutDialog(timeout = false).size mustEqual 0
    }
  }
}

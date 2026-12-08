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

package controllers.actions

import base.SpecBase
import models.AgentSelectedClient
import models.requests.DataRequest
import pages.AgentSelectedClientPage
import play.api.Application
import play.api.mvc.{AnyContent, Results}
import play.api.test.FakeRequest
import play.api.test.Helpers.*

class ActionsSpec extends SpecBase {

  "Actions" - {

    "authAndGetDraftData" - {

      "must execute the block when user data exists" in {
        given application: Application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.authAndGetDraftData(testDraftId)((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result           = action.apply(FakeRequest())

          status(result) mustEqual OK
          contentAsString(result) mustEqual "success"
        }
      }

      "must redirect to Unauthorised when no user data exists" in {
        given application: Application = applicationBuilder(userAnswers = None).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.authAndGetDraftData(testDraftId)((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result           = action.apply(FakeRequest())

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.UnauthorisedController.onPageLoad().url
        }
      }
    }

    "authAndGetDraftDataWithGuard" - {

      "must execute the block when user data exists and predicate passes" in {
        given application: Application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.authAndGetDraftDataWithGuard(testDraftId, _ => true)((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result           = action.apply(FakeRequest())

          status(result) mustEqual OK
          contentAsString(result) mustEqual "success"
        }
      }

      "must redirect to Journey Recovery when predicate fails" in {
        given application: Application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.authAndGetDraftDataWithGuard(testDraftId, _ => false)((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result           = action.apply(FakeRequest())

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised when no user data exists" in {
        given application: Application = applicationBuilder(userAnswers = None).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.authAndGetDraftDataWithGuard(testDraftId, _ => true)((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result           = action.apply(FakeRequest())

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.UnauthorisedController.onPageLoad().url
        }
      }
    }

    "vatTraderAuthAndGetDraftDataWithGuard" - {

      "must execute the block when user data exists and predicate passes" in {
        given application: Application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action = actions.vatTraderAuthAndGetDraftDataWithGuard(testDraftId, _ => true)((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result = action.apply(FakeRequest())

          status(result) mustEqual OK
          contentAsString(result) mustEqual "success"
        }
      }

      "must redirect to Journey Recovery when predicate fails" in {
        given application: Application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action = actions.vatTraderAuthAndGetDraftDataWithGuard(testDraftId, _ => false)((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result = action.apply(FakeRequest())

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.JourneyRecoveryController.onPageLoad().url
        }
      }
    }

    "novaAgentAuthAndGetUserData" - {

      "must execute the block when user data exists" in {
        given application: Application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.novaAgentAuthAndGetUserData()((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result           = action.apply(FakeRequest())

          status(result) mustEqual OK
          contentAsString(result) mustEqual "success"
        }
      }

      "must redirect to Unauthorised when no user data exists" in {
        given application: Application = applicationBuilder(userAnswers = None).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.novaAgentAuthAndGetUserData()((_: DataRequest[AnyContent]) => Results.Ok("success"))
          val result           = action.apply(FakeRequest())

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.UnauthorisedController.onPageLoad().url
        }
      }
    }

    "novaAgentAuthAndGetDraftDataRequiringClientWithGuard" - {

      "must execute the block when user is not an agent" in {
        given application: Application = applicationBuilder(userAnswers = Some(emptyUserAnswers)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.novaAgentAuthAndGetDraftDataRequiringClientWithGuard(testDraftId, _ => true)((_: DataRequest[AnyContent]) =>
            Results.Ok("success")
          )
          val result = action.apply(FakeRequest())

          status(result) mustEqual OK
          contentAsString(result) mustEqual "success"
        }
      }

      "must execute the block when agent has a selected client" in {
        val answersWithClient          = emptyUserAnswers.set(AgentSelectedClientPage, AgentSelectedClient("123456789")).success.value
        given application: Application = applicationBuilderWithAgentAsNovaAgent(userAnswers = Some(answersWithClient)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.novaAgentAuthAndGetDraftDataRequiringClientWithGuard(testDraftId, _ => true)((_: DataRequest[AnyContent]) =>
            Results.Ok("success")
          )
          val result = action.apply(FakeRequest())

          status(result) mustEqual OK
          contentAsString(result) mustEqual "success"
        }
      }

      "must redirect to Journey Recovery when agent has no selected client" in {
        given application: Application = applicationBuilderWithAgentAsNovaAgent(userAnswers = Some(emptyUserAnswers)).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.novaAgentAuthAndGetDraftDataRequiringClientWithGuard(testDraftId, _ => true)((_: DataRequest[AnyContent]) =>
            Results.Ok("success")
          )
          val result = action.apply(FakeRequest())

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.JourneyRecoveryController.onPageLoad().url
        }
      }

      "must redirect to Unauthorised when no user data exists" in {
        given application: Application = applicationBuilder(userAnswers = None).build()

        running(application) {
          val actions: Actions = application.injector.instanceOf[Actions]
          val action           = actions.novaAgentAuthAndGetDraftDataRequiringClientWithGuard(testDraftId, _ => true)((_: DataRequest[AnyContent]) =>
            Results.Ok("success")
          )
          val result = action.apply(FakeRequest())

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.UnauthorisedController.onPageLoad().url
        }
      }
    }

  }
}

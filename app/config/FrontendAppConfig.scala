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

package config

import com.google.inject.{Inject, Singleton}
import models.{AddressJourney, Country, CountryVrnValidation, Currency}
import play.api.Configuration
import play.api.i18n.Lang
import play.api.mvc.RequestHeader

@Singleton
class FrontendAppConfig @Inject() (configuration: Configuration) {

  val host: String    = configuration.get[String]("host")
  val appName: String = configuration.get[String]("appName")

  private val contactHost                  = configuration.get[String]("contact-frontend.host")
  private val contactFormServiceIdentifier = "nova-imports-notification-frontend"

  def feedbackUrl(implicit request: RequestHeader): String =
    s"$contactHost/contact/beta-feedback?service=$contactFormServiceIdentifier&backUrl=${host + request.uri}"

  val loginUrl: String         = configuration.get[String]("urls.login")
  val loginContinueUrl: String = configuration.get[String]("urls.loginContinue")
  val signOutUrl: String       = configuration.get[String]("urls.signOut")
  val novaLogInUrl: String     = configuration.get[String]("urls.novaLogIn")

  val importingVehiclesIntoTheUKUrl: String        = configuration.get[String]("urls.importingVehiclesIntoTheUKUrl")
  val euCountriesUrl: String                       = configuration.get[String]("urls.euCountriesUrl")
  val multipleVehiclesSpreadsheetsUrl: String      = configuration.get[String]("urls.multipleVehiclesSpreadsheetsUrl")
  val onlineServicesHelpdeskUrl: String            = configuration.get[String]("urls.onlineServicesHelpdeskUrl")
  val technicalSupportUrl: String                  = configuration.get[String]("urls.technicalSupportUrl")
  val vatOnlineServicesTechnicalSupportUrl: String = configuration.get[String]("urls.vatOnlineServicesTechnicalSupportUrl")
  val vatNotice728Url: String                      = configuration.get[String]("urls.vatNotice728Url")
  val personalTransportUnitUrl: String             = configuration.get[String]("urls.personalTransportUnitUrl")
  val findingCommodityCodesUrl: String             = configuration.get[String]("urls.findingCommodityCodesUrl")
  val secureRegistrationSchemeUrl: String          = configuration.get[String]("urls.secureRegistrationSchemeUrl")
  val registerAVehicleUrl: String                  = configuration.get[String]("urls.registerAVehicleUrl")

  val hmrcOnlineAccountAuthorisationUrl: String  = configuration.get[String]("urls.hmrcOnlineAccountAuthorisationUrl")
  val onlineAgentAuthorisationUrl: String        = configuration.get[String]("urls.onlineAgentAuthorisationUrl")
  val vatMarginSchemeGuideUrl: String            = configuration.get[String]("urls.vatMarginSchemeGuideUrl")
  val vatReliefOnAdaptedMotorVehiclesUrl: String = configuration.get[String]("urls.vatReliefOnAdaptedMotorVehiclesUrl")

  private val exitSurveyBaseUrl: String = configuration.get[Service]("microservice.services.feedback-frontend").baseUrl
  val exitSurveyUrl: String             = s"$exitSurveyBaseUrl/feedback/nova-imports-notification-frontend"

  val novaImportsBackendBaseUrl: String =
    configuration.get[Service]("microservice.services.nova-imports-backend").baseUrl

  val uploadStatusRefreshIntervalSeconds: Int = configuration.get[Int]("uploadStatusRefreshIntervalSeconds")
  val uploadStatusMaxPollSeconds: Int         = configuration.get[Int]("uploadStatusMaxPollSeconds")

  val addressLookupFrontendBaseUrl: String =
    configuration.get[Service]("microservice.services.address-lookup-frontend").baseUrl

  def addressLookupCallbackUrl(draftId: models.DraftId, journey: AddressJourney): String = {
    val path = journey match {
      case AddressJourney.Notifier         => controllers.routes.AddressLookupCallbackController.callback(draftId, None).url
      case AddressJourney.Supplier(number) => controllers.routes.AddressLookupCallbackController.supplierCallback(draftId, number, None).url
      case AddressJourney.Purchaser        => controllers.routes.AddressLookupCallbackController.purchaserCallback(draftId, None).url
    }
    s"$host$path"
  }

  val languageTranslationEnabled: Boolean =
    configuration.get[Boolean]("features.welsh-translation")

  def languageMap: Map[String, Lang] = Map(
    "en" -> Lang("en"),
    "cy" -> Lang("cy")
  )

  val timeout: Int   = configuration.get[Int]("timeout-dialog.timeout")
  val countdown: Int = configuration.get[Int]("timeout-dialog.countdown")

  val cacheTtl: Long = configuration.get[Int]("mongodb.timeToLiveInSeconds")

  val clientListPageSize: Int           = configuration.get[Int]("client-list.page-size")
  val clientListMaxRetries: Int         = configuration.get[Int]("client-list.max-retries")
  val clientListFallbackIntervalMs: Int = configuration.get[Int]("client-list.fallback-interval-ms")

  val savedNotificationsPageSize: Int = configuration.get[Int]("saved-notifications.page-size")

  lazy val vrnValidationList: Seq[CountryVrnValidation]          = loadVrnValidationList()
  private def loadVrnValidationList(): Seq[CountryVrnValidation] = {
    configuration.get[Seq[Configuration]]("euVrnRegistrationValidationList").map { config =>
      CountryVrnValidation(
        code = config.get[String]("code"),
        vrnValidationRegex = config.get[String]("regex-vrn-validation")
      )
    }
  }

  lazy val countries: List[Country] =
    configuration.get[Seq[Configuration]]("countries").toList.map { config =>
      Country(code = config.get[String]("code"), name = config.get[String]("name"))
    }

  lazy val currencies: List[Currency] =
    configuration.get[Seq[Configuration]]("currencies").toList.map { config =>
      Currency(code = config.get[String]("code"), name = config.get[String]("name"))
    }

  lazy val supplierCurrencies: List[Currency] = {
    val codes = configuration.get[Seq[String]]("supplierCurrencyCodes")
    currencies.filter(currency => codes.contains(currency.code))
  }

}

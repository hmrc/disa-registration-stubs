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

package uk.gov.hmrc.disaregistrationstubs.controllers

import com.github.tomakehurst.wiremock.client.WireMock.*
import play.api.http.HeaderNames.AUTHORIZATION
import play.api.http.Status.*
import play.api.libs.json.*
import play.api.libs.ws.DefaultBodyReadables.readableAsString
import play.api.libs.ws.JsonBodyWritables.writeableOf_JsValue
import play.api.libs.ws.WSResponse
import uk.gov.hmrc.disaregistrationstubs.utils.BaseIntegrationSpec

class GrsControllerISpec extends BaseIntegrationSpec {
  
  private val limitedCompanyJourneyRoute         = "/incorporated-entity-identification/api/limited-company-journey"
  private val createJourneyRoutes = Seq(
    limitedCompanyJourneyRoute,
    "/incorporated-entity-identification/api/registered-society-journey",
    "/partnership-identification/api/general-partnership-journey",
    "/partnership-identification/api/scottish-partnership-journey",
    "/partnership-identification/api/scottish-limited-partnership-journey",
    "/partnership-identification/api/limited-partnership-journey",
    "/partnership-identification/api/limited-liability-partnership-journey"
  )
  private val partnershipJourneyUrl = "/partnership-identification/api/journey"
  private val registrationUrl = "/register-for-manage-isas"
  private val incorporatedJourneyUrl        = "/incorporated-entity-identification/api/journey"
  
  private val businessVerificationKey    = "businessVerification"
  private val companyProfileKey          = "companyProfile"
  private val identifiersMatchKey        = "identifiersMatch"
  private val journeyStartUrlKey          = "journeyStartUrl"
  private val registrationKey = "registration"
  private val registrationStatusKey = "registrationStatus"
  private val unsanitisedCHROAddressKey = "unsanitisedCHROAddress"
  private val verificationStatusKey = "verificationStatus"
  
  private val journeyJson = Json.obj(
    "continueUrl"               -> "/testUrl",
    "businessVerificationCheck" -> true,
    "deskProServiceId"          -> "DeskProServiceId",
    "signOutUrl"                -> "/testSignOutUrl",
    "regime"                    -> "DISA",
    "accessibilityUrl"          -> "/accessibility-statement/my-service"
  )
  private val token                       = "Bearer test-token"

  private def stubAuth(providerId: Option[String] = Some("grs-create-journey-success")): Unit = {
    val credentials = providerId.fold(Json.obj()) { id =>
      Json.obj("optionalCredentials" -> Json.obj("providerId" -> id, "providerType" -> governmentGateway))
    }
    wireMockServer.stubFor(
      post(urlEqualTo("/auth/authorise"))
        .withHeader(AUTHORIZATION, equalTo(token))
        .willReturn(okJson(Json.stringify(credentials)))
    )
  }

  private def stubAuthFailure(): Unit =
    wireMockServer.stubFor(
      post(urlEqualTo("/auth/authorise"))
        .withHeader(AUTHORIZATION, equalTo(token))
        .willReturn(aResponse().withStatus(UNAUTHORIZED))
    )

  private def postJourney(path: String, body: JsValue = journeyJson): WSResponse =
    wsClient
      .url(s"$baseUrl$path")
      .withHttpHeaders(AUTHORIZATION -> token)
      .post(body)
      .futureValue

  private def getJourney(path: String): WSResponse =
    wsClient
      .url(s"$baseUrl$path")
      .withHttpHeaders(AUTHORIZATION -> token)
      .get()
      .futureValue

  "GRS create journey routes" should {
    createJourneyRoutes.foreach { path =>
      s"return 201 with a journeyStartUrl for $path" in {
        stubAuth()
        val response = postJourney(path)
        response.status shouldBe CREATED
        (response.json \ journeyStartUrlKey).as[String] shouldBe
          s"$registrationUrl/incorporated-identity-callback?journeyId=grs-create-journey-success"
      }
    }

    "hand off a created journey id to the retrieval route" in {
      val expectedJourneyId = "grs-retrieval-success-ct-enrolled"
      stubAuth(Some(expectedJourneyId))
      val created = postJourney(limitedCompanyJourneyRoute)
      created.status shouldBe CREATED
      val startUrl = java.net.URI.create((created.json \ journeyStartUrlKey).as[String])
      startUrl.getPath shouldBe s"$registrationUrl/incorporated-identity-callback"
      startUrl.getQuery shouldBe s"journeyId=$expectedJourneyId"

      val journeyId = startUrl.getQuery.stripPrefix("journeyId=")
      val retrieved = getJourney(s"$incorporatedJourneyUrl/$journeyId")
      retrieved.status shouldBe OK
      (retrieved.json \ businessVerificationKey \ verificationStatusKey).as[String] shouldBe "CT_ENROLLED"
      (retrieved.json \ registrationKey \ registrationStatusKey).as[String] shouldBe "REGISTERED"
    }

    "return 400 with INVALID_JSON for the invalid JSON credentials" in {
      stubAuth(Some("grs-create-journey-invalid-json"))
      val response = postJourney(limitedCompanyJourneyRoute)

      response.status shouldBe BAD_REQUEST
      (response.json \ "code").as[String] shouldBe "INVALID_JSON"
      (response.json \ messageKey).as[String] shouldBe "Request body is invalid"
    }

    "return 400 for the invalid URL credentials" in {
      stubAuth(Some("grs-create-journey-invalid-urls"))
      val response = postJourney(limitedCompanyJourneyRoute)

      response.status shouldBe BAD_REQUEST
      response.json shouldBe JsString("JourneyConfig contained non-relative urls")
    }

    "return 400 when required fields are missing" in {
      stubAuth()
      postJourney(limitedCompanyJourneyRoute, Json.obj("continueUrl" -> "/testUrl")).status shouldBe BAD_REQUEST
    }

    "return 400 when the continue URL is absolute" in {
      stubAuth()
      val absoluteUrl = journeyJson ++ Json.obj("continueUrl" -> "https://example.com/testUrl")
      val response = postJourney(limitedCompanyJourneyRoute, absoluteUrl)

      response.status shouldBe BAD_REQUEST
      response.json shouldBe JsString("JourneyConfig contained non-relative urls")
    }

    "return 401 for the unauthorised credentials" in {
      stubAuth(Some("grs-create-journey-unauthorised"))
      postJourney(limitedCompanyJourneyRoute).status shouldBe UNAUTHORIZED
    }

    "return 401 when Auth rejects the request" in {
      stubAuthFailure()
      postJourney(limitedCompanyJourneyRoute).status shouldBe UNAUTHORIZED
    }

    "return 500 for the upstream-error credentials" in {
      stubAuth(Some("grs-create-journey-upstream-error"))
      postJourney(limitedCompanyJourneyRoute).status shouldBe INTERNAL_SERVER_ERROR
    }

    "return 500 when Auth returns no credentials" in {
      stubAuth(None)
      val response = postJourney(limitedCompanyJourneyRoute)

      response.status shouldBe INTERNAL_SERVER_ERROR
      response.body[String] shouldBe "Internal ID could not be retrieved from Auth"
    }
  }

  "GRS journey retrieval routes" should {
    Seq(
      "grs-retrieval-success"                       -> "PASS",
      "grs-retrieval-success-ct-enrolled"           -> "CT_ENROLLED",
      "grs-retrieval-success-no-registered-address" -> "PASS",
      "unknown-journey"                            -> "PASS"
    ).foreach { case (id, verificationStatus) =>
      s"return incorporated entity success for $id" in {
        stubAuth()
        val response = getJourney(s"$incorporatedJourneyUrl/$id")

        response.status shouldBe OK
        (response.json \ identifiersMatchKey).as[Boolean] shouldBe true
        (response.json \ businessVerificationKey \ verificationStatusKey).as[String] shouldBe verificationStatus
        (response.json \ registrationKey \ registrationStatusKey).as[String] shouldBe "REGISTERED"
        (response.json \ companyProfileKey \ "companyName").as[String] shouldBe "Test Ltd"
        if (id.endsWith("no-registered-address")) {
          (response.json \ companyProfileKey \ unsanitisedCHROAddressKey).toOption shouldBe None
        } else {
          (response.json \ companyProfileKey \ unsanitisedCHROAddressKey).isDefined shouldBe true
        }
      }
    }

    Seq(
      ("grs-retrieval-success", false, false),
      ("grs-retrieval-success-incorporated-partnership", true, true),
      ("grs-retrieval-success-no-registered-address", true, false),
      ("unknown-journey", false, false)
    ).foreach { case (id, hasCompanyProfile, hasRegisteredAddress) =>
      s"return partnership success for $id" in {
        stubAuth()
        val response = getJourney(s"$partnershipJourneyUrl/$id")

        response.status shouldBe OK
        (response.json \ identifiersMatchKey).as[Boolean] shouldBe true
        (response.json \ businessVerificationKey \ verificationStatusKey).as[String] shouldBe "PASS"
        (response.json \ registrationKey \ registrationStatusKey).as[String] shouldBe "REGISTERED"
        (response.json \ companyProfileKey).isDefined shouldBe hasCompanyProfile
        (response.json \ companyProfileKey \ unsanitisedCHROAddressKey).isDefined shouldBe hasRegisteredAddress
      }
    }

    Seq(incorporatedJourneyUrl, partnershipJourneyUrl).foreach { path =>
      Seq(
        ("grs-retrieval-bv-fail", "FAIL", "REGISTRATION_NOT_CALLED", true),
        ("grs-retrieval-registration-failed", "PASS", "REGISTRATION_FAILED", true),
        ("grs-retrieval-absent-utr", "UNCHALLENGED", "REGISTRATION_NOT_CALLED", false)
      ).foreach { case (id, verificationStatus, registrationStatus, identifiersMatch) =>
        s"return the business outcome for $path/$id" in {
          stubAuth()
          val response = getJourney(s"$path/$id")

          response.status shouldBe OK
          (response.json \ businessVerificationKey \ verificationStatusKey).as[String] shouldBe verificationStatus
          (response.json \ registrationKey \ registrationStatusKey).as[String] shouldBe registrationStatus
          (response.json \ identifiersMatchKey).as[Boolean] shouldBe identifiersMatch
        }
      }

      Seq("grs-retrieval-data-not-found" -> NOT_FOUND, "grs-retrieval-unauthorised" -> UNAUTHORIZED)
        .foreach { case (id, status) =>
          s"return $status for $path/$id" in {
            stubAuth()
            getJourney(s"$path/$id").status shouldBe status
          }
        }

      s"return 401 for $path when Auth rejects the request" in {
        stubAuthFailure()
        getJourney(s"$path/grs-retrieval-success").status shouldBe UNAUTHORIZED
      }
    }

    "return the ETMP failure codes for a failed partnership registration" in {
      stubAuth()
      val response = getJourney(s"$partnershipJourneyUrl/grs-retrieval-registration-failed")

      response.status shouldBe OK
      val failures = (response.json \ registrationKey \ "failures").as[Seq[JsObject]]
      failures.map(failure => (failure \ "code").as[String]) shouldBe Seq("INVALID_PAYLOAD", "INVALID_REGIME")
    }
  }
}

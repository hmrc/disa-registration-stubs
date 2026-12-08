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
import org.scalatest.concurrent.Eventually
import play.api.http.HeaderNames.{AUTHORIZATION, CONTENT_TYPE}
import play.api.http.Status.*
import play.api.libs.json.*
import play.api.libs.ws.JsonBodyWritables.writeableOf_JsValue
import play.api.libs.ws.WSResponse
import uk.gov.hmrc.disaregistrationstubs.helpers.TaxEnrolmentControllerSpecHelper
import uk.gov.hmrc.disaregistrationstubs.utils.{BaseIntegrationSpec, Utils}

class TaxEnrolmentControllerISpec
    extends BaseIntegrationSpec
    with TaxEnrolmentControllerSpecHelper
    with Utils
    with Eventually {

  private val token             = "Bearer test-token"
  private val groupsPath        = "/tax-enrolments/groups"
  private val subscriptionsPath = "/tax-enrolments/subscriptions"
  private val timestampFields   = Seq("created", "lastModified")
  private val pendingGroupId    = "groupId-state-pending"
  private val offlineGroupId    = "groupId-state-offline"
  private val errorState        = "ERROR"

  private def stubAuth(body: JsObject): Unit =
    wireMockServer.stubFor(
      post(urlEqualTo("/auth/authorise"))
        .withHeader(AUTHORIZATION, equalTo(token))
        .willReturn(okJson(Json.stringify(body)))
    )

  private def getSubscriptions(groupId: String): WSResponse = {
    stubAuth(Json.obj())

    wsClient
      .url(s"$baseUrl$groupsPath/$groupId/subscriptions")
      .withHttpHeaders(AUTHORIZATION -> token)
      .get()
      .futureValue
  }

  s"$groupsPath/:groupId/subscriptions endpoint" should {
    s"respond with 200 status and an $errorState state payload" in {
      val response = getSubscriptions("groupId-state-error")
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = stripFields(Json.toJson(expectedErrorState).as[JsArray], timestampFields *)

      response.status shouldBe OK
      json            shouldBe expected
    }

    "respond with 200 status and a not found state payload with a random groupId" in {
      val response = getSubscriptions("testGroupId")
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = stripFields(Json.toJson(expectedNotFoundState).as[JsArray], timestampFields *)

      response.status shouldBe OK
      json            shouldBe expected
    }

    "respond with 200 status and a not found state payload" in {
      val response = getSubscriptions("groupId-notfound")
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = stripFields(Json.toJson(expectedNotFoundState).as[JsArray], timestampFields *)

      response.status shouldBe OK
      json            shouldBe expected
    }

    s"respond with 200 status and a $pendingGroupId state payload" in {
      val response = getSubscriptions(pendingGroupId)
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = stripFields(Json.toJson(expectedPendingState).as[JsArray], timestampFields *)

      response.status shouldBe OK
      json            shouldBe expected
    }

    s"respond with 200 status and a $offlineGroupId state payload" in {
      val response = getSubscriptions(offlineGroupId)
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = stripFields(Json.toJson(expectedOfflineState).as[JsArray], timestampFields *)

      response.status shouldBe OK
      json            shouldBe expected
    }

    "respond with 500 status when groupId is blank" in {
      getSubscriptions("%20").status shouldBe INTERNAL_SERVER_ERROR
    }
  }

  s"$subscriptionsPath/:subscriptionId/subscriber endpoint" should {
    s"return 204 and POST an $errorState callback for the issuer failure credentials" in {
      val subscriptionId = "subscription-id-123"
      val callbackPath   = "/disa-registration/callback/subscriptions"
      val callbackUrl    = s"${wireMockServer.baseUrl()}$callbackPath"

      stubAuth(
        Json.obj(
          "optionalCredentials" -> Json.obj(
            "providerId"   -> "tax-enrolment-issuer-failure",
            "providerType" -> "GovernmentGateway"
          )
        )
      )
      wireMockServer.stubFor(post(urlEqualTo(callbackPath)).willReturn(aResponse().withStatus(NO_CONTENT)))

      val response = wsClient
        .url(s"$baseUrl$subscriptionsPath/$subscriptionId/subscriber")
        .withHttpHeaders(AUTHORIZATION -> token)
        .put(
          Json.obj(
            "serviceName" -> "HMRC-DISA-ORG",
            "callback"    -> callbackUrl,
            "etmpId"      -> "62724841-c368-4645-b755-839e19d2af39"
          )
        )
        .futureValue

      response.status shouldBe NO_CONTENT

      val expectedCallback = Json.obj(
        "url"           -> s"http://tax-enrolments.service$subscriptionsPath/$subscriptionId",
        "state"         -> errorState,
        "errorResponse" -> "error message"
      )
      eventually {
        wireMockServer.verify(
          1,
          postRequestedFor(urlEqualTo(callbackPath))
            .withHeader(CONTENT_TYPE, equalTo("application/json"))
            .withRequestBody(equalToJson(Json.stringify(expectedCallback)))
        )
      }
    }
  }
}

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
import play.api.http.MimeTypes.JSON
import play.api.http.Status.*
import play.api.libs.json.*
import play.api.libs.ws.DefaultBodyReadables.readableAsString
import play.api.libs.ws.JsonBodyWritables.writeableOf_JsValue
import play.api.libs.ws.WSResponse
import uk.gov.hmrc.disaregistrationstubs.models.{TaxEnrollmentSubs, groupIdIdentifier}
import uk.gov.hmrc.disaregistrationstubs.utils.BaseIntegrationSpec

import java.time.Instant
import java.util.UUID

class TaxEnrolmentControllerISpec extends BaseIntegrationSpec with Eventually {

  private val errorGroupId      = "groupId-state-error"
  private val errorState        = "ERROR"
  private val groupsPath        = "/tax-enrolments/groups"
  private val offlineGroupId    = "groupId-state-offline"
  private val pendingGroupId    = "groupId-state-pending"
  private val subscriptionsPath = "/tax-enrolments/subscriptions"
  private val succeededGroupId  = "groupId-state-succeeded"
  private val timestampFields   = Seq("created", "lastModified")
  private val token             = "Bearer test-token"

  private def stripFields(json: JsArray, fields: String*): JsArray =
    JsArray(json.value.map { item =>
      fields.foldLeft(item.as[JsObject])(_ - _)
    })

  private def expectedSubscriptions(groupId: String, state: String, errorResponse: Option[String] = None): JsArray = {
    val subscription = TaxEnrollmentSubs(
      Instant.now,
      Instant.now,
      identifiers = Some(Seq(groupIdIdentifier("ZREF", "Z0001"))),
      callback = Some("url passed in by the subscriber service"),
      state = state,
      etmpId = Some("da4053bf-2ea3-4cb8-bb9c-65b70252b656"),
      errorResponse = errorResponse,
      groupIdentifier = Some(groupId)
    )
    stripFields(Json.arr(subscription), timestampFields *)
  }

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

  private def subscriberBody(callbackUrl: String): JsObject =
    Json.obj(
      "serviceName" -> disaEnrolment,
      "callback"    -> callbackUrl,
      "etmpId"      -> UUID.randomUUID().toString
    )

  private def putSubscriber(subscriptionId: String, callbackUrl: String): WSResponse =
    wsClient
      .url(s"$baseUrl$subscriptionsPath/$subscriptionId/subscriber")
      .withHttpHeaders(AUTHORIZATION -> token)
      .put(subscriberBody(callbackUrl))
      .futureValue

  private def expectedCallback(
    subscriptionId: String,
    state: String,
    errorResponse: Option[String] = None
  ): JsObject =
    Json.obj(
      "url"   -> s"http://tax-enrolments.service$subscriptionsPath/$subscriptionId",
      "state" -> state
    ) ++ errorResponse.fold(Json.obj())(error => Json.obj("errorResponse" -> error))

  private def verifyCallback(callbackPath: String, expected: JsObject): Unit =
    eventually {
      wireMockServer.verify(
        1,
        postRequestedFor(urlEqualTo(callbackPath))
          .withHeader(CONTENT_TYPE, equalTo(JSON))
          .withRequestBody(equalToJson(Json.stringify(expected)))
      )
    }

  s"$groupsPath/:groupId/subscriptions endpoint"            should {
    s"respond with 200 status and an $errorState state payload" in {
      val response = getSubscriptions(errorGroupId)
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = expectedSubscriptions(errorGroupId, errorState, Some(taxEnrolmentErrorMessage))

      response.status shouldBe OK
      json            shouldBe expected
    }

    "respond with 200 status and a not found state payload with a random groupId" in {
      val response = getSubscriptions("testGroupId")
      val json     = stripFields(response.json.as[JsArray], timestampFields *)

      response.status shouldBe OK
      json            shouldBe Json.arr()
    }

    "respond with 200 status and a not found state payload" in {
      val response = getSubscriptions("groupId-notfound")
      val json     = stripFields(response.json.as[JsArray], timestampFields *)

      response.status shouldBe OK
      json            shouldBe Json.arr()
    }

    s"respond with 200 status and a $pendingGroupId state payload" in {
      val response = getSubscriptions(pendingGroupId)
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = expectedSubscriptions(pendingGroupId, "PENDING")

      response.status shouldBe OK
      json            shouldBe expected
    }

    s"respond with 200 status and a $offlineGroupId state payload" in {
      val response = getSubscriptions(offlineGroupId)
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = expectedSubscriptions(offlineGroupId, "OFFLINE")

      response.status shouldBe OK
      json            shouldBe expected
    }

    s"respond with 200 status and a $succeededGroupId state payload" in {
      val response = getSubscriptions(succeededGroupId)
      val json     = stripFields(response.json.as[JsArray], timestampFields *)
      val expected = expectedSubscriptions(succeededGroupId, "SUCCEEDED")

      response.status shouldBe OK
      json            shouldBe expected
    }

    "respond with 500 status when groupId is blank" in {
      getSubscriptions("%20").status shouldBe INTERNAL_SERVER_ERROR
    }
  }

  s"$subscriptionsPath/:subscriptionId/subscriber endpoint" should {
    val subscriptionId = UUID.randomUUID().toString
    val callbackPath   = "/disa-registration/callback/subscriptions"
    def callbackUrl    = s"${wireMockServer.baseUrl()}$callbackPath"

    def stubCredentials(providerId: String): Unit =
      stubAuth(
        Json.obj(
          "optionalCredentials" -> Json.obj(
            "providerId"   -> providerId,
            "providerType" -> governmentGateway
          )
        )
      )

    "return 204 and POST a SUCCEEDED callback for the success credentials" in {
      stubCredentials("tax-enrolment-success")
      wireMockServer.stubFor(post(urlEqualTo(callbackPath)).willReturn(aResponse().withStatus(NO_CONTENT)))

      putSubscriber(subscriptionId, callbackUrl).status shouldBe NO_CONTENT
      verifyCallback(callbackPath, expectedCallback(subscriptionId, "SUCCEEDED"))
    }

    "return 204 and POST a SUCCEEDED callback by default" in {
      stubCredentials("unrecognised-credential")
      wireMockServer.stubFor(post(urlEqualTo(callbackPath)).willReturn(aResponse().withStatus(NO_CONTENT)))

      putSubscriber(subscriptionId, callbackUrl).status shouldBe NO_CONTENT
      verifyCallback(callbackPath, expectedCallback(subscriptionId, "SUCCEEDED"))
    }

    Seq(
      "tax-enrolment-enrolment-error" -> "EnrolmentError",
      "tax-enrolment-enrolled"        -> "Enrolled",
      "tax-enrolment-auth-refreshed"  -> "AuthRefreshed"
    ).foreach { case (providerId, state) =>
      s"return 204 and POST a $state partial callback" in {
        stubCredentials(providerId)
        wireMockServer.stubFor(post(urlEqualTo(callbackPath)).willReturn(aResponse().withStatus(NO_CONTENT)))
        val error = s"Subscription with formBundleId $subscriptionId partially processed. " +
          s"This could indicate an error but will depend on your regime. " +
          s"Check the state [$state] Note This subscription can still be retried by making a call to " +
          s"PUT /tax-enrolments/subscription/$subscriptionId/issuer"

        putSubscriber(subscriptionId, callbackUrl).status shouldBe NO_CONTENT
        verifyCallback(callbackPath, expectedCallback(subscriptionId, state, Some(error)))
      }
    }

    "return 400 for the bad request credentials without posting a callback" in {
      stubCredentials("tax-enrolment-bad-request")

      val response = putSubscriber(subscriptionId, callbackUrl)
      response.status       shouldBe BAD_REQUEST
      response.body[String] shouldBe "Bad request from Tax Enrolments stub"
      wireMockServer.verify(0, postRequestedFor(urlEqualTo(callbackPath)))
    }

    "return 500 for the internal server error credentials without posting a callback" in {
      stubCredentials("tax-enrolment-internal-server-error")

      val response = putSubscriber(subscriptionId, callbackUrl)
      response.status       shouldBe INTERNAL_SERVER_ERROR
      response.body[String] shouldBe "Internal server error from Tax Enrolments stub"
      wireMockServer.verify(0, postRequestedFor(urlEqualTo(callbackPath)))
    }

    "return 400 for an invalid body without posting a callback" in {
      stubCredentials("tax-enrolment-success")

      val response = wsClient
        .url(s"$baseUrl$subscriptionsPath/$subscriptionId/subscriber")
        .withHttpHeaders(AUTHORIZATION -> token, CONTENT_TYPE -> JSON)
        .put(Json.obj("invalid" -> true))
        .futureValue

      response.status       shouldBe BAD_REQUEST
      response.body[String] shouldBe invalidRequestPayloadMessage
      wireMockServer.verify(0, postRequestedFor(urlEqualTo(callbackPath)))
    }

    "return 401 when credentials are missing without posting a callback" in {
      stubAuth(Json.obj())

      putSubscriber(subscriptionId, callbackUrl).status shouldBe UNAUTHORIZED
      wireMockServer.verify(0, postRequestedFor(urlEqualTo(callbackPath)))
    }

    "return 401 when authorisation fails without posting a callback" in {
      wireMockServer.stubFor(
        post(urlEqualTo("/auth/authorise"))
          .withHeader(AUTHORIZATION, equalTo(token))
          .willReturn(aResponse().withStatus(UNAUTHORIZED))
      )

      putSubscriber(subscriptionId, callbackUrl).status shouldBe UNAUTHORIZED
      wireMockServer.verify(0, postRequestedFor(urlEqualTo(callbackPath)))
    }

    "return 204 when the callback upstream fails" in {
      stubCredentials("tax-enrolment-success")
      wireMockServer.stubFor(post(urlEqualTo(callbackPath)).willReturn(aResponse().withStatus(INTERNAL_SERVER_ERROR)))

      putSubscriber(subscriptionId, callbackUrl).status shouldBe NO_CONTENT
      verifyCallback(callbackPath, expectedCallback(subscriptionId, "SUCCEEDED"))
    }

    s"return 204 and POST an $errorState callback for the issuer failure credentials" in {
      stubCredentials("tax-enrolment-issuer-failure")
      wireMockServer.stubFor(post(urlEqualTo(callbackPath)).willReturn(aResponse().withStatus(NO_CONTENT)))

      putSubscriber(subscriptionId, callbackUrl).status shouldBe NO_CONTENT
      verifyCallback(callbackPath, expectedCallback(subscriptionId, errorState, Some(taxEnrolmentErrorMessage)))
    }
  }
}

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

import play.api.http.Status.*
import play.api.libs.json.*
import play.api.libs.ws.JsonBodyWritables.writeableOf_JsValue
import uk.gov.hmrc.disaregistrationstubs.utils.BaseIntegrationSpec

class EtmpControllerISpec extends BaseIntegrationSpec {

  private val downstreamEtmpErrorMessage = "Downstream error from ETMP stub"
  private val submissionEndpoint         = "/etmp/enrolment/submission"

  private def submit(body: JsValue) =
    wsClient.url(s"$baseUrl$submissionEndpoint").post(body).futureValue

  private def request(fcaNumber: String): JsObject =
    Json.obj("groupId" -> "group-123", "providerDetails" -> Json.obj("fcaNumber" -> fcaNumber))

  "ETMP enrolment endpoint" should {
    "return 200 with a generated form bundle ID for a valid FCA number" in {
      val response = submit(request("1234567"))

      response.status shouldBe OK
      val formBundleId = (response.json \ "formBundleId").as[String]
      formBundleId should fullyMatch regex """\d{12}"""
    }

    "return 502 with the downstream error for FCA number 0000000" in {
      val response = submit(request("0000000"))

      response.status shouldBe BAD_GATEWAY
      (response.json \ errorKey).as[String] shouldBe downstreamEtmpErrorMessage
    }

    "return 400 when the FCA number is missing" in {
      val response = submit(Json.obj("groupId" -> "group-123", "providerDetails" -> Json.obj()))

      response.status shouldBe BAD_REQUEST
      (response.json \ errorKey).as[String] shouldBe invalidRequestPayloadMessage
    }

    "return 400 when the payload is invalid" in {
      val response = submit(Json.obj("json" -> "bad"))

      response.status shouldBe BAD_REQUEST
      (response.json \ errorKey).as[String] shouldBe invalidRequestPayloadMessage
    }
  }
}

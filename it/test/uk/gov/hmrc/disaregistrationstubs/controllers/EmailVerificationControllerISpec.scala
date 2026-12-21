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

class EmailVerificationControllerISpec extends BaseIntegrationSpec {

  private val codeNotValidated  = "CODE_NOT_VALIDATED"
  private val emailKey          = "email"
  private val sendEndpoint      = "/email-verification/v2/send-code"
  private val verificationEmail = "any@test.com"
  private val verifyEndpoint    = "/email-verification/v2/verify-code"

  private def post(endpoint: String, body: JsValue) =
    wsClient.url(s"$baseUrl$endpoint").post(body).futureValue

  private def sendBody(email: String): JsObject                 = Json.obj(emailKey -> email)
  private def verifyBody(email: String, code: String): JsObject =
    Json.obj(emailKey -> email, "verificationCode" -> code)

  "Email verification send-code endpoint" should {
    "return 200 with CODE_SENT for a successful email" in {
      val response = post(sendEndpoint, sendBody("success@test.com"))

      response.status                         shouldBe OK
      (response.json \ statusKey).as[String]  shouldBe "CODE_SENT"
      (response.json \ messageKey).as[String] shouldBe "Email containing verification code has been sent"
    }

    "return 400 with CODE_NOT_SENT when sending fails" in {
      val response = post(sendEndpoint, sendBody("code-not-sent@test.com"))

      response.status                        shouldBe BAD_REQUEST
      (response.json \ statusKey).as[String] shouldBe "CODE_NOT_SENT"
    }

    "return 500 for a server-error email" in {
      post(sendEndpoint, sendBody("server-error@test.com")).status shouldBe INTERNAL_SERVER_ERROR
    }

    "return 400 when the send request body is invalid" in {
      post(sendEndpoint, Json.obj("invalidField" -> "value")).status shouldBe BAD_REQUEST
    }
  }

  "Email verification verify-code endpoint" should {
    "return 200 with CODE_VERIFIED for ABCDEF" in {
      val response = post(verifyEndpoint, verifyBody(verificationEmail, "ABCDEF"))

      response.status                         shouldBe OK
      (response.json \ statusKey).as[String]  shouldBe "CODE_VERIFIED"
      (response.json \ messageKey).as[String] shouldBe "The verification code for the email verified successfully"
    }

    "return 400 with CODE_NOT_VALIDATED for NOTVAL" in {
      val response = post(verifyEndpoint, verifyBody(verificationEmail, "NOTVAL"))

      response.status                        shouldBe BAD_REQUEST
      (response.json \ statusKey).as[String] shouldBe codeNotValidated
      (response.json \ messageKey).isDefined shouldBe false
    }

    "return 400 with an invalid-code message for an unknown verification code" in {
      val response = post(verifyEndpoint, verifyBody(verificationEmail, "ZZZZZZ"))

      response.status                         shouldBe BAD_REQUEST
      (response.json \ statusKey).as[String]  shouldBe codeNotValidated
      (response.json \ messageKey).as[String] shouldBe "Invalid verification code"
    }

    "return 404 with CODE_NOT_FOUND for NOTFND" in {
      val response = post(verifyEndpoint, verifyBody(verificationEmail, "NOTFND"))

      response.status                         shouldBe NOT_FOUND
      (response.json \ statusKey).as[String]  shouldBe "CODE_NOT_FOUND"
      (response.json \ messageKey).as[String] shouldBe "Verification code not found"
    }

    "return 500 for SERERR" in {
      post(verifyEndpoint, verifyBody(verificationEmail, "SERERR")).status shouldBe INTERNAL_SERVER_ERROR
    }

    "return 400 when the verify request body is invalid" in {
      post(verifyEndpoint, Json.obj(emailKey -> "test@test.com")).status shouldBe BAD_REQUEST
    }
  }
}

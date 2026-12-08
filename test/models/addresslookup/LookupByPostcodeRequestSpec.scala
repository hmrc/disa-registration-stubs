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

package models.addresslookup

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import play.api.libs.json.*
import uk.gov.hmrc.disaregistrationstubs.models.addresslookup.{LookupByPostcodeRequest, Postcode}

class LookupByPostcodeRequestSpec extends AnyWordSpec with Matchers {

  "LookupByPostcodeRequest" should {

    "normalise a compact postcode and ignore a blank filter" in {
      val json = Json.obj("postcode" -> " m11ae ", "filter" -> " \t ")

      json.as[LookupByPostcodeRequest] shouldBe LookupByPostcodeRequest(Postcode("M", "1", "1", "AE"))
    }

    "write the postcode as a string and preserve the filter" in {
      val request = LookupByPostcodeRequest(Postcode("ZZ", "11", "1", "ZZ"), Some("Test Street"))

      Json.toJson(request) shouldBe Json.obj("postcode" -> "ZZ11 1ZZ", "filter" -> "Test Street")
    }

    Seq("M1", "ZZ11 ZZ1").foreach { postcode =>
      s"reject an invalid postcode ($postcode)" in {
        val json = Json.obj("postcode" -> postcode)

        json.validate[LookupByPostcodeRequest] shouldBe JsError(JsPath \ "postcode", "error.invalid")
      }
    }

    "reject a non-string postcode" in {
      val json = Json.obj("postcode" -> 12345)

      json.validate[LookupByPostcodeRequest] shouldBe JsError(JsPath \ "postcode", "error.expected.jsstring")
    }
  }
}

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

class AddressLookupControllerISpec extends BaseIntegrationSpec {

  private val addressLookupEndpoint = "/address-lookup/lookup"
  
  private val addressKey                     = "address"
  private val countryKey                     = "country"
  private val linesKey                       = "lines"
  private val postcodeKey                    = "postcode"
  private val townKey                        = "town"
  
  private val addressLookupMultilinePostcode = "ZZ33 3ZZ"
  private val addressLookupMultiplePostcode = "ZZ22 2ZZ"
  private val addressLookupNoResultsPostcode = "ZZ00 1ZZ"
  private val addressLookupSinglePostcode = "ZZ11 1ZZ"
  private val addressLookupUnknownPostcode = "AA1 1ZZ"

  private def lookup(postcode: String, filter: Option[String] = None) = {
    val body = Json.obj(postcodeKey -> postcode) ++ filter.map(value => Json.obj("filter" -> value)).getOrElse(Json.obj())
    wsClient.url(s"$baseUrl$addressLookupEndpoint").post(body).futureValue
  }

  "Address lookup endpoint" should {
    "return a single address with the expected address details" in {
      val response = lookup(addressLookupSinglePostcode)

      response.status shouldBe OK
      val addresses = response.json.as[JsArray].value
      addresses should have size 1
      val address = addresses.head
      (address \ "id").as[String] shouldBe "990091234512"
      (address \ "uprn").as[Long] shouldBe 990091234512L
      (address \ addressKey \ linesKey).as[Seq[String]] shouldBe Seq("10 Test Street")
      (address \ addressKey \ townKey).as[String] shouldBe "Test town"
      (address \ addressKey \ postcodeKey).as[String] shouldBe addressLookupSinglePostcode
      (address \ addressKey \ countryKey \ "code").as[String] shouldBe "GB"
    }

    "return multiple addresses for a postcode with multiple results" in {
      val response = lookup(addressLookupMultiplePostcode)

      response.status shouldBe OK
      val addresses = response.json.as[JsArray].value
      addresses should have size 2
      (addresses.head \ "id").as[String] shouldBe "990091234512"
      (addresses.head \ addressKey \ linesKey).as[Seq[String]] shouldBe Seq("10 Test Street")
      (addresses(1) \ "id").as[String] shouldBe "990091234513"
      (addresses(1) \ addressKey \ linesKey).as[Seq[String]] shouldBe Seq("11 Test Street")
    }

    "return a multi-line address for postcode ZZ33 3ZZ" in {
      val response = lookup(addressLookupMultilinePostcode)

      response.status shouldBe OK
      val address = response.json.as[JsArray].value.head
      (address \ addressKey \ linesKey).as[Seq[String]] shouldBe Seq("Flat 2", "12 Test Road", "Test Estate")
      (address \ addressKey \ townKey).as[String] shouldBe "Test Town"
      (address \ addressKey \ postcodeKey).as[String] shouldBe addressLookupMultilinePostcode
    }

    "return only addresses matching the filter" in {
      val response = lookup(addressLookupMultiplePostcode, Some("10"))

      response.status shouldBe OK
      val addresses = response.json.as[JsArray].value
      addresses should have size 1
      (addresses.head \ "id").as[String] shouldBe "990091234512"
      (addresses.head \ addressKey \ linesKey).as[Seq[String]] shouldBe Seq("10 Test Street")
    }

    "return an empty array when a known postcode has no results or no filter match" in {
      Seq(addressLookupNoResultsPostcode -> None, addressLookupMultiplePostcode -> Some("No Match")).foreach { case (postcode, filter) =>
        val response = lookup(postcode, filter)
        response.status shouldBe OK
        response.json shouldBe Json.arr()
      }
    }

    "return an empty array for an unknown valid postcode" in {
      val response = lookup(addressLookupUnknownPostcode)

      response.status shouldBe OK
      response.json shouldBe Json.arr()
    }

    "return 400 for an invalid postcode or request body" in {
      Seq(Json.obj(postcodeKey -> "not a postcode"), Json.obj("filter" -> "10")).foreach { body =>
        val response = wsClient.url(s"$baseUrl$addressLookupEndpoint").post(body).futureValue
        response.status shouldBe BAD_REQUEST
      }
    }
  }
}

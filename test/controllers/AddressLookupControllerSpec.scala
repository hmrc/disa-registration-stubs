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

package controllers

import org.scalatest.matchers.must.Matchers.mustBe
import play.api.libs.json.*
import play.api.mvc.Result
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import utils.BaseUnitSpec

import scala.concurrent.Future

class AddressLookupControllerSpec extends BaseUnitSpec {

  private val addressKey                     = "address"
  private val addressLookupMultilinePostcode = "ZZ33 3ZZ"
  private val addressLookupMultiplePostcode  = "ZZ22 2ZZ"
  private val addressLookupNoResultsPostcode = "ZZ00 1ZZ"
  private val addressLookupSinglePostcode    = "ZZ11 1ZZ"
  private val addressLookupUnknownPostcode   = "AA1 1ZZ"
  private val addressLookupUrl               = "/address-lookup/lookup"
  private val countryKey                     = "country"
  private val linesKey                       = "lines"
  private val postcodeKey                    = "postcode"
  private val townKey                        = "town"

  private def addressLookupRequest(json: JsValue) =
    FakeRequest(POST, addressLookupUrl)
      .withHeaders(
        CONTENT_TYPE -> "application/json"
      )
      .withJsonBody(json)

  private def addressLookupJson(result: Future[Result]): JsValue =
    contentAsJson(result)

  private def addressLookupArray(result: Future[Result]): Seq[JsValue] =
    addressLookupJson(result).as[Seq[JsValue]]

  private def lookupJson(postcode: String, filter: Option[String] = None): JsObject =
    Json.obj(postcodeKey -> postcode) ++
      filter.map(value => Json.obj("filter" -> value)).getOrElse(Json.obj())

  "AddressLookupController.lookup" should {

    "return 200 with an empty array when postcode maps to no results" in {
      running(fakeApplication()) {
        val result = route(app, addressLookupRequest(lookupJson(addressLookupNoResultsPostcode))).get

        status(result) mustBe OK
        addressLookupArray(result) mustBe Seq.empty
      }
    }

    "return 200 with a single address record when postcode maps to single result" in {
      running(fakeApplication()) {
        val result = route(app, addressLookupRequest(lookupJson(addressLookupSinglePostcode))).get

        status(result) mustBe OK

        val json = addressLookupArray(result)

        json.size mustBe 1
        (json.head \ "id").as[String] mustBe "990091234512"
        (json.head \ "uprn").as[Long] mustBe 990091234512L
        (json.head \ addressKey \ linesKey).as[Seq[String]] mustBe Seq("10 Test Street")
        (json.head \ addressKey \ townKey).as[String] mustBe "Test town"
        (json.head \ addressKey \ postcodeKey).as[String] mustBe addressLookupSinglePostcode
        (json.head \ addressKey \ countryKey \ "code").as[String] mustBe "GB"
        (json.head \ addressKey \ countryKey \ "name").as[String] mustBe "United Kingdom"
        (json.head \ "language").as[String] mustBe "en"
        (json.head \ "localCustodian" \ "code").as[Int] mustBe 121
        (json.head \ "localCustodian" \ "name").as[String] mustBe "NORTH SOMERSET"
      }
    }

    "return 200 with multiple address records when postcode maps to multiple results" in {
      running(fakeApplication()) {
        val result = route(app, addressLookupRequest(lookupJson(addressLookupMultiplePostcode))).get

        status(result) mustBe OK

        val json = addressLookupArray(result)

        json.size mustBe 2
        (json.head \ "id").as[String] mustBe "990091234512"
        (json.head \ addressKey \ linesKey).as[Seq[String]] mustBe Seq("10 Test Street")
        (json.head \ addressKey \ postcodeKey).as[String] mustBe addressLookupMultiplePostcode

        (json(1) \ "id").as[String] mustBe "990091234513"
        (json(1) \ addressKey \ linesKey).as[Seq[String]] mustBe Seq("11 Test Street")
        (json(1) \ addressKey \ postcodeKey).as[String] mustBe addressLookupMultiplePostcode
      }
    }

    "return a single address with multiple lines, a separate town, and a GB country" in {
      running(fakeApplication()) {
        val result = route(app, addressLookupRequest(lookupJson(addressLookupMultilinePostcode))).get

        status(result) mustBe OK

        val json = addressLookupArray(result)

        json.size mustBe 1
        (json.head \ addressKey \ linesKey).as[Seq[String]] mustBe
          Seq("Flat 2", "12 Test Road", "Test Estate")
        (json.head \ addressKey \ townKey).as[String] mustBe "Test Town"
        (json.head \ addressKey \ postcodeKey).as[String] mustBe addressLookupMultilinePostcode
        (json.head \ addressKey \ countryKey \ "code").as[String] mustBe "GB"
        (json.head \ addressKey \ countryKey \ "name").as[String] mustBe "United Kingdom"
      }
    }

    "return only matching address records when filter matches one address line" in {
      running(fakeApplication()) {
        val result = route(app, addressLookupRequest(lookupJson(addressLookupMultiplePostcode, Some("10")))).get

        status(result) mustBe OK

        val json = addressLookupArray(result)

        json.size mustBe 1
        (json.head \ "id").as[String] mustBe "990091234512"
        (json.head \ addressKey \ linesKey).as[Seq[String]] mustBe Seq("10 Test Street")
      }
    }

    "return all matching address records when filter matches multiple address lines" in {
      running(fakeApplication()) {
        val result =
          route(app, addressLookupRequest(lookupJson(addressLookupMultiplePostcode, Some("Test Street")))).get

        status(result) mustBe OK

        val json = addressLookupArray(result)

        json.size mustBe 2
        (json.head \ addressKey \ linesKey).as[Seq[String]] mustBe Seq("10 Test Street")
        (json(1) \ addressKey \ linesKey).as[Seq[String]] mustBe Seq("11 Test Street")
      }
    }

    "return an empty array when filter does not match any address lines" in {
      running(fakeApplication()) {
        val result = route(app, addressLookupRequest(lookupJson(addressLookupMultiplePostcode, Some("No Match")))).get

        status(result) mustBe OK
        addressLookupArray(result) mustBe Seq.empty
      }
    }

    "default to an empty array for an unknown postcode" in {
      running(fakeApplication()) {
        val result = route(app, addressLookupRequest(lookupJson(addressLookupUnknownPostcode))).get

        status(result) mustBe OK
        addressLookupArray(result) mustBe Seq.empty
      }
    }

    "return 400 when request json does not match the expected model" in {
      running(fakeApplication()) {
        val result = route(
          app,
          addressLookupRequest(Json.obj("filter" -> "10"))
        ).get

        status(result) mustBe BAD_REQUEST
      }
    }
  }
}

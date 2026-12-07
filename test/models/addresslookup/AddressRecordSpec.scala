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
import play.api.libs.json.Json
import uk.gov.hmrc.disaregistrationstubs.models.addresslookup.AddressRecord

class AddressRecordSpec extends AnyWordSpec with Matchers {

  private val addressRecordJson = Json.obj(
    "id"             -> "990091234512",
    "uprn"           -> 990091234512L,
    "address"        -> Json.obj(
      "lines"    -> Seq("10 Test Street"),
      "town"     -> "Test town",
      "postcode" -> "ZZ11 1ZZ",
      "country"  -> Json.obj("code" -> "GB", "name" -> "United Kingdom")
    ),
    "language"       -> "en",
    "localCustodian" -> Json.obj("code" -> 121, "name" -> "NORTH SOMERSET")
  )

  "AddressRecord" should {

    "read and write a pair of coordinates without changing their order" in {
      val coordinates = Seq(BigDecimal("-2.9"), BigDecimal("51.4"))
      val json        = addressRecordJson ++ Json.obj("location" -> coordinates)
      val record      = json.as[AddressRecord]

      record.location     shouldBe Some(coordinates)
      Json.toJson(record) shouldBe json
    }

    "reject a location containing only one coordinate" in {
      val record = addressRecordJson.as[AddressRecord]

      an[IllegalArgumentException] should be thrownBy {
        record.copy(location = Some(Seq(BigDecimal("-2.9"))))
      }
    }
  }
}

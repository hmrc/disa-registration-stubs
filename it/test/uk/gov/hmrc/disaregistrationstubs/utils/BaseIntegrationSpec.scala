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

package uk.gov.hmrc.disaregistrationstubs.utils

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import org.scalatest.concurrent.{IntegrationPatience, ScalaFutures}
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.{BeforeAndAfterAll, BeforeAndAfterEach}
import org.scalatestplus.play.guice.GuiceOneServerPerSuite
import play.api.Application
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.ws.WSClient
import utils.{InjectorSupport, TestConstants}

trait BaseIntegrationSpec
    extends AnyWordSpec
    with Matchers
    with ScalaFutures
    with IntegrationPatience
    with GuiceOneServerPerSuite
    with BeforeAndAfterAll
    with BeforeAndAfterEach
    with InjectorSupport
    with TestConstants {

  protected val wireMockServer = new WireMockServer(wireMockConfig().dynamicPort())

  protected def config: Map[String, Any] =
    Map(
      "microservice.services.auth.host" -> "localhost",
      "microservice.services.auth.port" -> wireMockServer.port()
    )

  override def fakeApplication(): Application =
    GuiceApplicationBuilder().configure(config).build()

  override def beforeAll(): Unit = {
    wireMockServer.start()
    super.beforeAll()
  }

  override def beforeEach(): Unit = {
    wireMockServer.resetAll()
    super.beforeEach()
  }

  override def afterAll(): Unit =
    try super.afterAll()
    finally wireMockServer.stop()

  protected lazy val wsClient: WSClient = inject[WSClient]
  protected def baseUrl: String         = s"http://localhost:$port"
}

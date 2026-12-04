/*
 * Copyright 2024 HM Revenue & Customs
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

package businessrates.authorisation.connectors

import businessrates.authorisation.models._
import play.api.http.Status
import play.api.libs.json.{Json, Reads}
import play.api.libs.ws.writeableOf_JsValue
import uk.gov.hmrc.http.HttpReads.Implicits._
import uk.gov.hmrc.http.client.HttpClientV2
import uk.gov.hmrc.http.{HeaderCarrier, HttpResponse, StringContextOps, UpstreamErrorResponse}
import uk.gov.hmrc.play.bootstrap.config.ServicesConfig

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class ModernisedBackendConnector @Inject() (val http: HttpClientV2, servicesConfig: ServicesConfig)
    extends BackendConnector with ModernisedRequestErrorLogging {

  val modernisedName = "voa-modernised-api"
  lazy val backendUrl: String = servicesConfig.baseUrl(modernisedName)
  lazy val backendApiKeyHeader: Seq[(String, String)] = {
    val modernisedApiHeaderPath = s"$modernisedName.apiHeader"
    val keyPath = s"$modernisedApiHeaderPath.name"
    val maybeKey = servicesConfig.getConfString(keyPath, "")
    maybeKey match {
      case "" =>
        logger.error(s"Could not find config for microservice.services.$keyPath")
        None
      case key =>
        val valuePath = s"$modernisedApiHeaderPath.value"
        val maybeValue = servicesConfig.getConfString(valuePath, "")
        maybeValue match {
          case "" =>
            logger.error(s"Could not find config for microservice.services.$valuePath")
            None
          case value => Some(key -> value)
        }
    }
  }.toSeq

  val groupAccountsUrl = s"$backendUrl/customer-management-api/organisation"
  val individualAccountsUrl: String = s"$backendUrl/customer-management-api/person"

  override def getOrganisationByGGId(
        ggId: String
  )(implicit hc: HeaderCarrier, ec: ExecutionContext): Future[Option[Organisation]] =
    getOrganisation(ggId, "governmentGatewayGroupId")

  override def getPerson(
        externalId: String
  )(implicit hc: HeaderCarrier, ec: ExecutionContext): Future[Option[Person]] = {
    implicit val apiFormat: Reads[Person] = Person.apiFormat
    val url = s"$individualAccountsUrl?governmentGatewayExternalId=$externalId"
    logModernisedErrorResponse(
      response = http
        .get(url"$url")
        .setHeader(backendApiKeyHeader: _*)
        .withProxy
        .execute[Option[Person]],
      errorInfo = Seq("governmentGatewayExternalId" -> externalId),
      url = url
    )
  }

  private def getOrganisation(id: String, paramName: String)(implicit
        hc: HeaderCarrier,
        ec: ExecutionContext
  ): Future[Option[Organisation]] = {
    implicit val apiFormat: Reads[Organisation] = Organisation.apiFormat
    val url = s"$groupAccountsUrl?$paramName=$id"
    logModernisedErrorResponse(
      response = http
        .get(url"$url")
        .setHeader(backendApiKeyHeader: _*)
        .withProxy
        .execute[Option[Organisation]],
      errorInfo = Seq(paramName -> id),
      url = url
    )
  }

  override def updateCredentials(personId: String, groupId: String, externalId: String)(implicit
        hc: HeaderCarrier,
        ec: ExecutionContext
  ): Future[Unit] = {
    val url = s"$backendUrl/customer-management-api/credential/$personId"

    val headers = Seq("GG-Group-ID" -> groupId, "GG-External-ID" -> externalId) ++ backendApiKeyHeader

    logModernisedErrorResponse(
      response = http
        .patch(url"$url")
        .withBody(Json.obj())
        .setHeader(headers: _*)
        .withProxy
        .execute[HttpResponse]
        .flatMap { response =>
          response.status match {
            case status if Status.isSuccessful(status) => Future.unit
            case status                                => Future.failed(UpstreamErrorResponse(response.body, status))
          }
        },
      errorInfo = Seq(
        "personId"   -> personId,
        "groupId"    -> groupId,
        "externalId" -> externalId
      ),
      url = url
    )
  }
}

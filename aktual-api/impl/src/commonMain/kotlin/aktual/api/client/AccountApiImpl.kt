package aktual.api.client

import aktual.api.model.account.BootstrapRequest
import aktual.api.model.account.BootstrapResponse
import aktual.api.model.account.ChangePasswordRequest
import aktual.api.model.account.ChangePasswordResponse
import aktual.api.model.account.LoginMethodsResponse
import aktual.api.model.account.LoginRequest
import aktual.api.model.account.LoginResponse
import aktual.api.model.account.NeedsBootstrapResponse
import aktual.api.model.account.ValidateResponse
import aktual.core.model.Password
import aktual.core.model.ServerUrl
import aktual.core.model.Token
import aktual.di.ServerChosenScope
import dev.zacsweers.metro.ContributesBinding
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.ContentType.Text.Html
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType

@ContributesBinding(ServerChosenScope::class)
class AccountApiImpl(
  @param:AktualClient private val client: HttpClient,
  private val serverUrl: ServerUrl,
) : AccountApi {
  override suspend fun needsBootstrap(): NeedsBootstrapResponse.Success {
    val response =
      try {
        client.get { url(serverUrl, "/account/needs-bootstrap") }
      } catch (e: ResponseException) {
        if (e.response.status in LOGIN_STATUSES) e.response.requireNotHtml()
        throw e
      }
    response.requireNotHtml()
    return response.body<NeedsBootstrapResponse.Success>()
  }

  override suspend fun loginMethods(): LoginMethodsResponse.Success =
    client.get { url(serverUrl, "/account/login-methods") }.body<LoginMethodsResponse.Success>()

  override suspend fun ownerCreated(): Boolean =
    client
      .get {
        url(serverUrl, "/admin/owner-created/")
      }
      .body<Boolean>()

  override suspend fun bootstrap(body: BootstrapRequest): BootstrapResponse.Success =
    client
      .post {
        url(serverUrl, "/account/bootstrap")
        jsonContentType()
        setBody(body)
      }
      .body<BootstrapResponse.Success>()

  override suspend fun login(body: LoginRequest.Password): LoginResponse =
    try {
      client
        .post {
          url(serverUrl, "/account/login")
          jsonContentType()
          setBody(body)
        }
        .body<LoginResponse.Success>()
    } catch (e: ResponseException) {
      e.response.body<LoginResponse.Failure>()
    }

  override suspend fun login(body: LoginRequest.OpenId): LoginResponse =
    try {
      client
        .post {
          url(serverUrl, "/account/login")
          jsonContentType()
          setBody(body)
        }
        .body<LoginResponse.Success>()
    } catch (e: ResponseException) {
      e.response.body<LoginResponse.Failure>()
    }

  override suspend fun login(body: LoginRequest.Header, password: Password): LoginResponse =
    try {
      client
        .post {
          url(serverUrl, "/account/login")
          header(AktualHeaders.PASSWORD, password.value)
          jsonContentType()
          setBody(body)
        }
        .body<LoginResponse.Success>()
    } catch (e: ResponseException) {
      e.response.body<LoginResponse.Failure>()
    }

  override suspend fun changePassword(
    body: ChangePasswordRequest,
    token: Token,
  ): ChangePasswordResponse.Success =
    client
      .post {
        url(serverUrl, "/account/change-password")
        header(AktualHeaders.TOKEN, token.value)
        jsonContentType()
        setBody(body)
      }
      .body<ChangePasswordResponse.Success>()

  override suspend fun validate(token: Token): ValidateResponse =
    try {
      client
        .get {
          url(serverUrl, "/account/validate")
          header(AktualHeaders.TOKEN, token.value)
        }
        .body<ValidateResponse.Success>()
    } catch (e: ResponseException) {
      e.response.body<ValidateResponse.Failure>()
    }
}

private fun HttpResponse.requireNotHtml() {
  if (contentType()?.match(Html) == true) throw HtmlResponseException(request.url.toString())
}

// What a login page answers with if it doesn't redirect. Other errors are more likely a broken
// proxy or a wrong address
private val LOGIN_STATUSES = setOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)

package aktual.api.client

import aktual.api.model.account.LoginRequest
import aktual.core.model.AktualJson
import aktual.core.model.Password
import aktual.test.AccountResponses
import aktual.test.CoMockEngineInterceptor
import aktual.test.latestRequest
import aktual.test.respondJson
import aktual.test.testHttpClient
import app.cash.burst.InterceptTest
import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class AccountApiTest {
  @InterceptTest val mockEngineInterceptor = CoMockEngineInterceptor()
  private val mockEngine = mockEngineInterceptor.engine

  private val api =
    AccountApiImpl(client = testHttpClient(mockEngine, AktualJson), serverUrl = SERVER_URL)

  @Test
  fun `Header login sends raw password`() = runTest {
    mockEngine += { respondJson(AccountResponses.LOGIN_SUCCESS_200) }

    api.login(LoginRequest.Header(), Password("P@ssw0rd!"))

    val request = mockEngine.latestRequest()
    assertThat(request.headers[AktualHeaders.PASSWORD]).isEqualTo("P@ssw0rd!")
  }

  @Test
  fun `A login page in front of the server is recognised`() = runTest {
    for (status in
      listOf(HttpStatusCode.OK, HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)) {
      mockEngine += { respondHtml(status) }

      assertFailure { api.needsBootstrap() }.isInstanceOf<HtmlResponseException>()
    }
  }

  @Test
  fun `An error page from a proxy isn't taken for a login page`() = runTest {
    mockEngine += { respondHtml(BadGateway) }

    assertFailure { api.needsBootstrap() }.isInstanceOf<ResponseException>()
  }

  private fun MockRequestHandleScope.respondHtml(status: HttpStatusCode) =
    respond(
      content = "<html></html>",
      status = status,
      headers = headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8"),
    )
}

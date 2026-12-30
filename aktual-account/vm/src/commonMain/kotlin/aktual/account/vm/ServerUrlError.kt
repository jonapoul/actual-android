package aktual.account.vm

import aktual.core.tls.HostAndPort
import kotlin.jvm.JvmInline

sealed interface ServerUrlError {
  data class Failed(val message: String) : ServerUrlError

  // Failed to connect to a local network address without the permission
  data object LocalNetworkBlocked : ServerUrlError

  // A web page answered instead of the server, usually a login page in front of it
  data object BehindLoginPage : ServerUrlError

  // The user closed the certificate sheet without trusting it
  @JvmInline value class UntrustedCertificate(val hostAndPort: HostAndPort) : ServerUrlError
}

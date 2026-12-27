package aktual.core.utils

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlin.uuid.Uuid

class UuidV5Test {
  // From RFC 9562 appendix A.4
  @Test
  fun `Matches the RFC's example`() {
    val dns = Uuid.parse("6ba7b810-9dad-11d1-80b4-00c04fd430c8")
    assertThat(uuidV5(dns, "www.example.com").toString())
      .isEqualTo("2ed6657d-e927-568b-95e1-2665a8aea6a2")
  }
}

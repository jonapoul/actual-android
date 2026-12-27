package aktual.budget.model

import aktual.budget.model.CleanupTemplate.Overspend
import aktual.budget.model.CleanupTemplate.Sink
import aktual.budget.model.CleanupTemplate.Source
import aktual.test.isEqualToList
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test

class CleanupTemplateJsonTest {
  @Test
  fun `Reads back what it writes`() {
    val group = CleanupGroupId("a")
    val templates =
      listOf(Source(groupId = null), Source(group), Sink(group, weight = 2), Overspend(group))
    assertThat(CleanupTemplateJson.decode(CleanupTemplateJson.encode(templates)))
      .isEqualTo(templates)
  }

  @Test
  fun `Writes null groups`() {
    assertThat(CleanupTemplateJson.encode(listOf(Source(groupId = null))))
      .isEqualTo("""[{"groupId":null,"role":"source"}]""")
  }

  @Test
  fun `Skips what it can't read`() {
    val json = """[{"role":"new-role"},5,{"role":"sink","groupId":null,"weight":3,"extra":true}]"""
    assertThat(CleanupTemplateJson.decode(json)).isEqualToList(Sink(groupId = null, weight = 3))
    assertThat(CleanupTemplateJson.decode("null")).isEmpty()
    assertThat(CleanupTemplateJson.decode("not json")).isEmpty()
  }
}

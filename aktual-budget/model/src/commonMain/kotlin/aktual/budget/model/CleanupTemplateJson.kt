package aktual.budget.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

/**
 * Reads and writes a category's cleanup_def as upstream stores it. Anything we don't understand is
 * left out, as upstream ignores it too.
 */
object CleanupTemplateJson {
  // Unlike other columns, upstream tells a null group apart from a missing one
  private val json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
  }

  fun decode(string: String): List<CleanupTemplate> =
    try {
      (json.parseToJsonElement(string) as? JsonArray)?.mapNotNull(::decode).orEmpty()
    } catch (_: IllegalArgumentException) {
      emptyList()
    }

  fun encode(templates: List<CleanupTemplate>): String = json.encodeToString(templates)

  private fun decode(element: JsonElement): CleanupTemplate? =
    try {
      json.decodeFromJsonElement(CleanupTemplate.serializer(), element)
    } catch (_: IllegalArgumentException) {
      null
    }
}

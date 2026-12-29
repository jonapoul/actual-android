package aktual.budget.rules.domain

import aktual.budget.model.Condition
import aktual.budget.model.Field
import aktual.budget.model.Operator
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleAction
import aktual.budget.model.ScheduleId
import aktual.budget.rules.domain.EntityName.Named
import aktual.test.isEqualToList
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import kotlin.test.Test
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

class EntityNamesTest {
  @Test
  fun `A list keeps the rule's order and its missing ids`() {
    val ids = JsonArray(listOf("b", "gone", "a").map(::JsonPrimitive))
    assertThat(condition(Payee, OneOf, ids).entityNames(NAMES))
      .isNotNull()
      .isEqualToList(Named("Bravo"), Deleted, Named("Alpha"))
  }

  @Test
  fun `No payee is blank rather than deleted`() {
    assertThat(condition(Payee, Is, JsonNull).entityNames(NAMES)).isNotNull().isEqualToList(Blank)
  }

  @Test
  fun `Text matched against a payee isn't an id`() {
    assertThat(condition(Payee, Contains, JsonPrimitive("a")).entityNames(NAMES)).isNull()
    assertThat(condition(Notes, Is, JsonPrimitive("a")).entityNames(NAMES)).isNull()
  }

  @Test
  fun `Schedules can be named or unnamed or deleted`() {
    assertThat(link("s").entityName(NAMES)).isEqualTo(Named("Rent"))
    assertThat(link("unnamed").entityName(NAMES)).isEqualTo(UnnamedSchedule)
    assertThat(link("gone").entityName(NAMES)).isEqualTo(Deleted)
  }

  @Test
  fun `Only actions setting an id have a name`() {
    assertThat(set(Payee).entityName(NAMES)).isEqualTo(Named("Alpha"))
    assertThat(set(Notes).entityName(NAMES)).isNull()
    assertThat(set(Payee, RuleAction.Options(template = "{{notes}}")).entityName(NAMES)).isNull()
  }

  private fun condition(field: Field, operator: Operator, value: JsonElement) =
    Condition(field = field, operator = operator, value = value)

  private fun link(id: String) = RuleAction(value = JsonPrimitive(id), op = LinkSchedule)

  private fun set(field: Field, options: RuleAction.Options? = null) =
    RuleAction(
      value = JsonPrimitive("a"),
      op = RuleAction.Op.Set,
      field = field,
      options = options,
    )

  private companion object {
    val NAMES =
      EntityNames(
        payees = persistentMapOf(PayeeId("a") to "Alpha", PayeeId("b") to "Bravo"),
        schedules = persistentMapOf(ScheduleId("s") to "Rent", ScheduleId("unnamed") to ""),
      )
  }
}

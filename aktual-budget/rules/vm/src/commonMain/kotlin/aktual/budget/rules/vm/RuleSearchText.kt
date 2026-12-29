package aktual.budget.rules.vm

import aktual.budget.model.Condition
import aktual.budget.model.RuleAction
import aktual.budget.rules.domain.EntityName
import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.Rule
import aktual.budget.rules.domain.entityName
import aktual.budget.rules.domain.entityNames
import aktual.core.l10n.StringLookup
import dev.zacsweers.metro.Inject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

// Mirrors ruleToString in packages/desktop-client/src/components/ManageRules.tsx
@Inject
internal class RuleSearchText(private val strings: StringLookup) {
  suspend fun of(rule: Rule, names: EntityNames): String = buildList {
    if (rule.stage == Pre || rule.stage == Post) add(strings[rule.stage.label()])
    rule.conditions.forEach { addAll(conditionText(it, names)) }
    rule.actions.forEach { addAll(actionText(it, names)) }
  }
    .joinToString(separator = " ")

  private suspend fun conditionText(condition: Condition, names: EntityNames) = buildList {
    add(strings[condition.field.label(condition.options)])
    val operator = condition.operator
    add(if (operator is Unknown) operator.raw else strings[operator.label()])
    val entityNames = condition.entityNames(names)
    val value = condition.value
    when {
      entityNames != null -> entityNames.forEach { add(text(it)) }
      value is JsonArray -> value.forEach { add(it.jsonPrimitive.content) }
      value is JsonPrimitive -> value.contentOrNull?.let(::add)
    }
  }

  private suspend fun actionText(action: RuleAction, names: EntityNames) = buildList {
    add(strings[action.op.label()])
    action.field?.let { add(strings[it.label(options = null)]) }
    when (action.op) {
      RuleAction.Op.Set,
      LinkSchedule,
      AppendNotes,
      PrependNotes,
      SetSplitAmount -> {
        val name = action.entityName(names)
        val text = if (name != null) text(name) else action.value?.contentOrNull
        text?.let(::add)
      }
      DeleteTransaction,
      Unknown -> Unit
    }
  }

  private suspend fun text(name: EntityName): String =
    when (name) {
      is Named -> name.name
      is Missing -> strings[name.label()]
    }
}

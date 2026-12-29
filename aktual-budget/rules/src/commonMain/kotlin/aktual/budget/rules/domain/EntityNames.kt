package aktual.budget.rules.domain

import aktual.budget.model.AccountGroupId
import aktual.budget.model.AccountId
import aktual.budget.model.CategoryGroupId
import aktual.budget.model.CategoryId
import aktual.budget.model.Condition
import aktual.budget.model.Field
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleAction
import aktual.budget.model.ScheduleId
import aktual.budget.model.isIdField
import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * The name of everything in the budget that a rule can refer to by ID. Deleted things keep their
 * name, and merged payees have the name of the payee they were merged into.
 */
@Immutable
data class EntityNames(
  private val accounts: ImmutableMap<AccountId, String> = persistentMapOf(),
  private val accountGroups: ImmutableMap<AccountGroupId, String> = persistentMapOf(),
  private val categories: ImmutableMap<CategoryId, String> = persistentMapOf(),
  private val categoryGroups: ImmutableMap<CategoryGroupId, String> = persistentMapOf(),
  private val payees: ImmutableMap<PayeeId, String> = persistentMapOf(),
  private val schedules: ImmutableMap<ScheduleId, String> = persistentMapOf(),
) {
  operator fun get(id: AccountId): String? = accounts[id]

  operator fun get(id: AccountGroupId): String? = accountGroups[id]

  operator fun get(id: CategoryId): String? = categories[id]

  operator fun get(id: CategoryGroupId): String? = categoryGroups[id]

  operator fun get(id: PayeeId): String? = payees[id]

  /** Empty for a schedule without a name */
  operator fun get(id: ScheduleId): String? = schedules[id]

  /** For IDs in a rule's JSON. Null when there's no such entity, or [field] doesn't hold IDs */
  fun of(field: Field, id: String): String? =
    when (field) {
      Acct,
      Account -> get(AccountId(id))
      AccountGroup -> get(AccountGroupId(id))
      Category -> get(CategoryId(id))
      CategoryGroup -> get(CategoryGroupId(id))
      Description,
      Payee -> get(PayeeId(id))
      Amount,
      Cleared,
      Date,
      ImportedDescription,
      ImportedPayee,
      Notes,
      Parent,
      PayeeName,
      Reconciled,
      Saved,
      Transfer,
      Unknown -> null
    }

  /** What to show for an ID in a rule's JSON, null or empty if there isn't one */
  fun nameOf(field: Field, id: String?): EntityName =
    if (id.isNullOrEmpty()) Blank else of(field, id).toEntityName()
}

/** What to show in place of an ID */
@Immutable
sealed interface EntityName {
  data class Named(val name: String) : EntityName

  /** Nothing to call it, so say why instead */
  sealed interface Missing : EntityName

  /** The ID points at something the budget no longer has any record of */
  data object Deleted : Missing

  data object UnnamedSchedule : Missing

  /** There's no ID, as in "payee is nothing" */
  data object Blank : Missing
}

/** Null when the condition's value isn't an ID, like the text of "payee contains" */
fun Condition.entityNames(names: EntityNames): List<EntityName>? {
  val kind = conditionValueKind(field, operator)
  if (!field.isIdField() || kind != Entity && kind != EntityList) return null
  return when (val value = value) {
    is JsonArray -> value.map { names.nameOf(field, it.jsonPrimitive.contentOrNull) }
    is JsonPrimitive -> listOf(names.nameOf(field, value.contentOrNull))
    is JsonObject -> null
  }
}

/** Null when the action's value isn't an ID */
@Suppress("ElseCaseInsteadOfExhaustiveWhen")
fun RuleAction.entityName(names: EntityNames): EntityName? {
  val field = field
  val id = value?.contentOrNull
  return when (op) {
    RuleAction.Op.Set -> {
      val isTemplated = options?.template != null || options?.formula != null
      if (field.isIdField() && !isTemplated) names.nameOf(field, id) else null
    }

    LinkSchedule ->
      when {
        id.isNullOrEmpty() -> Blank
        names[ScheduleId(id)]?.isEmpty() == true -> UnnamedSchedule
        else -> names[ScheduleId(id)].toEntityName()
      }

    else -> null
  }
}

private fun String?.toEntityName(): EntityName =
  if (this == null) Deleted else EntityName.Named(this)

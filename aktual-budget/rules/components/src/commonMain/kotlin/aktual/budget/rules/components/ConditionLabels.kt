package aktual.budget.rules.components

import aktual.budget.model.Amount
import aktual.budget.model.Condition
import aktual.budget.model.Field
import aktual.budget.model.Operator
import aktual.budget.rules.domain.AmountFlow
import aktual.budget.rules.domain.ConditionSchema
import aktual.budget.rules.domain.ConditionValueKind
import aktual.budget.rules.domain.EntityName
import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.RANGE_END
import aktual.budget.rules.domain.RANGE_START
import aktual.budget.rules.domain.amountFlow
import aktual.budget.rules.domain.editableKind
import aktual.budget.rules.domain.entityNames
import aktual.budget.rules.domain.toRecurConfigOrNull
import aktual.budget.schedules.components.description
import aktual.core.l10n.Strings
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.LocalDateFormatter
import aktual.core.ui.formattedString
import aktual.core.utils.capitalized
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

@Composable
fun Field.label(): String =
  when (this) {
    Account,
    Acct -> Strings.rulesFieldAccount
    AccountGroup -> Strings.rulesFieldAccountGroup
    Field.Amount -> Strings.rulesFieldAmount
    Category -> Strings.rulesFieldCategory
    CategoryGroup -> Strings.rulesFieldCategoryGroup
    Date -> Strings.rulesFieldDate
    Notes -> Strings.rulesFieldNotes
    Description,
    Payee -> Strings.rulesFieldPayee
    PayeeName -> Strings.rulesFieldPayeeName
    ImportedDescription,
    ImportedPayee -> Strings.rulesFieldImportedPayee
    Saved -> Strings.rulesFieldSaved
    Transfer -> Strings.rulesFieldTransfer
    Parent -> Strings.rulesFieldParent
    Cleared -> Strings.rulesFieldCleared
    Reconciled -> Strings.rulesFieldReconciled
    Unknown -> Strings.rulesFieldUnknown
  }

// The field with its direction, e.g. "amount (outflow)"
@Composable
fun Condition.fieldLabel(): String =
  when (amountFlow) {
    Either -> field.label()
    Inflow -> Strings.rulesFieldAmountInflow
    Outflow -> Strings.rulesFieldAmountOutflow
  }

@Composable
fun AmountFlow.label(): String =
  when (this) {
    Either -> Strings.reportsFormulaQueryFlowEither
    Inflow -> Strings.reportsFormulaQueryFlowInflow
    Outflow -> Strings.reportsFormulaQueryFlowOutflow
  }

@Composable
fun Operator.label(): String =
  when (this) {
    Contains -> Strings.rulesOperatorContains
    DoesNotContain -> Strings.rulesOperatorDoesNotContain
    GreaterThan -> Strings.rulesOperatorGreaterThan
    GreaterThanOrEquals -> Strings.rulesOperatorGreaterThanOrEquals
    HasAnyTag -> Strings.rulesOperatorHasAnyTag
    HasNoneOfTags -> Strings.rulesOperatorHasNoneOfTags
    HasTags -> Strings.rulesOperatorHasTags
    Is -> Strings.rulesOperatorIs
    IsApprox -> Strings.rulesOperatorIsApprox
    IsBetween -> Strings.rulesOperatorIsBetween
    IsNot -> Strings.rulesOperatorIsNot
    LessThan -> Strings.rulesOperatorLessThan
    LessThanOrEquals -> Strings.rulesOperatorLessThanOrEquals
    Matches -> Strings.rulesOperatorMatches
    NotOneOf -> Strings.rulesOperatorNotOneOf
    OffBudget -> Strings.rulesOperatorOffBudget
    OnBudget -> Strings.rulesOperatorOnBudget
    OneOf -> Strings.rulesOperatorOneOf
    is Unknown -> Strings.rulesOperatorUnknown(raw)
  }

@Composable
fun EntityName.text(): String =
  when (this) {
    is Named -> name
    Deleted -> Strings.commonDeletedName
    UnnamedSchedule -> Strings.commonUnnamedSchedule
    Blank -> Strings.reportsFormulaQueryNothing
  }

/** With text standing in for a missing name italic and subdued */
@Composable
fun List<EntityName>.styledText(): AnnotatedString {
  val missing = SpanStyle(color = colors.textTertiary, fontStyle = Italic)
  val texts = map { it.text() }
  return buildAnnotatedString {
    texts.forEachIndexed { index, text ->
      if (index > 0) append(", ")
      if (this@styledText[index] is Missing) {
        withStyle(missing) { append(text) }
      } else {
        append(text)
      }
    }
  }
}

@Composable
fun Condition.valueLabel(
  names: EntityNames,
  schema: ConditionSchema = FilterConditions,
): AnnotatedString? {
  val kind = editableKind(schema)
  return if (kind == Entity || kind == EntityList) {
    entityNames(names)?.styledText()
  } else {
    plainValueLabel(kind)?.let(::AnnotatedString)
  }
}

@Composable
private fun Condition.plainValueLabel(kind: ConditionValueKind?): String? =
  when (kind) {
    Entity,
    EntityList -> null
    TextList -> (value as JsonArray).joinToString { it.jsonPrimitive.content }
    Text,
    Day -> value.jsonPrimitive.content
    DayRange ->
      value.jsonObject.let { range ->
        Strings.reportsFormulaQueryRange(
          range[RANGE_START]?.jsonPrimitive?.content.orEmpty(),
          range[RANGE_END]?.jsonPrimitive?.content.orEmpty(),
        )
      }
    Recurrence -> value.toRecurConfigOrNull()?.description(LocalDateFormatter.current)
    Money -> Amount(value.jsonPrimitive.long).formattedString()
    MoneyRange ->
      value.jsonObject.let { range ->
        Strings.reportsFormulaQueryRange(
          Amount(range.getValue(RANGE_START).jsonPrimitive.long).formattedString(),
          Amount(range.getValue(RANGE_END).jsonPrimitive.long).formattedString(),
        )
      }
    Flag ->
      if (value.jsonPrimitive.boolean) {
        Strings.reportsFormulaQueryTrue
      } else {
        Strings.reportsFormulaQueryFalse
      }
    NoValue -> null
    null -> value.toString()
  }

// E.g. "Category is one of Food, Fuel"
@Composable
fun Condition.description(
  names: EntityNames,
  schema: ConditionSchema = FilterConditions,
): String =
  listOfNotNull(
      fieldLabel().capitalized(),
      operator.label(),
      valueLabel(names, schema)?.text,
    )
    .joinToString(separator = " ")

package aktual.budget.rules.ui.list

import aktual.budget.model.Amount
import aktual.budget.model.Condition
import aktual.budget.model.CurrencyConfig
import aktual.budget.model.Field.Amount
import aktual.budget.model.NumberFormatConfig
import aktual.budget.model.RecurConfig
import aktual.budget.model.RuleAction
import aktual.budget.model.RuleAction.Op.Set
import aktual.budget.model.RuleStage
import aktual.budget.rules.domain.EntityName
import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.entityName
import aktual.budget.rules.domain.entityNames
import aktual.budget.rules.ui.displayString
import aktual.budget.rules.ui.string
import aktual.budget.rules.vm.label
import aktual.budget.schedules.components.description
import aktual.core.l10n.Strings
import aktual.core.ui.LocalCurrencyConfig
import aktual.core.ui.LocalDateFormatter
import aktual.core.ui.LocalNumberFormatConfig
import aktual.core.ui.LocalPrivacyEnabled
import aktual.core.ui.highlighted
import aktual.core.ui.redacted
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.stringResource

@Composable internal fun RuleStage.string(): String = stringResource(label())

private fun Condition.recurConfig(): RecurConfig? =
  (value as? JsonObject)
    ?.takeIf { field == Date }
    ?.let { Json.decodeFromJsonElement(RecurConfig.serializer(), it) }

@Composable
internal fun rememberConditionText(
  prefix: String,
  condition: Condition,
  names: EntityNames,
  styles: RuleSpanStyles,
  query: String = "",
): AnnotatedString {
  val fieldText = condition.field.string(condition.options)
  val opText = condition.operator.displayString()

  val dateFormat = LocalDateFormatter.current
  val numberFormat = LocalNumberFormatConfig.current
  val currency = LocalCurrencyConfig.current
  val privacy = LocalPrivacyEnabled.current

  val missingNames = missingNameStrings()
  val recurConfig = remember(condition) { condition.recurConfig() }
  val recurText = recurConfig?.description(dateFormat)

  return remember(
      condition,
      styles,
      opText,
      fieldText,
      names,
      missingNames,
      recurText,
      numberFormat,
      currency,
      privacy,
      query,
    ) {
      buildAnnotatedString {
          withStyle(styles.default) { append(prefix) }
          withStyle(styles.highlighted) { append(fieldText) }
          withStyle(styles.default) {
            append(" ")
            append(opText)
            append(" ")
          }
          val value = condition.value
          val entityNames = condition.entityNames(names)
          when {
            entityNames != null && value is JsonArray ->
              appendList(entityNames, styles) { appendName(it, missingNames, styles) }

            entityNames != null -> entityNames.forEach { appendName(it, missingNames, styles) }

            value is JsonPrimitive -> {
              withStyle(styles.highlighted) {
                if (condition.field == Amount) {
                  append(
                    Amount(value.int)
                      .toString(
                        numberFormatConfig = numberFormat,
                        currencyConfig = currency,
                        includeSign = true,
                        isPrivacyEnabled = privacy,
                      ),
                  )
                } else {
                  append(value.contentOrNull.orEmpty())
                }
              }
            }

            value is JsonArray -> {
              appendList(value, styles) { element ->
                withStyle(styles.highlighted) { append(element.jsonPrimitive.content) }
              }
            }

            value is JsonObject -> {
              if (condition.field != Date || recurText == null) {
                error("Should only see a JSON object in a condition value for a date: $condition")
              }
              withStyle(styles.highlighted) { append(recurText) }
            }
          }
        }
        .highlighted(query)
    }
    .redacted()
}

@Composable
internal fun rememberActionText(
  action: RuleAction,
  names: EntityNames,
  styles: RuleSpanStyles,
  query: String = "",
): AnnotatedString {
  val opText = action.opString()
  val fieldText = action.field?.string(options = null)
  val setToText = if (action.op == Set) Strings.rulesActionSetTo else null

  val numberFormat = LocalNumberFormatConfig.current
  val currency = LocalCurrencyConfig.current
  val privacy = LocalPrivacyEnabled.current

  val missingNames = missingNameStrings()

  return remember(
      action,
      styles,
      opText,
      fieldText,
      setToText,
      names,
      missingNames,
      numberFormat,
      currency,
      privacy,
      query,
    ) {
      buildAnnotatedString {
          val content = action.value?.content.orEmpty()
          val name = action.entityName(names)
          when (action.op) {
            AppendNotes -> {
              withStyle(styles.default) {
                append(opText)
                append(" ")
              }
              withStyle(styles.highlighted) { append(content) }
            }
            DeleteTransaction,
            Unknown -> withStyle(styles.default) { append(opText) }
            LinkSchedule -> {
              withStyle(styles.default) {
                append(opText)
                append(" ")
              }
              name?.let { appendName(it, missingNames, styles) }
            }
            PrependNotes -> {
              withStyle(styles.default) {
                append(opText)
                append(" ")
              }
              withStyle(styles.highlighted) { append(content) }
            }
            Set -> {
              withStyle(styles.default) {
                append(opText)
                append(" ")
              }
              withStyle(styles.highlighted) { append(fieldText) }
              withStyle(styles.default) { append(setToText) }
              if (name != null) {
                appendName(name, missingNames, styles)
              } else {
                withStyle(styles.highlighted) {
                  if (action.field == Amount) {
                    append(formatAmount(action, numberFormat, currency, privacy))
                  } else {
                    append(content)
                  }
                }
              }
            }
            SetSplitAmount -> {
              withStyle(styles.default) {
                append(opText)
                append(" ")
              }
              withStyle(styles.highlighted) {
                append(formatAmount(action, numberFormat, currency, privacy))
              }
            }
          }
        }
        .highlighted(query)
    }
    .redacted()
}

private fun AnnotatedString.Builder.appendName(
  name: EntityName,
  missingNames: ImmutableMap<EntityName.Missing, String>,
  styles: RuleSpanStyles,
) =
  when (name) {
    is Named -> withStyle(styles.highlighted) { append(name.name) }
    is Missing -> withStyle(styles.missing) { append(missingNames.getValue(name)) }
  }

private inline fun <T> AnnotatedString.Builder.appendList(
  items: List<T>,
  styles: RuleSpanStyles,
  appendItem: (T) -> Unit,
) {
  withStyle(styles.default) { append("[") }
  items.forEachIndexed { index, item ->
    if (index > 0) withStyle(styles.default) { append(", ") }
    appendItem(item)
  }
  withStyle(styles.default) { append("]") }
}

private fun formatAmount(
  action: RuleAction,
  numberFormat: NumberFormatConfig,
  currency: CurrencyConfig,
  privacy: Boolean,
): String =
  Amount(action.value?.content?.toInt() ?: 0)
    .toString(
      numberFormatConfig = numberFormat,
      currencyConfig = currency,
      includeSign = true,
      isPrivacyEnabled = privacy,
    )

@Composable private fun RuleAction.opString(): String = stringResource(op.label())

// The text of each name that's missing, looked up here since building an AnnotatedString can't
@Composable
private fun missingNameStrings(): ImmutableMap<EntityName.Missing, String> =
  listOf(EntityName.Deleted, EntityName.UnnamedSchedule, EntityName.Blank)
    .associateWith { stringResource(it.label()) }
    .toImmutableMap()

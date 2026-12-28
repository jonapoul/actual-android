package aktual.budget.model

/** How far back an account's balance chart goes. */
enum class BalanceChartRange(override val value: String) : SerializableByString {
  ThreeMonths("three-months"),
  Year("year"),
  AllTime("all-time");

  companion object {
    val Default = Year
  }
}

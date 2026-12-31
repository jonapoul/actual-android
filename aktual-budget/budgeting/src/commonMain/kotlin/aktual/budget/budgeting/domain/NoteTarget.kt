package aktual.budget.budgeting.domain

import aktual.budget.model.CategoryGroupId
import aktual.budget.model.CategoryId
import kotlin.jvm.JvmInline
import kotlinx.datetime.YearMonth

// What a note is about. Its ID is the note's row in the notes table, as upstream
sealed interface NoteTarget {
  val id: String

  @JvmInline
  value class Category(val category: CategoryId) : NoteTarget {
    override val id: String
      get() = category.value
  }

  @JvmInline
  value class Group(val group: CategoryGroupId) : NoteTarget {
    override val id: String
      get() = group.value
  }

  @JvmInline
  value class Month(val month: YearMonth) : NoteTarget {
    override val id: String
      get() = "budget-$month"
  }
}

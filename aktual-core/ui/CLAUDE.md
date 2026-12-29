# aktual-core:ui

Shared Compose components and theming. The components' KDoc covers how to use them. This file is about which to pick.

## Material wrappers

Outside this module, use the `Aktual*` wrappers (`AktualButton`, `AktualTextField`, `AktualTopAppBar`, ...) rather than Material3's composables. If a wrapper lacks a parameter you need, add it to the wrapper. When wrapping another Material3 composable, add it to `REPLACEMENTS` in the `WrappedMaterialImport` detekt rule.

## Tokens

- Read colors, typography, text sizes, line heights and letter spacings from `AktualTheme`. Never write a raw `N.sp`: import the scale statically (`import aktual.core.ui.AktualTheme.textSizes`, then `textSizes.small`) and use the nearest entry, or add one if none fits.
- Spacing uses `Dimens` (dp), not `AktualTheme`.

## Text

- Don't use `FontFamily.Monospace`, except for log messages and stack traces. Use `TextStyle.tabular()` for numbers that should line up and `TextStyle.disambiguated()` for code and IDs (`FontFeatures.kt`). Names and prose get plain Inter.
- Never join text with a ` · ` dot separator. Use separate `Text`s with spacing, commas (`joinToString()`), parentheses (`Queries (3)`), or `; ` when the items can contain commas.
- Section labels, card titles and table headers are sentence case. Don't `uppercase()` them or add letter spacing.
- Text standing in for a missing value, like "No payee" or "Nothing", is italic and subdued.

## Layout

- **Top bars**: pass `scrollBehavior = hazeState.scrollBehavior` to `AktualTopAppBar`, `hazedTopBar(hazeState, listState)` as its modifier, and `hazedTopBarContent` to the content. Custom toolbars use `topAppBarHeight()`.
- **Navigation icon**: budget screens that can be the root of a tab's stack use `NavDrawerOrBackIconButton()`, and don't take a `BackNavigator` for it.
- **Cards**: use `CardColumn` or `CardRow`, passing `contentPadding` and `onClick` rather than chaining `padding`/`clickable`. `Modifier.card` is only for cases they can't cover.
- **Settings**: use `SectionLabel` above a card of `SettingRow`s separated by `SettingDivider`s (`SettingRows.kt`).
- **Content width**: forms, settings and lists of plain rows shouldn't stretch across a wide window. Use `Modifier.limitContentWidth()` on a scrolling `Column`, or `LimitedWidthBox` around a `LazyColumn`.
- **Scrollbars**: pass the screen's `contentPadding` to `scrollbar` / `verticalScrollWithBar` when content scrolls behind the top or bottom bars, or `Zero` when only the bottom bars overlap it.

## Sheets

- Lay out a sheet's page with `SheetPage`, or `EditorSheet` when it edits one value with cancel and confirm. Don't build the title, margins and button row yourself.
- For a list of single choices, use `RadioOptionRow` in a `selectableGroup()` column.
- When something in a sheet leads to another sheet, show it as a page of the same one with `SheetHost`.
- When deleting something from a list, do it straight away with an undo snackbar if it can be restored, like anything tombstoned in the budget. Otherwise ask first with `ConfirmSheet`.

## Lists

- Put a row's actions, like delete, in `RowActionsBox`. Use `RowMenuButtonSpacer` on the shimmer and on rows without actions, so they line up.
- Put the screen's main action and its search in FABs, not the top bar: `SearchCornerFabs`, or `CornerFabs` without search. Labels are one word (`Create`, `Add`). Toggle FABs with `isVisible` rather than an `if`, and hide the create FAB when the empty state has its own create button.
- Search in place rather than on a separate screen: keep the query in the list's view model and filter there.
- End scroll content behind FABs with `FabClearance` + `BottomSpacing`.
- `ListSchedulesScreen` is the reference for all of this.

## Edit screens

Screens with unsaved-change tracking use `EditFabs`, `BackOrDiscardButton` and `DiscardChangesDialog` (`EditScreens.kt`). If a text field's `TextFieldState` lives in the UI, reset it alongside the view model's revert. `EditRuleScreen` is the reference.

## Loading, failure and empty states

- Build shimmers from `ShimmerLine`, `ShimmerBlock` and `ShimmerChip`, not hardcoded bar heights. Lay them out like the loaded content, using the real composable's padding and size constants, in the same file.
- Put `.shimmer()` on the content, not on anything with a background, or the background fades too. Share one `rememberShimmer(Window)` between the pieces.
- For a whole loading screen without a shimmer use `LoadingScreen`. Size `AktualProgressIndicator` with `size`, not `Modifier.size`, so the stroke scales.
- Use `FailureScreen` (or `FailureCard` inside a list) for load failures and empty lists. Icons: the default for local failures, `CloudWarning` for server or network ones, `MaterialIcons.SearchOff` for an entity that wasn't found. Empty lists and unsupported features use the feature's own icon with `tone = Neutral`.

## Buttons and clickables

- Use `AktualButton` and `AktualIconButton` with a `ButtonKind`, passing `isLoading` rather than building a spinner, and `variant = Secondary` for the less prominent of two. Only drop to `BasicTextButton` / `BasicIconButton` for colours no kind covers.
- Use `DialogTextButton` in dialog button slots.
- Plain `Modifier.clickable` / `selectable` already show hover. Where the surface is known, pass `hoverIndication(...)` the matching upstream token, like `tableRowBackgroundHover`. Don't pass `indication = ripple()`, which brings back Material's hover layer.
- An opaque hover colour hides any background drawn before the clickable, so put a translucent highlight like a selected state after it.
- For an icon that shows text when tapped use `AktualTooltip`, or `AktualHelpTooltip` for a "?" beside a label.

## Other

- Use `CapturedAnimatedVisibility` when the content depends on state that goes away as it hides, like an error (`SyncBudgetSheet` is the reference). Keep plain `AnimatedVisibility` for content that must stay live while it leaves: interactive pieces, content with its own animations, and items in lazy lists.
- When an icon depends on state, use `AnimatedIcon`, or `ExpandChevron` for expand/collapse. The `Aktual*` buttons already do this.
- Show snackbars through `AktualSnackbarHost`, or `LocalSnackbars` for ones that should outlive the screen, with `showNoticeSnackbar`, `showWarningSnackbar` or `showErrorSnackbar`.
- Screens take a single `onAction: OnAction<FooAction>` for their sealed action type. Don't declare a per-screen `fun interface FooActionHandler`.

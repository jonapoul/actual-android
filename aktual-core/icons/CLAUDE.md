# aktual-core:icons

Icons as `ImageVector` properties, one per file, in two families: `AktualIcons` (custom SVGs, package `aktual.core.icons`) and `MaterialIcons` (package `aktual.core.icons.material`).

- Before adding or picking an icon, check whether upstream Actual has one for the same purpose, and prefer it over a Material icon. Upstream SVGs live in `/home/jon/dev/actual/packages/component-library/src/icons/{v0,v1,v2}/`. To see which one Actual uses for a given action, grep `packages/desktop-client/src` for `Svg<Name>` (e.g. delete uses `SvgTrash`).
- Add icons with the `/add-svg-icon` and `/add-material-icon` skills, and country flags with `/add-flag`.
- Square `AktualIcons` whose paths fill the whole viewBox pass `padded = true`, so they don't look bigger than Material icons. Non-square ones pass `width`/`height` instead of `size`.
- Show a flag with `Flag(regionCode)` or `flagPainter(regionCode)` (`aktual.core.icons.flags`). Only the flags the app uses are bundled.

---
name: add-flag
description: Add a country flag to the aktual-core:icons module by converting a Flagpack SVG to a vector drawable. Use when the app needs a flag it doesn't bundle yet, or when fixing an existing one.
argument-hint: "<region-code>"
---

Add a country flag as `aktual-core/icons/src/commonMain/composeResources/drawable/flag_<region>.xml`, and a branch for it to `flagResource` in `aktual.core.icons.flags`.

## Source

Flags come from the large (32x24) set of [Flagpack](https://github.com/Yummygum/flagpack-core) (`svg/l/`), with some exceptions:
- `sa`, `ar`, `es`, `pt` and `hr` use the small set (`svg/s/`), since their large ones are much bigger.
- `gb`, the Union Jack in `au`, and the taegeuk in `kr` are generated from the official geometry, since Flagpack's are inaccurate. They keep Flagpack's colours, and `au` and `kr` keep its stars and trigrams.
- `hu` uses the official red `#CE2939`, since Flagpack's looks orange.
- `eu` is drawn by hand, since Flagpack has none.

## Converting

Convert with `npx svg2vectordrawable`, but prepare the SVG first, since the converter has gaps:
- It turns named colours (`white`, `black`, `red`) black and ignores `style="fill:..."`. Use hex attributes.
- It ignores `clip-path`, and only turns a `<mask>` into a clip when the mask is top-level (not in `<defs>`), defined before its use, and made of `<path>`s rather than `<rect>`s. Rewrite each `<clipPath>` as a `<mask>` that meets those rules.
- It ignores `transform` on rects. Bake translations into `x`/`y`.
- Flagpack's "outside" stroke masks only show the outer half of a stroke. Drop the mask and draw the stroke before the fill it outlines (e.g. South Africa, Liechtenstein).

Then round the `pathData` numbers to 1 decimal place to save space (2 for `li`, whose crown outline breaks at 1). Render the result and compare it with the source before committing.

Run `./gradlew :aktual-core:icons:compileAll` to check it compiles.

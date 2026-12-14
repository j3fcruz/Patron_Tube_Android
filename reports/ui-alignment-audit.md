# UI audit — label and button alignment (static, source-level)

Scope: all Compose UI under `app/src/main/java/.../ui/**` (17 files; no XML layouts exist). Method: scripted inventory of padding/spacing/size literals, every `Row` without `verticalAlignment`, every button/chip row, then manual review in context. **No rendering was possible** (no Android SDK or emulator in this workspace), so nothing below is screenshot-verified.

## Defects found and corrected (IMPLEMENTED)
| P | Defect | Fix |
|---|---|---|
| P0 | Chip/button rows were plain `Row`s and clip or overflow off-screen on narrow screens or large font size: Settings theme / SafeSearch / speed chips (speed = 5 chips ≈ 360dp), Search type chips, Home quick chips, Library add buttons, Channel subscribe row, Account sign-out row, API-key button row, three link TextButtons in Settings and API-key, consent link row | New `ActionRow` (wrapping `FlowRow`, 8dp gap on both axes) used in all of them |
| P1 | Home "Recently opened": source tag positioned with a hard-coded `padding(start = 188.dp)` that silently depended on VideoRow's thumbnail width | `VideoRow` gained a `footer` slot; the tag now sits inside the text column |
| P1 | Region field and its Save button top-aligned, so the button sat above the field's centre | Row centred vertically |
| P1 | Playlist rows used a 140dp thumbnail, video rows 160dp, so row text started at different x on Search/Playlists/Home | One `Dimens.RowThumbnailWidth` (160dp) for both |
| P2 | Trailing/leading TextButtons and IconButtons used 8dp outer padding; with Material's own 12dp that puts labels at 20dp while body text starts at 16dp (SectionHeader actions, Library/Settings/API-key/Search text buttons, YouTube attribution link also had 8dp padding inside a 16dp inset) | `Dimens.ButtonEdgeInset` (4dp) so labels/icons land on the 16dp margin |
| P2 | Library saved/history rows: delete icon sat 4dp inside the margin used by every other row | End inset applied |
| P2 | Channel rows 10dp vertical padding vs 8dp in all other list rows | 8dp |
| P2 | "SafeSearch" and "Default speed" labels were flush against their chips with no gap | `ControlLabel` (16dp start, 8dp above/below) |
| P2 | "Play all" button touched the top bar | 8dp vertical padding |
| P3 | Media tag gap 6dp, media text gap 12dp literals; API-key progress spinner at default 40dp enlarged the button row | tokens; spinner 24dp |

New shared tokens: `ui/theme/Dimens.kt` (`Screen`, `ItemGap`, `ContentGap`, `IconGap`, `RowThumbnailWidth`, `ButtonEdgeInset`). New components in `Components.kt`: `ActionRow`, `ControlLabel`; `VideoRow(footer=)`.

## Checked and left unchanged
- Button label centring, icon-to-label gap: Material buttons handle centring; icon gaps already use `ButtonIconGap()` since r06.
- Button heights: no custom heights anywhere; all buttons use Material defaults, so heights are consistent. The only full-width button is the consent "Accept and continue".
- Corner radii: all from the theme shapes; no per-screen radii.
- Typography: only the theme text styles are used (no per-screen font sizes or weights, except `SourceTag`'s intentional Medium label).
- Remaining literals still in screens (mostly `16.dp` screen margin, 8/12dp gaps) are consistent values but not yet routed through `Dimens`; migrating all ~100 sites without a compiler to catch mistakes was judged riskier than the benefit. DEFERRED.

## Not done / limits
- NOT VERIFIED: Android compile, lint, any rendered layout, light/dark, landscape, font scaling, small screens. BLOCKED here (no SDK/emulator).
- Not counted individually: text labels. Controls reviewed: about 90 (buttons, chips, switches, tabs, icon buttons, clickable rows) on 19 screens.

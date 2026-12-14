# UI audit — labels and buttons (static, source-level)

Scope: every Button/IconButton/Chip/Switch/Checkbox/Tab/NavigationBarItem/clickable and its visible or spoken label in `app/src/main/java/.../ui/**` (about 90 controls, 19 screens). Method: scripted inventory of control declarations plus manual review in context. **Not** a runtime or screen-reader test.

## Result
- No dead controls found: every control calls a real handler. The only no-op `onClick` is the intentionally disabled "Checking…" button on the channel screen.
- Defects found were accessibility and label clarity. Fixed in r06.

| ID | Finding | Fix |
|---|---|---|
| A1 | Icon-only buttons with generic names ("Remove", "More", "Rename", "Delete", "Clear") in lists: screen reader could not tell which item | Names now include the item (e.g. "Remove <title> from saved videos") |
| A2 | Selected filter chips (search type, theme, SafeSearch, speed, Explore categories) indicated by color only | `TubeFilterChip` adds a check mark when selected |
| A3 | Row + inner control both focusable (consent checkbox, attest checkbox, all Settings switches) | Whole row is one `toggleable` node with a checkbox/switch role; inner control is display-only |
| A4 | Bottom navigation: labels hidden on unselected tabs; icon name duplicated the label | Labels always shown; icon decorative |
| A5 | Section/screen titles not exposed as headings | `heading()` on `SectionHeader` and top bar titles |
| A6 | Video thumbnail acted as a button with no label; channel-name link under 48dp | Click label "Play video" + title as description; channel link min height 48dp with "Open channel" label |
| A7 | Ambiguous or non-descriptive spoken names: "Allow", "Save" (region), "Show"/"Hide" (API key) | Spoken names "Allow: <permission>", "Save region", "Show/Hide API key" (each contains the visible text) |
| A8 | External links in Settings used the in-app chevron | Open-in-new icon and "Open in browser" click label |
| L1 | "Clear all" (search history) vs "Clear app history" vs "Clear history" | Search: "Clear search history" |
| L2 | "YouTube playlist" button read as a noun, not an action | "Add to YouTube playlist" |
| L3 | SafeSearch option labeled "None" | "Off" |
| L4 | Icon/label gaps inconsistent (4dp spacer, 6dp spacer, two leading spaces in "  Play all") | Single `ButtonIconGap()` |
| L5 | Empty `Text("")` used as a spacer in Settings | `Spacer` |

## Observed, not changed
- All strings are hard-coded in Kotlin (no `strings.xml`), so nothing is translatable. Extracting them is a separate, mechanical change. DEFERRED.
- The privacy gate offers "Accept and continue" only; declining means leaving the app. Acceptable for a gate, but consider an explicit "Exit".
- "Clear search history", "Clear history" and "Clear app history" act immediately with no confirmation or undo (only "Delete all data" confirms).
- Region field does not force uppercase keyboard (value is upper-cased on input).

## Verification status
IMPLEMENTED (source). NOT VERIFIED: Android compile, lint, TalkBack, device/emulator, screenshots.

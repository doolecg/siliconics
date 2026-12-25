# Window Mockups — Pixel Layout & Theme Notes

All three windows are drawn at 1× Minecraft game pixels using the mod's `widgets.png` / `widgets.json`, `Layout.java` constants (`MARGIN=7`, `WORDS=8`, `TOP=24`, `GAP=4`, `SPLIT=2`, `BUTTON=14`, `TAB=22`, `SLOT=18`, `NINE=162`), `Theme.java` colours, and Minecraft's native 8 px bitmap font (`ascii.png`), then scaled 4× with nearest-neighbor.

Every window fits inside the `854 × 480` GUI scale 2 budget (**`427 × 240` game pixels**), including any left-edge back tab and open suggestions dropdown.

---

## 1. Power Bank (`power_bank.png`)

- **Window size**: `216 × 143` game px (fits comfortably inside `427 × 240`; no player inventory).
- **Window frame**: `Theme.window(0, 0, 216, 143, false)` (`panel` 9-slice + orange upper/lower rail strip).

### Positions & Sizes (game pixels, window-relative)
| Element | `x` | `y` | `w` | `h` | Widget / Notes |
|---|---:|---:|---:|---:|---|
| Title `"Battery Bank"` | 8 | 8 | — | 8 | `Theme.title`, `Theme.TEXT` |
| Block count `"27 blocks"` | right `208` | 8 | — | 8 | `Theme.textRight`, `Theme.DIM` |
| Bank-window gauge (outer steel) | 7 | 24 | 34 | 68 | Picture of the Power Bank's casing & window |
| Gauge iron window frame | 12 | 29 | 24 | 58 | 1 px `Theme.IRON` outline |
| Gauge glass well (fill area) | 13 | 30 | 22 | 56 | `Theme.SLOT` empty back; calm green level + bright top row |
| `"Stored"` / `"334.8M / 540M FE"` | 47 / right `208` | 26 | 161 | 8 | Label `Theme.DIM`, value `Theme.TEXT` |
| `"In"` / `"+42,000 FE/t"` | 47 / right `208` | 40 | 161 | 8 | Label `Theme.DIM`, value `Theme.OK` |
| `"Out"` / `"-18,500 FE/t"` | 47 / right `208` | 52 | 161 | 8 | Label `Theme.DIM`, value `Theme.WARN` |
| `"Full in"` / `"7m 16s"` | 47 / right `208` | 66 | 161 | 8 | Label `Theme.DIM`, value `Theme.TEXT` (switches to `"Empty in"` when draining) |
| `"Max rate"` / `"540,000 FE/t"` | 47 / right `208` | 80 | 161 | 8 | Label `Theme.MUTED`, value `Theme.DIM` |
| Horizontal rule | 7 | 97 | 202 | 2 | Top line `Theme.HEADER`, lower line `Theme.EDGE` |
| `"Input"` label | 8 | 107 | 35 | 8 | `Theme.DIM` |
| Input limit `TextField` | 47 | 104 | 88 | 14 | `search_box`, value `Theme.TEXT`, `"FE/t"` right-aligned `Theme.MUTED` |
| Input redstone `UiButton` | 137 | 104 | 72 | 14 | Cycles `Always` / `With signal` / `No signal` / `Never`; `button_normal` (`Theme.TEXT`) when Always, `button_active` (`Theme.GOLD`) when gated |
| `"Output"` label | 8 | 125 | 35 | 8 | `Theme.DIM` |
| Output limit `TextField` | 47 | 122 | 88 | 14 | `search_box`, value `Theme.TEXT`, `"FE/t"` right-aligned `Theme.MUTED` |
| Output redstone `UiButton` | 137 | 122 | 72 | 14 | Shown active (`"With signal"`, `button_active`, `Theme.GOLD`) |

### Colours Used (`Theme.java` names)
- Chrome & surfaces: `PANEL`, `PLATE`, `EDGE`, `RIM`, `HEADER`, `SLOT`, `IRON`
- Accents & states: `WARN`, `GOLD`, `OK`
- Text: `TEXT`, `DIM`, `MUTED`
- Gauge energy fill (matches Power Bank block `model.py`): calm green cells `#133D1C` / `#1D622B` / `#277D37`, meniscus `OK` + `#7CE87B`, glass sheen `#7A8C9E` / `#B8C8D8`.

---

## 2. List Filter (`list_filter.png`)

- **Window size**: `176 × 183` game px (`198 × 183` total when left back-arrow tab is shown; fits inside `427 × 240`).
- **Window frame**: `Theme.window(0, 0, 176, 183, false)`.

### Positions & Sizes (game pixels, window-relative; back tab sits at `x = -22`)
| Element | `x` | `y` | `w` | `h` | Widget / Notes |
|---|---:|---:|---:|---:|---|
| Back-arrow tab (when opened from a card) | -22 | 24 | 24 | 22 | `tab_unselected`, overlaps window left edge by 2 px; 7×7 pixel back arrow in `Theme.DIM` |
| Title `"List Filter"` | 8 | 8 | — | 8 | `Theme.title`, `Theme.TEXT` |
| 27 sample slots (3 rows × 9 cols) | 7 | 24 | 162 | 54 | `slot` (`18 × 18` each) |
| Mode button `"Only these"` / `"All but these"` | 7 | 82 | 96 | 14 | `button_normal` (`Theme.TEXT`) |
| `"Kind only"` toggle button | 105 | 82 | 64 | 14 | `button_active` (`Theme.GOLD`) when on, `button_normal` (`Theme.TEXT`) when off |
| Player inventory (3 × 9) | 7 | 100 | 162 | 54 | `slot` (`18 × 18` each) |
| Player hotbar (1 × 9) | 7 | 158 | 162 | 18 | `Layout.GAP = 4` below main inventory |

### Colours Used (`Theme.java` names)
- Chrome & widgets: `panel`, `slot`, `tab_unselected`, `button_normal`, `button_active`
- Text & icon: `TEXT`, `DIM`, `GOLD`

---

## 3. Advanced Filter (`advanced_filter.png`)

- **Window size**: `258 × 233` game px (`280 × 233` total when left back-arrow tab is shown).
- **Fits `427 × 240` without cramping**: placing `"Kind only"` and the quiet rule note beside the `162`-wide player inventory in the bottom band keeps `Layout.TOP = 24`, `Layout.MARGIN = 7`, `Layout.GAP = 4`, and full `16 px` rows for all 6 visible list entries while staying `7 px` under the `240 px` vertical cap.

### Positions & Sizes (game pixels, window-relative; back tab sits at `x = -22`)
| Element | `x` | `y` | `w` | `h` | Widget / Notes |
|---|---:|---:|---:|---:|---|
| Back-arrow tab (when opened from a card) | -22 | 24 | 24 | 22 | `tab_unselected`, 7×7 pixel back arrow in `Theme.DIM` |
| Title `"Advanced Filter"` | 8 | 8 | — | 8 | `Theme.title`, `Theme.TEXT` |
| Line count `"9 / 64"` | right `250` | 8 | — | 8 | `Theme.textRight`, `Theme.DIM` |
| Example slot | 7 | 24 | 18 | 18 | `slot`; dropping an item opens suggestions for itself, its `#tag`s, and its `@mod` |
| Filter `TextField` | 27 | 26 | 182 | 14 | `search_box`, focused `1 px` `Theme.WARN` outline, hint `"Item, #tag or @mod"` in `Theme.MUTED` |
| `"Add"` `UiButton` | 211 | 26 | 40 | 14 | `button_normal`, `Theme.TEXT` |
| Suggestions dropdown (overlay) | 27 | 41 | 182 | 38 | `Theme.HEADER` fill, `1 px` `Theme.RIM` outline, `12 px` rows; hovered row `Theme.EDGE` with `Theme.GOLD` word and `Theme.DIM` kind (`item` / `tag` / `mod`); other rows `Theme.TEXT` + `Theme.MUTED` |
| Scrolling list container | 7 | 46 | 244 | 100 | `inset`; holds 6 visible rows × `16 px` + `2 px` top/bottom padding |
| List row `i` (`i = 0..5`) | 9 | `48 + 16*i` | 237 | 16 | Plain row (hovered row `Theme.PLATE`, no coloured left border) |
| — Row picture | 11 | `ry` | 16 | 16 | Item / fluid bucket / mod icon |
| — Row name | 30 | `ry + 4` | up to 118 | 8 | `Theme.TEXT`, truncated with `Theme.fit` |
| — Row kind label (`item` / `fluid` / `tag` / `mod`) | right `187` | `ry + 4` | — | 8 | `Theme.textRight`, `Theme.MUTED` |
| — `Allow` / `Not` switch | 191 | `ry + 1` | 36 | 14 | `button_normal`, label in `Theme.OK` (`Allow`) or `Theme.WARN` (`Not`) |
| — Remove `x` button | 229 | `ry + 1` | 14 | 14 | `button_danger`, `"x"` in `UiButton.RED` (`#EB8F8A`) |
| Scrollbar thumb | 247 | 48 | 2 | 96 track | `Theme.DIM`, thumb height proportional to `6 / lines.size()` |
| `"Kind only"` button | 7 | 150 | 74 | 14 | `button_normal` / `button_active` |
| Quiet rule note (`"Not wins over Allow"`) | 8 | 170 | 74 | 20 | Two lines, `Theme.DIM` |
| Player inventory (3 × 9) | 89 | 150 | 162 | 54 | `slot` (`18 × 18` each) |
| Player hotbar (1 × 9) | 89 | 208 | 162 | 18 | `Layout.GAP = 4` below main inventory |

### Colours Used (`Theme.java` names)
- Chrome & surfaces: `HEADER`, `PANEL`, `PLATE`, `EDGE`, `RIM`, `SLOT`
- Text & labels: `TEXT`, `DIM`, `MUTED`
- Semantic states: `OK` (`Allow`), `WARN` (`Not`, focused field border), `GOLD` (active toggle / chosen suggestion), `UiButton.RED` (`x` remove button)

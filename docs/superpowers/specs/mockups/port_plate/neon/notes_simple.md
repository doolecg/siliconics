# Port Plate Redesign — Simplified Notes (C & D)

Two minimal designs distilled to four elements matching the owner's sketch: **wide flat base**, **status light**, **plain raised ring**, and **plain dark centred socket** (with one plain 3-box round gland when cables connect). No screws, lug caps, ticks, gold pins, clamps, ribs, flutes, or corner steps.

**Recommendation:** **Design C (Unbroken Line)** for the strongest, cleanest silhouette at both close range and 64 px/block; **Design D (Four Short Bars)** if an even quieter glow footprint on large walls is preferred.

---

## Shared Constraints & Palette

- **Box count:** **12 boxes** for each plate (limit: 14); **3 boxes** for the plain round gland (limit: 3). Axis-aligned boxes only on the plate; exact 4-way D4 symmetry.
- **Steel tones (3 total):**
  - `N0` (`#171619`) — plain dark socket opening (`6..10`)
  - `N2` (`#2F2D33`) — wide base (`1..15`), side walls, well floor (`4..12`), rear chest anchor (`2..14`, `z = -1..0`), plain socket surround (`5..11`)
  - `N4` (`#4D4A53`) — raised ring front face (`3..4`), socket side rim, gland front
- **Status colours (1 colour + at most 1 brighter tone per state):**
  - Green (working): `#3CC44B` / `#8CFF86`
  - Amber (waiting): `#E89220` / `#FFD46B`
  - Red (not connected): `#DC3A3A` / `#FF827A`
- **Central socket & plain gland:**
  - Socket: `5.0..11.0` plain dark housing (`z = 1.2..1.6`) on the flat `z = 1.2` well floor (`4..12`), with a `6..10` pitch-dark `N0` opening.
  - Gland (3 boxes, `z = 1.6..3.0`, max `6.2..9.8`): two crossed octagonal body boxes (`z = 1.6..2.6`) + one plain `6.7..9.3` entry collar (`z = 2.6..3.0`).

---

## Design C — Thin Unbroken Light Line (12 boxes)

- **Light:** One thin unbroken glowing line (`m = 2.4..3.0`, `z = 1.0..1.65`) sitting all the way round between the wide `1..15` base and the `3..4` raised ring — visible cleanly from both front and side.
- **Greatest depth (`z1`) by edge distance (`d`):**
  | Edge distance `d` | Greatest `z1` | Rule (`z1 <= min(d, 3)`) | Part |
  |---:|---:|:---:|---|
  | `1.0` | `1.00` | OK | Wide flat base (`1.0..15.0`) |
  | `2.4` | `1.65` | OK | Thin unbroken light line (`2.4..3.0`) |
  | `3.0` | `2.75` | OK | Plain raised ring (`3.0..4.0`) |
  | `4.0` | `1.20` | OK | Flat well floor (`4.0..12.0`) |
  | `5.0` | `1.60` | OK | Plain dark centred socket (`5.0..11.0`) |
  - Rear chest anchor: `d = 2.0`, `z = -1.0..0.0`.
- **Green animation (`simple_c_green_anim.png`):** Optional slow brightness breath (`16×32`, 2 frames: `#3CC44B` steady -> `#8CFF86` pulse, `frametime: 20` ticks / 1.0 s per frame), or static `#3CC44B`.

---

## Design D — Four Short Centred Light Bars (12 boxes)

- **Light:** Four short glowing bars (`6.0..10.0`, `m = 2.0..3.0`, `z = 1.0..1.85`) centred on the four sides between the wide base and the raised ring, with `#8CFF86` / `#FFD46B` / `#FF827A` on the middle 2 px of each front face.
- **Greatest depth (`z1`) by edge distance (`d`):**
  | Edge distance `d` | Greatest `z1` | Rule (`z1 <= min(d, 3)`) | Part |
  |---:|---:|:---:|---|
  | `1.0` | `1.00` | OK | Wide flat base (`1.0..15.0`) |
  | `2.0` | `1.85` | OK | Four short centred light bars (`6..10`, `2.0..3.0`) |
  | `3.0` | `2.75` | OK | Plain raised ring (`3.0..4.0`) |
  | `4.0` | `1.20` | OK | Flat well floor (`4.0..12.0`) |
  | `5.0` | `1.60` | OK | Plain dark centred socket (`5.0..11.0`) |
  - Rear chest anchor: `d = 2.0`, `z = -1.0..0.0`.
- **Green animation (`simple_d_green_anim.png`):** Optional slow centre pulse (`16×32`, 2 frames: flat `#3CC44B` -> `#8CFF86` 2 px bar core, `frametime: 16` ticks / 0.8 s per frame), or static.

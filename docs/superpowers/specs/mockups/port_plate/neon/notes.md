# Port Plate Redesign — Design Notes

Two finished port plate designs with a heavy stepped foot gripping the block/chest, a glowing scanner-style ring around the central well, one centred hopper-iron socket at `z = 1.2`, and one fixed-size round cable gland (`z = 1.2..3.0`, max `6.2..9.8`) where up to nine S-curved cables converge cleanly.

**Recommendation:** **Design A (Stepped Scanner)**. It captures the four bolted corner lugs and segmented scanner cell ring directly, reads clearly as heavy hardware from ten blocks away, and stays calm on dense walls because dark steel frames each of the 12 small cells.

---

## Design A — Stepped Scanner (Recommended)

- **What it takes from each reference picture:**
  - `1_scanner.png`: Four projecting bolted corner lugs (`N6` screw heads on outer corners), 12 discrete glowing scanner cells (3 per side with `N1` dividers) circling the central opening, and inward cardinal alignment ticks on the collar.
  - `2_stacked_discs.png`: Three concentric stepped dark-steel tiers widest against the block (`m = 1.0` foot, `m = 2.0` scanner housing, `m = 3.0` raised inner collar) plus a `z = -1..0` dark anchor collar that closes the 1px chest gap.
  - `5_ribbed_flared_shade.png`: Segmented light rhythm around the collar and a tapered, round-looking central cable gland.
- **Box count (plate without gland/cables):** **30 boxes** (limit: 32; 0 turned boxes; exact 4-way D4 symmetry).
- **Central socket & gland:**
  - Socket: `5.0..11.0` outer hopper-iron rim (`z = 1.2..1.75`), `5.6..10.4` dark recessed opening with 4 symmetrical gold contact pins (`z = 1.2`).
  - Gland (when 1–9 cables connect): 3 stacked octagonal steps (`6` boxes total, `z = 1.2..3.0`, widest nut `6.2..9.8`).
- **Greatest depth (`z1`) by distance from block edge (`d`):**
  | Edge distance `d` | Greatest `z1` | Rule (`z1 <= min(d, 3)`) | Part |
  |---:|---:|:---:|---|
  | `1.0` | `1.00` | OK | Corner lug bases (`1.0..4.0`) |
  | `1.2` | `0.80` | OK | Cardinal base flanges (`1.2..2.0`) |
  | `2.0` | `2.00` | OK | Corner lug retainer caps (`2.0..4.0`) & backing beds (`z1 = 1.40`) |
  | `2.1` | `1.95` | OK | Glowing 3-cell scanner strips (`2.1..3.0`) |
  | `3.0` | `2.65` | OK | Raised inner aperture collar rails (`3.0..4.0`) |
  | `4.0` | `1.20` | OK | Central well floor (`4.0..12.0`) |
  | `5.0` | `1.75` | OK | Centred socket rim (`5.0..5.6`) |
  - Rear anchor sleeve: `d = 2.0`, `z = -1.0..0.0` (hidden on full blocks, flush inside chest `1..15 x 0..14`).
- **Green working animation (`scanner_cells_green_anim.png`):**
  - Strip size: `16 x 64` (4 frames of `16 x 16`).
  - Frame order & timing: `frametime: 5` ticks (0.25 s/frame), `frames: [0, 1, 2, 3]` (1.0 s cycle).
  - Motion: All 12 cells stay steadily lit in `G2` (`#3CC44B`) while a single `G3` (`#8CFF86`) highlight sweeps clockwise across Cell 1 -> Cell 2 -> Cell 3 on all four sides in 4-way lockstep, followed by a calm 1-frame settle on Frame 3. No dark blink, so large walls stay calm.

---

## Design B — Clamped Diffuser

- **What it takes from each reference picture:**
  - `2_stacked_discs.png`: Wide chamfered-octagon dark-steel backplate widest right against the block (`m = 1.0`, corners chamfered to `1.8`) plus the `z = -1..0` chest-grip anchor.
  - `4_square_glass_lamp.png`: Thick glowing diffuser layer (`z = 0.9..1.85`) sitting proudly off the dark backplate so light reads from both its side wall and exposed front rim.
  - `5_ribbed_flared_shade.png`: Alternating fluted light/mid glass ribs around the glowing collar so it reads as optical glass rather than a flat neon bar.
  - `3_brown_plates_teal_channels.png`: Chamfered corners and four stepped dark-steel cardinal clamps locking over the glowing diffuser ring, splitting it into four luminous L-wrapped corner arcs.
- **Box count (plate without gland/cables):** **31 boxes** (limit: 32; 0 turned boxes; exact 4-way D4 symmetry).
- **Central socket & gland:** Same centred `5.0..11.0` hopper-iron socket (`5.6..10.4` opening) and `z = 1.2..3.0` (`<= 6.2..9.8`) round gland as Design A.
- **Greatest depth (`z1`) by distance from block edge (`d`):**
  | Edge distance `d` | Greatest `z1` | Rule (`z1 <= min(d, 3)`) | Part |
  |---:|---:|:---:|---|
  | `1.0` | `0.90` | OK | Wide cardinal base skirts (`1.0..1.8`) |
  | `1.2` | `1.20` | OK | Cardinal outer clamp feet (`1.2..2.0`) |
  | `1.8` | `0.90` | OK | Chamfered-octagon base core (`1.8..14.2`) |
  | `2.0` | `2.00` | OK | Cardinal clamp straps (`z = 1.85..2.00`) over ribbed diffuser (`z = 0.90..1.85`) |
  | `2.8` | `2.65` | OK | Raised dark front aperture shroud (`2.8..4.0`) |
  | `3.0` | `1.85` | OK | Inner backing wall behind diffuser (`3.0..4.0`) |
  | `4.0` | `1.20` | OK | Central well floor (`4.0..12.0`) |
  | `5.0` | `1.75` | OK | Centred socket rim (`5.0..5.6`) |
  - Rear anchor sleeve: `d = 2.0`, `z = -1.0..0.0`.
- **Green working animation (`diffuser_ring_green_anim.png`):**
  - Strip size: `16 x 64` (4 frames of `16 x 16`).
  - Frame order & timing: `frametime: 6` ticks (0.30 s/frame), `frames: [0, 1, 2, 3, 2, 1]` (1.8 s smooth ping-pong cycle).
  - Motion: A quiet `G3` highlight pulses outward from the four chamfered corners along each ribbed L-arc toward the cardinal clamps while keeping total ring brightness constant.

# Siliconics — Default Visual Style Language

**Reference Anchor Block:** Coal / Fuel Generator (`generator`, v4)
**Inspirations:** Minecraft vanilla Netherite & Hopper metals, **EnderIO** (3D recessed voxel geometry & green accents), **Nodeworks** (warm industrial orange accents), **Create** (riveted/framed industrial hardware), **AE2** (clean tech readability), and Siliconics' existing colorful cable & server-rack language.

---

## 1. Core Pixel-Art Rules (Strict)

1. **Exact 16×16 Grid:** Every standard block face is strictly `16×16` pixels (`16×(16*N)` vertical strip + `.png.mcmeta` for animations). Nearest-neighbor only — **zero** AI smoothing, anti-aliasing, blur, or soft gradients.
2. **No Baked Directional Shading:** Textures are **unshaded and flat-lit**. Do **not** bake top-bright / bottom-dark bevel lighting or cast drop-shadows onto block faces; let Minecraft's lighting engine and 3D model geometry handle shading.
3. **Symmetry First:** Structural faces (`top`, `bottom`, `side`, and left-right `front`) must use **clean symmetrical patterns** (4-way symmetrical on `top`/`bottom`/`side` wherever possible) so blocks tile and rotate cleanly.
4. **Very Slight Deliberate Variation:** Never use random per-pixel noise or salt-and-pepper speckle. Break flat sterility only with **very, very slight** (±3 to ±4 RGB) hand-placed tonal nudges that preserve the exact same symmetrical pattern.
5. **Cohesive 3D Voxel Trimmings (EnderIO Aspect):**
   - Outer chassis frame sits flush at `0..16`, while functional panels, intake grates, fireboxes, sockets, and top cooling channels recess inward (`1–2.5` units deep).
   - Use 3D extruded edge trimmings, grate bars, top channel pipes, and notched base feet where appropriate.
   - Inner recess walls use clean dark netherite metal (`#3D3B42` / `#2F2D33`) so recessed bevels never bleed accent colors.

---

## 2. Official Color Palette

### Primary Chassis — Netherite / Hopper Dark Metal
| Token | Hex | Role |
|---|---|---|
| `N0` | `#171619` | Deep cavities, firebox interior, socket wells |
| `N1` | `#232226` | Inner recess borders, seams, panel grooves |
| `N2` | `#2F2D33` | Outer block border, matte recessed panels |
| `N3` | `#3D3B42` | Secondary bezel step, inner walls, backing |
| `N4` | `#4D4A53` | Primary raised metal frame & rails |
| `N5` | `#5F5C66` | Corner caps, bolts, rivets |
| `N6` | `#73707B` | High-contrast metallic accent (sparingly) |

### Secondary Hardware — Hopper Iron (Grates, Pipes, Socket Bezels)
| Token | Hex | Role |
|---|---|---|
| `H1` | `#282B30` | Pipe/socket outer edge |
| `H2` | `#393E45` | Grate bar tips, pipe shoulders |
| `H3` | `#4D535C` | Grate bar body, socket bezel |
| `H4` | `#656C77` | Pipe center ridge |

### Industrial Accents — Warm Nodeworks Orange
| Token | Hex | Role |
|---|---|---|
| `O0` | `#6E320F` | Recessed bar end cap |
| `O1` | `#A84E16` | Bar end transition / warm ember bounce |
| `O2` | `#DA7420` | Primary warm orange trim bar |
| `O3` | `#F29E38` | Symmetrical center highlight on orange bars |

### Status & Power Accents — EnderIO Green
| Token | Hex | Role |
|---|---|---|
| `G0` | `#16331B` | Unlit LED / inactive energy socket |
| `G1` | `#226E2E` | Active LED bezel / socket rim glow |
| `G2` | `#3CC44B` | Active EnderIO-green status indicator |
| `G3` | `#8CFF86` | Fullbright active LED / power port core |

### Animated Furnace Fire (Lit Generators & Thermal Blocks)
| Token | Hex | Role |
|---|---|---|
| `F0` | `#5E1C0A` | Deep ember |
| `F1` | `#A83810` | Flame tip / outer fire |
| `F2` | `#DF6416` | Warm orange flame body |
| `F3` | `#F69924` | Bright amber flame |
| `F4` | `#FDE054` | Hot yellow core |
| `F5` | `#FFF8B8` | White-hot base |

---

## 3. Standard Block Anatomy & Conventions

- **Outer Frame:** 1px outer seam (`N2`), 1px raised rim (`N4`) with `N5` corner caps, 1px inner step (`N3`) with `N5` corner bolts — identical on all 4 edges (no baked lighting).
- **Side Power / Cable Ports:** Centered `6×6` stepped hopper-iron socket (`H3` with `H2` corners), `4×4` dark well (`N0`), `2×2` EnderIO-green core (`G0` when off, `G3` with `G1` rim when active).
- **Warm Orange Trim Bars:** Symmetrical horizontal accent strips (`O1`–`O2`–`O3`–`O2`–`O1`) matching the Server Rack's orange accents.
- **Animations:** Clean, readable pixel silhouettes (e.g. 3 distinct flickering flame peaks in a 4-frame `16×64` vertical strip with `frametime: 4`, `frames: [0, 1, 2, 3, 2, 1]`). Emissive flames and active green LEDs render fullbright in lit models.
- **Wires & Cables:** Keep existing colorful Siliconics cable/patch-lead language; dark netherite machines are intentionally calm so colorful wires, warm orange trims, and green/lit indicators pop cleanly.

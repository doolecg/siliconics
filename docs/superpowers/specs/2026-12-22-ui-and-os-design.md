# Siliconics UI Overhaul & SiliconOS Desktop Design Spec

Status: Mockups reviewed and approved on 2026-12-22. Ready for implementation.
Target: `port/26.4.1` first, then ported to other `port/*` branches.
Related specs: [STYLE_LANGUAGE.md](../../STYLE_LANGUAGE.md), [2026-12-22-comms-design.md](./2026-12-22-comms-design.md).

---

## 1. Visual Direction & Core Rules

Every GUI screen in Siliconics moves from the legacy cool blue-grey / bright pale-silver Win95 style (`#3b4048` + `#c4cacf` header) to match the **new Netherite / Hopper-Iron / Warm Orange / EnderIO Green block style** defined in [STYLE_LANGUAGE.md](../../STYLE_LANGUAGE.md).

### Strict Pixel-Art Rules
- **Chunky, flat, matte vanilla-Minecraft pixel art** — nearest-neighbor only, 1:1 GUI texel grid, zero smooth gradients, zero glossy reflections, zero soft bloom/glow haze.
- **Dark machined headers** — replace bright silver title bars with dark `#232226` recessed faceplates and crisp off-white title text (`#ECEFF1`).
- **Symmetrical Netherite framing** — 1px `#171619` outer border, raised `#4D4A53` rail (`#5F5C66` highlight / `#3D3B42` inner edge), chunky `7×7` corner caps (`#5F5C66` / `#73707B`) with single-pixel corner rivets, and symmetrical flat stepped **Warm Nodeworks Orange** accent bars (`#6E320F` → `#A84E16` → `#DA7420` → `#F29E38`) centered in the top and bottom outer rails.
- **Quantum variant** — Quantum family screens (`QuantumScreen`, `ControllerScreen`, `CryostatScreen`, `MatterScreen`) use the exact same dark Netherite chassis, swapping only the top/bottom accent bar from warm orange to stepped **Quantum Violet** (`#3F2B5C` → `#7A5CA3` → `#B99BE0` → `#D5C0F2`).
- **Recessed EnderIO-green LEDs & segmented bars** — status LEDs sit inside a dark recessed hopper-iron bezel (`#393E45` / `#171619`) using crisp EnderIO green (`#16331B` off, `#226E2E` / `#3CC44B` / `#8CFF86` on). Progress/capacity bars use segmented pixel blocks (5px lit + 1px `#171619` divider) matching the Battery Bank cells.

### Official GUI Palette (`tools/gui.py` & `Theme.java`)

| Role | Token | Hex | Java ARGB |
|---|---|---|---|
| Deep cavity / outline | `N0` / `SLOT` | `#171619` | `0xFF171619` |
| Dark header / inset / inactive tab | `N1` / `HEADER` | `#232226` | `0xFF232226` |
| Main matte panel body | `N2` / `PANEL` | `#2F2D33` | `0xFF2F2D33` |
| Inner step / active tab face | `N3` | `#3D3B42` | `0xFF3D3B42` |
| Raised chassis rail | `N4` | `#4D4A53` | `0xFF4D4A53` |
| Corner cap / rivet base | `N5` | `#5F5C66` | `0xFF5F5C66` |
| Corner highlight | `N6` | `#73707B` | `0xFF73707B` |
| Hopper-iron shadow / button face | `H1` / `H2` | `#282B30` / `#393E45` | `0xFF282B30` / `0xFF393E45` |
| Hopper-iron mid / top highlight | `H3` / `H4` | `#4D535C` / `#656C77` | `0xFF4D535C` / `0xFF656C77` |
| Warm Orange trim & active state | `O0..O3` | `#6E320F`, `#A84E16`, `#DA7420`, `#F29E38` | `0xFFDA7420` / `0xFFF29E38` |
| EnderIO Green status & bars | `G0..G3` | `#16331B`, `#226E2E`, `#3CC44B`, `#8CFF86` | `0xFF3CC44B` / `0xFF8CFF86` |
| Quantum Violet accent | `Q_D..Q_H` | `#3F2B5C`, `#7A5CA3`, `#B99BE0`, `#D5C0F2` | `0xFFB99BE0` |
| Danger / error / red LED | `RED_L..RED_H` | `#8E2C28`, `#E0605A`, `#EB8F8A` | `0xFFE0605A` |
| Fluid / link / cyan | `CYAN_L..CYAN_H` | `#3878AB`, `#5AA9E6`, `#8CC5F0` | `0xFF5AA9E6` |
| Text (primary / dim / muted) | `TEXT / DIM / MUTED` | `#ECEFF1`, `#A9B1B9`, `#737982` | `0xFFECEFF1` / `0xFFA9B1B9` |
| Option B PCB (dark industrial green) | `PCB_D..PCB_2` | `#0B1913`, `#10231B`, `#163025`, `#1F4434` | `0xFF10231B` |
| PCB Silkscreen / Data / Power | `SILK / DATA / SUPPLY` | `#9FD0B5`, `#DCB754`, `#DA7420` | `0xFF9FD0B5` / `0xFFDCB754` / `0xFFDA7420` |

---

## 2. Reference Mockups (Native 1:1 Pixel Art)

All mockups live in `docs/superpowers/specs/mockups/`:

1. **SiliconOS Desktop Home (16:9 Widescreen):** [`mockup_01_os_desktop_home.png`](./mockups/mockup_01_os_desktop_home.png)
2. **Computer Hardware Tab (Option B Dark Green PCB + OS Drive Slot + PC Side Buttons):** [`mockup_02_hardware_os_slot.png`](./mockups/mockup_02_hardware_os_slot.png)
3. **SiliconOS Apps — Comms & Jobs:** [`mockup_03_os_comms_jobs.png`](./mockups/mockup_03_os_comms_jobs.png)
4. **SiliconOS Apps — Storage & Settings:** [`mockup_04_os_storage_settings.png`](./mockups/mockup_04_os_storage_settings.png)
5. **Terminals & Storage Blocks (Crafting Terminal, NAS Bays, Battery Bank, Fluid Tank):** [`mockup_05_terminals_storage.png`](./mockups/mockup_05_terminals_storage.png)
6. **Processing Machines (Fuel Generator, Lithography Machine, Recovery Bench — exact `Diagram.*` layouts preserved & upgraded):** [`mockup_06_machines_processing.png`](./mockups/mockup_06_machines_processing.png)
7. **Quantum Processing Machines (Matter Condenser, Scanner, Replicator — exact `Diagram.*` layouts + Quantum Violet trim):** [`mockup_06b_quantum_machines.png`](./mockups/mockup_06b_quantum_machines.png)
8. **Networking, Rack, Dish & Quantum Core (Server Rack, Router, Dish Antenna, Quantum Core):** [`mockup_07_network_quantum.png`](./mockups/mockup_07_network_quantum.png)

---

## 3. Global Widget & Screen Changes (All Blocks)

### 3.1 `tools/gui.py` (`textures/gui/widgets.png` & `widgets.json`)
Regenerate the shared GUI atlas with the new palette and widget geometry:
- **`panel` (nine-slice, strictly `border.top = 20` matching `SyncedScreen.TITLE = 20`):** Dark Netherite frame (`N0` outline at `y=0`, `N4`/`N5`/`N3` raised rail, `6×6` corner caps with rivets, `N2` body, `N1` dark header `y=4..18` with `N0` seam at `y=19`). **Keeping `TITLE = 20` is mandatory** so every existing screen (`GeneratorScreen`, `LithographyScreen`, `BenchScreen`, `MatterScreen`, etc.) keeps its exact `TOP = 22` slot and `Diagram` coordinates with zero overlap! Centered stepped orange/violet trim bar (`2px` tall at `y=1..2` and `y=h-3..h-2`) is drawn separately via `Theme.trim(...)` so nine-slice never stretches the steps.
- **`panel_plain`:** Same dark Netherite outer frame + corner caps without the header bar (used for drawers and tooltips).
- **`inset`:** `N0` outer border, `H3` bottom-right lip, `N1` or `N0` cavity.
- **`slot` (`18×18`):** `N0` cavity, `INK` top-left border, `N3` bottom-right border, `N1` inner top-left shadow.
- **`led_off / led_green / led_amber / led_red / led_blue / led_quantum` (`6×6`):** Crisp flat-lit pixel LEDs with `G0` off, `G1/G2/G3` green, `O1/O2/O3` amber, `RED_*` red, `CYAN_*` blue, `Q_*` quantum violet. Add a tiny bezel helper in `SyncedScreen` around the header LED strip (`N0` + `H2/H3` rim).
- **`button_normal / hover / pressed / disabled / active` + `small_button_*` + `button_danger`:**
  - Normal: hopper-iron `H2` face, `H4` top-left lip, `N1` bottom shadow, `N0` outline.
  - Hover: `H3` face, `N6` top-left lip.
  - Active/toggled (e.g., active `HS`, active VLAN, active Port Plate mode): recessed `N0` interior with crisp 1px `O2` orange border and `O3` text.
  - Danger (new variant for `Erase OS Drive`, `Unpair Link`, `Delete`): `#4A2322` face, `RED` top-left lip, `RED_L` bottom shadow, `RED_H` text.
- **`tab_unselected / tab_selected`:**
  - Unselected: `N1` body, `N3` rim, `N0` outline, `DIM` text.
  - Selected: `N3` body, `N5` top rim, **2px-wide vertical warm-orange accent bar (`O2`/`O3`) on the outer left edge**, `O3` text.
- **`progress_empty / progress_full / progress_warn / progress_bad / progress_link / progress_quantum`:**
  - Segmented pixel fill (5px filled + 1px `N0` divider repeating) inside `INK`/`H2` recessed trough.
- **`scrollbar_track / scrollbar_thumb`:** `N0` track with `H2` rim; machined `H3`/`H4` thumb with 3 horizontal `H1` grip notches.
- **Machine diagrams (`litho`, `generator`, `rotor_0..5`, `bench`, `condenser`, `jaw_top/bottom`, `scanner`, `replicator`, `coil`, `tank`, `water_tank`):**
  - **Preserve every existing `Diagram.*` animation, silhouette, and exact coordinate** in `tools/gui.py` and `Diagram.java` — do NOT replace machine diagrams with generic progress bars!
  - Upgrade materials & accents directly in `tools/gui.py` `diagrams()`:
    - Metal plates/housings/jaws/rotors: swap legacy steel (`C_ALU`/`C_HI`) to Netherite & Hopper Iron (`N4/N5/N6` and `H1..H4`), adding 4 corner rivets to the Generator boiler.
    - Active flow channels, rotor hub, wafer dies, actuator arm, and Replicator gantry: swap old dull gold to Warm Nodeworks Orange (`O1/O2/O3`), and use Quantum Violet (`Q_L/Q_M/Q_H`) on Condenser/Scanner/Replicator matter channels.
    - Vertical `tank` (`12×54`): upgrade from plain blue to **EnderIO Green (`G1/G2/G3`)** with hopper-iron top/bottom caps and subtle 6px horizontal cell dividers matching the new green battery sockets!

### 3.2 `Theme.java`, `SyncedScreen.java`, `UiButton.java`
- **`Theme.java`:**
  - Update color constants (`PANEL = 0xFF2F2D33`, `SLOT = 0xFF171619`, `EDGE = 0xFF4D4A53`, `OK = 0xFF3CC44B`, `WARN = 0xFFDA7420`, `BAD = 0xFFE0605A`, `GOLD = 0xFFF29E38`).
  - Add `Theme.Level.QUANTUM` (optional, or map quantum LEDs) and `Theme.trim(g, x, y, w, boolean quantum)` for centered stepped orange/violet frame trim bars.
  - Update `Theme.meter(...)` to tile/draw segmented 6px cells without stretching the dividers.
- **`SyncedScreen.java`:**
  - Change header title color in `extractLabels` from `Theme.DARK` to `Theme.TEXT` (`0xFFECEFF1`) so every screen's title is readable on the new dark `#232226` header!
  - Adjust header title Y/padding (`x = 12, y = 11` or keep `TITLE = 22` to clear the `6px` top rail + corner caps cleanly).
  - Draw the recessed hopper-iron bezel around the top-right status LEDs when `!lights.isEmpty()`.
  - Add `protected boolean quantumTheme() { return false; }` hook so Quantum screens automatically get the violet top/bottom trim bar.
- **`UiButton.java`:**
  - Active text color becomes `O3` (`0xFFF29E38`).
  - Add `.danger()` fluent modifier for destructive actions (`Erase OS Drive`, `Unpair Link`, `Delete`).
  - Add `.pcButton(boolean active)` or custom side-module widget helper for the Computer's physical left-bezel push-buttons.

---

## 4. Computer Screen Architecture: Physical Side Buttons + Hardware Tab + SiliconOS Desktop

Opening a **Computer** (Tower Case or Rack Server) now presents a unified two-view device controlled by **physical PC case side buttons** bolted along the left edge of the window:

### 4.1 Physical PC Front-Panel Side Buttons (Left Bezel)
Replace the legacy `Power` / `Reset` / `Jobs` folder tabs on `ComputerScreen` with **two bolted dark-metal switch modules** (`23×46` each, `N2`/`N4` housing with `N0` border, separated by an `8px` vertical gap):
1. **Top Module — Case Controls:**
   - **Power Button (`17×18`):** Tactile raised hopper-iron push-button with `⏻` icon (`G2` when switched on, `DIM` when off) and a `2×2` bright `G3` LED pip in the upper-right corner when running (`RED` if faulted/no power).
   - **Reset Button (`17×18`):** Tactile push-button with `↻` reset arrow icon (`O2` when running, disabled `MUTED` when off).
2. **Bottom Module — View Switch:**
   - **Desktop Mode Button (`17×18`):** Monitor icon. Active when viewing `SiliconOS` (depressed `N1` keycap + 2px `O2/O3` left vertical bar + `O3` icon).
   - **Hardware Mode Button (`17×18`):** Microchip icon. Active when viewing the Motherboard / Player Inventory (depressed `N1` keycap + 2px `O2/O3` left vertical bar + `O3` icon).

> **Default View Behavior:**
> - Opening a running Computer with a motherboard & OS drive fitted opens **Desktop OS** (or remembers last mode per player session).
> - Opening an unbuilt Computer (no motherboard, or switched off) opens **Hardware** directly, or shows a clean boot message on Desktop with a one-click jump to Hardware.
> - Clicking **Desktop** / **Hardware** toggles the view seamlessly without closing the computer (either swapping layout inside `ComputerScreen` with dynamic `imageWidth`/`imageHeight` and hiding/disabling container slots in Desktop mode, or switching server menu cleanly).

### 4.2 Hardware Tab (Option B: Deep Dark Industrial Green PCB + New OS Drive Slot)
Reference: [`mockup_02_hardware_os_slot.png`](./mockups/mockup_02_hardware_os_slot.png).
- **Window size:** `212 × 251` (plus `22px` left PC button housing).
- **Motherboard (`mb_board`, `196 × 116`):**
  - Substrate: **Option B Deep Dark Industrial Green** (`PCB_D #0B1913` edge, `PCB_0 #10231B` base, `PCB_1 #163025` ground planes, `PCB_2 #1F4434` highlight border).
  - 4 brass mounting screw rings (`GOLD_L`/`GOLD_H` with `N0` center) in the board corners.
  - Ribbed dark-netherite VRM heatsink beside CPU (`bx+58, by+2`) and ribbed **Chipset (PCH) heatsink** (`bx+72, by+95`, `32×17`) with an embedded stepped warm-orange trim bar (`24×2`) and a green board power LED (`G2/G3`) to its right.
  - Steel-armored PCIe x16 slots (`mb_pcie`) with `H3/H4` armor rim, gold contacts, and `O2/O3` orange retention latch on the right end.
  - Upgraded `mb_cpu` steel LGA frame with silver load arm, `mb_dimm` with hopper-iron latches, `mb_m2` silkscreen outline + standoff, `mb_psu` 24-pin ATX header, `mb_sata` dark hopper-iron framed drive ports.
  - **New `OS` Drive Socket** (from [2026-12-22-comms-design.md](./2026-12-22-comms-design.md)):
    - Placed cleanly at board-relative `(127, 96)` with a distinct `O2` warm-orange 1px socket highlight rim and orange `"OS"` silkscreen label at `(113, 102)` so players immediately distinguish it from storage SATA drives and the `"BRD"` motherboard slot at `(174, 96)`.
    - Accepts any empty, working Hard Drive or SATA SSD supported by the board; never holds items/fluids and never wears.
  - **Trace colors (`ComputerScreen.java`):**
    - `SILK = 0xFF9FD0B5`, `BARE = 0xFF1F4434`, `DATA = 0xFFDCB754`, `SUPPLY = 0xFFDA7420`, `PULSE = 0xFFF3DC8C`.
    - Add a short gold trace from the Chipset heatsink to the `OS` slot that lights up when an OS drive is fitted!
  - Below the board: existing `Fill first: 0` + `-- / - / + / ++` priority controls and `9×4` player inventory.

### 4.3 SiliconOS Desktop Screen (16:9 Widescreen — ComputerCraft Style)
Reference: [`mockup_01_os_desktop_home.png`](./mockups/mockup_01_os_desktop_home.png), [`mockup_03_os_comms_jobs.png`](./mockups/mockup_03_os_comms_jobs.png), [`mockup_04_os_storage_settings.png`](./mockups/mockup_04_os_storage_settings.png).

- **Aspect Ratio & Sizing:**
  - **Size:** the window takes up 80% of the game window each way, so it has the shape of the game window. Below 480 × 270 GUI pixels it takes up more, because the programs need at least `350 × 183` inside the frame. The guidebook follows the same rule. (Changed on 2026-12-24. It was a fixed 16:9 viewport of `304 × 171` before.)
  - Where even that does not fit, the viewport is `304 × 171`.
  - **No player inventory** is shown on Desktop mode (all container `Slot`s set inactive/hidden while in Desktop mode, just like ComputerCraft's full screen!).
- **Monitor Interior Chrome:**
  - `2px` recessed hopper-iron bezel (`N0` + `H1/H3`) around the `304×171` viewport.
  - **Top OS Status Bar (`14px` tall, `#1E242B` with `#0E1216` bottom border):**
    - Left: `4×4` green OS indicator + `"SiliconOS"` (or computer name).
    - Right: live telemetry `"48W"` (`CYAN_H`) and `"38C"` (`G2` / `O2` / `RED` by thermal level).
  - **Wallpaper (No Grid!):**
    - Stepped pixel-art gradient across calm dark slate-teal tones (`#1C2830` top-left → `#0C1217` bottom-right) with tight 4×4 Bayer dithering at band transitions and very slight deterministic `±1..2 RGB` pixel-to-pixel tonal variation. Can be pre-baked once into a lightweight texture or drawn into a cached dynamic texture.
  - **Bottom Taskbar (`16px` tall, `#1E242B` with `H2` top border — NO `"ONLINE"` text!):**
    - Left: chunky `[OS]` button (`26×11` hopper-iron button with 2px `O2` left accent) that returns to the Desktop Home (or closes/minimizes the active app).
    - Next to `[OS]`: when an app is open, show a compact depressed taskbar pill for the active app (`N1` fill, `O2` bottom underline, `O3` app name).
    - Right side of taskbar remains clean and empty.
- **Boot / Missing-Hardware States (inside the 16:9 monitor):**
  - **Switched off / No power:** Dark screen (`#0E1216`) with centered subtle `"Computer offline — press Power"` (`MUTED`).
  - **No OS drive installed:** Clean BIOS-style dark prompt: `"No OS drive detected"` + `"Fit a Hard Drive or SATA SSD in the OS slot"` + `[Open Hardware]` button (clicking switches straight to the Hardware tab). (Note: `Storage` can optionally remain accessible or all OS apps require the OS drive as defined in `2026-12-22-comms-design.md`.)

### 4.4 The Four SiliconOS Programs
Every program opens inside a clean retro **App Frame** (`296 × 135` inside the desktop area, `N2` body, `H3` border, `13px` dark `N1` title bar with `O2` underline, right-aligned metadata, and a red `9×9` `[X]` close button returning to Desktop Home):

1. **`Jobs`** ([`mockup_03_os_comms_jobs.png`](./mockups/mockup_03_os_comms_jobs.png))
   - Hosts the existing `CrontabScreen` functionality inside SiliconOS (or opens `CrontabMenu` rendered in this exact 16:9 SiliconOS frame).
   - Top toolbar inside app: `[Nodes]` `[Script]` `[Example]` `[Hosts]` `[Help]` (`active` orange state on current mode; right header shows world clock `Day 41 06:12`).
   - Left column (`84px`): 8 job slots (`1..8`) with status LED (`G2` running, `O2` warning, `RED` error, `N2` empty) + `[Run now]`, `[Undo]`, `[Clear]` buttons.
   - Right area: Node graph / `ScriptBox` editor (with syntax tinting: keywords `CYAN_H`, `send` `O3`, `mail` `G2`, comments `MUTED`) + bottom 2-line job log inset.
   - Supports the new `mail <to> <text>`, `send <to> <word>`, and `when message <word> do` script lines from `2026-12-22-comms-design.md`.

2. **`Comms`** ([`mockup_03_os_comms_jobs.png`](./mockups/mockup_03_os_comms_jobs.png))
   - Directly implements the Messages UI from `2026-12-22-comms-design.md`.
   - Title bar right text displays the OS drive's comms address (`10.0.1.42`).
   - Sub-tabs: `[Inbox N]`, `[Write]`, `[Contacts]`, `[Settings]` (shortcuts to Comms Access section or inline).
   - **Inbox view:**
     - Pending message-only link requests pinned at top in a warm-amber tinted banner (`#2B231C`, `O2` left bar): `"Link req: Alex (10.0.4.12)"` with `[Accept]` and `[Decline]`.
     - Split pane: left scrollable message list (unread `G2/G3` dot, sender, timestamp) + right message reader (sender in `O3`, day/time, plain body text with formatting codes stripped, job-sender footer when applicable).
     - Bottom action bar: `[Reply]`, `[Save contact]`, `[Block]`, `[Delete]` (danger style).
     - Shows a subtle notice when `comms.log = true` on the server.
   - **Write view:** `To` (address or contact autocomplete), plain text body box (capped at `comms.mailLength`), `[Send]` button + clear refusal reason line if delivery fails.
   - **Contacts view:** Saved `name -> 10.x.x.x` entries on the OS drive with `[Add]` / `[Remove]`.

3. **`Storage`** ([`mockup_04_os_storage_settings.png`](./mockups/mockup_04_os_storage_settings.png))
   - Clean overview of this computer's drives and priority without needing to open the physical case:
   - Header right text shows total usage (`18.4 / 32 GB`).
   - Top section: segmented EnderIO-green overall capacity meter + `Fill first / Empty first` priority stepper (`Fill first: 0`, `--`, `-`, `+`, `++`) + `[Hardware...]` shortcut button.
   - Drive table inset: lists every fitted drive (`OS`, `M.2-1..2`, `SATA-1..4`) with health LED (`G2` healthy, `O2` worn, `RED` failing), slot tag (`OS` highlighted in `O3` with `"OS Drive (no wear)"`), model, used/cap text, and mini segmented capacity bar.

4. **`Settings`** ([`mockup_04_os_storage_settings.png`](./mockups/mockup_04_os_storage_settings.png))
   - Left column:
     - **Computer Name:** Text field + `[Save]` button (sends `ComputerMenu.RENAME`).
     - **OS Drive Card:** Recessed `N1` panel with `O2` left accent showing `Addr: 10.x.x.x`, drive type `(no wear)`, and job/mail counts.
     - **`[Erase OS Drive]`** (danger button): prompts confirmation, then clears OS data and returns the drive to the player as an ordinary drive (per `2026-12-22-comms-design.md`).
   - Right column:
     - **Comms Access Levels:** Cycler buttons for `Mail:` (`Owner` / `Users` / `Everyone` / `Admin`) and `Signals:` (`Owner` / `Users` / `Everyone` / `Admin`).
     - **Blocked Players:** Scrollable inset listing blocked players (`RED_H`) with `[Unblock]` buttons.

---

## 5. Coverage Matrix: All Other Block Screens

Because every screen extends `SyncedScreen` and draws through `Theme` + `widgets.png`, updating the shared atlas and base classes automatically reskins the entire mod. Per-screen checks and custom tweaks:

| Category | Screen Classes | Frame Accent | Specific Notes |
|---|---|---|---|
| **Terminals** | `TerminalScreen`, `JobsScreen`, `WarningsScreen`, `ViewCardScreen` | Warm Orange | Left icon tabs get active orange bar; JEI tab uses `tab_selected`; search box & scrollbar use `N0`/`H3`; dark header with off-white title (`mockup_05`). |
| **Storage & Fluid** | `NasScreen`, `TapeScreen`, `BenchScreen`, `TankScreen` | Warm Orange | `NasScreen` `HS` toggles use active orange border (`button_active`); segmented green capacity bar; `TankScreen` uses dark hopper-iron glass gauge (`mockup_05`). |
| **Energy** | `StoreScreen` (Battery Bank) | Warm Orange | Vertical `Diagram.TANK` recolored to EnderIO green (`G1/G2/G3`) + segmented green network bar (`mockup_05`). |
| **Making & Automation** | `GeneratorScreen`, `LithographyScreen`, `FabricatorScreen`, `PlateScreen`, `CardHolderScreen` | Warm Orange | Preserve exact `Diagram.GENERATOR` (boiler + 6-blade `rotor` + flame + vertical green `TANK`), `Diagram.LITHOGRAPHY` (left green `TANK` + mask/wafer/material slots + UV beam), and `Diagram.BENCH` (platter + actuator arm) from `tools/gui.py` with upgraded Netherite/Hopper-Iron/Warm-Orange/EnderIO-Green palette (`mockup_06`). `Eject` tab gets active orange bar. |
| **Quantum Processing** | `MatterScreen` (Condenser, Scanner, Replicator) | **Quantum Violet** (`quantumTheme() = true`) | Preserve exact `Diagram.CONDENSER` + closing `jaw_top`/`jaw_bottom`, `Diagram.SCANNER` (teal voxel scanlines), and `Diagram.REPLICATOR` (orange gantry + rising violet cube) with upgraded dark hardware palette (`mockup_06b`). |
| **Racks & Patching** | `RackScreen`, `PatchScreen` | Warm Orange | 6U rack rows use `N3`/`N5` unit plates inside `N0` rack bay with tiny port vent slits and green/amber/blue LEDs (`mockup_07`). |
| **Networking & Security** | `SwitchScreen`, `MapScreen`, `AccessScreen`, `HackScreen` | Warm Orange | `SwitchScreen` selected port & active VLAN buttons use orange active border (`mockup_07`); `MapScreen` dark background (`N0`/`N1`) makes colored cable/link lines pop. |
| **Long-Range Relays** | `DishScreen` | Warm Orange | Add the **message-only link request** address input + `[Send]` button and `(Msg-only)` partner badge per `2026-12-22-comms-design.md`, plus danger-styled `[Unpair Link]` (`mockup_07`). |
| **Quantum & Pocket Worlds** | `QuantumScreen`, `ControllerScreen`, `CryostatScreen`, `MatterScreen`, `LoaderScreen`, `PortScreen` | **Quantum Violet** (`quantumTheme() = true`) | Same dark Netherite chassis with violet stepped top/bottom trim bars (`Q_D..Q_H`), violet active world indicators, cyan coolant tank/coil, green energy tank (`mockup_07`). |
| **Guide & Practice** | `GuideScreen`, `SceneScreen`, `PracticeScreen` | Warm Orange | Uses updated `UiButton` & dark panel chrome; keep readable light-on-dark typography. |

### 5.1 Machine Status Boxes, Alignment & Live Animations

Every processing machine screen with status text (`BenchScreen`, `MatterScreen` — Condenser, Scanner, Replicator — and any other machine showing live status) MUST follow strict alignment and padding rules instead of floating raw text on the panel:

- **Inventory-aligned recessed status bar (`inset`):**
  - Left and right edges MUST align pixel-for-pixel with the 9-slot player inventory (`x = 7..169` / width `162px` on `176px` screens; `x = 12..174` / width `162px` on `186px` `BenchScreen`).
  - Equal vertical padding above and below (`5px` above/below on `BenchScreen`, `6px` above/below on `MatterScreen`).
  - Internal layout: `4×4` status LED pip at `(x + 5, centered)`, status label at `x + 12`, right-aligned numeric progress (`62%`, `142/256`, `48/64`, `4/8`) at `right - 5`.
  - When paired with an `[Eject]` button (`Scanner` / `Replicator`), split the `162px` row cleanly into a **`116×18` status box** (`x = 7..123`) + **`4px` gap** + height-matched **`42×18` `[Eject]` button** (`x = 127..169`, flush with the inventory's right edge).
- **Per-Machine Live Animations (in `Diagram.java` + `tools/gui.py`):**
  - **Fuel Generator:** Flickering `flame_full` scissored by burn time; rising white steam bubbles inside the boiler sight-glass (4-frame loop); moving white steam pulse dash (`6×1`) along the steam channel; 6-blade swept turbine (`rotor_0..5`) spinning every tick; moving `GOLD_H` current pulse dash (`6×1`) along the orange power pipe into the vertical green energy tank.
  - **Lithography Machine:** Animated `GOLD_H` flow pulses in the input channels (`0.00..0.25`); bright `WHITE` horizontal UV scanline wave sweeping down the violet exposure cone (`0.25..0.75`); silicon die columns lighting up progressively left-to-right on the wafer chuck; output pulse into the result slot (`0.75..1.00`).
  - **Recovery Bench:** 4-frame rotating specular glint arc on the spinning circular platter + subtle sweeping warm-orange actuator arm (2–3 angular steps while working); moving flow pulse on active input/material channels; live `%` in the aligned status bar.
  - **Matter Condenser:** Existing smooth hydraulic jaw closure (`jaw_top`/`jaw_bottom`, `shut = 0..5px`) + pulsing white-hot singularity core (`Q_L → Q_M → Q_H → WHITE`) at peak compression + `Q_H` pulse dashes along input/output pipes.
  - **Scanner:** Horizontal `1px` `TEAL`/`WHITE` laser sweep bar riding smoothly down the sample window at `y = top + 8 + progress * 20`, revealing glowing teal voxel scanlines above the beam while leaving the dark raw silhouette below it.
  - **Replicator:** Twin vertical `Q_L` laser rails with bright `WHITE` emitter nodes + a `1px` horizontal `Q_H`/`WHITE` construction laser beam riding the rising top surface of the solidifying violet cube (unbuilt upper wireframe above the beam, solid violet block below).

---

## 6. Recommended Build Order for Claude

1. **Phase 1 — Shared Visual Skin (touches every screen at once):**
   - Update `tools/gui.py` palette, `panel`, `panel_plain`, `inset`, `slot`, `led_*`, `button_*` (+ `button_danger`), `tab_*`, `scrollbar_*`, `search_box`, segmented `progress_*`, vertical `tank`/`water_tank`, and machine diagrams. Regenerate `textures/gui/widgets.png` and `textures/gui/widgets.json`.
   - Update `Theme.java` constants, `Theme.trim(...)` (centered stepped orange/violet rails), segmented `Theme.meter(...)`, and `UiButton.java` (orange active text, `.danger()`).
   - Update `SyncedScreen.java` (off-white header text `Theme.TEXT`, recessed header LED bezel, centered `Theme.trim(...)`, `quantumTheme()` hook).
   - Set `quantumTheme() -> true` on `QuantumScreen`, `ControllerScreen`, `CryostatScreen`, `MatterScreen`, `LoaderScreen`, `PortScreen`.

2. **Phase 2 — Motherboard Redesign (Option B) + OS Drive Slot + Physical PC Side Buttons:**
   - Redraw `motherboard()` in `tools/gui.py` to match [`mockup_02_hardware_os_slot.png`](./mockups/mockup_02_hardware_os_slot.png): Option B dark industrial green PCB, brass corner screws, ribbed Netherite VRM + PCH heatsinks with orange bar & green LED, armored PCIe slots with orange latches, clean silkscreen.
   - Add the `OS` drive slot to `Computer.java` / `ComputerMenu.java` at board-relative `(127, 96)` (per `2026-12-22-comms-design.md`) and update `ComputerScreen.java` trace colors + OS slot trace + orange highlight rim.
   - Replace the 3 folder tabs on `ComputerScreen` with the 2-module **physical PC side buttons** (`Power`, `Reset`, `Desktop`, `Hardware`).

3. **Phase 3 — SiliconOS 16:9 Widescreen Desktop Shell + `Storage`, `Settings`, `Jobs` Apps:**
   - Implement the `320 × 205` (`304 × 171` 16:9 viewport) Desktop OS view in `ComputerScreen` (or paired screen/mode) sharing the exact same left physical PC side buttons, with the stepped Bayer-dithered dark gradient wallpaper (no grid), top status bar (`SiliconOS`, `W`, `C`), minimal `[OS]` taskbar (no `ONLINE`), and 4 chunky 16×16 desktop icons (`Jobs`, `Comms`, `Storage`, `Settings`).
   - Implement the `Storage` and `Settings` app panes (including rename, OS drive summary, `[Erase OS Drive]` confirmation, and comms access/block stubs).
   - Wire `Jobs` to open the existing job editor cleanly inside the 16:9 SiliconOS frame (preserving all `CrontabScreen` node/script/undo/host/log functionality).

4. **Phase 4 — `Comms` App & `DishScreen` Integration:**
   - Implement `Comms` (`Inbox`, `Write`, `Contacts`, `Settings` + message-only link request banner) backed by the OS drive and comms map from [2026-12-22-comms-design.md](./2026-12-22-comms-design.md).
   - Add the message-only address request bar to `DishScreen`.

5. **Phase 5 — Visual Verification:**
   - Run existing shot scripts / take fresh in-game screenshots of Terminal, Computer (Desktop + Hardware + all 4 OS apps), NAS, Generator, Lithography, Port Plate, Rack, Router, Dish, and Quantum Core to verify zero text overlaps, clean contrast, and exact alignment with the mockups.

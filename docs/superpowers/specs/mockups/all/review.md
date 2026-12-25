# Siliconics — Full Visual Review (Blocks & Windows)

Benchmark style: **Tower Case**, **Server Rack**, **Flux Generator**, **Port Plate**, **Dish A**, **Entangled Link A**, **Power Bank A**, and the approved dark-steel UI screens (**PlateScreen**, **GeneratorScreen**, **LithographyScreen**, **CommsApp**, plus the new **BankScreen** / **ListFilterScreen** / **AdvancedFilterScreen** mockups).

Contact sheets of everything as it is now:
- Blocks (48 total, from `tools/data/features/*.py`): [blocks_now.png](blocks_now.png)
- Windows & Computer Apps (41 concrete classes): [windows_now_1.png](windows_now_1.png), [windows_now_2.png](windows_now_2.png), [windows_now_3.png](windows_now_3.png)

---

## Summary Counts

| Category | Total | Keep | Touch up | Redraw |
|---|---:|---:|---:|---:|
| Blocks | 48 | 23 | 14 | 11 |
| Windows & Apps | 41 | 29 | 11 | 1 |

---

## Blocks (48)

### Computers, Racks & Storage
- `tower_case` — **keep**: Approved reference standard; calm dark steel mini-tower with crisp orange trim and green LEDs.
- `server_rack` — **keep**: Approved reference standard; clean 11-box dark steel frame with legible rack-mounted units.
- `nas_4` — **keep**: Matches the dark steel and orange rail language cleanly and reads at a glance as 4 drive bays.
- `nas_8` — **keep**: Matches `nas_4` cleanly and reads distinctly as 8 bays.
- `nas_12` — **keep**: Matches `nas_4`/`nas_8` cleanly and reads distinctly as 12 bays.
- `tape_library` — **keep**: Calm dark steel chassis with clear recessed tape slots and restrained orange accent.
- `recovery_bench` — **touch up**: Good open C-frame silhouette (7 boxes), but the bright green PCB and pale clutter on the bed look slightly busy; calm the bed palette to sit tighter beside `generator` and `rack`.

### Terminals & Monitors
- `terminal` — **touch up**: Good 8-box desk monitor silhouette and clear icon, but the pale aluminium stand and speckled white keyboard clash with the dark steel hardware; switch stand/foot to dark steel and calm the keyboard.
- `crafting_terminal` — **touch up**: Same monitor family fix as `terminal` (dark steel stand and calmer keyboard, keep distinct screen icon).
- `pattern_terminal` — **touch up**: Same monitor family fix as `terminal` (dark steel stand and calmer keyboard, keep distinct screen icon).
- `job_monitor` — **touch up**: Same monitor family fix as `terminal` (dark steel stand and calmer keyboard, keep distinct bar-chart icon).
- `warning_monitor` — **touch up**: Same monitor family fix as `terminal` (dark steel stand and calmer keyboard, keep distinct check/warning icon).

### Processing, Energy & Fluid
- `generator` — **keep**: Approved anchor block (`docs/STYLE_LANGUAGE.md`).
- `lithography` — **keep**: Clean 7-box open C-frame in dark steel and orange with a clear cyan wafer stage.
- `battery_bank` — **keep**: Already uses the approved Layout A calm dark-steel casing with Create-style recessed glass window.
- `advanced_battery_bank` — **keep**: Already uses the approved Layout A with Hopper-iron outer edge and window frame.
- `capacitor` — **redraw**: Chunky light-grey base, banded drum, and two protruding orange/copper top ears look cartoonish and clash beside the new `battery_bank`; redraw as a sleek dark-steel burst-cell block (`<= 12 boxes`).
- `fluid_tank` — **touch up**: Good dark steel frame, but bright orange ticks and blue glints on all four corners feel busy next to `battery_bank`; calm the steel frame, use one restrained orange top line, and match `battery_bank`'s calm glass sheen.

### Automation & Cables
- `fabricator` — **keep**: Clean 7-box open C-frame matching `lithography` with an unmistakable warm crafting grid.
- `memory_reader` — **keep**: Calm dark steel housing with crisp slot array and quiet cyan indicator.
- `cable` — **keep**: Approved reference standard (clean dark `port_plate` and colourful cable strands).

### Networking Gear
- `switch_8` — **keep**: Cohesive dark steel and orange rail housing with crisp recessed 8-port bank.
- `switch_24` — **keep**: Cohesive dark steel housing cleanly distinguishable from `switch_8` by its dense dual-row port bank.
- `router` — **keep**: Clean dark steel housing with distinct multicolour port LEDs matching the switch family.
- `repeater` — **touch up**: Fits the dark steel chassis, but the front green/orange bowtie graphic looks slightly toy-like; refine the front into a clean recessed signal repeater bar.
- `power_injector` — **touch up**: Fits the dark steel chassis, but the flat bright green/orange front square feels slightly blocky; refine into a crisp port with a thin orange power strip.
- `wall_socket` — **redraw**: Glaring bright white/light-grey cube (`94 boxes`) that clashes starkly with every other block in the mod; redraw in calm dark steel with a Hopper-iron bezel and clean recessed socket (`<= 10 boxes`).

### Long-Range & Sensing
- `dish` — **keep**: Already uses the approved Dish A (19 boxes, calm dark steel, smooth bowl, orange tip and collar).
- `entangled_link` — **keep**: Already uses the approved Entangled Link A (10 boxes, calm dark steel, thin violet bands, glowing violet cube).
- `quantum_sensor` — **keep**: Calm dark steel housing with recessed glowing violet dome and top viewport; already fits the quantum set well.

### Clean Room & Quantum Machines
- `clean_wall` — **touch up**: Clean rooms should stay light to read as sterile, but pure chalk-white feels flat; shift to calm light cool-steel (`#9AA1AB`/`#B4BBC4` with clean Hopper-iron seams).
- `clean_glass` — **touch up**: Keep light clean-room framing to match `clean_wall`, but replace the dotted corner streaks with a calmer diagonal glass sheen.
- `clean_filter` — **touch up**: Good louvred vent silhouette, just shift its bright chalk-white frame into the same calm light cool-steel palette as `clean_wall`.
- `clean_door` — **touch up**: Keep the light clean-room door identity, but calm the noisy flat grey shading and crisp up its window and handle in light cool-steel.
- `clean_controller` — **redraw**: `342 boxes` of bright mint-teal and white plastic that looks unrelated to Siliconics hardware; redraw as a clean `<= 12-box` light cool-steel clean-room panel with a dark steel screen recess and single status lamp.
- `cryostat` — **redraw**: `46 boxes` of cluttered floating gold/copper stages and bright blue side bars with no quantum-violet cohesion; redraw in the calm architectural language of `entangled_link` (dark steel caps, four corner posts, stacked dark-steel/iron cryo stages, restrained violet/gold core, `<= 16 boxes` per half).
- `matter_condenser` — **redraw**: Uses an orange C-frame (wrong accent for a quantum machine) and looks like an empty grey box indistinguishable from `fabricator`; redraw in dark steel with violet accent and an enclosed compression chamber window (`<= 12 boxes`).
- `replicator` — **redraw**: Copy-pasted orange C-frame with an orange floor pad; redraw as a violet-accented dark steel synthesis bay with calm top/bottom violet emitter pads (`<= 12 boxes`).
- `scanner` — **redraw**: Copy-pasted orange C-frame; redraw as a violet-accented dark steel scan chamber with an overhead violet optical head and dark stage (`<= 12 boxes`).

### Pocket Worlds
- `quantum_casing` — **redraw**: Loud neon purple cross-stripes plus 8 bright orange corner dots on every face look noisy on walls and mix orange into a quantum block; redraw as calm dark steel with quiet block seams and one restrained violet accent strip.
- `quantum_glass` — **redraw**: Heavy purple circular brackets and orange corner dots feel noisy; redraw as a calm dark-steel frame with subtle violet corner accents and calm glass sheen.
- `quantum_plate` — **redraw**: Same noisy purple cross and orange dots; redraw as a calm dark-steel floor pad with a quiet recessed violet border.
- `quantum_port` — **redraw**: Busy purple cross, orange dots, and cluttered centre bullseye; redraw as calm dark steel matching the new `quantum_casing` with one crisp violet-ringed I/O socket.
- `world_loader` — **touch up**: Good dark steel chassis, but carries an orange top rail and a busy speckled purple front grid; swap the top rail to violet and calm the front disk/pad window.
- `world_edge` — **keep**: Pitch-dark void wall with sparse quiet violet flecks; calm and unobtrusive.

### Worldgen Ruins
- `cracked_screen` — **keep**: Fits the dark steel palette and reads clearly as a broken terminal ruin.
- `ruined_casing` — **keep**: Fits the dark steel and weathered orange palette cleanly.
- `ruined_rack` — **keep**: Fits the server rack silhouette and weathered dark steel palette cleanly.

---

## Windows & Computer Apps (41)

### Machines, Power, Storage & Automation
- `GeneratorScreen` — **keep**: Approved reference standard; clean diagram, crisp gauge, and balanced slots.
- `LithographyScreen` — **keep**: Approved reference standard; clean process diagram, `Sides` tab, and upgrade strip.
- `StoreScreen` — **touch up**: Old stacked plain-text readout (`20,000,000 FE stored / Holds...`) feels wordy and dated beside the new `BankScreen`; align Capacitor's screen with `BankScreen`'s compact gauge and clean right-aligned `Stored` / `In` / `Out` rows.
- `BankScreen` — **keep**: Already being built from the approved `mockups/windows/power_bank.png`.
- `TankScreen` — **touch up**: Same dated verbose text block and thin unframed bar as `StoreScreen`; give it a calm miniature tank-window gauge on the left and clean right-aligned `Fluid` / `Stored` / `Capacity` / `Blocks` rows.
- `FabricatorScreen` — **keep**: Clean crafting diagram, readable queue status, and compact `- 10 + Stop` bar.
- `MemoryReaderScreen` — **keep**: Clean two-column slot-and-searchable-list layout matching the mod's UI language.
- `PlateScreen` — **keep**: Approved reference standard; crisp tabs, filter strip, priority steppers, and channel swatches.
- `CardHolderScreen` — **keep**: Clean, minimal 9-slot card wallet with zero waste.
- `ListFilterScreen` — **keep**: Already being built from the approved `mockups/windows/list_filter.png`.
- `AdvancedFilterScreen` — **keep**: Already being built from the approved `mockups/windows/advanced_filter.png`.
- `BenchScreen` — **keep**: Simple, clear repair diagram and status bar matching `GeneratorScreen`.
- `TapeScreen` — **keep**: Clean, minimal single-slot backup window with status strip.
- `NasScreen` — **touch up**: Clean left tabs (`Bays` / `Array` / `Snaps`), but the `Array` tab leaves a large empty void above `Make Array` and the top bay chips sit tight; tighten the array summary and bay-row spacing.

### Racks, Networking, Terminals, Security & Long-Range
- `RackScreen` — **keep**: Clear, distinctive 12U vertical rack view with crisp unit rows and hover tips.
- `PatchScreen` — **keep**: Clean, well-aligned two-column 24-port patch table with `Rack` tab.
- `SwitchScreen` — **keep**: Clean port-LED matrix with `Map` / `Rack` tabs and quiet VLAN detail area.
- `MapScreen` — **touch up**: Network nodes render as tiny flat grey labels in a wide empty dark box; give nodes crisp dark-steel tiles with status LEDs and tidy orthogonal links.
- `TerminalScreen` — **keep**: Clean, familiar searchable grid with compact left sort/mode buttons.
- `JobsScreen` — **touch up**: Currently a large empty dark box with `"No jobs"` tucked in the top-left; add a quiet column/status header and clean empty-state layout matching `JobsApp`.
- `WarningsScreen` — **keep**: Compact, calm alert list with severity dots and coordinates.
- `ViewCardScreen` — **keep**: Minimal, clear 9-slot filter card window.
- `AccessScreen` — **keep**: Clean `Rights` / `Log` tabs, crisp `V I T C R M` permission grid, and `Player name + Add` bar.
- `HackScreen` — **keep**: Compact, clear intrusion window with mode tabs and target list.
- `DishScreen` — **keep**: Newly polished; clean address header, name input, pairing list, and message-link row.
- `SensorScreen` — **touch up**: Uses an orange rail instead of violet (quantum block), and ore counts wrap onto a second line causing truncated names (`Diamond O...`); switch to `quantum=true` violet rail and place counts right-aligned on the same row.
- `LoaderScreen` — **touch up**: Uses an orange rail instead of violet (quantum pocket-world machine) and feels slightly cramped around the disk slot and pad map; switch to `quantum=true` violet rail and tidy the two-column alignment.
- `PortScreen` — **touch up**: Uses an orange rail instead of violet and stacks wordy helper lines loosely (`Waits for a job...`, `Takes`, `Side: Plate side`, `Holds`); switch to `quantum=true` violet rail and tighten into clean aligned rows.

### Quantum, Computer, SiliconOS Apps, Guide & Practice
- `ControllerScreen` — **redraw**: Still uses vanilla Minecraft's light-grey container chrome with a white title pill instead of Siliconics' `Theme.window`; redraw in `Theme.window` with a calm air-purity bar, status line, and `Show the fault` button.
- `CryostatScreen` — **touch up**: Good violet quantum trim, but the coil diagram sits loosely above a big empty band; balance the `QPU`/`Drives` slots, coil graphic, and temperature/coolant readout cleanly.
- `MatterScreen` — **touch up**: Used by Matter Condenser, Scanner, and Replicator (all quantum machines), yet uses an orange rail and leaves a wide empty dark panel around two small slots; switch to `quantum=true` violet rail and add a clean centred violet process diagram.
- `QuantumScreen` — **touch up**: Good violet trim and rich info, but `0 K` hugs the top-right edge and the pad controls (`- 0 + On`) and world-disk rows have uneven spacing; tidy header, status row, and world-disk strip alignment.
- `ComputerScreen` — **keep**: Iconic Siliconics motherboard-as-UI screen with crisp sockets and copper traces.
- `DesktopScreen` — **keep**: Clean 80%-screen SiliconOS desktop with calm top bar, app icons, and taskbar.
- `CommsApp` — **keep**: Approved reference style; clean tabs, message list, and reader pane.
- `JobsApp` — **keep**: Clean 80%-screen node and script editor fitting SiliconOS seamlessly.
- `StorageApp` — **keep**: Clean drive list with clear health and capacity bars.
- `SettingsApp` — **keep**: Clean two-column computer and comms settings layout.
- `GuideScreen` — **keep**: Clean 80%-screen searchable guidebook with readable page typography.
- `SceneScreen` — **keep**: Clean full-screen 3D scene viewer with restrained dark HUD controls.
- `PracticeScreen` — **keep**: Unobtrusive top-left tutorial card overlay.

---

## Proposed Step 3 Priority Order (Greatest Visual Impact First)

### Blocks (`all/blocks_1.png` … `all/blocks_4.png`, <= 8 pairs per sheet)
1. **Sheet 1 (Biggest outliers & quantum machines — 7 pairs)**: `wall_socket`, `capacitor`, `clean_controller`, `cryostat`, `matter_condenser`, `replicator`, `scanner`
2. **Sheet 2 (Pocket Worlds & Fluid Tank — 6 pairs)**: `quantum_casing`, `quantum_glass`, `quantum_plate`, `quantum_port`, `world_loader`, `fluid_tank`
3. **Sheet 3 (Clean Room set & misc machines — 7 pairs)**: `clean_wall`, `clean_glass`, `clean_filter`, `clean_door`, `recovery_bench`, `repeater`, `power_injector`
4. **Sheet 4 (Monitors & Terminals — 5 pairs)**: `terminal`, `crafting_terminal`, `pattern_terminal`, `job_monitor`, `warning_monitor`

### Windows (`all/windows_1.png` … `all/windows_2.png`, <= 8 pairs per sheet)
1. **Sheet 1 (Redraw + Quantum windows — 6 pairs)**: `ControllerScreen`, `MatterScreen`, `SensorScreen`, `LoaderScreen`, `PortScreen`, `CryostatScreen`
2. **Sheet 2 (Remaining touch-ups — 6 pairs)**: `QuantumScreen`, `StoreScreen`, `TankScreen`, `MapScreen`, `NasScreen`, `JobsScreen`

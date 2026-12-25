# Porting Siliconics to older Minecraft lines

Written 2026-12-20. Source line: Minecraft 26.4.1, NeoForge 26.4.1.3-beta, Java 25.
Targets: 26.3 (NeoForge 26.3.0.119), 26.2 (26.2.0.95), 26.1.2 (26.1.2.130), 1.21.1 (NeoForge 21.1.x, Java 21).

Each claim is marked **[checked]** (read in the code, a maven listing or a primer) or **[memory]** (from knowledge of the older API, not looked up for this document; confirm before relying on it).

`docs/BUILD_PLAN.md` line 29 says 26.3 "is not a target" and plans Fabric first. This document follows the newer instruction: 26.3 is a target and only NeoForge is covered. The plan needs one line changed.

## 1. Where the code stands

| Module | Files | Lines | Imports | Ported? |
|---|---|---|---|---|
| `core` | 146 | 10,661 | none from Minecraft; already compiled with `release = 21` | never |
| `common` | 352 | 46,788 | vanilla only (NeoForm `26.4.1-1`), plus the JEI common API | yes, the bulk of the work |
| `neoforge` | 24 | 2,270 | NeoForge, JEI, Jade, Curios | yes, small but almost every line is version bound |

Build **[checked]**: ModDevGradle 2.0.151. `common` uses `neoFormVersion` (vanilla only), `neoforge` uses `version` and packs `core` and `common` classes into one jar. Versions come from `gradle/libs.versions.toml`. `checkImports` keeps loader packages out of `common`. Data (recipes, models, language) is written by `tools/data/build.py` into `common/src/generated`; the script takes no version argument today.

The loader seam is good: `Platform` (89 lines) hides menus, packets, capabilities, chunk tickets, fluids in items, fake players and the creative tab. The transfer API is only touched in `neoforge`. What is missing is a seam for **vanilla** changes inside `common`; that is what the ports need.

## 2. What changed, step by step

Counts are `lines / files` from grep over `common/src/main/java` unless `neoforge` is named. Read each step downwards: the left column is what the code has now.

### 2.1 26.4.1 to 26.3: small

About **29 of 352** common files touched. Source: NeoForge 26.4 primer **[checked, first two thirds read in full]**.

| Now (26.4.1) | In 26.3 | Size |
|---|---|---|
| `Renderable#extractRenderState(GuiGraphicsExtractor)`, mouse and partial tick read from the extractor | `extractRenderState(g, mouseX, mouseY, partialTick)` | 15 / 7 overrides, 9 / 5 reads |
| `GuiPipeline` passed to draw calls | `RenderPipeline` constants | 6 / 3 |
| `new Slot(..., Slot.Section.X)`, `SlotWidget` on the client | `new Slot(...)` without a section, `Slot` on the client | 21 / 11, and 20 / 16 constructors |
| `BlockSoundSet` keys in block properties (data pack registry) | `SoundType` | 9 / 4 |
| One `Fluid` per fluid, `isSource` | Separate source and flowing fluids | 31 / 13 mention fluids; most only compare with `Fluids.EMPTY` |
| `BuiltInClientRegistries` for menu screens and block entity renderers | `MenuScreens` and the NeoForge client register events | neoforge 5 / 1 |
| `MenuType` public constructor | NeoForge `IMenuTypeExtension` (already used) | none |
| `SerializableArgument` for command arguments | Brigadier `ArgumentType` | no custom argument types found; 3 imports of vanilla arguments to check |
| Data: `block_sound_set`, `dispense_behavior`, optional sounds | not present | none generated today |
| `BlockState#getSounds(level)` with optional sounds | `getSoundType()`, `getPlaceSound()` | `CableWall` |
| `CommandPermissionLevels`, `IntegerArgument`, `StringArgument` | `Commands.LEVEL_*`, Brigadier `IntegerArgumentType`, `StringArgumentType` | `CommsCommands` |
| `Fluid#getBucket` returns a key | returns the item | `Suggest`, `AdvancedFilterScreen` |
| `RegisterEvent` for the registry of block state model types | `RegisterBlockStateModels` | `power_bank`, `boxes`, `connected` |

### 2.2 26.3 to 26.2: medium

About **31 more** files. Source: NeoForge 26.3 primer **[checked, first half only: the page is 348k characters]**.

| Now | In 26.2 | Size |
|---|---|---|
| SDL input: `KeyEvent#key` is a physical scancode, `keycode` the logical key; `InputConstants.KEY_*` hold SDL values | GLFW: `key` is the logical key, `scancode` physical; `InputConstants` hold GLFW values | `KeyEvent` 16 / 8, key fields 68 / 31, `InputConstants` 21 / 8. Easy to get subtly wrong: shortcuts work on one keyboard layout and not another |
| Text fields call `Minecraft#onTextInputFocusChange` | not needed | 3 / 1 |
| Title menu starts at `height / 4 + 48` | at `height / 4 + 32`, in 26.1.2 and 1.21.1 too | the guide button in `PracticeClient` |
| Loot table pools have one `condition` with a `type` | a list of `conditions`, each named by `condition`; a copied table is wrong and no test notices | run the data generator of each line, never copy |
| `com.mojang.renderpearl.api.*` | `com.mojang.blaze3d.*` | 13 / 11 blaze3d imports to check |
| `PoseStack#rotate` | `mulPose` | 5 / 4 |
| `submitModel` and `submitItem` take `UvMapping` and `ItemQuads` | take `TextureAtlasSprite` and quad lists | 6 / 2 |
| `textWithWordWrap` returns the next y; tooltip spacing overload | returns nothing; no overload | 17 / 10 |
| Recipes, loot tables and advancements are reloadable registries | `RecipeManager`, loot data | 14 / 7, 12 / 4; data generator output path may differ |
| `BakedQuad` shade is a nullable `Direction` | boolean | neoforge 16 / 2 (`ConnectedModel`, `BoxStateModel`) |
| Trim palettes, `armor_trims` atlas removed | atlas present | clean suit equipment asset: check once |
| `TransmuteResult` | `ItemStackTemplate` | `UpgradeRecipe` |
| `Prediction` on `placeItemBackInInventory` | no such argument | `CableWall` |
| `Material#withSuffix` | on the sprite name only | `BankModel` |
| A block state in saved data is `{id, properties}`, or a plain name when it is the default one | `{Name, Properties}` | `BankTests`, `WallTests` |

### 2.3 26.2 to 26.1.2: medium

Source: NeoForge 26.2 primer **[checked, about 80% read]**. This step reverses the Vulkan and HUD rewrite, so anything that draws outside plain screens is at risk.

| Now | In 26.1.2 | Size |
|---|---|---|
| `Gui#screen`, `Gui#setScreen`; HUD parts on `Hud` | `Minecraft#screen`, `Minecraft#setScreen`; all on `Gui` | `setScreen` 8 / 5, `Hud` 9 / 5 |
| `Font#prepareText`; no `drawInBatch` | `Font#drawInBatch` | `Font` 30 / 10, no direct `prepareText` use found |
| Gizmos through `submitGizmoPrimitives` | `DrawableGizmoPrimitives#render` | 11 / 2 |
| `PrimitiveTopology`, `GpuFormat`, `BindGroupLayout` | `VertexFormat.Mode`, `TextureFormat`, uniforms and samplers on the pipeline | 2 / 1 (`RenderType` use) |
| `ChatFormatting` is not `StringRepresentable` | it is | 60 / 20 uses, most unaffected |
| `BlockIds`, `ItemIds`, `EntityTypes` holder classes | keys on `Blocks`, `Items`, `EntityType` | 2 / 1 |
| `OrderedSubmitNodeCollector` signatures (name tags, model parts) | older signatures | 8 / 3 |
| `DimensionType#infiniburn` is a block set | a tag | 1 generated file |
| `advancements.predicates.MinMaxBounds` | `advancements.criterion.MinMaxBounds` | `UpgradeRecipe` |

Upper bound for this step is 70 files, but that count includes every file that names `ChatFormatting` or `Font`; the real figure is likely 20 to 30.

Across all three 26.x steps: **at most 99 of 352** common files differ from 26.4.1, about 28%.

### 2.4 26.1.2 to 1.21.1: large

About **203 of 352** common files (58%) name at least one API that does not exist in 1.21.1, and almost all of `neoforge` changes. The right-hand column is **[memory]** throughout; the counts are **[checked]**.

| Now | In 1.21.1 | Changed in | Size |
|---|---|---|---|
| Java 25 | Java 21: no unnamed `_` (none found), no flexible constructor bodies, no module imports | 26.1 | compile to find out |
| `Identifier` | `ResourceLocation` | 1.21.11 | 121 / 33, neoforge 14 / 7; a scripted rename |
| `GuiGraphicsExtractor`, `extractRenderState` | `GuiGraphics`, `render`; drawing happens at once, with a `PoseStack` | 26.1 and 1.21.6 | 188 / 47 |
| `MouseButtonEvent`, `KeyEvent`, `CharacterEvent` | `mouseClicked(double, double, int)`, `keyPressed(int, int, int)`, `charTyped(char, int)` | 1.21.9 | 63 / 19 |
| `ValueInput` and `ValueOutput` | `CompoundTag` with `HolderLookup.Provider` in `loadAdditional` and `saveAdditional` | 1.21.6 | 240 / 50 |
| `ProblemReporter` | none | 1.21.6 | 26 / 10 |
| `SavedData` with `SavedDataType` and a codec | `SavedData.Factory`, `save(CompoundTag, Provider)` | 1.21.5 | 45 / 12, 8 classes |
| `CompoundTag` getters return `Optional` | return the value or a default | 1.21.5 | 31 / 12 |
| `InteractionResult` for everything | `ItemInteractionResult`, `InteractionResultHolder` | 1.21.2 | 170 / 26 |
| `Properties#setId` on blocks and items | not present | 1.21.2 | 11 / 6 |
| Item definitions in `assets/.../items` (153 files) | item models only, in `models/item` | 1.21.4 | generator |
| Equipment asset, `Equippable` component | `ArmorMaterial` registry and `ArmorItem` | 1.21.2 to 1.21.4 | 13 / 5, clean suit |
| Block entity renderers with render states and `SubmitNodeCollector` | `render(be, partialTick, PoseStack, MultiBufferSource, light, overlay)` | 1.21.9 | 5 renderers, 34 / 10 |
| `BlockStateModel` | `BakedModel`, `IDynamicBakedModel` | 1.21.5 | neoforge 333 lines in 2 files, rewritten |
| Gizmos | none; draw in a level render event | 1.21.11 | 11 / 2 |
| Recipe displays, recipes sent to the client on request (`OnDatapackSyncEvent#sendRecipes`) | client has `RecipeManager` with every recipe | 1.21.2 | 59 / 10, 9 display imports; JEI code gets simpler |
| Recipe JSON: ingredient as a string | ingredient as `{"item": ...}` or `{"tag": ...}` | 1.21.2 | 159 files, generator |
| Game tests registered as `FunctionGameTestInstance` with `TestData` and an environment | `@GameTest` methods or `TestFunction` through `RegisterGameTestsEvent` | 1.21.5 | registration in one place; 431 / 25 helper calls mostly survive |
| `KeyMapping.Category` | category is a string | 1.21.9 | 12 / 4 |
| Game rules registry, `Permission` objects | `GameRules.Key`, integer levels | 1.21.11 | 4 / 2, 3 / 2 |
| Game rules in commands: `advance_time`, `advance_weather`, `spawn_mobs`, `keep_inventory`, `send_command_feedback`, `random_tick_speed` | `doDaylightCycle`, `doWeatherCycle`, `doMobSpawning`, `keepInventory`, `sendCommandFeedback`, `randomTickSpeed`; a wrong name fails without a word | 1.21.11 | guide world, picture scripts |
| Text in block entity data (signs, books, text displays) is plain NBT | a JSON string | 1.21.5 | `Builder` of the guide world |
| Test world: random ticks on, no roof in the way of the height map | random ticks off, a roof of barriers over each test | 1.21.5 | set where the tests are registered |
| Item definitions choose a model by component | a model override with a predicate per component | 1.21.4 | `ClientReg.MARKS` |
| `dimension_type` and worldgen JSON with environment attributes | older fields | 1.21.11 | 14 files |
| NeoForge `ResourceHandler<T>`, `EnergyHandler`, `Transaction`, `ItemResource`, `FluidResource` | `IItemHandler`, `IFluidHandler`, `IEnergyStorage` with a simulate flag | NeoForge 21.9 | neoforge 29 + 21 + 36 + 40 lines in 8 files, about 560 lines rewritten |
| `ClientPacketDistributor` | `PacketDistributor.sendToServer` | NeoForge 21.5 | 1 file |
| `MultiLineEditBox.builder()` with colours and no frame | a constructor, always framed; `mc/PlainTextBox` leaves the frame out | 1.21.6 | `CommsApp` |
| Colours of a block that looks like another: `IClientBlockExtensions#collectDynamicTintValues` | `RegisterColorHandlersEvent.Block` | NeoForge 26.1 | client setup |
| Each quad knows its layer | a model names its layers, so a cover and the cables in it are drawn layer by layer | 1.21.5 | `BoxStateModel` |
| `TransmuteRecipe` | none; `UpgradeRecipe` is a crafting recipe of its own | 1.21.2 | 1 file |
| `getLightDampening(state)`, `getAnalogOutputSignal` with a side | `getLightBlock(state, level, pos)`, no side | 1.21.2, 1.21.9 | `CableBlock`, `BankBlock` |
| Saved data is written when `saveAndJoin` returns | written in the background; tests call `Platform#waitForSaves` | NeoForge 21.1 | `CommsTests` |
| `GuiGraphics#nextStratum` puts what follows on a layer of its own | none; a lift in z, and each lift adds up until things leave the view | 1.21.6 | `TerminalScreen`: one lift per frame, slots only on the storage page |
| Glow and shading of a model face: `light_emission`, `shade_direction_override` | `neoforge_data` with `block_light` and `sky_light`, and `shade` | 1.21.4 | `tools/data/lib.py` converts; models that are copied by hand need it too |
| `NetworkRegistry.configureMockConnection` gives test players NeoForge's settings channel, which 26.x then expects them to have used | harmless | NeoForge 26 | the channel is taken out in `SiliconicsNeoForge` on 26.x |
| Same in both: data components (142 / 43), `Codec` and `StreamCodec` (274 / 54), `CustomPacketPayload`, `ModConfigSpec`, `BlockCapabilityCache`, `neoforge.mods.toml` | | | check component names only |

Two things make 1.21.1 harder than its line count suggests:

- **Transactions against a simulate flag.** `ResourcePort` promises "all or none" moves (`fillAll`, `move`). On 26.x a `Transaction` gives that for free. On 1.21.1 it must be built from simulate, then commit, then undo on a short commit, against blocks from other mods that may lie when simulating. This is the place where items can be lost or copied.
- **Immediate drawing.** The 26.x GUI code builds render state; 1.21.1 draws at once with a pose stack and scissor stack. Every custom widget, the guide book, the network map and the terminal need eyes on them, not just a compile.

## 3. Where to keep the versions

There is no git, so whatever is copied must be kept in step by hand or by a tool.

| Layout | Copied | Keeping fixes in step | Verdict |
|---|---|---|---|
| A. Full copy: `ports/<mc>/common` and `neoforge` | 4 × 49,000 lines | every fix made five times; no record of what was missed | no |
| B. One tree with a comment preprocessor (Stonecutter) | nothing | one place | works for 26.x; unreadable for 1.21.1, where over half the files differ. Rewrites sources when the active version is switched, which is risky without git. New build plugin |
| C. Shim layer only: all version differences behind helper classes | helpers only | one place | right for call sites; cannot hide a changed class name (`Identifier`) or a changed method signature that the code overrides |
| **D. Layered overrides plus shims** | only files that differ | automatic for shared files; tracked for the rest | **recommended** |

### 3.1 Layout D

```
core/  common/  neoforge/            26.4.1, unchanged: the main line
integrations/<mod>/java              compat source shared by every line that has the mod
ports/
  port.gradle.kts                    shared build logic for all ports
  26.3/    settings.gradle.kts  versions.toml  port.properties
           common/src/main/java/...  only files that differ from 26.4.1
           neoforge/src/main/java/...
           .base/...                 copy of the main file each override was made from
  26.2/    only files that differ from the 26.3 result
  26.1.2/  only files that differ from the 26.2 result
  1.21.1/  only files that differ from the 26.1.2 result
```

Rules:

1. **Layers.** The source of a port is the main tree, with each file replaced by the newest override found walking 26.3, 26.2, 26.1.2, 1.21.1 down to that port. A change needed in 26.3 is nearly always needed in every older line, so it is written once and flows down. `port.gradle.kts` adds the layers as source directories and excludes every path that a lower layer overrides (about 30 lines of Gradle).
2. **Each port is its own Gradle build** in `ports/<mc>/`, pulling in `core` with `project(":core").projectDir = file("../../core")`. The main build stays fast and cannot be broken by a port; each port pins its own NeoForge, NeoForm, Java toolchain and mod versions. The version catalogue is the main one with versions overridden in `settings.gradle.kts`, so `core/build.gradle.kts` works unchanged.
3. **Tracked overrides.** When a file is first overridden, the main file it came from is copied to `.base/`. A check task compares `.base/` with the current main file and lists every override whose original has since changed. A sync script then does a three-way merge (base, main, override) and leaves conflict marks for a person. `git merge-file` does this on loose files with no repository, as does the `diff3` program that ships with Git for Windows; the lead decides whether that counts as a git command under the project rules. This check is what replaces git: without it, layout D is no safer than A.
4. **Shims shrink the override count.** Before porting, move version-bound calls in the main tree behind a small package, `dev.siliconics.mc`, so that the caller is identical on every line and only the shim is overridden:

| Shim | Hides | Removes from the override list |
|---|---|---|
| `Draw` (wraps the graphics object) and a base screen and widget that own the vanilla `extractRenderState` or `render` override | draw signature, pipeline type, tooltip and wrap calls | most of the 47 GUI files |
| `Input` (own click, key and character records; key constants) | SDL against GLFW, event records against raw numbers | 19 to 31 files |
| `Slots.make(...)` | `Slot.Section` | 16 files |
| `Sounds`, `FluidKind` | `BlockSoundSet` against `SoundType`, one fluid against two | up to 17 files |
| `Client.screen()`, `Client.open(screen)` | `Gui` against `Minecraft` | 5 files |
| `Store.In` and `Store.Out` for block entity and saved data | `ValueInput` and `ValueOutput` against `CompoundTag` | 50 files, only if 1.21.1 goes ahead |

Only four classes extend `Screen` directly and two extend `AbstractWidget`; the rest already go through `client/ui` (`SyncedScreen`, `UiButton`, `Theme`, `Diagram`), so the base-class shim is a small change.

5. **Data per version.** `tools/data/build.py` gains `--mc <version> --out <dir>`; each port generates into its own `ports/<mc>/generated`. Hand-written resources in `common/src/main/resources` (guide pages, sounds, structures) are shared; the nine test structures carry a newer data version than old games expect and may need saving again per line.

Expected override counts after the shims: 26.3 about 10 files, 26.2 about 15 more, 26.1.2 about 15 more, 1.21.1 about 120 to 150 more plus all of `neoforge`. 1.21.1 is in effect a fork, but one that still shares about half of `common` and is told when the other half moves.

### 3.2 `neoforge` per line

2,270 lines. On 26.3, 26.2 and 26.1.2 expect three to six overridden files each (client registration, models, game test registration, `Platform` details). On 1.21.1 override nearly everything: `HandlerPort`, `HandlerEnergy`, `IntakeHandler`, `TankHandler`, `NeoForgeFaces`, `StandIn`, both model classes and the JEI classes.

## 4. Integrations

### 4.1 What exists for which line **[checked 2026-12-20 unless marked]**

| Mod | 26.4.1 | 26.3 | 26.2 | 26.1.2 | 1.21.1 |
|---|---|---|---|---|---|
| JEI `mezz.jei:jei-<mc>-neoforge-api` | 32.5.0.18 (`jei-26.4.1-*`) | 31.25.0.136 | 30.48.0.244 | 29.54.0.123 | 19.76.1.484 |
| Jade (Modrinth id) | 26.4.3 `TGzBmrcQ` | 26.3.5 `dVB8U7Td` | 26.2.10 `GBES6etT` | 26.1.12 `Pr1h4azo` | 15.11.0 `j3kLnyzH` (beta) |
| Curios `top.theillusivec4.curios:curios-neoforge` | 18.0.0-beta.2+26.4 | 17.0.2+26.3 | 16.0.1+26.2 | 15.0.1+26.1.2 | 9.6.1+1.21.1 |
| AE2 (`maven.modrinth:ae2`, needs GuideME) | 26.4.1-alpha | 26.3.3-alpha | 26.2.1-alpha | 26.1.16-beta | 19.2.20 |
| Refined Storage (Modrinth id, as the number alone gives the Fabric file) | none | none | none | 3.3.2 `11KN9jq1` | 2.0.11 `xk1Tyx25` |
| Mekanism | none | none | none | none | 10.7.20.86 |
| FramedBlocks | none | none | none | 11.4.1 | 10.6.3 |
| Ender IO | none | none | none | 9.0.8-alpha | 8.2.15-beta |
| Create, Copycats+ | none | none | none | none | 6.0.10, 3.0.11 |
| Nodeworks (needs Kotlin for Forge) | none | none | none | 0.11.3 `lF8FKeTo` | none |
| Pipe Connector | none | none | none | 0.6.12 `jFZX7416` | 0.5.29 `nhdka1R6` |
| CC: Tweaked `cc.tweaked:cc-tweaked-<mc>-forge-api` | none yet | 1.122.0 | 1.120.2 | 1.120.0 | 1.122.0 |
| KubeJS `dev.latvian.mods:kubejs-neoforge` | none | none | none | 26.1.2-8.0.9 (beta) | 2101.7.2-build.382 |
| FTB Quests `dev.ftb.mods:ftb-quests-neoforge` | none | none | none | 26.1.2.10 | 2101.1.42 |
| EMI `dev.emi:emi-neoforge` | none | none | none | none (unofficial ports only) | 1.1.24+1.21.1 |

Repositories: JEI `https://maven.blamejared.com`; Jade `https://api.modrinth.com/maven` (`maven.modrinth:jade:<id>`); Curios `https://maven.theillusivec4.top/` or Modrinth as now; CC: Tweaked `https://maven.squiddev.cc` (the `-forge` artefacts are the NeoForge ones); KubeJS `https://maven.latvian.dev/releases`; FTB `https://maven.ftb.dev/releases` (also needs `ftb-library-neoforge` 2101.1.41 and `ftb-teams-neoforge` 2101.1.12); EMI `https://maven.terraformersmc.com/` (listing could not be read, version taken from Modrinth).

Two things the lead may not know: FTB Quests also has a 26.1.2 line, and the main build could move from `jei-26.4-*` 32.5.0.15 to `jei-26.4.1-*` 32.5.0.18, which may make the `mezz_config` 0.7.5 workaround in `libs.versions.toml` unnecessary (untested).

### 4.2 How compat code stays optional

Today **[checked]**: compat classes live in `neoforge/.../compat`. JEI and Jade find their plug-in classes by annotation, so nothing loads them when the mod is absent; `CuriosWorn` is only reached after `Platform#modLoaded("curios")`. That pattern is sound. Extend it like this:

1. **One source folder per integration**, `integrations/<mod>/java`, added to the `neoforge` main source set only when `port.properties` lists it: `integrations=jei,jade,curios,ae2,cc`. A line without the mod simply does not compile that folder. Where an API differs between lines, the port overrides the file like any other.
2. **One entry class per integration**, named in a small table in `neoforge`: mod id, class name. The table is read after `modLoaded(id)` and the class is loaded by name. No other class may import a compat class. Add a `checkImports` rule for it.
3. **`neoforge.mods.toml`** gets its optional dependency blocks generated from the same list, with the version range for that line.
4. **Tests.** Each line's game test run starts once with no optional mods (`-PoptionalMods=false`, already supported) and once with all of them.

**Preparing 26.4.1.** Write and test each integration on the newest line that has the mod (CC: Tweaked on 26.3, KubeJS and FTB Quests on 26.1.2), in the shared `integrations/` folder. On 26.4.1 the folder exists but is not listed in `port.properties`. When the mod ships for 26.4.1: add the version to the catalogue, add the name to the list, run the tests. Anything that is pure data (KubeJS recipe schema JSON, see below) can ship in the 26.4.1 jar now, since it does nothing without the mod.

### 4.3 Per integration

**CC: Tweaked** (26.3, 26.2, 26.1.2, 1.21.1). API package `dan200.computercraft.api`; use nothing outside it. A peripheral is a class with `@LuaFunction` methods implementing `IPeripheral`, offered through CC's block capability (`PeripheralCapability` in `dan200.computercraft.api.peripheral` **[memory, name not confirmed]**) and registered in `RegisterCapabilitiesEvent` beside `NeoForgeFaces`. Offer one peripheral type, `siliconics_network`, on blocks that have a network port:

| Group | Methods | Notes |
|---|---|---|
| Network | `getNetwork()`, `listDevices()`, `getLinkLoad()` | id, device count and roles, load from `LinkMeter` |
| Storage | `list([filter])`, `count(name)`, `getCapacity()`, `pushTo(target, name, count)`, `pullFrom(target, name, count)` | reads come from the existing storage index snapshot, never a fresh scan; `list` is capped and paged |
| Jobs | `craftable([filter])`, `plan(name, count)`, `craft(name, count)`, `jobs()`, `cancel(id)` | `plan` runs on the planner's background thread and answers by event |
| Events | `siliconics_job_done`, `siliconics_job_failed`, `siliconics_plan_ready` | queued to attached computers |

Rules: methods that change the world run on the main thread; the peripheral acts with the rights of whoever placed the block, checked through `core/security`; calls per tick are capped per computer so that a loop in Lua cannot stall a large pack. All logic sits in a loader-free class over `core`, so the CC class is thin and identical on all four lines.

**KubeJS** (26.1.2, 1.21.1). Two parts:
- *Recipe schemas* as JSON under `kubejs/recipe_schema`, which the KubeJS readme calls the preferred way **[checked for the 26.1 branch; not confirmed for 2101]**. One per machine recipe type (lithography, recovery bench, and any others registered in `Reg`). No Java, so it is optional by nature. If 2101 does not read these files, fall back to schema registration in the plug-in.
- *Events* through a plug-in class listed in `src/main/resources/kubejs.plugins.txt` as `dev.siliconics.neoforge.compat.SiliconicsKubeJS kubejs` (KubeJS only loads it when the named mod is present). Interface `dev.latvian.mods.kubejs.plugin.KubeJSPlugin`, hooks `registerEvents` and `registerBindings`. Events: job finished, job failed, drive failed, intrusion started, network changed. Each fire site first asks whether anyone listens. The three data pack registries (`Part`, `MatterCost`, `PadOre`) are already plain JSON and need nothing.

**EMI** (1.21.1 only). API package `dev.emi.emi.api`; plug-in class marked `@EmiEntrypoint` implementing `EmiPlugin` **[memory]**. Mirror the JEI side: two categories (lithography, recovery) sharing the same `Diagram` drawing, workstations, click areas on the two machine screens, and recipe transfer for the crafting and processing terminals (the logic in `Transfer`, `CraftingTransfer`, `ProcessingTransfer` moved to a helper both plug-ins call). JEI and EMI can be installed together; test both ways.

**FTB Quests** (1.21.1; 26.1.2 also possible). Start with no code: the 14 advancements and ordinary item tasks already let pack makers build a quest line, and KubeJS events cover custom triggers. Optional later: two task types, "network holds N of X" and "job finished for X", registered with FTB Quests' task type registry (`dev.ftb.mods.ftbquests.quest.task.TaskTypes` **[memory]**). The first matters in large packs, where items sit in the network and not in the player's inventory.

**JEI** (all lines). Already done on 26.4.1: 5 classes plus 3 transfer classes, 480 lines. Per line: change the artefact name and version; on 1.21.1 the recipe lookup changes because the client has all recipes, and the category drawing follows the `Draw` shim.

**Jade** (all lines). One class, 75 lines, API `snownee.jade.api`. Version change per line; 1.21.1 uses Jade 15, where a few helper names differ (`JadeIds`, `JadeUI`, `IThemeHelper`) **[memory]**.

**Curios** (all lines). One class, 16 lines, plus one data file in `data/siliconics/curios`. Version change only; check the slot data format on 1.21.1.

**AE2** (all lines), **Refined Storage** (26.1.2, 1.21.1). Each network is storage to the other. `Ae2Network` and `RefinedStoragePort` let a store card use the whole network behind an interface with nothing set in it; `Ae2Plate` and `SiliconicsRefinedStorage` show ours on an Access plate with full 64-bit counts. Moves of both go through `NetworkPort`. Neither orders crafting from the other.

**Mekanism** (1.21.1). Chemicals live in our Fluid Tank and never on a drive. `SiliconicsMekanism` holds everything that names the mod; `common` knows only `Chemicals`.

**Covers** (`cover_with_data`). `FramedCover`, `EnderIOCover` and `CopycatCover` put the item into a block entity that is never in the world, and `CoverView` lets the model of the other mod ask it. On lines without these mods the shared part is there and is tested with a beehive.

**Pipe Connector** (26.1.2, 1.21.1). It reads its own tag `unbreakable_blocks` the wrong way round, so `PipeConnectorMixin` answers for our blocks. Take the mixin out once that is mended there: `PipeConnectorTests` will still pass.

### 4.4 Testing a line

- One group of tests runs alone on 26.x only. 1.21.1 has no `--tests`: Gradle says `BUILD SUCCESSFUL` and has run nothing. Only `All N required tests passed` counts.
- 1.21.1 is tested with CC: Tweaked 1.122.0 and with 1.113.1, the one ATM10 ships. The older one has no `BlockPeripheral`. Override only the names that begin with `cc-tweaked`.
- Picture scripts for 26.2 and older use GLFW key numbers, and 1.21.1 the older names of the game rules.
- Gradle shares its background process between folders. If the session that started it ends, a test run in another folder dies with it: use `--no-daemon`.

## 5. Order of work

Hardest first by name: **1.21.1 `common`**, then **1.21.1 transfer layer**, then **26.2 input**, then **26.1.2 HUD and font**, then **CC: Tweaked**.

| # | Step | Size | Notes |
|---|---|---|---|
| 1 | Port build: `ports/port.gradle.kts`, layer logic, override check and sync script, `integrations/` wiring, `port.properties` | medium | prove it with an empty 26.3 port that fails to compile in the expected places |
| 2 | Shims in the main tree: `Draw`, base screen and widget, `Input`, `Slots`, `Sounds`, `FluidKind`, `Client` | medium | pure refactor on 26.4.1; all current tests must still pass |
| 3 | `tools/data/build.py --mc --out` | small | 26.x output differs little; 1.21.1 needs recipe, item model and armour changes |
| 4 | 26.3 port | small | about 10 overrides; client registration, fluids and sounds |
| 5 | CC: Tweaked on 26.3 | medium | new code, one design; then free on 26.2, 26.1.2, 1.21.1 |
| 6 | 26.2 port | medium | key handling, render package move, recipe and loot access; test on a non-US keyboard layout |
| 7 | 26.1.2 port | medium | HUD, font, gizmos, renderers |
| 8 | KubeJS on 26.1.2 | small to medium | schema JSON small; events medium |
| 9 | AE2 interop tests on all 26.x lines | small | bridge is a separate medium step, after release |
| 10 | Decide on 1.21.1 after steps 1 to 7 | | the cost is then known from real override counts |
| 11 | 1.21.1 `neoforge`: transfer, capabilities, models, game test registration | large | about 1,500 of 2,270 lines rewritten; all-or-nothing moves need new tests |
| 12 | 1.21.1 `common`: `Store` shim, rename script for `Identifier`, GUI, input, block entities, saved data, renderers, recipes | large | 120 to 150 overrides; the largest single step, several times the three 26.x ports together |
| 13 | 1.21.1 data and assets | medium | 159 recipes, 153 item definitions, equipment, dimension files |
| 14 | EMI, KubeJS, FTB Quests on 1.21.1 | medium, small, small | |
| 15 | JEI, Jade, Curios on each line | small each | done with each port, not at the end |

Steps 4, 6 and 7 must run in that order because the layers build on each other. Step 5 can run beside 6.

## 6. Risks

1. **1.21.1 is a second code base.** 58% of `common` and most of `neoforge` differ. Every later feature costs about twice. Decide whether it ships at all, or ships frozen at a feature level.
2. **Fixes drifting between lines with no git.** Layout D only works if the override check runs with every build and nobody edits a port without updating `.base/`.
3. **Item loss on 1.21.1.** All-or-nothing moves built on a simulate flag against other mods' handlers. Needs its own tests with a handler that lies.
4. **Silent behaviour changes that still compile.** SDL against GLFW key values (26.3 to 26.2), inverted depth tests and changed draw order (26.2 to 26.1.2), fluid identity (26.4 to 26.3). Game tests do not see screens; the `shots` run should be kept working on every line.
5. **Alpha and beta dependencies.** NeoForge 26.4.1 is beta; CC: Tweaked on 26.2 and 26.1.2 is alpha and behind; AE2 is alpha on 26.2 to 26.4; KubeJS on 26.1.2 is beta. APIs may move under the ports.

## 7. Not found

- The last 20% of the 26.2 primer, the second half of the 26.3 primer and the last third of the 26.4 primer and its change list were not read in full. Sections on recipes, menus, saved data and game tests in those steps are unconfirmed; the tables above may be missing rows.
- Resource and data pack format numbers per line. Only seen: data pack 121.0 at 26.3 pre-release 3.
- The EMI maven listing (blocked); the exact CC: Tweaked capability class name; whether KubeJS 2101 reads recipe schema JSON as the 26.1 branch does; FTB Quests task registration API.
- Whether NeoForm for 1.21.1 works with ModDevGradle 2.0.151 in a vanilla-only `common` as it does on 26.4.1 (expected, not tested), and the NeoForm version string to use.
- Whether any Java 22 to 25 language feature is used in `common` beyond what grep can see. Nothing was compiled.

## 8. Sources

- NeoForge primers: `https://docs.neoforged.net/primer/docs/26.2/`, `https://docs.neoforged.net/primer/docs/26.3/`, `https://raw.githubusercontent.com/neoforged/.github/main/primers/26.4/index.md`
- Fabric release notes for 26.2, 26.3, 26.4: `https://fabricmc.net/2026/06/15/262.html`, `https://fabricmc.net/2026/09/15/263.html`, `https://fabricmc.net/2026/12/08/264.html`
- NeoForge 26.1 release post: `https://neoforged.net/news/26.1release/`
- Maven listings: `https://maven.squiddev.cc/cc/tweaked/`, `https://maven.latvian.dev/releases/dev/latvian/mods/kubejs-neoforge/`, `https://maven.ftb.dev/releases/dev/ftb/mods/`, `https://maven.blamejared.com/mezz/jei/`, `https://maven.theillusivec4.top/top/theillusivec4/curios/curios-neoforge/`
- Modrinth version lists for Jade, CC: Tweaked, KubeJS, Curios, EMI; CurseForge file list for AE2
- CC: Tweaked readme (`mc-1.21.x` branch) and KubeJS readme (`2601` branch) on GitHub

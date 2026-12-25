# Siliconics in All the Mods 10 and FTB Evolution 2

24 December 2026. No pack was started. The tables further down describe the mod **before** [the work](#the-work-in-order); this part says where it stands now.

## Where it stands

| What | Lines | Tested with |
|---|---|---|
| Loads beside CC: Tweaked 1.113.1, which ATM10 ships | 1.21.1 | All tests with 1.113.1 and with 1.122.0 |
| Our store card on an ME Interface with nothing set in it lists, takes and puts the whole AE2 network | All | AE2 itself |
| An ME Storage Bus on our Access plate sees every kind with its true amount | All | AE2 itself |
| The same both ways for Refined Storage 2 | 1.21.1, 26.1.2 | Refined Storage itself |
| Chemicals of Mekanism in our Fluid Tank: shown, moved by a Fluid Card, used and made by machines from an order. Not on drives | 1.21.1 | Mekanism itself |
| The cover keeps the look of framed cubes and of full blocks painted with Ender IO | 1.21.1, 26.1.2 | FramedBlocks and Ender IO |
| The cover keeps the look of copycat blocks | 1.21.1 | Create and Copycats+ |
| Pipe Connector digs round our blocks | 1.21.1, 26.1.2 | Pipe Connector itself |
| Pipes that put first and take after, such as those of Nodeworks, neither double nor lose anything | All | Nodeworks on 26.1.2, a stand-in elsewhere |
| Cables stop at another team's claim, recipes take any mod's silicon and copper wire, covers of leaves and grass are coloured | All | Our own tests |

The versions tested are the ones the packs ship, with these differences:

- FTB Evolution 2 has Refined Storage 3.2.1, which passes too, and Pipe Connector 0.6.13. Only 0.6.12 was tested, as 0.6.13 is on CurseForge alone.
- ATM10 has Refined Storage 2.0.9, Mekanism 10.7.19 and KubeJS build 381 where our tests use 2.0.11, 10.7.20 and 382. All 589 tests pass with those versions and CC: Tweaked 1.113.1, without Create and Copycats+.
- In a bare test setup CC: Tweaked 1.113.1 stops the game beside Create 6.0.10: it asks for `BlockMovementChecks$AttachedCheck`, which Create has moved. Our mod has no part in that. ATM10 ships both, so it must have a way round it.

Still open:

- Both packs have to be started with the jar in them.
- Mana, source and other special resources stay with their own mods.
- AE2 and Refined Storage do not craft for our orders, nor ours for theirs. Each uses the other as storage.
- Explosions still break a cable frame that looks like a block.
- A pack with an addon that keeps its things out of AE2's or Refined Storage's own lists.

Limits to know:

- Refined Storage shows us only what its own disks and external storages hold, not another network of ours behind it.
- An External Storage of Refined Storage looks about once a second.
- Radioactive chemicals are left alone by our cards. Chemicals do not go through entangled links, scheduled tasks or ComputerCraft.
- A Fluid Card without a filter now moves chemicals too.

## The packs

| Pack | Version read | Date | Minecraft | NeoForge | List read |
|---|---|---|---|---|---|
| All the Mods 10 | 8.8 | 19 Dec 2026 | 1.21.1 | 21.1.268 | All 493 jar files |
| FTB Evolution 2 | 1.13.2 | 22 Dec 2026 | 26.1.2 | 26.1.2.130 | All 446 jar files |

Sources: the public FTB modpack service, `api.feed-the-beast.com/v1/modpacks/public`, pack 135 for FTB Evolution 2 and `curseforge/925200/10433859` for ATM10. Pack settings come from the same service and from the `AllTheMods/ATM-10` repository on GitHub.

"FTB Evolution" is another, older pack: 1.50.0, 17 Dec 2026, Minecraft 1.21.1. It was read only for a cross-check. Our 1.21.1 jar will not start there either: it ships CC: Tweaked 1.121.0 and Jade 15.10.6, and we ask for 1.122.0 and 15.11.

Not in either pack: EMI, REI, The One Probe, CraftTweaker, Open Parties and Claims, Storage Drawers, Iron Chests, Embeddium, Packing Tape, Polymorph. Sable and Create Aeronautics are in the older FTB Evolution only.

## What our code does today

Paths are short. `CardRun.java` on 26.4.1 was being edited during this work, so its line numbers may move. `NF` is `neoforge/src/main/java/dev/siliconics/neoforge`, `C` is `common/src/main/java/dev/siliconics`. `1.21.1:` means the copy in `.worktrees/1.21.1`. Everything here was read in the code.

| Key | What | Where |
|---|---|---|
| E1 | Every block entity offers items, fluids and FE through the NeoForge capabilities | `NF/NeoForgeFaces.java:31-42`; `1.21.1:NF/NeoForgeFaces.java:28-39` |
| E2 | A card reads and fills any neighbour that has those capabilities | `NF/NeoForgePlatform.java:193-219`; `1.21.1:NF/NeoForgePlatform.java:184-216` |
| E3 | Access mode opens storage to pipes. It lists 512 kinds at most and shares the speed of the card | `C/automation/CardRun.java:499`, `:534`; `1.21.1:C/automation/CardRun.java:492`, `:527` |
| E4 | On 1.21.1 an Access slot shows no more than one stack | `1.21.1:NF/AccessHandler.java:62-68` |
| E5 | Slots with more than a stack are emptied and filled in rounds | `1.21.1:NF/HandlerPort.java:186-242` |
| E6 | The machine card puts all ingredients in together, items and fluids only | `C/automation/CardRun.java:917-942`; `1.21.1:C/automation/CardRun.java:891` |
| E7 | A plate with a machine card takes results that are pushed into it, 9 kinds and 64 items at a time | `1.21.1:C/automation/PortPlate.java:82`, `:245-258` |
| E8 | `GAS` exists as a name, but nothing reads or moves one | `core/src/main/java/dev/siliconics/core/ResKey.java:10`; no `GAS` in `NF` |
| E9 | One card that throws is stopped, and the others go on | `C/automation/PortPlate.java:526`; `1.21.1:C/automation/PortPlate.java:521` |
| E10 | World cards act as a fake player with the owner's id | `NF/NeoForgePlatform.java:125-165`; `1.21.1:NF/NeoForgePlatform.java:116-156` |
| E11 | Laying a cable asks only the vanilla `mayInteract`, and no place event is sent | `C/cable/Laying.java:154`, the same line on 26.1.2 and 1.21.1 |
| E12 | Our cover takes full blocks only, and none with a block entity | `C/cable/CableWall.java:35-40`; `1.21.1:C/automation/CableCover.java:35-37` |
| E13 | A covered cable draws the model of the other block | `NF/client/BoxStateModel.java:69-72`; `1.21.1:NF/client/BoxStateModel.java:89-111` |
| E14 | Neither `getAppearance` nor a block colour handler is used anywhere | Search of `C` and `NF` on 26.4.1 and 1.21.1 |
| E15 | Cables and machines that arrive somewhere else with their data are joined again or cut | `C/cable/Moved.java:33-130`; tests in `MovedTests.java` |
| E16 | A port plate offers no FE side to other mods' cables. FE goes in through machines, injectors and stores | `C/cable/CablePart.java:60`, which nothing overrides |
| E17 | A store that is being moved into is closed for that move, so one plate cannot loop into itself | `C/automation/PlateStore.java:35-48` |

## The mods

Marks:

- **Works**: both sides use the standard interface, and the other mod's own source was read to confirm it. Not tried in a game.
- **Check**: likely fine, but the other side was assumed or the outcome depends on the game.
- **Work**: something is missing on our side.

Packs: A is ATM10, E is FTB Evolution 2.

### 1. Pipes and cables

| Mod | Pack | How it meets us | Today | Missing | Mark |
|---|---|---|---|---|---|
| Pipez | A E | Item, fluid and energy capabilities | E1, E3 | Its gas pipe carries nothing of ours | Works |
| Mekanism transporters and pipes | A | Item and fluid capabilities | E1, E3 | Chemical tubes, see group 4 | Works |
| Ender IO conduits | A E | Item, fluid and energy capabilities | E1, E3 | Nothing seen | Works |
| XNet | A E | Item, fluid and energy capabilities | E1, E3 | Nothing seen | Works |
| Flux Networks | A | Own energy interface first, then the energy capability | E1, E16 | A plug belongs on a capacitor or machine, not on a plate | Works |
| Create funnels, chutes, pipes | A | Item and fluid capabilities | E1, E3 | Nothing seen | Works |
| Integrated Dynamics and Tunnels | A E | Capabilities, by its own lookup | E1, E3 | It indexes whole inventories: check the cost | Check |
| LaserIO | A E | Capabilities, assumed | E1, E3 | | Check |
| Modular Routers | A E | Capabilities, assumed | E1, E3 | | Check |
| Modern Dynamics | A | Capabilities, assumed | E1, E3 | | Check |
| Super Factory Manager | A E | Capabilities, assumed | E1, E3 | Its cable must touch the plate | Check |
| Logistics Networks | A E | Capabilities, assumed | E1, E3 | | Check |
| Nodeworks | E | Item, fluid and energy capabilities. It puts in with one call for the whole handler, which ours has | E1, E3, `.worktrees/26.1.2/NF/AccessHandler.java` | It puts items in at the target first and takes them from us after. If less comes out than we offered, items are doubled. Try it with both ends on one busy network of ours | Works |
| Transfer Labels | A | Capabilities, assumed | E1, E3 | | Check |
| Little Big Redstone | A E | Redstone, assumed | Redstone card, `C/automation/CardRun.java:642` | | Check |
| Immersive Engineering wires | A | Energy capability, assumed | E1 | | Check |
| Powah cables | A E | Energy capability, assumed | E1 | | Check |
| Entangled, Tesseract | A E | They pass on another block's capabilities, assumed | E2 | Lookup must refresh when the far block changes. Tesseract is in E only | Check |

### 2. Storage

| Mod | Pack | How it meets us | Today | Missing | Mark |
|---|---|---|---|---|---|
| Applied Energistics 2: storage bus on our Access plate | A E | Item and fluid capabilities | E3, E4 | On 1.21.1 the AE2 terminal shows 64 of a thing when we hold 10,000. 512 kinds at most on every line | Work |
| Applied Energistics 2: our card on an ME interface | A E | The interface gives its own nine slots. The whole network is only on AE2's `ME_STORAGE` | E2 | A reader for `ME_STORAGE` | Work |
| Refined Storage 2: external storage on our Access plate | A E | Item and fluid capabilities | E3, E4 | As for AE2 | Work |
| Refined Storage 2: our card on its interface | A E | Its slots only | E2 | A reader for its network | Work |
| AE2 pattern provider into our machine plate | A E | Item and fluid capabilities | E7 | The 64-item tray may slow large patterns | Check |
| Both networks joined to each other in a ring | A E | AE2 stops a call that comes back to it | E17 covers one plate only | Try for loops and wrong counts, above all with Refined Storage | Check |
| AE2 and Refined Storage addons | A E | Through the two mods above | As above | FE, chemical, source, soul and matter cells hold things we cannot | Check |
| Functional Storage | A E | Item and fluid capabilities, slots far above a stack | E2, E5 | | Check |
| Sophisticated Storage | A E | Item capability, slots above a stack | E2, E5 | | Check |
| Sophisticated Backpacks | A E | Item capability when placed | E2, E5 | | Check |
| Dank Storage | E | Item capability on its dock, assumed | E2, E5 | | Check |
| EnderStorage, DimStorage | A E | Capabilities, assumed | E2 | Two plates on two linked chests count the same items twice. EnderStorage is in A only | Check |
| RFTools Storage, Pocket Storage | A | Capabilities, assumed | E2 | | Check |
| Trash Cans | A E | Capabilities, assumed | E2 | An export card without a filter empties the network into it. Say so in the guide | Check |

### 3. Facades, covers and hidden cables

| Mod | Pack | How it meets us | Today | Missing | Mark |
|---|---|---|---|---|---|
| Cable Facades, on our cables | E | A config list and the tag `cable_facades:supports_facade`. FTB Evolution 2 allows every block | Nothing of ours names it | The tag for other packs. Check the drawing, the shape, and breaking a piece under a facade | Check |
| Pipe Connector, laying our cables | E | The tag `pipe_connector:placeable_items` for items that place a block | Our cable joins two ends and is no such item | Nothing. Our own cable already goes from click to click. Do not add the tag | Check |
| Pipe Connector, digging through our blocks | E | The tag `pipe_connector:unbreakable_blocks` | Not used | Add all our blocks to the tag | Work |
| Mekanism Covers | A | For Mekanism's own pipes | No contact | Nothing | Works |
| AE2 facades | A E | On AE2 cables only | No contact | Our blocks as a facade: most have a block entity, so AE2 may refuse them | Check |
| Ender IO conduit facades | A E | On its conduits only | No contact | Nothing | Works |
| Ender IO painted blocks in our cover | A E | They have a block entity | E12 refuses them | Copy of the block's data in the cover | Work |
| FramedBlocks in our cover | A E | They have a block entity | E12 refuses them | As above | Work |
| Create Copycats+ in our cover | A | They have a block entity | E12 refuses them | As above | Work |
| Domum Ornamentum in our cover | A | They have a block entity, assumed | E12 refuses them | As above | Work |
| Grass, leaves and other tinted blocks in our cover | A E | The game asks our block for the colour | E14 | A colour handler that asks the covered block. Expect grey leaves until then | Work |
| Chisel, Rechiseled, Connected Glass, CTM, Fusion | A E | Textures that join, through `getAppearance` or the block next door | E13, E14 | Report the covered block in `getAppearance`, so joins do not break at a cable. Rechiseled is in A only | Work |
| Chipped | A | Plain full blocks | E12, E13 | | Check |

### 4. Machines

| Mod | Pack | How it meets us | Today | Missing | Mark |
|---|---|---|---|---|---|
| Mekanism: items, fluids, FE | A | Capabilities, by side | E2, E6 | Sides must be set in the machine and on the card | Check |
| Mekanism: chemicals | A | Its own `chemical_handler` capability | E8 | Storage, cards, terminal, filters and recipes for chemicals | Work |
| Create | A | Item and fluid capabilities on basins, depots and belts | E2, E6 | Speed is not ours to give | Check |
| Industrial Foregoing | A E | Capabilities, by side | E2, E6 | | Check |
| Modern Industrialization and addons | A | Capabilities for items and fluids. Its own energy | E2, E6 | Its EU is not FE. Converters are its job | Check |
| Ars Nouveau: items | A | Item capability | E2, E6 | | Check |
| Ars Nouveau: source | A | Its own source interface | E8 | As for chemicals. Use its own relays | Work |
| Powah, Oritech | A E | Capabilities | E2, E6 | Powah's energizing orb takes one recipe at a time: use blocking | Check |
| PneumaticCraft | A | Capabilities, and its own pressure and heat | E2, E6 | Pressure stays with its tubes | Check |
| Immersive Engineering | A | Capabilities at certain blocks of a multiblock | E2, E6 | The plate must sit on the right block | Check |
| Actually Additions, Just Dire Things, Mystical Agriculture | A E | Capabilities | E2, E6 | Actually Additions is in A only | Check |
| Draconic Evolution | A | Capabilities. Its own long energy as well | E1, E6 | Moves above 2.1 billion FE are cut to that | Check |
| Occultism, Theurgy, Neo Vitae, EvilCraft | A E | Items by capability. Blood, spirits and sulphur are their own | E2, E8 | Theurgy is in A only | Check |
| Replication | E | Its own matter network | E8 | Items work. Matter stays with its pipes | Check |
| Productive Bees, Iron Furnaces, reactors | A E | Capabilities | E2, E6 | | Check |

### 5. Recipe viewers and tooltips

| Mod | Pack | How it meets us | Today | Missing | Mark |
|---|---|---|---|---|---|
| JEI | A E | Its plugin API | `1.21.1:NF/compat/SiliconicsJei.java:51-53`. Pack versions equal ours: 19.76.1.484 and 29.54.0.123 | Chemicals are left out of a pattern without a word, `1.21.1:NF/compat/Transfer.java:80-92` | Check |
| Jade | A E | Its plugin API | `NF/compat/SiliconicsJade.java`. A has 15.11.0, E has 26.1.12. Both are in our range | | Check |

### 6. Scripts, claims, movers and drawing

| Mod | Pack | How it meets us | Today | Missing | Mark |
|---|---|---|---|---|---|
| KubeJS | A E | Its plugin list | `1.21.1:NF/compat/SiliconicsKubeJS.java`, and the same on 26.1.2 | We build against 382, A ships 381 | Check |
| Almost Unified | A | It rewrites recipes by tag. ATM10 lists `c:silicon` and `c:wires` | Our items carry both tags, `tools/data/features/compat.py:5-7` | Our silicon recipe will give another mod's silicon there. Check that each of our recipes still works | Check |
| Other mods' silicon and copper wire | A E | The tags `c:silicon` and `c:wires/copper` | Only `wafer.json` asks for the tag. The other recipes name our own items | Ask for the tag. FTB Evolution 2 has no Almost Unified to hide this | Work |
| FTB Chunks: world cards | A E | Place, break and click events. It accepts a fake player by the owner's id | E10 | Tested against our own events, not against FTB Chunks | Check |
| FTB Chunks: laying cables | A E | Place event | E11 | Send the event for each block, or ask first. Today only the clicked ends are protected | Work |
| FTB Teams | A E | Its own API | None. Our rights are per player | Optional: let a team share rights | Check |
| FTB Quests | A E | Items and advancements | Standard | | Check |
| FTB Ultimine | A E | Breaks each block as the player | `C/block/MachineBlock.java:108-116` checks the right to break | Try it on a row of our machines and cables | Check |
| Curios | A E | Its slot API and tag | `NF/compat/CuriosWorn.java`. Pack versions are in our range | | Check |
| CC: Tweaked | A | Its peripheral API | `1.21.1:NF/compat/SiliconicsComputerCraft.java:5`, `:9`. Those two classes are not in 1.113.1 or 1.121.0 | A path without them, and a lower version in `neoforge.mods.toml` | Work |
| CC: Tweaked | E | The same | Pack and jar both have 1.120.0. The two classes are not used on that line | | Check |
| Advanced Peripherals | A | Its own readers for known mods | No contact | Nothing | Check |
| Mekanism cardboard box | A | Moves a block with its data. Honours `c:relocation_not_supported` | E15 | Try a full NAS, a rack and a cable | Check |
| Create contraptions | A | Moves blocks with their data. Honours the same tag | E15 | Racks are two blocks tall: try one | Check |
| RFTools Builder | A E | Moves blocks with their data, by its own setting | E15 | As above | Check |
| Building Gadgets 2 | A E | Moves blocks, by its own list | E15 | Copying must not copy drives | Check |
| Carry On | E | Picks up a block with its data. FTB Evolution 2 allows only a short list, without ours | E15 | Nothing for this pack | Works |
| Chunk loading: FTB Chunks | A E | Keeps chunks running | Our devices run while loaded | | Check |
| Time in a Bottle, Accelerated Decay | A E | Runs a block's own tick faster | Networks tick on their own, so cards gain nothing | Generators may gain | Check |
| Wrenches of other mods | A E | The tag `c:tools/wrench` | No use of the tag in our code | Optional: let them take off a part | Check |
| Fast Workbench, Fast Suite | A E | Change the crafting table and recipe search | Our terminals have their own menu | Fast Suite is in A only | Check |
| Sodium, Iris, Entity Culling, ImmediatelyFast | A E | Replace drawing | Our blocks are normal models, E13 | Look at covers, cables, displays and the fabricator with shaders on. Entity Culling is in E only | Check |

## What exists for which Minecraft version

From the NeoForge files on Modrinth, 24 December 2026. A tick means a file is listed. Mods found on CurseForge only are named below the table.

| Mod | 1.21.1 | 26.1.2 | 26.2 | 26.3 | 26.4.1 |
|---|---|---|---|---|---|
| AE2, Sophisticated Storage and Backpacks | yes | yes | yes | yes | yes |
| Pipez, Integrated Dynamics and Tunnels | yes | yes | yes | yes | yes |
| JEI, Jade, Sodium, Iris, Rechiseled, Fusion, Entangled, Tesseract | yes | yes | yes | yes | yes |
| Curios, Carry On, Occultism | yes | yes | yes | yes | only "26.4" listed |
| XNet, RFTools Builder, Powah, CC: Tweaked | yes | yes | yes | yes | no |
| Modern Dynamics | yes | yes | yes | yes | no |
| DimStorage | yes | yes | no | yes | no |
| Modular Routers | yes | yes | yes | no | no |
| Refined Storage, Functional Storage, Ender IO, FramedBlocks | yes | yes | no | no | no |
| Cable Facades, Pipe Connector, Super Factory Manager, KubeJS | yes | yes | no | no | no |
| Industrial Foregoing, Oritech, Replication, ExtendedAE, AdvancedAE, Transfer Labels | yes | yes | no | no | no |
| Nodeworks | no | yes | no | no | no |
| Mekanism, Create, Copycats+, Mekanism Covers, Almost Unified, Chipped | yes | no | no | no | no |
| Modern Industrialization, Ars Nouveau, PneumaticCraft, Immersive Engineering, Draconic Evolution, Actually Additions, Advanced Peripherals | yes | no | no | no | no |

Seen in both packs, so they exist for 1.21.1 and 26.1.2, newer versions not checked: LaserIO, Logistics Networks, FTB Chunks, Teams, Quests and Ultimine, Building Gadgets 2, Trash Cans, Just Dire Things. Seen in ATM10 only: Flux Networks, EnderStorage, MEGA Cells, Pocket Storage. Seen in FTB Evolution 2 only: Dank Storage.

So:

- **26.4.1**: AE2, Pipez, Integrated Tunnels and Sophisticated Storage can be tried now.
- **26.1.2**: the best line for facades, Refined Storage and Ender IO.
- **1.21.1**: the only line for Mekanism, Create and the other large machine mods.
- All lines have filters, the power bank, the cable wall and Comms.

## The work, in order

| # | What | Size | Line | Test |
|---|---|---|---|---|
| 1 | **Done.** Load with older CC: Tweaked. Lower the range to 1.113.1, and keep the two newer classes behind a check. Look at the Jade range too | Small | 1.21.1 | Start with 1.113.1 and with 1.122.0. Run `ComputerCraftTests` with both |
| 2 | Start both packs with the jar, make a world, place one of each block | Small | 1.21.1, 26.1.2 | No error in the log that names `siliconics` |
| 3 | **Done.** Ask claim mods for each block a cable goes through | Small | All | Game test `cableStopsAtClaims`: a listener refuses one block in the middle, and nothing is laid |
| 4 | **Done.** Recipes ask for `c:silicon` and `c:wires/copper` | Small | All | Craft a port plate from another mod's copper wire |
| 5 | **Done.** Our blocks in `pipe_connector:unbreakable_blocks`, our cable in `cable_facades:supports_facade` | Small | All, tried on 26.1.2 | The pipe goes round a server. The facade sits on the cable |
| 6 | **Done.** Show true amounts to AE2 and Refined Storage on 1.21.1, and more than 512 kinds | Medium | 1.21.1 first | 10,000 cobblestone shows as 10,000 in the AE2 terminal |
| 7 | **Done**, joined textures not tried with another mod. Colours and joined textures on covered cables | Small | All | Covered oak leaves are green. Chiselled walls join across a cable |
| 8 | **Done.** Read a whole AE2 network with a storage card on an ME interface. The interface must have nothing set in its slots. Nodeworks does this in `Ae2Storage.kt`: a useful example | Medium | 26.4.1, then 26.1.2 and 1.21.1 | Our terminal lists what AE2 holds. A ring of both settles and counts stay right |
| 9 | **Done.** The same for Refined Storage 2 | Medium | 26.1.2, then 1.21.1 | As above |
| 10 | Tests for movers: cardboard box, Create, RFTools Builder, Building Gadgets | Medium | 1.21.1 | Same items before and after, and no second copy of a drive |
| 11 | Say when a recipe has parts we cannot store | Small | All | A Mekanism chemical recipe gives a message in the pattern terminal |
| 12 | **Done.** Framed, copycat and painted blocks in the cover | Large | 26.1.2, 1.21.1 | A framed cube keeps its look after a reload |
| 13 | **Done**, in tanks and not on drives. Chemicals: storage, card, terminal, filter, recipes | Large | 1.21.1 only | An ore line with chemicals runs from one order |
| 14 | Other mods' wrenches, and shared rights for an FTB team | Small, medium | All | A Mekanism configurator takes off a plate with its settings |

For 6, the one-stack limit in E4 is there on purpose, for mods that expect it. An AE2 reader of its own is safer than showing big stacks to everybody.

## Try in the game

Use a copy of each pack and a new world.

**ATM10**

1. Add the 1.21.1 jar and start. Look at JEI for our items.
2. Smelt silicon. Note which mod's silicon comes out. Make a port plate, a terminal and a motherboard.
3. Put a plate with an item card in Access mode on a network. Join a Pipez item pipe set to extract, with a chest at the other end. Items arrive, and the terminal goes down by the same number.
4. Put an AE2 storage bus on that plate. Compare the numbers in both terminals.
5. Put a plate with a machine card on a Mekanism enrichment chamber. Set its sides. Order 64 of something.
6. Put a store card on a Functional Storage controller with more than 10,000 of one item. Compare the count.
7. Pick up a NAS with drives in a Mekanism cardboard box. Put it down elsewhere. Count the items.

**FTB Evolution 2, 26.1.2 jar**

1. Add the jar and start.
2. Lay a cable of ours. Put a facade from Cable Facades on it. Break the facade, then the cable, then a plate under a facade.
3. Hide a cable with our own cover: planks, then leaves, then a framed block.
4. Run Pipe Connector through a wall with one of our machines behind it.
5. Join an Ender IO conduit and an XNet connector to an Access plate. Then let Nodeworks move items from one Access plate to another on the same network, for a minute. The total must not change.
6. Put a Refined Storage external storage on an Access plate, and our store card on its interface. Wait one minute. The counts must not climb.
7. Claim two chunks as one team. As another player, lay a cable across them from outside.
8. Turn on a shader. Look at cables, covers and a running fabricator.

**26.4.1, now**

1. AE2 storage bus on an Access plate: numbers, put in, take out.
2. AE2 pattern provider into a plate with a machine card.
3. Pipez and Integrated Tunnels on Access, both ways, with a filter.

## Our own documents against the code

- `docs/STAPLE.md` item 5 says there is no `api` package. There is one, `C/api/`, on every line.
- `docs/STAPLE.md` item 16 lists Access as open. It is built, E3.
- `docs/STAPLE.md` item 2 says one bad block stops the server. Cards are now guarded, E9.
- `docs/BUILD_PLAN.md:330`, the run in a pack with AE2, JEI and Jade, is still open.

## Read in other mods' source

- **NeoForge loader**, branch `1.21.1`, `ModSorter.java`: an optional mod that is present in the wrong version counts as an error, not a warning.
- **CC: Tweaked**: `ForgePeripheralTargets` and `PeripheralTargets` are missing at tags 1.113.1 and 1.121.0 and present at 1.122.0.
- **AE2** `1.21.1`: `ExternalStorageFacade`, `NetworkStorage`, `InitCapabilityProviders`.
- **Refined Storage** `support/2.x`: `ItemHandlerExternalStorageProvider`.
- **FTB Chunks** `1.21.1/main`: `ClaimedChunkManagerImpl`, `ChunkTeamDataImpl`.
- **Mekanism**, **Create**, **Ender IO**, **Pipez**, **XNet**, **Flux Networks**: capability lookups. Mekanism's cardboard box and Create's movement rules.
- **Nodeworks** `main`, 0.11.3, the version in the pack: `NeoForgeStorageService.kt`, `Ae2Storage.kt`.
- **Pipe Connector** `main` and **Almost Unified** `1.21.1`: tags and recipe rules.

Most of these are the 1.21.1 branches. That their 26.1.2 builds behave the same is assumed.

## Not found out

- Neither pack was tried. "Works" in the tables rests on source on both sides.
- Cable Facades links no source. Its page and the pack's settings were read.
- What is inside the jars, such as the exact version text of KubeJS that our range is compared with.
- Whether AE2, Sophisticated Storage and the others with a 26.4.1 file are stable there.
- What `camol` and `universalgrid` do in these packs.
- How Logistics Networks looks up blocks.

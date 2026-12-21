# Gallery pictures for the CurseForge page

Ten pictures, each 1920 x 1080. They are in-game screenshots, cropped and captioned by `compose.html`. Nothing in them is drawn by hand except the captions, the name labels and the logo.

## The look

- **One set.** Every world picture is taken on a wide floor of smooth stone under the noon sky, with the HUD off. The camera stands far away with a field of view of 30 degrees and looks down by 24 to 33 degrees, so only the floor is behind the machines: no walls, no sky, no signs. The dark machines and their coloured cables stand out against the light stone.
- **One caption band.** A 150 px band in the mod's darkest steel (`#16181c`) carries one plain sentence, one line of detail and the logo. The title picture carries its band at the top, 290 px tall, with the logo at 5 times and the one sentence beside it.
- **The logo is the pixel original.** `textures/gui/logo.png` (170 x 50) is shown at 2 times and 5 times with hard pixels. It is never redrawn or smoothed.
- **Screens are shown at their own size**, cut out of the screenshot at the window's edge, beside a picture of the block they belong to.
- **Labels** are the blocks' own names from the language file, with the logo's ink outline. Only the rack has leader lines.
- **Type.** Bahnschrift, which ships with Windows. Render on Windows, or the fallback (Segoe UI, Arial) is used.

## The pictures

| # | Purpose | What is in it | Caption | Raw pictures | Script |
|---|---|---|---|---|---|
| 1 | Title. Leads the gallery. | The example base from above: generators, server tower, switch, NAS, tape library, router, the screens and the small switch, on their cables. Logo and sentence in a band above. | Build computers from parts and wire them into the network that runs your base. | `ex_base` | `promo_example.txt` |
| 2 | Show the blocks. | Two rows of six machines, seen from the front, each with its name. The tower is cabled to the terminal so its screen is lit. | Twelve of the machines you build, from the first generator to the cryostat. / Each one is a block you place, power and cable. | `blocks_row_a`, `blocks_row_b` | `promo_blocks.txt` |
| 3 | Cables are the mod's signature. | A small network whole: computer, switch, NAS, chest and three screens, each run in its own colour. | Each cable joins two ports. Dye the runs to tell them apart. / Up to nine cables share one block. Cat5e, Cat6a and fibre each have their own speed and reach. | `net_whole` | `promo_network.txt` |
| 4 | Computers are assembled. | Left: generator, tower case and terminal on two cables. Right: the tower's board screen with parts fitted. | A computer is a case you fill with parts. / Board, processor, memory, drives, power supply and cooling each have a slot. | `first_set`, `scr_computer` | `promo_blocks.txt` |
| 5 | Storage in use. | Left: three screens on their cables. Right: the crafting terminal with a stocked grid. | Everything on the network, in one grid. / Search by name, mod or tag. The crafting terminal adds a 3 x 3 grid fed from storage. | `net_screens`, `scr_terminal` | `promo_network.txt`, `promo_example.txt` |
| 6 | RAID. | Left: an 8-bay NAS with drives. Right: its Bays and Array screens. | Items live on drives, and drives sit in RAID arrays. / This 8-bay NAS runs RAID 6 with a hot spare, so two drives can fail at once. | `nas_close`, `scr_nas_bays`, `scr_nas_array` | `promo_blocks.txt`, `promo_example.txt` |
| 7 | Automation, annotated. | The automation station: switch, fabricator, import chest, furnace, stock chest and store barrel, each named. | Port plates and cards move items for you. / One switch here feeds a fabricator, runs a furnace, keeps a chest stocked and adds a barrel to storage. | `ex_auto` | `promo_example.txt` |
| 8 | The rack, annotated. | The server rack from the front, each unit named, and from the back with its cables. | A server rack holds a whole base in two blocks. / Servers, NAS units, switches, a router, patch panel, power strip and battery slide into one frame. | `rack_front`, `rack_back` | `promo_rack.txt` |
| 9 | The end game. | Left: the clean room with its generators and cables. Right: a cryostat from close by. | Quantum hardware runs inside a sealed clean room. / The cryostat keeps the quantum processor cold. Lose the seal, power or cooling and the work stops. | `ex_clean`, `cryostat_close` | `promo_example.txt`, `promo_blocks.txt` |
| 10 | The guide. | A demonstration from the guidebook, part of the way through. | The guidebook shows each machine in a moving demonstration. / Every demonstration has a page behind it, with the recipes and the detail. | `guide_scene_tower_case` (`_server_rack`, `_switch_8` to choose from) | `promo_blocks.txt` |

Left out on purpose: the network map (the screen is nearly empty on a small network), the radio relay (the two dishes are too far apart to show in one clean picture) and worlds on disks (needs more than one caption to explain). Each could be an eleventh picture later.

## Making them

1. Run the four scripts with the picture tool: `tools/shots/promo_blocks.txt`, `promo_network.txt`, `promo_rack.txt`, `promo_example.txt`. Window 1920 x 1080, default resource pack, GUI scale as in the earlier runs (the screen crops assume it). Each script makes its own new world.
2. Copy the screenshots named above into `docs/store/source/shots/`, over the old ones.
3. Serve the project root and open `tools/promo/compose.html?shot=1` to `?shot=10` in a headless browser with a 1920 x 1080 viewport. Save each as a PNG. The logo is read from `textures/gui/logo.png` at the project root.

## What is still a guess

The second pass proved the set and the field of view: `fov 30` gives the planned framing. The third pass changed these, and they have not been seen in the game:

- `net_whole`, `net_screens`, `nas_close` and `ex_clean` have new cameras, and their crops are worked out on paper;
- `promo_example.txt` now clears the neighbours of each station before its picture (the wall screens before `ex_auto`, the first computer and the automation, but not its switch, before `ex_base`, the rack station and the relay before `ex_clean`). Removing one block of a cable cuts the whole cable, so no ends should be left; check the three pictures for loose ends and dropped items;
- the lit terminal in `blocks_row_a` depends on the cable from the tower beside it.

The close view of the cables on a switch was given up: from every angle a screen or another block was cut by the edge of the picture.

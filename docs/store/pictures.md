# Pictures for the CurseForge page

Every picture in `design/own` is drawn by a script (`tools/render.py` for scenes and parts). **They are renders, not in-game screenshots**, and each caption says so. Replace them with screenshots once the game shows the same things.

## Before using any render

- **Vanilla textures.** `showcase.png`, `bundle.png` and `plate.png` show vanilla blocks, drawn with the textures in `design/tex`. Those textures are marked for mockups only. The files in `design/tex` are never uploaded on their own, but these three scenes contain them. If you do not want that on the store page, use only the `part_*.png` renders until you have screenshots.
- **Desk and monitors.** `showcase.png` also shows a wooden desk with two monitors. The design page calls it a computer desk, but no desk or monitor block is in the item tables or the build plan. Hold this picture until you know players can build it.
- **Transparent backgrounds.** The renders have none of their own. Check them on a dark page, where the black cable and dark frames may be hard to see.
- **AI disclosure.** The textures were drawn by script from AI concept sheets (`tools/items.py`, `tools/blocks.py`). CurseForge asks for a visible disclaimer on AI-generated or AI-edited showcase images that may misrepresent the mod. These renders show the mod's own models, so one is probably not needed, but that is your decision.

## Existing pictures

| File | Where | Caption |
|---|---|---|
| `design/own/bundle.png` | Description, under "Networking" | Render: five cables share a block as they leave an 8-port switch. One feeds a chest through a port plate. Chest is vanilla. |
| `design/own/plate.png` | Description, under "Port plates and cards" | Render: one cable serves a chest and a furnace from the same block, with a port plate on each. Chest and furnace are vanilla. |
| `design/own/showcase.png` | Description, under "What it is", and gallery lead, after the desk check above | Render: a machine room. Separate cables leave the server rack, each for its own device. Furnaces, chests, barrel, lamp and stone floor are vanilla. |
| `design/own/part_tower_case.png` | Gallery | Render: tower case |
| `design/own/part_rack.png` | Gallery | Render: server rack |
| `design/own/part_switch_24.png` | Gallery | Render: 24-port switch |
| `design/own/part_cryostat.png` | Gallery, or under "Quantum end game" | Render: cryostat |
| `design/own/part_dish.png` | Gallery, or beside the radio relay text | Render: dish antenna |
| `design/own/part_entangled_link.png` | Gallery | Render: entangled link |

The part renders are small (about 90 to 250 pixels). Do not enlarge them in the page editor, as they will blur.

Not used: the 16 x 16 icons in `design/own/item` are too small to show as they are. One of them, `motherboard.png`, is the logo, scaled 24 times with nearest neighbour on a plain bevelled panel.

To put a picture in the description, upload it on the project's Images tab first, then insert it in the description editor.

## Screenshots to take

Use a release build, the default resource pack, no shaders and 1920 x 1080. Hide the HUD with F1 for world shots. Keep other mods out of frame except where the shot is about them. Captions below are drafts: change them if the game differs.

Take these first, as they carry the page.

| Shot | What to show | Caption |
|---|---|---|
| Machine room | Daylight or well lit. Rack, switch, cable bundle, several plates on chests and machines. This replaces `showcase.png` and leads the gallery. | A base network: every cable runs to its own device. |
| Terminal | Open terminal with a well-filled grid and the four lights visible. | Stored items, searchable from one screen. |
| First network | Generator, tower case, one cable and a terminal, nothing else. | What you need to start storing items. |
| Case assembly | Motherboard screen with parts fitted and a tooltip on a drive. | Each computer is built part by part. |
| Cable bundle | Close view of five or more dyed cables, with a corner. | Up to nine cables in one block. |
| Port plate | Plate screen with an export card and an import card on a furnace. | One card sends ore in, another takes ingots out. |
| NAS manager | RAID 6 with one failed bay and one rebuilding. | A drive has failed and the array is still running. |
| Craft plan | Plan screen for 64 pistons. | The plan lists what is available and what will be crafted. |
| Job monitor | Several jobs, one of them slowed. | A slow job names the part that is short. |

Then these.

| Shot | What to show | Caption |
|---|---|---|
| Network map | Map with one saturated link and its tooltip. | The map marks the link that is holding you back. |
| Server racks | A row of racks with patch panels and fibre. | Racks for a larger base. |
| Radio relay | Two dishes some distance apart, one shot in rain. | Linking bases without cable. Rain slows the link. |
| Entangled link | The link in use far from its bound block. | A machine elsewhere, used as if it were here. |
| Clean room | Interior with cryostat and controller, seen through the door or glass. | Quantum parts are made and run in a clean room. |
| Ruin | An abandoned server room as found in the world. | Old server rooms hold parts worth repairing. |
| Guidebook | A page with a moving demonstration. | The guide shows how each system works. |
| JEI | Recipe transfer into the crafting terminal. | Optional: recipe transfer with JEI. |
| Jade | Tooltip on a switch or NAS. | Optional: block information with Jade. |

A short animated clip of cable being laid between two ports, and of an array rebuilding, would explain both better than a still.

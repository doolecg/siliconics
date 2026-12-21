# Siliconics as a staple: where it stands and what to change

Reviewed on 20 December 2026 from the code, the guide pages, `docs/BUILD_PLAN.md` and `.superpowers/progress.md`. Nothing was built or run for this review. Where a claim was not checked in the code it says "likely" or "unsure".

## Verdict

The rules are in better shape than most mods at release. Moves are tested for loss and doubling (`RandomMovesTest`, `totalsNeverChange`, `killedServerKeepsTotals`), overload slows work and never refuses it, an idle network costs almost nothing, and the benchmark figures are recorded. Depth is real: RAM per item type, link speed, RAID, VLANs and the quantum tier give choices at every stage, much as channels, crafting CPUs and P2P do in Applied Energistics 2.

What it lacks is the part players never see until it fails. A staple earns its place by what happens on a bad day: a mod update, a removed mod, a broken save file, one faulty block on a busy server. Siliconics has no answer yet for any of those. Saved data has no version and no fallback, one exception in one device stops the server, the tick limit is per network with no limit for the mod as a whole, and there is nothing an addon or another mod can call. The rename on 20 December already threw away every older world (`.superpowers/progress.md:187`), and the World Port change did the same for placed ports (`progress.md:147`). That habit has to end before release.

The gap is about five pieces of work, marked **[TOP 5]** below. None of them adds a feature.

## How it compares

- **Trust.** AE2 keeps cell contents in the drive's own chunk, so a crash leaves chest and cell in step. Siliconics keeps contents in world data and writes it every ten seconds (`common/.../network/Storage.java:80`, `:151`), which is close but not equal. AE2 and Refined Storage have both shipped data migrations for years; Siliconics has none.
- **Depth.** Comparable to AE2, and wider than Refined Storage. Hardware that slows and never blocks is kinder than channels. Drive wear and heat are the only upkeep with no AE2 equal.
- **Pack use.** Mekanism and Create are staples partly because pack makers can change everything and addons can build on them. Siliconics has good config and data files but no API and no documents for pack makers.
- **Clarity.** The Warning Monitor, job reasons and the practice world are ahead of AE2. Integrated Dynamics is the warning here: clever and deep, but dropped by players who cannot tell why a thing stands still. The card level is where Siliconics still has that risk.

## Ranked changes

### 1. Saved data that cannot be lost by a bad load **[TOP 5]**
- **Now:** all six saved data types are created with no data fixer and no version field (`network/Storage.java:43`, `:78`; `network/Networks.java:63`; `far/FarData.java:51`; `nas/Backups.java:28`; `pocket/PocketData.java:24`; `security/SecurityData.java:60`). Names of enums are read with `Enum.valueOf` and ids with `Long.parseLong`, which throw on an unknown value (`network/GraphCodecs.java:24`, `:27`). Fields such as `level`, `wear`, `role` and `next_device` are required (`Storage.java:48`, `:66`; `GraphCodecs.java:45`).
- **Risk:** renaming one RAID level, cable type or right in a later version makes the whole file unreadable. What the game does then was not tested here; likely it logs an error and starts with an empty file, which the next save writes over the old one. That is every drive on the server gone, silently.
- **Change:** add a `version` number to each file. Read unknown enum names to a safe default and log them. If a file fails to read, keep it as `<name>.broken`, stop the mod's networks, and tell operators in chat and the log. Never write an empty file over one that failed to load. Add a test that loads a file with an unknown name and a missing field.
- **Files:** `network/GraphCodecs.java`, `network/Storage.java`, `network/Networks.java`, the four other saved data classes, `core/.../storage/VaultSave.java`, `test/HardeningTests.java`.
- **Size:** medium.

### 2. One fault must not stop the server **[TOP 5]**
- **Now:** every network is ticked in a plain loop with no guard (`network/Networks.java:570-574`), and each device's work is called directly (`network/Network.java:331`). Only the world card's block use is caught (`automation/CardRun.java:634`).
- **Risk:** an exception from another mod's inventory, or from our own code, crashes the server. Because the device runs again after restart, the world can become unloadable. This is the bug report that makes pack makers drop a mod.
- **Change:** catch per network. On an exception, log it once with the device and position, switch that network off, and show a fault on the Warning Monitor and in Jade ("Stopped after an error, see the log"). An operator command restarts it.
- **Files:** `network/Networks.java`, `network/Network.java`, `terminal/Warnings.java`, `network/Profile.java`, `tools/data` for the text.
- **Size:** small to medium.

### 3. A tick limit for the whole mod, and a profile command that finds the cause **[TOP 5]**
- **Now:** `network.tickBudgetMs` is 2 ms for each network (`Networks.java:42`, `:569-573`). There is no limit across networks, so many busy bases on one server add up without bound. `/siliconics profile` shows the ten dearest networks by the position of their first device, without the dimension, and nothing inside a network (`network/Profile.java:16`, `:33`).
- **Change:** add `network.totalBudgetMs`, shared out by need, with work beyond it waiting a tick as it does now. Extend the command: dimension and a click to teleport, owner name, `profile <network>` listing the dearest devices and cards, and how often a network hit its limit. Count time per device kind in `Network.tick`.
- **Why:** on All the Mods or GregTech servers the admin's first question is "which base is it". A mod that answers in one command stays in the pack.
- **Files:** `network/Networks.java`, `network/Network.java`, `network/Profile.java`, guide page `server_settings.md`.
- **Size:** medium.

### 4. An update promise, kept by tests **[TOP 5]**
- **Now:** blocks and whole features have been removed with their placed copies (`progress.md:147`, `:187`). No test loads a world made by an older build.
- **Change:** from 1.0, no registry name, saved field or config path is removed without an alias or a migration. Keep a small saved world from each released version in the test folder and load it in a game test: items counted before must be there after. Use the loader's registry aliases for renames. Write the promise in the store description.
- **Files:** `Reg.java`, `neoforge/.../SiliconicsNeoForge.java`, new fixture worlds and a test in `test/HardeningTests.java`, `docs/store/description.md`.
- **Size:** medium, then a small cost on every release.

### 5. A public API, small and frozen **[TOP 5]**
- **Now:** there is no `api` package. `Hooks` (`Hooks.java:16`) and `NetDevice` are public but internal. Other mods can only push items into the mod through a block face that takes and never gives (`platform/Faces.java:17`). KubeJS and CC: Tweaked have no build for 26.4.1 (`progress.md:182`), so nothing is lost today, but the ports to 1.21.1 will need hooks on day one.
- **Change:** a package `dev.siliconics.api` with: read and move access to a network's storage from a position, with rights checked; registration of a card kind and of a device; events for job started, job finished, drive failed and network stopped. Mark everything else internal. Build the KubeJS and CC: Tweaked bindings on top of it when those mods exist for the version.
- **Why:** AE2 and Mekanism are staples because addons multiply them. Without an API, addons reach into internals and break on each update, and the blame lands here.
- **Files:** new `common/.../api/`, `network/Network.java`, `automation/CardKind`, `Hooks.java`.
- **Size:** large.

### 6. Stored stacks must survive a Minecraft update
- **Now:** a stored item is its id and the text of its extra data (`core/.../ResKey.java:18`, `Keys.java:63-65`). Neither passes through the game's data fixers. If an update renames an item or a component, `Keys.stack` returns an empty stack (`Keys.java:99-106`) and the terminal does nothing when the row is clicked (`terminal/TerminalMenu.java:406-407`). The items stay on the drive, unreachable.
- **Change:** save the game's data version with each volume, and on load run stored keys through the item stack fixer when the version is older. Sure of the gap; the fix needs a check of what 26.4.1 offers.
- **Files:** `network/Storage.java`, `Keys.java`, `network/GraphCodecs.java`.
- **Size:** medium to large.

### 7. Items of a removed mod: shown, kept, never dropped as nothing
- **Now:** such items stay on drives, which is right. But a plate's tray turns them into empty stacks when it drops (`automation/PortPlate.java:254-255`; the same in `pocket/WorldSocket.java:403-404`), so they vanish. In the terminal they cannot be taken and there is no word why.
- **Change:** keep unknown keys in the tray's saved data and skip them when dropping. Show them in the terminal as "Unknown item" with the id and a tooltip saying which mod is missing.
- **Files:** `automation/PortPlate.java`, `pocket/WorldSocket.java`, `terminal/TerminalMenu.java`, `client/terminal/TerminalScreen.java`.
- **Size:** small.

### 8. A failed drive should give items out, not lock them in
- **Now:** drive failure is on by default (`core/.../storage/StorageSettings.java:16`), the smallest hard drive lasts about 100 hours switched on (guide `storage.md`), and a failed drive is offline for both directions (`core/.../storage/Drive.java:83-85`).
- **Risk:** a base left running for weeks comes back with its first drives failed and its automation stopped. The Warning Monitor reports it, but the player was not there. AE2 has no such event, so this is the first thing a new player will hold against the mod.
- **Change:** in RECOVERABLE mode let a failed loose drive be read and emptied but not filled. Keep "offline" for arrays past their limit and for PERMANENT mode. Tell the owner at next login what failed while they were away.
- **Files:** `core/.../storage/Drive.java`, `core/.../storage/Vault.java`, `computer/Computer.java:228`, `nas/Nas.java:495`, guide `storage.md` and `raid.md`.
- **Size:** medium. This changes a rule; the owner decides.

### 9. Close or shrink the ten-second crash gap
- **Done.** Every move a device makes between a drive and the world is written to a journal in the same tick, with the chunk that holds its other half (`core/.../storage/Journal.java`, `network/Storage.java`). Each save of such a chunk is noted in the journal before the chunk can reach the disk. On the next start the journal is read before the first tick: a move whose chunk was never saved is taken back from the drive, and a move whose chunk was saved is made again if the drive's own file missed it. So the drives match what the chests show, whichever side was written last.
- A start writes down what it decided, so a second kill before the drives are saved gives the same answer. A frame that was cut off counts as never written. Parts of the journal go once the drives' files include them and their chunks have had 30 seconds to reach the disk. `storage.journal` turns it off.
- **Cost:** moves of one tick are added up by chunk, drive and kind and written as one frame, about ten bytes each. The file is not forced to the disk, so it covers a killed or crashed server, not a power cut.
- **Not covered:** moves by a player at a terminal, craft jobs and other moves outside a device's work are still saved every `storage.saveSeconds`, as before. An item that went from one chunk through a drive into a chunk saved later can be there twice after a kill, as with two chests and a hopper; the log says how many. A plate counts for the chunk of the block it faces, so what sits in its own tray across a chunk border may differ.
- **Tests:** `JournalTest` in core kills a model server hundreds of times, with lost writes and with the world's time going back. `killedAtAnyTickKeepsTotals` reads drive, journal and chunks as a killed server would find them, at random ticks.

### 10. Finish the pack test and add a soak test
- Run the example base and its automation with `gradlew :neoforge:runGameTestServer -Psoak` for two game minutes, or set `-Psoak=30` for a longer run. The test circulates stock through the import chest, unloads and reloads the base's chunks, and reads the graph and drives back from disk between stretches.
- The test compares item totals, counts of objects held in networks, indexes, caches and listeners, and the mod's mean tick cost against the start. Run the large synthetic benchmark separately with `-Pbenchmark`.
- The 30-game-minute run passed six unload and restart cycles. Each of the five item totals held, with 1,037 items altogether and 1,007 moves through the import chest. All measured object counts held, and mean mod tick cost went from 0.1403 to 0.0337 ms.
- The pack play-through with AE2, JEI and Jade remains open (`docs/BUILD_PLAN.md:330`).

### 11. Every card says why it moved nothing
- **Now:** the job log says nothing was found when the cable was in fact full (`progress.md:152`, still open). A network knows when a link held work back (`network/Network.java:148-153`), but the card does not pass it on.
- **Change:** each card keeps the reason for its last empty run: nothing to move, target full, link full, filter, no route, no right, no power. Show it on the plate screen, in Jade through `overlay/Overlays.java:62`, and in the job log.
- **Why:** this is the Integrated Dynamics problem. A player who can read the reason fixes it; one who cannot removes the mod.
- **Files:** `automation/CardRun.java`, `automation/PortPlate.java`, `overlay/Overlays.java`, `client/automation/PlateScreen.java`, `automation/Crontab.java`.
- **Size:** medium.

### 12. Tell the player when a plan fails
- **Now:** if planning throws, the error goes to the log only (`network/CraftRunner.java:167-168`). Unsure what the terminal then shows; likely it waits for ever.
- **Change:** complete the request with a failed plan and show "Planning failed, see the server log" in the plan screen.
- **Files:** `network/CraftRunner.java`, `terminal/TerminalMenu.java:284`.
- **Size:** small.

### 13. Documents for pack makers
- **Now:** the guide page for server owners lists 8 settings (`guide/en_gb/server_settings.md`); the code declares over 100. Parts, matter costs and pad ores are data files (`computer/Part.java:23`, `quantum/MatterCost.java:23`, `pocket/PadOre.java:19`), and there are tags `not_makeable`, `not_linkable`, `not_storable`, `dirty` and `clean_wall`, but no page explains any format. One preset exists (`docs/presets/expert/`).
- **Change:** `docs/PACKS.md` with every data format, tag, recipe type (lithography, recovery) and a worked example of a new CPU. Generate the settings table from `Config.all()` so it cannot go stale.
- **Files:** `docs/PACKS.md`, `tools/data/`, `guide/en_gb/server_settings.md`.
- **Size:** small.

### 14. Config changes without a restart
- **Now:** link speed and the simulation figures are read once, when the world's networks are first asked for (`network/Networks.java:122-129`). Storage settings are read when the vault opens (`network/Storage.java:113`). A changed config file has no effect until restart.
- **Change:** read them again when the loader reports a config reload.
- **Files:** `network/Networks.java`, `network/Storage.java`, `neoforge/.../NeoForgeConfig.java`.
- **Size:** small.

### 15. Say what the quantum tier is for
- **Now:** the guide leads with "plans crafts at once" (`guide/en_gb/quantum_computer.md`). But ordinary plans already run off the server thread and deep trees finish in about 200 ms (`progress.md:174`), and the instant plan only applies to books of up to 256 results (`CraftRunner.java:154`, `:166`). The rewards that matter are the cheapest route, craft speed with no cap for each qubit (`network/Network.java:303-309`), 64 TB drives and stored worlds.
- **Change:** rewrite the page and the advancement text to lead with those. No rule change.
- **Files:** `guide/en_gb/quantum_computer.md`, `guide/en_gb/plans.md`, `tools/data/`.
- **Size:** small.

### 16. Other mods can pull from the network
- **Now:** the only face offered to other mods' pipes is the one-way intake (`platform/Faces.java:17-18`), plus fluid tanks. To get items out, a player must use our export card.
- **Change:** an "Access" mode on the item and fluid card that offers the network's storage, filtered, as an inventory on that plate, limited by link speed like any card.
- **Why:** mixed bases are normal in big packs. Mekanism and Create pipes should be able to draw from Siliconics as they can from an AE2 interface.
- **Files:** `automation/CardRun.java`, `automation/PortPlate.java`, `platform/Faces.java`, `neoforge/.../NeoForgeFaces.java`.
- **Size:** medium.

### 17. A lighter first hour
- **Now:** the first stored item needs a case, motherboard, CPU, cooler, RAM, drive, power supply, generator, power cable, terminal, data cable and crimper (`guide/en_gb/getting_started.md`). Heat and drive wear apply from the start.
- **Change:** no rule change. Make sure one salvage ruin chest gives a working part set, and that the starter tower cannot overheat or wear out a drive inside the first play sessions with default settings. Check both in the pack test.
- **Files:** `world/Ruins.java`, loot tables in `tools/data/`, `tools/data/hardware.py`.
- **Size:** small.

### 18. Listen to the sounds
- **Now:** "Nobody has listened to them" (`progress.md:28`). Levels were set by measurement only (`progress.md:117`).
- **Change:** the owner plays an hour beside a rack and a NAS and marks each sound keep, quieter or replace. Loops that tire the ear are the usual reason players mute a mod, and then they miss the alert beep.
- **Files:** `tools/sounds.py`, `docs/SOUND_CREDITS.md`.
- **Size:** small.

## Order of work

Items 1 and 2 first: they are the cheapest and guard against the worst outcomes. Then 3 and 4 before the first public file. Item 5 can ship in a later version, but the package boundary should be drawn before addons appear. Items 7, 12, 13, 14 and 15 are small and can fill gaps between the larger ones.

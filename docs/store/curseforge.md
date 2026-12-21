# CurseForge project page: draft

For the owner to review and upload. Do not upload until the two items below are settled.

- **Name.** Renamed to Siliconics, because CurseForge already has a project called Silicon Age. The mod id is `siliconics`.
- **Blank to fill in.** The issue tracker address, marked `[OWNER: ISSUE TRACKER ADDRESS]` near the end of the description.

## Form fields

| Field | Value |
|---|---|
| Game | Minecraft |
| Class | Mods |
| Name | Siliconics |
| Summary | A storage and automation mod where you build computers from parts and wire them into the network that runs your base. |
| Main category | Technology |
| Additional categories | Storage; Energy, Fluid, and Item Transport; Automation |
| Licence | Custom licence, named "All Rights Reserved", with the text below |
| Editor | Markdown |
| Logo | `docs/store/logo.png` (400 x 400) |

Licence text to paste:

```
Siliconics
Copyright (c) 2026. All rights reserved.

Modpack use: you may include the unmodified mod file in any modpack.

No other right is granted to copy, change, or redistribute this mod, its
code, its textures or its other assets without written permission.
```

A custom licence is suggested over a plain "All Rights Reserved" choice so that the modpack permission is part of the licence itself.

## Description

Paste everything below the next line. Delete the "In development" paragraph only when the release file is uploaded.

---

**In development.** Siliconics is being built and has not been released. This page describes what is planned for version 1.0.0, and details may change before then. The first build is for Minecraft 26.4.1 on NeoForge.

## What it is

Siliconics is a storage and automation mod in which the network is built from computers. You assemble each machine from parts, wire machines together with cable and switches, keep items on drives in RAID arrays, and spend computing power on crafting. The ICS in the name stands for Interconnected Computer Systems.

- **Machines are assembled.** A computer is a case with a motherboard, processor, memory, drives, power supply and cooling, each in its own slot.
- **A small base stays simple.** One computer and one cable work on their own. Heat, VLANs, RAID and bonding start to matter as the base grows.
- **Hardware is shared.** Autocrafting and automation cards draw on the same processor and memory. Ask for more than you have and work slows down, but nothing is refused.
- **Cables follow network rules.** A cable joins two ports. Splitting it takes a switch, and each run has its own speed.
- **Storage can fail.** Drives wear out, so RAID and backups are part of normal play.

Power is FE from any mod. A basic fuel generator is included, so Siliconics also works on its own.

## Your first network

1. Gather iron, copper and quartz. Build the generator and the lithography machine.
2. Make chips: quartz becomes silicon, silicon becomes a wafer, and the lithography machine turns wafers into chips.
3. Once you have diamonds, build a tower case. Fit a motherboard, processor, memory, hard drive, power supply and cooler.
4. Run a power cable from the generator to the case.
5. Craft Cat5e cable. Click the port on the case, then the port on a terminal, and the cable is laid between them.
6. Open the terminal. Put items in, search them and take them out again.

You can automate before you can afford a computer. An 8-port switch with port plates and cards moves items by itself at a tenth of normal speed, and adding a computer brings it to full speed.

The terminal has a tall item grid, search by name, mod, tag or tooltip, sorting, filters and, on the crafting terminal, a 3 x 3 grid fed from the network. Disk, memory, network and RAID state show as four lights in the title bar. Hover one for figures, or click it for detail.

## Storage and RAID

Items live on drives as data. One item takes 1 MB of disk, or 8 MB if it carries extra data such as enchantments or a custom name. A bucket of fluid takes 1 MB. Each different item type takes 1 MB of memory on the computer that indexes it.

- **Hard drive:** 4 to 16 GB, slow, wears with time powered on.
- **SATA SSD:** 64 GB, fast, wears as it is written to.
- **NVMe drive:** 256 GB, faster again, needs an M.2 slot.
- **Enterprise SSD:** 1 TB, fast, lasts much longer.
- **Quantum drive:** 64 TB, does not wear, and works only in a running cryostat.

Drives go into a NAS with 4, 8 or 12 bays.

- **RAID 0:** two drives or more. All the capacity and the most speed, but one failure loses the array.
- **RAID 1:** two drives or more. Every drive holds the same data, so you get one drive of capacity.
- **RAID 5:** three drives or more. Survives one failure.
- **RAID 6:** four drives or more. Survives two failures, with slower writes.
- **RAID 10:** four drives or more. Half the capacity, and survives one failure in each mirrored pair.

Each drive shows its health. When one fails, the array runs degraded until you swap in a new drive or a hot spare takes over, then rebuilds. Scheduled snapshots copy your storage to a second NAS or a tape library, ideally in another base.

Server owners choose how harsh drive failure is: off, recoverable or permanent loss. **On the default setting, recoverable, items are never lost.**

## Port plates and cards

Run a cable to a machine and a flat port plate appears where they meet. A block can have up to six plates, one on each side, and every cable reaching that side ends in the same plate. Each plate holds four cards, and you fit one by clicking the plate with the card in hand.

- **Item, fluid and power cards** move those between the block and the network.
- **Redstone cards** send or read a redstone signal over the network.
- **Machine cards** hold nine recipes, feed a machine and collect what it makes.
- **World cards** break or place the block in front.

A card can import from the block, export to it, keep a set amount in it, make it part of network storage, or emit redstone when an amount passes a value. Power can be moved but not stored by the network. Modules add speed, larger moves, fuzzy matching and more filter slots.

Two cards on the same VLAN can move items straight from one machine to another with no server.

## Autocrafting

Write a recipe to a recipe stick in the crafting terminal. A fabricator makes crafting table recipes, and machine cards handle furnaces and other machines.

Ask for an item and an amount, and the plan shows what is available, what will be crafted and what is missing. Only missing ingredients stop you starting. Jobs run side by side and share your processor and memory, so an overloaded computer works slowly instead of queuing or refusing. A GPU processes many copies of the same step at once. The job monitor names the part that is holding a slow job back.

## Networking

Up to nine cables share one block without touching. Cables can be dyed, followed by looking at them, cut one at a time with the crimper, and hidden behind a cover that looks like any full block.

- **Cable:** Cat5e at 1 Gb and Cat6a at 10 Gb run up to 100 blocks and carry power to small devices. Fibre runs up to 1,000 blocks at 100 Gb and needs a transceiver at each end.
- **Switches:** 8, 24 and 48 ports. The larger ones add bonding, which combines two runs, and VLANs, which keep traffic apart.
- **Routers:** join VLANs and separate networks, and hold access rules for each player or team.
- **Racks:** a two-block server rack takes servers, NAS units, switches, patch panels, battery backups and fans.
- **Wi-Fi:** access points give the portable terminal a range.
- **Radio relays:** a computer with a radio card and a dish antenna links to another with no cable, up to 2,000 blocks at 1 Gb or 10,000 blocks at 10 Gb with the advanced card. Rain halves the speed and a thunderstorm cuts it to a tenth.
- **Entangled link:** bind it to a block anywhere, in any dimension, and use it as though that block were next to you.
- **Diagnostics:** the network map shows which link is slowing things down, and the cable tester reads one run.

Networks run in loaded chunks. A powered relay computer keeps its own chunk loaded, within a limit set by the server.

## Quantum end game

Quantum parts are made and run inside a clean room, from 5 x 5 x 5 to 15 x 15 x 15, with a controller, filters, a great deal of power and cooling.

- **Instant planning.** A quantum processor plans any craft in one tick and picks the cheapest of the alternative recipes.
- **Joined networks.** Two entangled links bound to each other make two networks into one, across any distance.
- **Quantum drives.** 64 TB each. If the cryostat warms up they go offline, and they return with their contents when it is cold.
- **Making items.** Scan an item, then make more of it from matter pellets and a large amount of power. A matter condenser turns unwanted items into pellets. Modpacks can price or ban any item, and items that hold other items cannot be made.

If the seal, power or cooling fails while the quantum processor is working, the work stops and the processor loses some qubits until you repair it.

## Security

A network owner gives each player or team any of six rights: view, insert, take, craft, rewire and manage.

**Hacking is off by default.** A server can turn it on. An attacker then needs an intrusion kit plugged into your cable or port, or must stand in Wi-Fi range, and the hack takes time that firewalls on your routers extend. A successful hack can show what you store, take one stack every 10 seconds or halve your network's speed for a minute. You are told where it is coming from, and cutting the cable or pulling the kit out ends it. By default a network can be hacked only while its owner or a team member is online.

## Finding your way

The mod has its own searchable guidebook with recipes and short moving demonstrations, and advancements that lead from the first chip to quantum. Abandoned server rooms and offices hold broken parts to repair, along with a few working ones.

## What you need

- Minecraft 26.4.1
- NeoForge for 26.4.1, which is still a beta. The mod is being built against 26.4.1.3-beta.
- Java 25, as Minecraft 26.x requires
- The mod on the server and on every player's client

No other mod is required.

## Optional mods

- **JEI:** move recipes into the crafting terminal and, if you like, keep the two search boxes in step.
- **Jade:** see information about Siliconics blocks by looking at them.

## Modpacks and licence

You may include the unmodified mod file in any modpack, without asking. All other rights are reserved: do not copy, change or redistribute the mod, its code or its textures without written permission.

## Reporting problems

Report bugs here: **[OWNER: ISSUE TRACKER ADDRESS]**

Please include the Siliconics version, the NeoForge version, the steps that cause the problem and the game log.

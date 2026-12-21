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

## Storage and RAID

Items live on drives as data. One item takes 1 MB of disk, or 8 MB if it carries extra data such as enchantments or a custom name. A bucket of fluid takes 1 MB.

- **Hard drive:** 4 to 16 GB, slow, wears with time powered on.
- **SATA SSD:** 64 GB, fast, wears as it is written to.
- **NVMe drive:** 256 GB, faster again, needs an M.2 slot.
- **Enterprise SSD:** 1 TB, fast, lasts much longer.
- **Quantum drive:** 64 TB, does not wear, and works only in a running cryostat.

Drives go into a NAS with 4, 8 or 12 bays, in RAID 0, 1, 5, 6 or 10. When a drive fails, the array runs degraded until you swap in a new one or a hot spare takes over, then rebuilds. Scheduled snapshots copy your storage to a second NAS or a tape library.

Server owners choose how harsh drive failure is: off, recoverable or permanent loss. **On the default setting, recoverable, items are never lost.**

## Port plates and cards

Run a cable to a machine and a flat port plate appears where they meet. Each plate holds four cards.

- **Item, fluid and power cards** move those between the block and the network.
- **Redstone cards** send or read a redstone signal over the network.
- **Machine cards** hold nine recipes, feed a machine and collect what it makes.
- **World cards** break or place the block in front.

Two cards on the same VLAN can move items straight from one machine to another with no server.

## Autocrafting

Write a recipe to a recipe stick in the crafting terminal. A fabricator makes crafting table recipes, and machine cards handle furnaces and other machines.

Ask for an item and an amount, and the plan shows what is available, what will be crafted and what is missing. Jobs run side by side and share your processor and memory. A GPU processes many copies of the same step at once. The job monitor names the part that is holding a slow job back.

## Networking

Up to nine cables share one block without touching. Cables can be dyed, followed by looking at them, cut one at a time with the crimper, and hidden behind a cover that looks like any full block.

- **Cable:** Cat5e at 1 Gb and Cat6a at 10 Gb run up to 100 blocks and carry power to small devices. Fibre runs up to 1,000 blocks at 100 Gb.
- **Switches and routers:** 8, 24 and 48 ports, bonding, VLANs, and access rules for each player or team.
- **Racks:** a two-block server rack takes servers, NAS units, switches, patch panels, battery backups and fans.
- **Wi-Fi:** access points give the portable terminal a range.
- **Radio relays:** a computer with a radio card and a dish links to another with no cable, up to 10,000 blocks away. Rain and thunder slow it down.
- **Entangled link:** bind it to a block anywhere, in any dimension, and use it as though that block were next to you.

## Quantum end game

Quantum parts are made and run inside a clean room, from 5 x 5 x 5 to 15 x 15 x 15, with a controller, filters, a great deal of power and cooling.

- **Instant planning.** A quantum processor plans any craft in one tick and picks the cheapest of the alternative recipes.
- **Joined networks.** Two entangled links bound to each other make two networks into one, across any distance.
- **Quantum drives.** 64 TB each. If the cryostat warms up they go offline, and they return with their contents when it is cold.
- **Making items.** Scan an item, then make more of it from matter pellets and a large amount of power. Modpacks can price or ban any item.

## Security

A network owner gives each player or team any of six rights: view, insert, take, craft, rewire and manage.

**Hacking is off by default.** A server can turn it on. The owner is told where an attack is coming from, and cutting the cable ends it.

## What you need

- Minecraft 26.4.1
- NeoForge for 26.4.1, which is still a beta
- Java 25, as Minecraft 26.x requires
- The mod on the server and on every player's client

No other mod is required. JEI and Jade are supported if you have them.

## Modpacks and licence

You may include the unmodified mod file in any modpack, without asking. All other rights are reserved: do not copy, change or redistribute the mod, its code or its textures without written permission.
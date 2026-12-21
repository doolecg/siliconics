---
title: Stored worlds
icon: world_loader
category: quantum
order: 5
items: world_loader, quantum_plate, world_disk
---
A world disk holds a piece of the world with everything on it. A [quantum computer](page:quantum_computer) keeps it running, so a whole factory fits in one slot.

{scene:stored_world}

## Set up the loader

- Lay a rectangle of [Quantum Plates](item:quantum_plate), up to 16 × 16.
- Stand a [World Loader](item:world_loader) beside it.
- Run a power cable to it. A heavy cable fills it faster.
- Run a data cable from it to the network of the quantum computer. It does nothing until that computer runs.

## Make a world

- Build on the plates, up to 16 blocks high.
- Add at least one [world port](page:world_ports). It is the only way in and out.
- Put a [World Disk](item:world_disk) in the loader, set the height and press **Store**.
- Press **Run**. The disk goes to the quantum computer.

To change it, open the empty loader, click the number of its slot and press **Load**. The pad has to be empty.

## What it costs

| Space | Needs |
|---|---|
| 16 blocks | 1 qubit |
| 1 block | 4 MB of memory |
| 1 block | 2 FE each tick |

If there is too little for all worlds, the ones with the highest priority run. Set it with the plus and minus in the screen of the quantum computer.

Players on the pad go with the world and cannot get out by themselves. If the world stops, they have 20 seconds before they die. In the loader they are safe.

{recipe:quantum_plate}
{recipe:world_loader}
{recipe:world_disk}

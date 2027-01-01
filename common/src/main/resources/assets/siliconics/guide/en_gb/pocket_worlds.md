---
title: Stored Worlds
icon: world_disk
category: quantum
order: 5
items: world_loader, quantum_plate, world_disk
---
A world disk holds a piece of the world with everything on it. A [quantum computer](page:quantum_computer) keeps it running, so a whole factory fits in one slot.

{scene:stored_world}

## Set up

1. Lay a full rectangle of [Quantum Plates](item:quantum_plate), up to 16 × 16. This is the pad.
2. Stand a [World Loader](item:world_loader) beside it.
3. Give it power. A Heavy Cable is faster.
4. Run a data cable to the network of a running quantum computer.

## Make a world

1. Build on the plates, up to 16 blocks high.
2. Add at least one [world port](page:world_ports). It is the only way in and out.
3. Put a [World Disk](item:world_disk) in the loader, set the height and press **Store**.
4. Press **Run**. The disk goes to the quantum computer, which has room for four.

To change a world, clear the pad. Click the number of its slot in the empty loader and press **Load**.

**Take care:** players on the pad go with the world, and cannot get out by themselves. If the world stops, they die after 20 seconds. In the loader they are safe.

## What it costs

| For | Needs |
|---|---|
| 16 blocks of space | 1 qubit |
| 1 block of space | 4 MB of memory in the network's computers |
| 1 block of space | 2 FE each tick |
| Store or Load | 100,000 FE, and 200 FE for each block |

If there is too little for all worlds, those with the highest priority run.

## If it does not work

The loader names the fault and the place. The common ones are:

| Words | What to do |
|---|---|
| Place a world port on the pad | A world needs one |
| The plates have to form a full rectangle | Fill the holes |
| Not enough energy yet | Wait, or use a Heavy Cable |
| Too little memory on the network | Add RAM to a computer |
| Too few free qubits | Store a lower or smaller world |

{recipe:quantum_plate}
{recipe:world_loader}
{recipe:world_disk}

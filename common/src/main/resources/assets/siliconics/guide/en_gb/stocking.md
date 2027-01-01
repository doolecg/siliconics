---
title: Stocking Bus and Hatch
icon: stocking_bus
category: cards
order: 10
items: stocking_bus, stocking_hatch
---
These two feed a GregTech multiblock straight from your network. The [bus](item:stocking_bus) does items, and the [hatch](item:stocking_hatch) does fluids.

1. Build it into the multiblock in place of an input bus or hatch.
2. Plug a network cable into its front. The light turns green.
3. Open it and set up to 16 kinds, or turn on Auto-Pull.

Things stay in storage until a recipe starts.

| Setting | What it does |
|---|---|
| Auto-Pull | The button at the left. It fills the slots from storage, the largest amounts first |
| Keep in storage | This much of each kind is never used |
| Circuit | The programmed circuit, as on any input bus |

| The window says | What to do |
|---|---|
| No storage | Plug a cable into the front, and check there are drives |
| May not take things | Whoever placed it needs the right to take |

Two of them in one multiblock may hold the same kind. The first one shows it. With Auto-Pull they share the kinds.

## A network for one multiblock

Your main network sends one recipe at a time into a small network, which feeds the multiblock. A [Storage Interface](page:storage_interface) joins the two.

**The small network**

1. Join these with one data cable: the stocking parts, a chest, and a [Fluid Tank](item:fluid_tank) for each fluid. The tanks must not touch.
2. Put an [Item Card](item:item_card) on Store in the plate on the chest.
3. Turn on Auto-Pull in the stocking parts.
4. Run the same cable to the orange side of the Storage Interface.

This network needs no computer, switch or power.

**The main network**

1. Lay a cable to any other side of the Storage Interface. It ends in a [Port Plate](item:port_plate).
2. Put in a [Machine Card](page:machine_card) with the recipe sticks. Name a machine group.
3. Make the side with the plate blue, and strike out the others.
4. Set blocking to Inputs.

**The results**

1. Lay a cable of the main network to the output bus or hatch.
2. Put in a Machine Card with the same group.
3. Turn Push in off. Make the side with the plate orange, and strike out the others.

**Without a Storage Interface**

Two plates, face to face, work too. Put an Item Card and a [Fluid Card](item:fluid_card), both on [Access](page:card_access), in the plate of the small network.

{recipe:stocking_bus}
{recipe:stocking_hatch}

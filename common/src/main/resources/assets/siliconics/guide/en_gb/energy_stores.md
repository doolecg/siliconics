---
title: Energy Stores
icon: battery_bank
category: start
order: 2
items: battery_bank, advanced_battery_bank, capacitor, heavy_cable
---
A store keeps spare power. It gives it back when your generators make too little.

| Store | Holds | In and out, each tick |
|---|---|---|
| [Battery Bank](item:battery_bank) | 20,000,000 FE | 20,000 FE |
| [Advanced Battery Bank](item:advanced_battery_bank) | 160,000,000 FE | 160,000 FE |
| [Capacitor](item:capacitor) | 4,000,000 FE | Fills at 40,000 FE, gives all at once |

The Capacitor is a part of the [quantum computer](page:quantum_computer).

## Battery banks

Banks of one kind that touch work as one, in any shape, up to 512 blocks. Each block adds its share to both figures.

- Cables, port plates and pipes work on any block of it.
- Machines that touch it get power.
- A comparator reads how full it is.
- A bank you pick up keeps its charge.
- One bank never fills another.

## Settings

Click the bank. **Input** and **Output** each have a limit in FE a tick, and a rule:

| Rule | When it works |
|---|---|
| Always | All the time |
| Never | Not at all |
| With signal | While a block of the bank has redstone |
| No signal | While no block of it has redstone |

## Heavy Cable

A [Heavy Cable](item:heavy_cable) is for the largest machines. It fits energy stores, port plates, quantum ports, Quantum Sensors, world loaders and world ports. Everything else takes Power Cable.

{recipe:battery_bank}
{recipe:advanced_battery_bank}
{recipe:capacitor}
{recipe:heavy_cable}

---
title: Energy stores
icon: battery_bank
category: start
order: 2
items: battery_bank, capacitor, heavy_cable
---
A store fills with what your generators have to spare and gives it back when they fall short.

The [Battery Bank](item:battery_bank) holds much and gives it slowly. The [Capacitor](item:capacitor) holds less, but gives all of it at once. A [quantum computer](page:quantum_computer) needs that burst to start.

Stores that touch work as one, so a wall of them needs only one cable. The bars on the front show how full each one is. A store that you pick up keeps its charge.

| Store | Holds | Each tick |
|---|---|---|
| Battery Bank | 20,000,000 FE | 10,000 FE |
| Capacitor | 4,000,000 FE | Fills at 40,000 FE |

The [Heavy Cable](item:heavy_cable) is thick and takes up a whole side of a block. It only fits stores, port plates, world loaders, world ports and quantum ports.

Stores never fill each other. If nothing on the cable makes energy, they only drain.

{recipe:battery_bank}
{recipe:capacitor}
{recipe:heavy_cable}

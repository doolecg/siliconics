---
title: Wi-Fi
icon: wifi_ap
category: network
order: 6
items: wifi_ap, range_module, portable_terminal, item_display
---
With Wi-Fi you open your storage from your hand, while you walk about.

{scene:wifi}

1. Click a cable with a [Wi-Fi Access Point](item:wifi_ap).
2. Use the [Portable Terminal](item:portable_terminal) on it to link the two.
3. Use the terminal in the air to open it. You can also set a [key](page:keys).

| Thing | Figure |
|---|---|
| Range | 16 blocks each way |
| Each [Range Module](item:range_module), up to four | 8 blocks more |
| Battery of the terminal | 100,000 FE |
| Use while open | 5 FE a tick |
| Charge near an access point | 1 FE a tick |

Chargers of other mods fill it too.

## Anywhere

Press **Remote** in the screen of a running [quantum computer](page:quantum_computer). Portable Terminals then open at any distance and in every dimension. Each open one uses 8 qubits.

Only the chunks next to that computer stay loaded, so drives further away may be missing.

## If it does not open

| Words | What to do |
|---|---|
| Use this on an access point | It is not linked yet |
| No signal from its network | Go nearer, or check the power of the access point |
| The battery is flat | Stand near an access point, or use a charger |
| Too few free qubits | See [Quantum Computer](page:quantum_computer) |

## Item displays

An [Item Display](item:item_display) shows one item or fluid, and how much you have. Click a cable with it, then use an item or full bucket on it.

| Click | What happens |
|---|---|
| With an empty hand | Takes a stack. Sneak for one |
| With the item it shows | Stores what you hold |
| Twice | Stores all you carry of it |
| With something else | Shows that instead |

{recipe:wifi_ap}
{recipe:portable_terminal}
{recipe:range_module}
{recipe:item_display}

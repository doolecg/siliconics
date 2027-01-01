---
title: Relays
icon: dish
category: network
order: 7
items: radio_card_basic, radio_card_advanced, dish
---
Relays join two far bases by radio, without cable. The two then share storage and rights.

{scene:relay}

At each base:

1. Fit a radio card in a running computer.
2. Run a data cable from it to a [Dish](item:dish).

Then open one dish and pick the other.

| Card | Range | Speed | Motherboard |
|---|---|---|---|
| [Basic](item:radio_card_basic) | 2,000 blocks | 1 Gb | Workstation |
| [Advanced](item:radio_card_advanced) | 10,000 blocks | 10 Gb | Server |

- Each dish in use needs a radio card of its own.
- Rain at either dish halves the speed. A thunderstorm cuts it to a tenth.
- A powered relay keeps its own chunk loaded, up to four for each player.
- Radio does not cross dimensions. Use [Entangled Links](page:entangled) or a [Quantum Tunnel](page:quantum_tunnel).

For [messages](page:messages) alone, type the other address under **For messages only**.

## If it does not work

| The dish says | What to do |
|---|---|
| Not wired to a relay computer | Run a data cable to the computer |
| The computer has no radio card | Fit one |
| Every radio card is in use | Fit one more |
| The relay computer has no power | Check its power |
| Out of range | Use a better card, or a relay in between |
| The other dish is not loaded | Its relay must run. It may be over the limit of four |

{recipe:dish}
{recipe:radio_card_basic}
{recipe:radio_card_advanced}

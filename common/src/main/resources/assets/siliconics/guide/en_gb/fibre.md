---
title: Fibre
icon: fibre_cable
category: cabling
order: 4
items: fibre_cable, glass_fibre, sfp_transceiver, qsfp_transceiver, nic_800g
---
Fibre is the quickest cable. Use it between switches, routers and computers.

| Link | Items each tick |
|---|---|
| 100 Gb | 1,600 |
| 800 Gb | 12,800 |

- Runs can be 1,000 blocks long.
- It carries no power.
- It does not fit port plates.

## Each end needs a fibre port

A transceiver is a small plug that turns a slot into a fibre port.

| End | For 100 Gb | For 800 Gb |
|---|---|---|
| Switch or router | [SFP Transceiver](item:sfp_transceiver) | [800 Gb Transceiver](item:qsfp_transceiver) |
| Computer, Server board | [100 Gb card](item:nic_100g) | [800 Gb card](item:nic_800g) |

For 800 Gb both ends need the 800 Gb part. An 8-port switch takes no fibre.

{recipe:glass_fibre}
{recipe:fibre_cable}
{recipe:sfp_transceiver}
{recipe:qsfp_transceiver}
{recipe:nic_800g}

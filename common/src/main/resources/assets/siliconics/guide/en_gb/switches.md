---
title: Switches
icon: switch_8
category: network
order: 1
items: switch_8, switch_24, switch_48, power_injector, repeater
---
A switch lets many cables meet. Every port gets its full speed.

{scene:switching}

| Switch | Ports |
|---|---|
| [8-port](item:switch_8) | 8 at 1 Gb |
| [24-port](item:switch_24) | 24 at 10 Gb and 2 fibre |
| [48-port](item:switch_48) | 48 at 10 Gb and 6 fibre, rack only |

A run goes as fast as its slowest part: the cable or either port. Two runs between the same devices add their speeds. Spare loops are safe, and the slower path takes over if one is cut.

{recipe:switch_8}

A [Power Injector](item:power_injector) adds power to a copper run. A [Repeater](item:repeater) starts the 100 block limit again.

{recipe:power_injector}
{recipe:repeater}

---
title: Power
icon: generator
category: start
order: 2
items: generator
---
Every machine needs power. The [Flux Generator](item:generator) makes it from furnace fuel.

1. Put coal in the generator.
2. Stand it beside a machine, or join them with [Power Cable](item:power_cable).

{scene:power}

Power is counted in FE, the unit most mods share. Machines show watts. **10 watts is 1 FE each tick**, and a second has 20 ticks.

| Thing | Power |
|---|---|
| Flux Generator | Makes 400 W, holds 20,000 FE |
| First computer | Draws 62 W at most |
| Computer with nothing to do | 40% of its full power |
| Terminal or 8-port switch | 5 W |
| 24-port and 48-port switch | 30 W and 60 W |
| NAS | 20 W and its drives |
| Lithography Machine | Up to 400 W |
| Cryostat | 2,000 W |

## Which cable
- **Power Cable** carries any amount.
- **Cat5e and Cat6a** carry data, and up to 60 W for small things such as terminals.
- **Fibre** carries no power.

## Other mods
- Their cables can plug straight into most of our machines, but not into switches.
- To share their power, lead it into a [Battery Bank](page:energy_stores). Run Power Cable from there.
- A Power Cable gives a machine of another mod up to 1,000 FE a tick. For more, use [Power Cards](page:power_card).

## If it does not work

| Problem | What to do |
|---|---|
| Connect a power cable | Use Power Cable, not a data cable. Put fuel in the generator |
| Short of power | Add a generator. A computer may need a bigger [power supply](page:parts) |
| A switch stays dark | A switch needs its own Power Cable |
| A cable will not plug in | A machine takes four power cables. Go on from the next machine |

With too little power a computer runs slower. With none it stops. Your items stay safe.

---
title: Clean Room
icon: clean_controller
category: quantum
order: 1
items: clean_wall, clean_glass, clean_filter, clean_door, clean_controller, clean_suit_helmet, clean_suit_chestplate, clean_suit_leggings, clean_suit_boots
---
Quantum parts only work in a sealed room with filtered air.

{scene:clean_room}

1. Build a box. Each side is an odd length from 5 to 15 blocks.
2. Use [wall](item:clean_wall) and [glass](item:clean_glass) for the floor and sides, and fit a [door](item:clean_door).
3. Put the [Controller](item:clean_controller) in the middle of the ceiling.
4. Fill the ceiling inside the rim with [Clean Filters](item:clean_filter).
5. Run a [Power Cable](item:power_cable) to the controller. It feeds every filter.
6. Close the door and wait.

| Floor, outside | Filters | Power |
|---|---|---|
| 5 × 5 | 8 | 170 W |
| 7 × 7 | 24 | 490 W |
| 9 × 9 | 48 | 970 W |

A [quantum computer](page:quantum_computer) needs a room 7 tall. With 9 × 9 you can walk round it.

## Cleanliness

It goes from 0 to 100. Quantum work needs 90, which takes at least 90 seconds.

| Each second | Points |
|---|---|
| All is well | +1 |
| Open door or hole | -5 |
| No power | -2 |
| Each player without a suit | -1 |

Wear all four pieces of the clean suit: [hood](item:clean_suit_helmet), [jacket](item:clean_suit_chestplate), [trousers](item:clean_suit_leggings) and [boots](item:clean_suit_boots). Wool mends it.

## If it does not get clean

Click the controller. It names the fault and the place. **Show the Fault** marks it for you.

- **A dirty block**: take out furnaces, generators, dirt, sand and gravel.
- **The wall has a gap**: fill it. Cables go in through a [Wall Socket](item:wall_socket) or a [Cable Cover](page:bundles).
- **The filters need more power**: see the table.

{recipe:clean_controller}
{recipe:clean_wall}
{recipe:clean_filter}
{recipe:clean_suit_helmet}

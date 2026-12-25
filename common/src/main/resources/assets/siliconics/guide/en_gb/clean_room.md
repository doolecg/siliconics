---
title: Clean Room
icon: clean_controller
category: quantum
order: 1
items: clean_wall, clean_glass, clean_filter, clean_door, clean_controller, clean_suit_helmet, clean_suit_chestplate, clean_suit_leggings, clean_suit_boots
---
Quantum parts only work in a sealed room with filtered air.

{scene:clean_room}

- Each side is an odd length from 5 to 15 blocks. A [quantum computer](page:quantum_computer) needs a room 7 tall.
- The [Controller](item:clean_controller) goes in the middle of the ceiling.
- The rest of the ceiling inside the rim is [Clean Filter](item:clean_filter).
- Everything else is [wall](item:clean_wall), [glass](item:clean_glass) and a [door](item:clean_door).

| Each second | Points |
|---|---|
| Filters have power | +1 |
| Open door or hole | -5 |
| No power | -2 |
| Player without a suit | -1 |

Quantum work needs 90. Wear a full [clean suit](item:clean_suit_helmet) inside. The controller names dirty blocks, such as furnaces.

{recipe:clean_controller}
{recipe:clean_wall}

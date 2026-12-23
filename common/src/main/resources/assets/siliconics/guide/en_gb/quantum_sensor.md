---
title: Quantum Sensor
icon: quantum_sensor
category: quantum
order: 9
items: quantum_sensor
---
A [Quantum Sensor](item:quantum_sensor) maps what lies in the ground round it: ores, open space and ruins.

- Run a power cable to it, and a data cable to the network of a running [quantum computer](page:quantum_computer).
- Choose a range from 1 to 8 chunks.
- Press Scan. Click a thing in the list to see it on the map.

| Range | Qubits | Area |
|---|---|---|
| 1 | 16 | 48 × 48 blocks |
| 4 | 64 | 144 × 144 blocks |
| 8 | 128 | 272 × 272 blocks |

It holds the qubits only while it scans. Each chunk costs 40,000 FE, and the widest scan takes a few minutes. If qubits or power run short it waits and goes on from the same place.

The map is seen from above, with north at the top, in squares of 4 × 4 blocks. Stronger colour means more. Point at a square for the number and the place of the highest one. The cross is the sensor.

A sensor reads only land that is loaded, and never loads any itself. Hatched parts of the map were not loaded. Have somebody walk there, or scan a shorter range.

The map stays until the next scan.

{recipe:quantum_sensor}

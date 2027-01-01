---
title: Quantum Computer
icon: quantum_casing
category: quantum
order: 2
items: quantum_casing, quantum_glass, quantum_port
---
A quantum computer finds the cheapest way to craft, and makes crafting much faster. It also runs [stored worlds](page:pocket_worlds), [pads](page:pads), [jump pads](page:jump_pads), the [Quantum Sensor](page:quantum_sensor) and [tunnels](page:quantum_tunnel).

{scene:quantum}

## Build it

It stands in a [clean room](page:clean_room) that is at least 7 blocks tall on the outside. The shell is 3 wide, 3 deep and 5 tall.

1. Lay a floor of 3 × 3.
2. Stand a [Cryostat](item:cryostat) in the middle, with a [Capacitor](item:capacitor) on top.
3. Close in all sides and the top with [Quantum Casing](item:quantum_casing) or [Quantum Glass](item:quantum_glass).
4. Put at least one [Quantum Port](item:quantum_port) anywhere in the shell.

Once whole it turns into one machine. If it does not, click the shell, and it names the missing block.

## Start it

1. Plug a [Heavy Cable](item:heavy_cable) and a data cable into a port. Power Cable does not fit.
2. Click the shell and put in the [QPU](item:qpu).
3. Click the shell with water buckets. You can also pipe water into a port, or store it on the network.
4. Wait about a minute until it is cold. It then starts by itself.

| It needs | Amount |
|---|---|
| To cool | 2 buckets of water |
| To stay cold | 2,000 W, and a bucket about every 17 minutes |
| To start | 2,000,000 FE at once, from the Capacitor |

If the cooling stops, so does the computer. The next start costs the same again.

## Qubits

A running computer doubles the 128 qubits of its QPU to 256. Point at the count in its screen to see who uses them. Worlds come first, and one qubit always stays free.

| Use | Qubits |
|---|---|
| Crafting | Each free one adds 40 work a tick |
| Stored world | 1 for every 16 blocks of space |
| [Portable Terminal](page:wifi) out of range | 8 |
| Jump pad | 16 |
| Quantum Sensor | 16 for each chunk of range |
| Quantum Tunnel | 32 for each Receiver |

It has room for four [quantum drives](page:quantum_drives) and four world disks.

## If it does not run

| The screen says | What to do |
|---|---|
| Needs a clean room | The room must be at 90 or more |
| Connect a heavy cable | Plug it into a port |
| Needs water as coolant | Add water |
| Charging to start | Wait, or give it more power |

{recipe:quantum_casing}
{recipe:quantum_glass}
{recipe:quantum_port}

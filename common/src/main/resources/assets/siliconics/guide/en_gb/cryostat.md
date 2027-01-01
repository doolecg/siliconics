---
title: Cryostat and QPU
icon: cryostat
category: quantum
order: 2
items: cryostat, cryostat_core, qpu
---
The [QPU](item:qpu) is the quantum processor. It gives 128 qubits, the units of quantum work. It sits in a [Cryostat](item:cryostat), which keeps it very cold.

Both do nothing without the whole shell of a [quantum computer](page:quantum_computer).

{scene:quantum}

To cool down it needs:

- a [clean room](page:clean_room) at 90 or more
- 2,000 W of power
- water
- about a minute

The QPU and the [Cryostat Core](item:cryostat_core) are made in a lithography machine that stands in a clean room.

## Damage

If the cooling fails while it works, the QPU loses a tenth of its qubits. To repair it, put these in a lithography machine in a clean room:

- the QPU
- an [Elite Chip](item:chip_elite)
- a [Quantum Mask](item:mask_quantum)

An [energy store](page:energy_stores) on the same cable keeps it cold in a power cut.

{recipe:cryostat}
{recipe:cryostat_core}
{recipe:qpu}

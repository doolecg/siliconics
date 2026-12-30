---
title: Quantum Tunnel
icon: tunnel_broadcaster
category: quantum
order: 10
items: tunnel_frame, tunnel_broadcaster, tunnel_receiver
---
A tunnel joins two places in any dimension: one network, shared power, and players walk through.

{scene:tunnel}

| Block | For each end |
|---|---|
| [Tunnel Frame](item:tunnel_frame) | 22 |
| [Quantum Port](item:quantum_port) | 1 |
| [Broadcaster](item:tunnel_broadcaster) or [Receiver](item:tunnel_receiver) | 1 |

1. Build one end with a Broadcaster and one with a Receiver. Click the Broadcaster or Receiver with an empty hand, and marks show where every block goes.
2. Click both ends with the [link tool](item:link_tool).
3. Plug heavy cable and data cable into the port of one end. The other end gets both through the tunnel.
4. Have a running [quantum computer](page:quantum_computer) on the network of either end.

| Needs | Amount |
|---|---|
| Each Receiver | 16 qubits |
| Each end | 200 FE a tick |

- One Broadcaster can have many Receivers. Click it to choose where players come out.
- From a Receiver, players come out at its Broadcaster.
- Both ends and the quantum computer stay loaded.
- The port can stand on either side of the ring's foot.
- Nothing may stand in the opening of the ring.

| Lamps | Meaning |
|---|---|
| Dark | Not linked |
| Blue or teal | Open |
| Amber, pulsing | Something is missing. Click it to see what |

{recipe:tunnel_frame}
{recipe:tunnel_broadcaster}
{recipe:tunnel_receiver}

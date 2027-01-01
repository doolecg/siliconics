---
title: Quantum Tunnel
icon: tunnel_broadcaster
category: quantum
order: 10
items: tunnel_frame, tunnel_broadcaster, tunnel_receiver
---
A tunnel joins two places in any dimension. They share one network and power, and players walk through.

{scene:tunnel}

| Block | For each end |
|---|---|
| [Tunnel Frame](item:tunnel_frame) | 22 |
| [Quantum Port](item:quantum_port) | 1 |
| [Broadcaster](item:tunnel_broadcaster) or [Receiver](item:tunnel_receiver) | 1 |

1. Build one end with a Broadcaster and one with a Receiver. Click the Broadcaster or Receiver with an empty hand, and marks show where every block goes.
2. Click both ends with the [Link Tool](item:link_tool).
3. Plug Heavy Cable and data cable into the port of one end. The other end gets both through the tunnel.
4. Have a running [quantum computer](page:quantum_computer) on the network of either end.

| Needs | Amount |
|---|---|
| Each Receiver | 32 qubits |
| Each end | 500 FE a tick |

The link between the networks carries 1,000 Gb.

- One Broadcaster can have many Receivers. Click it to choose where players come out.
- From a Receiver, players come out at its Broadcaster.
- Both ends and the quantum computer stay loaded.
- The port can stand on either side of the ring's foot.
- Nothing may stand in the opening of the ring.
- To unlink an end, sneak and use the Link Tool on it.

| Lamps | Meaning |
|---|---|
| Dark | Not linked |
| Blue or teal | Open |
| Amber, pulsing | Something is missing. Click it to see what |

## If it does not open

| Words | What to do |
|---|---|
| One end is not whole | Click that end with an empty hand for the marks |
| Too little power | Each end needs 500 FE a tick |
| Too few free qubits | Free some at the quantum computer |
| You have no rights | You need the [right](page:router) to view at both ends |
| No room at the other end | Clear the place where you come out |

{recipe:tunnel_frame}
{recipe:tunnel_broadcaster}
{recipe:tunnel_receiver}

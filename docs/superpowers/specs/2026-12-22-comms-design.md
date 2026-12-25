# OS drives and comms: messages between computers

Status: comms design and OS drive option 1 approved in conversation on 2026-12-22. The owner then gave the art directions below, which was taken as leave to plan the build.
Target: `port/26.4.1` first, then copied by hand to the other `port/*` branches.

Since then the owner approved SiliconOS, a desktop with programs, in [2026-12-22-ui-and-os-design.md](./2026-12-22-ui-and-os-design.md). It decides how the screens look and where things are. This document decides what they do.

Points marked **(call)** were not discussed. They are proposals and can be changed.

## Why

Players want to message a computer by its address wherever a chain of links joins the two. They build and maintain that chain, so long-distance contact is something a server earns. Computers send messages as part of jobs too, so one base can ask another to do something, even when one player owns both.

Jobs, mail and contacts need a home that survives a move. The owner wants that to be an OS drive in the computer, as in a real PC, which holds these and never items.

The motive for comms is inferred, and the owner approved the design that rests on it: comms give relays and quantum computers a purpose on multiplayer servers, and give single players remote automation.

## Goals

- Jobs, mail, contacts and the address live on a drive that can be moved to another tower or rack server.
- A person can send text to any computer they have a route to.
- A job can send text, or start a job on another computer.
- Relays carry messages within a dimension. Crossing dimensions needs a quantum link.
- Two players can link their bases for messages without sharing storage or rights.
- Neither end, nor anything between them, has to be loaded.
- Server owners can limit, moderate or turn off the feature.

## Non-goals

- Group chat, item or file attachments, reading mail on a Portable Terminal.
- Signals that carry amounts, item names or commands.
- Moving goods between different owners.
- Queued mail. It is delivered at once or refused.
- Backups of OS drives, and bigger or faster drives making a difference in the OS slot.

## What would make it a failure

- A stranger can start a job, see storage or find a base through comms without being allowed to.
- Two computers that signal each other slow the server.
- Mail spam hides failure notices or real mail.
- An existing world loses links, jobs or rights after the update.
- A computer that works today stops, or loses room for items, because it has no OS drive.

## How things work today

| Part | Today | Where |
|---|---|---|
| Address | `10.x.x.x`, worked out from the device id. The map and router screen show it. | `gear/Router.address` |
| Cabling | The whole graph is saved. Devices that are not loaded are marked as down. | `network/Networks`, `core/net/NetGraph` |
| Relay | Two paired dishes, each with a radio card in a running computer. The pair is saved. While one end is loaded and the other is not, the join is cut. | `far/Relays`, `far/FarData` |
| Quantum link | Two entangled links bound to each other, joined while both are loaded and either network has qubits. The pair is saved. | `far/Links` |
| Effect of a join | Both sides become one network. They share storage, and the rights of the older side apply to both. | `Networks.bridge`, `Networks.access` |
| Permission to join | Rewire rights on both ends. | `Dishes.pair`, `Links.bind` |
| Jobs | Eight scripts for each computer. They start on a clock, when the computer starts, or on a redstone signal. | `core/cron/Task`, `automation/Crontab` |
| Owners | Each device's saved entry names who placed it. Rights belong to the whole network. | `Networks.Entry`, `Networks.access` |
| Picked-up computers | A rack server keeps its jobs in the item. A tower case drops its parts, and its jobs are lost. | `computer/TowerCase`, `Computer.pack` |
| Drives | A computer has up to two M.2 and four SATA slots, and the basic board has two SATA. What a drive holds is saved with the world under the drive's id, so a copied item is useless. Small hard drives wear out after about 100 hours switched on. | `computer/DriveBay`, `core/storage/Vault` |
| Away notices | At most 20 lines wait for each player. The oldest is dropped. | `nas/Notices` |
| Operator command | `/siliconics profile`. The whole `siliconics` command is for operators. | `network/Profile` |

## Approaches considered

**Where jobs, mail and contacts live**

1. **An OS slot on every motherboard that takes an ordinary hard drive or SSD. Picked.** No new item, and no storage slot is lost. The board art needs one more socket.
2. **One of the storage drives, marked as the OS drive.** No new slot, but the basic board would lose half its storage, and existing computers may have no empty drive.
3. **A new OS drive item.** Cannot be confused with storage, but is one more thing to craft for the same result.

**How links between players work**

1. **Message-only links. Picked.** A new kind of link that exists only for comms. Storage and rights stay apart. It costs more work.
2. **Use the joins that exist.** Little work, but messaging another player would mean sharing storage and rights with them.

**How a route is found**

1. **A saved map of links with their last known state. Picked, on the owner's suggestion.** Nothing needs loading, and a message can reach a computer nobody is near. An unloaded relay keeps the state it was last seen in.
2. **Live networks only.** Always exact, but both ends and everything between must be loaded. That runs into the limit of four loaded relays for each player, and quantum links do not load chunks.

## The design

### The OS drive

**The slot**

- Every motherboard has one OS slot, in towers and rack servers alike. It is separate from the storage slots, whose number stays as it is.
- It takes any hard drive or SATA SSD the board supports. All sizes work the same. NVMe and quantum drives do not fit. **(call)**
- The drive must be empty and working, and not part of an array. Otherwise the slot refuses it and says why.
- Putting it in or taking it out needs what other parts need: manage rights, and standing near.

**What is on it**

- The eight jobs, mail, contacts, the two levels, the list of blocked players and the address.
- Never items or fluids. It does not count towards the storage of the network.
- Its contents are saved with the world under the drive's id, as with storage drives. Only one copy of the item works.
- Its tooltip says that it is an OS drive, and gives its address and the number of jobs and mails.

**Without one**

- The computer starts and runs storage, crafting and relays as today. Messages also pass through it.
- It has no desktop, jobs, mail, contacts or comms address. Opening it shows its hardware.

**Moving it**

- In another computer, everything on it carries on there. Host names in its jobs then mean the plates of the new network.
- Breaking a tower drops the drive with everything on it. A rack server that is taken out keeps its drive inside.
- Taking it out of a running computer stops its jobs and messages at once. The computer keeps running, as with SATA drives. **(call)**
- Fitting it in a running computer counts as a start for `when computer starts`. **(call)**
- Whoever has the drive can read what is on it, as with a stolen storage drive. They cannot send in the old owner's name, because the sender is whoever placed the computer.

**Wear and loss**

- A drive does not wear in the OS slot, so it does not fail there.
- If the item burns or blows up, its jobs, mail and contacts are gone. NAS backups do not cover it.

**Back to an ordinary drive**

- An OS drive does not fit in a storage slot or a NAS.
- **Erase**, in the Settings program, asks first, then empties the drive and hands it to the player as an ordinary one with the wear it had. It needs manage rights and standing near.

**Existing worlds**

- The first time a computer that has jobs loads, it gets a free 4 GB hard drive in its OS slot with those jobs on it. This happens once. It also applies to a rack server kept as an item, when it is next fitted.
- Other computers start with an empty OS slot.

### Addresses

- The address of a computer is that of its OS drive, and moves with it. Contacts that others saved keep working.
- It looks like today's, `10.x.x.x`, and comes from the same series of numbers, so it is never the address of another device. An erased drive's address is not used again.
- The network map, router and switch screens show it for a computer that has an OS drive. Everything else, and a computer without one, keeps the address it shows today.
- A drive that is not in a running computer keeps its mail. Sending to it fails with "that computer is off".

### Whose computer it is

A computer belongs to the player who placed it, which is already saved. "Owner" below means that player. **(call)**

The owner of the network cannot be used for this. When two players' bases have a full link, both networks take the rights of the older one, so the other player's jobs would send in the wrong name. Rights such as view, manage and rewire still come from the network, as today.

A computer no player placed has no owner. It matches no one at the Owner level, and its messages say so.

### The comms map

Saved with the world. It holds what the route search needs and is not already saved:

- which computer holds each OS drive
- whether each computer, and each device that traffic passes through, was last seen on
- for each paired dish, whether a radio card last served it, and that card's range
- for each bound entangled link, whether its network last had qubits
- message-only links and requests for them

Loaded devices update it when something changes. A device that is removed leaves the map.

**What counts as a change for the worse.** The parts of a base unload in any order. If the generator goes first, a computer that is still loaded turns off, although nothing is wrong. The map must not record that. **(call)**

- Recorded at once: a player switches a computer off, removes a part or card, cuts a cable, breaks a device or ends a link.
- Recorded only if it lasts 5 seconds and every device joined to it by data or power cable is loaded: any other loss, such as power, heat or qubits.
- A change for the better is always recorded at once.

A base that is only partly loaded therefore keeps its last good state through a real power cut, until all of it is loaded. That is the trade-off already accepted for unloaded relays.

**Route rules**

- A message travels over data cable, relay links, quantum links and message-only links, through any number of bases.
- VLANs and routers separate messages as they separate items. **(call)**
- A relay link counts if both dishes were last seen served by a card, and lie within the range of the weaker card. Rain and thunder never block a message.
- A quantum link counts if either side was last seen with qubits. `link.otherDimensions` and `link.maxDistance` still apply.
- Only a quantum link joins two dimensions. The joins inside a quantum computer, and between it and the World Ports of the worlds it runs, count as cable. A stored world is therefore reached through its quantum computer. **(call)**
- Computers on one network need only the cable between them.

An existing world starts with an empty comms map, which fills as chunks load. Until then a relay that has not been seen does not count. **(call)**

### Message-only links

- Used when a player links their dish or entangled link to one on a network where they lack rewire rights.
- **Dish:** the player types the other dish's address on their own dish screen. Dishes of other players are never listed, because that would reveal where bases are. **(call)**
- **Entangled link:** the player uses the Link Tool on the other link, then on their own. The gesture exists, but today it is refused without rewire rights. For a message-only link it makes a request instead, and works in claimed land too, because nothing there changes until the other side accepts. **(call)**
- **Bases stay hidden.** The dish screen always answers "Request sent", even if the address is wrong or out of range, because a different answer would let someone narrow down where a base is. It says beforehand that nothing happens in those cases. **(call)**
- Both sides see only the other's name, owner and address, also once linked. They never see a position or distance, and a dish with a message-only link does not turn towards its partner. **(call)**
- One player can have five requests open. A request ends after seven days. **(call)**
- The other side gets a request. Anyone with rewire rights there accepts or declines it in the Comms program of any computer on that network. **(call)**
- Range, card and dimension rules are those of normal links. A dish or entangled link still has one partner, and each paired dish still uses one radio card.
- Either side can end the link at any time.
- Storage, power, jobs and rights never cross it.
- Links that exist today stay as they are. A player with rewire rights on both ends still makes a full link, even between two owners, because groups that share a base rely on it. **(call)**

### Mail

- Plain text for people, sent from the Comms program or by a job.
- It names the player who wrote it. Mail from a job names the computer and its owner.
- Anyone with view rights on the receiving computer can read it. Sending, deleting and changing settings need manage rights. **(call)**
- Text is shown exactly as typed. Formatting codes, links and click actions never work in it.
- A full inbox drops its oldest read mail. If all of it is unread, new mail is refused. One other owner can fill at most a quarter of an inbox. **(call)**
- The owner gets a chat line, at most one a minute for each computer, with the number of new messages. At login they get one line with the total. This does not use the away notices, so mail cannot push out a drive failure. **(call)**

### Signals

- One word of up to 32 letters, digits, `-` or `_`, in lower case.
- It starts every job on the receiving computer whose first line asks for that word. It carries nothing else.
- If no job there listens for the word, the send fails. The words are kept on the comms map, so this also holds for an unloaded computer. **(call)**
- If the receiver is not loaded, or the job is still running, the word waits. Each word waits once, however often it is sent, and runs once.
- A waiting word remembers who sent it. The level, blocks and mutes are checked again when it is about to run, so blocking someone also stops what they already sent. **(call)**
- Words that wait are dropped when a player switches the computer off or takes out its OS drive, or when no job listens for them any more. **(call)**
- A send counts as worked once the word is accepted. It does not say how the job went.

### Script

| Line | Meaning |
|---|---|
| `mail <to> <text>` | Sends mail |
| `send <to> <word>` | Sends a signal |
| `when message <word> do` | First line of a job started by a signal |

`<to>` is an address or the name of a contact on that computer's OS drive. Names follow the rules for host names and cannot look like an address. All three also exist as nodes, and typing suggests contacts. `if failed` and `if worked` work as after any step, and the reason goes in the job log.

```
# Main base
every 300 seconds do
  if iron_ingot in store < 64 then
    send ironfarm restock
  end
end
```

```
# Iron farm
when message restock do
  signal lever1 on
end
```

### Who can reach a computer

Set for each computer and kept on its OS drive, separately for mail and signals:

| Level | Who gets through |
|---|---|
| Owner | The owner and their computers |
| Users | Also players with any right on that network, and their computers |
| Everyone | Anyone with a route |
| Admin | Server operators and their computers. Only an operator can set or change this level. |

- Mail starts at Everyone and signals at Owner.
- A blocked player gets through at no level, for mail or signals. Blocking a player covers the computers they own. Operators' announcements cannot be blocked.
- The sender of typed mail is the player. The sender of a job's message is the owner of the computer that runs it.

### The Comms program

A program on the desktop with Inbox, Write and Contacts. The list of messages is at the left and the one being read beside it. Its layout is in the UI document.

- Requests for links appear at the top of the inbox with Accept and Decline.
- The two levels and the list of blocked players are in the Settings program.
- Read and unread belong to the computer, not to each reader. **(call)**
- The program says when the server keeps a message log.

### Why a message is refused

Tell the sender one of: no such computer, no route, a quantum link is needed, that computer is off, not accepting messages from you, inbox full, nothing listens for that word, sending too fast, muted, or comms are off.

A blocked sender sees "not accepting messages from you", the same as one below the level. "A quantum link is needed" appears only when the two are in different dimensions and no quantum link lies on any chain between them.

### Server settings

In `siliconics-synced.toml`:

| Setting | Default | What it does |
|---|---|---|
| `comms.mode` | `EVERYONE` | `EVERYONE`, `OPERATORS` or `OFF` |
| `comms.signalsBetweenOwners` | `true` | Whether signals may pass between different owners at all |
| `comms.mailLength` | 256 | Most characters in one mail |
| `comms.inboxSize` | 100 | Mails kept by each computer |
| `comms.sendsPerMinute` | 60 | Messages one computer may send |
| `comms.sendsPerMinuteOwner` | 240 | Messages all computers of one owner may send |
| `comms.log` | `false` | Whether the server keeps a log of messages |

The numbers are proposals. **(call)**

- `OPERATORS` lets only operators and their computers send. Everyone can still read.
- `OFF` hides the program and makes `mail` and `send` fail. Mail, contacts and links are kept.
- The log holds time, sender, receiver and text, in its own file with the server logs. It starts when the setting is turned on and contains nothing from before.

### Operator commands

| Command | What it does |
|---|---|
| `/siliconics comms announce <text>` | Puts a message from the server in every inbox, without a route |
| `/siliconics comms mute <player> [minutes]` | Stops a player and their computers from sending |
| `/siliconics comms unmute <player>` | Lifts that |
| `/siliconics comms links [player]` | Lists relay, quantum and message-only links with owner and place |
| `/siliconics comms cut <link>` | Ends one of them |

- An announcement is stored once and shown in all inboxes. The newest 20 are kept. **(call)**
- Operators have no command that reads mail.

## Art

- Item pictures are made by Neon (Gemini, through Antigravity) with Nano Banana 3, then brought to the 16 × 16 grid and palette of the other items. If that image model is not available, stop and ask; do not use another.
- An OS drive has its own picture in the inventory, so it is not mistaken for a storage drive. That makes four pictures: the two hard drives and the two SATA SSDs. **(call)**
- Everything is shown as a mock-up beside the current art before it goes in.

## Constraints

- OS drives are built and working before comms, because messages rest on them and they are useful alone.
- Existing saves load, and lose nothing. New data goes in its own files through `Saves`, with a format number.
- The route search runs only when something is sent, and an answer is kept until the map changes. An idle comms map costs nothing each tick.
- Every rule is checked on the server. Contacts, addresses and text from the client are never trusted.
- Routes, limits and script parsing belong in `core`, with plain unit tests, as the mod does elsewhere.
- Uncertain states fail safely: unknown means no route.

## How we know it works

**Unit tests:** script lines read and write back unchanged; route over cable, relay chain, quantum link and message-only link; no route across dimensions without a quantum link; VLANs separate; levels and blocking; both sending limits; full inbox.

**Game tests:**

- A tower with jobs from before this feature loads with a 4 GB drive in its OS slot and the same jobs, once only. A packed rack server does the same.
- A broken tower drops its OS drive, and the jobs, mail, contacts and address work in another computer.
- A computer without an OS drive runs storage, crafting and relays.
- The OS slot refuses a drive with items on it, and a storage slot and a NAS refuse an OS drive.
- A copy of an OS drive does nothing while the original is fitted.
- An OS drive adds no storage and does not wear.
- Mail arrives between two bases joined by relays, and between dimensions over a quantum link.
- Mail reaches a computer in an unloaded chunk.
- A signal to an unloaded computer runs its job once after loading, even if sent ten times.
- A message-only link shares no storage, power or rights.
- A stranger cannot start a job at the default settings.
- Two computers that signal each other stop at the sending limit.
- A relay that loses power while its whole base is loaded breaks the route.
- A base whose generator unloads before its computer can still be reached.
- With two players' bases fully linked, each player's jobs send in their own name.
- A dish request to a wrong address and one out of range get the same answer, and the dish screen sends no position of a message-only partner.
- Blocking a sender stops a signal that already waits.
- A world saved before this feature keeps its links and jobs.

**Guide:** new pages for the OS drive and for Messages; additions to Your First Computer, Parts of a Computer, Jobs, Relays, Entangled Links, When a Job Runs, What a Job Can Do and Settings for Server Owners. The practice course fits an OS drive before its lesson on jobs.

## Left to the builder

- How the map is stored and searched, and whether it reuses `NetGraph`.
- Names of classes, files and translation keys.
- Wording of refusals and chat lines.
- Order of the work, apart from OS drives coming first.

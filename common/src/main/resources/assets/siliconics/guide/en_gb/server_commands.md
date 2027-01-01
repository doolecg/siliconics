---
title: Commands for Operators
icon: job_monitor
category: world
order: 4
---
These commands are for operators of a server. Players cannot use them.

## Find what slows the server

`/siliconics profile` shows the time that each network takes in a tick. It also names the devices that take the most.

## Messages between computers

Start each of these with `/siliconics comms`.

| Then write | What it does |
|---|---|
| announce, and your text | Writes to every inbox |
| mute, and a player | Stops a player from sending. Add a number for so many minutes |
| unmute, and a player | Lets them send again |
| links | Lists links between bases. Add a player to see only theirs |
| cut, and a number | Ends the link with that number |

Example: `/siliconics comms mute Steve 30`

Operators may also open and change the [rights](page:router) of any network. The [server settings](page:server_settings) can turn that off.

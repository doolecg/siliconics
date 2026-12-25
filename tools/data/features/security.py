"""The access key, the intrusion kit and the words of the rights and break-in screens."""
from lib import item, shaped, text

item("access_key", "Access Key", hint="Use on a device or cable to set who may use its network")
item("intrusion_kit", "Intrusion Kit", hint="Use on a cable of another player's network to break in")

# The key is workshop work: iron, copper and quartz. The kit is datacentre work and needs netherite.
shaped("access_key", [" iq", " i ", "w  "], {"i": "minecraft:iron_ingot", "q": "minecraft:quartz", "w": "#c:wires/copper"})
shaped("intrusion_kit", [" e ", "rnr", "ici"], {"e": "chip_elite", "r": "rj45_plug", "n": "minecraft:netherite_ingot", "i": "minecraft:iron_ingot", "c": "network_chip"})

for key, value in {
    "right.view": "View", "right.insert": "Insert", "right.take": "Take", "right.craft": "Craft", "right.rewire": "Rewire", "right.manage": "Manage",
    "right.view.short": "V", "right.insert.short": "I", "right.take.short": "T", "right.craft.short": "C", "right.rewire.short": "R", "right.manage.short": "M",
    "access.title": "Rights", "access.tab.rights": "Rights", "access.tab.log": "Log", "access.everyone": "Everyone else", "access.team": "Team %s",
    "access.on": "This right is given", "access.off": "This right is not given", "access.remove": "Remove", "access.add": "Add", "access.name": "Player name",
    "access.owner.row": "Owner, has every right", "access.owner": "The owner always has every right", "access.unknown": "Nobody of that name has played here",
    "access.nothing": "No device of this network is loaded",
    "access.log.empty": "Nothing has happened yet", "access.log.ago": "Minutes ago: %s", "access.log.at": "At %s, %s, %s",
    "security.alert_start": "Someone is breaking into your network at %s, %s, %s",
    "security.alert_success": "A break-in has succeeded at %s, %s, %s",
    "security.log.added": "%s added %s", "security.log.removed": "%s removed %s",
    "security.log.granted": "%s gave %s the right: %s", "security.log.revoked": "%s took from %s the right: %s",
    "security.log.hack_start": "%s started breaking in", "security.log.hack_success": "%s has broken in",
    "security.log.hack_end": "The break-in by %s ended", "security.log.take": "%s took %s of %s", "security.log.slow": "%s slowed the network",
    "hack.title": "Intrusion Kit", "hack.look": "Look", "hack.take": "Take", "hack.slow": "Slow",
    "hack.connecting": "Connecting, seconds left: %s", "hack.connected": "Connected", "hack.ended": "The break-in has ended",
    "hack.take_ready": "Click a thing to take a stack", "hack.take_wait": "Next stack in %s s", "hack.slowing": "The network is slowed",
    "hack.slow_wait": "Slowing is possible again in %s s", "hack.stored": "Stored: %s", "hack.page": "%s of %s",
    "hack.off": "Hacking is turned off on this server", "hack.no_network": "There is no running network on this cable",
    "hack.no_owner": "This network has no owner and is open already", "hack.own": "This network belongs to you or your team",
    "hack.offline": "Its owner and their team are all away", "hack.no_cable": "Use the kit on a data cable",
    "hack.too_far": "You are too far from that network", "hack.wait": "This network was slowed too recently", "hack.full": "Your inventory is full",
}.items(): text(f"siliconics.{key}", value)

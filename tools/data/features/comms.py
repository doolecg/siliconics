"""The words of messages between computers: the Comms program, why a message is refused, links for messages only, and commands."""
from lib import MOD, text

for key, value in {
    "inbox": "Inbox", "inbox.new": "Inbox %s", "write": "Write", "contacts": "Contacts", "settings.tip": "Whose messages this computer takes",
    "empty": "No messages yet", "choose": "Click a message to read it", "loading": "Loading", "server": "Server", "nobody": "Unknown", "day": "Day %s",
    "reply": "Reply", "save": "Save contact", "block": "Block", "delete": "Delete",
    "block.tip": "Stops mail and signals from this player and all their computers. Settings can undo it",
    "by.player": "Written at %s", "by.job": "Sent by job %s of %s, at %s", "by.server": "To every computer on this server",
    "to": "To", "to.hint": "Contact or address", "text": "Message", "text.hint": "Write your message here", "send": "Send", "sent": "Sent",
    "letters": "%s of %s letters", "logged": "This server keeps a log of all messages",
    "contacts.none": "No contacts yet. Give an address a name below, and jobs can use it too",
    "contact.name.field": "Name", "contact.address.field": "Address", "contact.save": "Save", "contact.remove": "Remove", "contact.saved": "Saved %s",
    "contact.name": "This name cannot be used. It must not look like an address", "contact.address": "An address has four numbers, such as 10.0.1.42",
    "contact.many": "There is room for %s contacts", "blocked": "%s is blocked",

    "access": "Messages from others", "mail": "Mail", "signals": "Signals", "mail.tip": "Who may write to this computer", "signals.tip": "Who may start jobs on this computer",
    "level.owner": "Owner", "level.owner.tip": "Whoever placed this computer, and their other computers",
    "level.users": "Users", "level.users.tip": "Also players with any right on this network, and their computers",
    "level.everyone": "Everyone", "level.everyone.tip": "Any computer that a chain of links leads from",
    "level.admin": "Admin", "level.admin.tip": "Operators of the server and their computers. Only they can choose or change this",
    "blocked_players": "Blocked players", "blocked.none": "Nobody is blocked", "unblock": "Unblock",

    "refused.no_contact": "There is no contact with that name", "refused.no_computer": "No computer has that address", "refused.no_route": "No chain of links leads to that computer",
    "refused.needs_quantum": "That computer is in another dimension. Only entangled links lead there", "refused.is_off": "That computer is off",
    "refused.not_accepted": "That computer does not take messages from you", "refused.inbox_full": "The inbox there is full", "refused.no_listener": "No job there waits for that word",
    "refused.too_fast": "Too many messages. Wait a moment", "refused.muted": "An operator has stopped you from sending messages",
    "refused.operators_only": "Only operators can send messages on this server", "refused.comms_off": "Messages are turned off on this server",

    "ask": "%s asks for a link to %s", "ask.more": "%s asks for a link to %s (%s more)", "ask.name": "The dish or link is called %s",
    "ask.tip": "It carries messages only. Neither side shares storage, power or rights, or sees where the other is",
    "ask.accept": "Accept", "ask.decline": "Decline", "ask.accepted": "The link is made", "ask.declined": "Declined",
    "ask.sent": "Request sent. The owner of the other link can accept it", "ask.address": "An address has four numbers, such as 10.0.1.42",
    "ask.many": "You have five open requests. Take one back first", "ask.taken": "One of the two has a partner already", "ask.far": "Out of range",
    "ask.gone": "That request has ended",

    "new": "%s new message at %s", "news": "%s new messages at %s", "at": "%s (%s)", "unread": "You have %s unread message", "unreads": "You have %s unread messages",
    "announced": "The server has sent a message to your computers",

    "command.announced": "The message is in every inbox", "command.muted": "%s can no longer send messages", "command.muted_for": "%s cannot send messages for %s minutes",
    "command.unmuted": "%s can send messages again", "command.not_muted": "%s was not muted",
    "command.links": "Links between dishes and entangled links: %s", "command.link": "%s: %s, %s and %s", "command.end": "%s at %s %s %s in %s",
    "command.cut": "Link %s has ended", "command.no_link": "There is no link %s",
    "link.relay": "relay", "link.quantum": "quantum link", "link.relay_messages": "relay for messages only", "link.quantum_messages": "quantum link for messages only",
}.items():
    text(f"{MOD}.comms.{key}", value)

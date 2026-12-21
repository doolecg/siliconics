"""The words of the jobs of a computer: the screen, its nodes, the log, and what is wrong with a script."""
from lib import text

for key, value in {
    "title": "Jobs", "heading": "%s, %s", "clock": "Day %s, %s", "board": "Parts",
    "nodes": "Nodes", "nodes.tip": "Put the job together from nodes", "script": "Script", "script.tip": "Write the job as text",
    "script.hint": "every 10 seconds do\n  move 64 iron_ingot from store to chest1\nend",
    "example": "Example", "example.tip": "Writes an example as the first empty job",
    "help": "Help", "help.tip": "Saves the job and opens the guide, with a first script and examples to copy",
    "hosts": "Hosts", "hosts.tip": "The port plates a job can name", "hosts.none": "No port plate has a name yet. Click one and name it",
    "run": "Run now", "run.tip": "Runs the job once, whatever its time", "undo": "Undo", "clear": "Clear", "new": "New job",
    "job": "Job %s", "job.empty": "Empty",
    "up": "Up", "down": "Down", "delete": "Delete", "add": "Add a step", "yes": "yes", "no": "no",
    "cannot_draw": "The nodes cannot be drawn until the script can be read. Open Script to mend it, or click Undo",
    "empty": "Click New job to start, or Example to see one", "comment": "A note for people. The computer skips it",
    "off": "The computer is off", "next": "Runs next: %s", "otherwise": "Otherwise:", "all": "all", "mb": "%s mB",

    "state.empty": "Nothing to run", "state.ready": "Has not run yet", "state.running": "Running", "state.done": "Last run worked (exit 0)",
    "state.failed": "Last run failed (exit 1)", "state.broken": "Cannot be read",

    "kind.move": "Move", "kind.move.tip": "Moves items or fluids between hosts and storage", "kind.craft": "Craft", "kind.craft.tip": "Orders a craft",
    "kind.keep": "Keep", "kind.keep.tip": "Tops a place up to an amount", "kind.if": "If", "kind.if.tip": "Goes one way or the other",
    "kind.signal": "Signal", "kind.signal.tip": "Switches the redstone signal of a host", "kind.say": "Say", "kind.say.tip": "Writes in the log or on the warning monitor",
    "kind.note": "Note", "kind.note.tip": "A note for people. One at the top names the job",

    "field.kind": "Runs", "field.count": "Every", "field.unit": "Unit", "field.time": "At", "field.day": "Day", "field.host": "Host", "field.state": "Signal",
    "field.note": "Note", "field.amount": "Amount", "field.thing": "Item, #tag or *", "field.from": "From", "field.to": "To", "field.in": "In",
    "field.say": "Where", "field.text": "Text", "field.test": "If", "field.compare": "Is", "field.number": "Amount",

    "option.every": "On the clock", "option.boot": "At start", "option.lit": "On a signal",
    "option.tick": "ticks", "option.second": "seconds", "option.hour": "hours", "option.day": "days", "option.week": "weeks",
    "option.on": "on", "option.off": "off", "option.echo": "Log", "option.warn": "Warning",
    "option.count": "Amount", "option.signal": "Signal", "option.worked": "Worked", "option.failed": "Failed",

    "unit.tick": "tick", "unit.ticks": "ticks", "unit.second": "second", "unit.seconds": "seconds", "unit.hour": "hour", "unit.hours": "hours",
    "unit.day": "day", "unit.days": "days", "unit.week": "week", "unit.weeks": "weeks",

    "node.every": "Every %s", "node.everys": "Every %2$s %1$s", "node.boot": "At start", "node.lit": "On a signal", "node.day_at": "day %s at %s", "node.at": "at %s",
    "node.move": "Move %s", "node.craft": "Craft %s", "node.keep": "Keep %s", "node.on": "Switch on", "node.off": "Switch off", "node.warn": "Warn", "node.echo": "Log",
    "node.if": "If %s %s", "node.if_on": "If signal on", "node.if_off": "If signal off", "node.if_worked": "If it worked", "node.if_failed": "If it failed",
    "node.in": "in %s", "node.before": "the step before", "node.way": "%s to %s",

    "when.day": "%s at %s.", "when.week": "%s on day %s at %s.", "when.lit": "When %s gets a redstone signal.", "when.next": "%s Next: %s.",

    "what.any": "of anything", "what.mod": "of anything from %s", "what.tag": "of any #%s", "place.store": "storage", "place.side": "%s (%s)",

    "do.move": "Move %s %s from %s to %s.", "do.craft": "Craft %s %s.", "do.keep": "Keep %s %s in %s.",
    "do.if.less": "If %s in %s is below %s:", "do.if.more": "If %s in %s is above %s:", "do.if.at_most": "If %s in %s is %s or less:",
    "do.if.at_least": "If %s in %s is %s or more:", "do.if.same": "If %s in %s is exactly %s:", "do.if.not": "If %s in %s is not %s:",
    "do.if.lit": "If %s has a redstone signal:", "do.if.dark": "If %s has no redstone signal:",
    "do.if.worked": "If the step before worked:", "do.if.failed": "If the step before failed:",
    "do.on": "Switch the signal of %s on.", "do.off": "Switch the signal of %s off.", "do.warn": "Warn \"%s\".", "do.echo": "Write \"%s\" in the log.",

    "log": "%s  job %s: %s", "log.empty": "The log is empty", "log.moved": "Moved %s", "log.moved_fluid": "Moved %s mB", "log.nothing": "Nothing moved", "log.full": "Nothing moved: the network links were full", "log.no_route": "Nothing moved: no cable joins the two blocks",
    "log.no_host": "No host is called %s", "log.no_signal": "%s cannot give a redstone signal", "log.on": "%s is on", "log.off": "%s is off", "log.craft": "Started crafting %s %s", "log.already": "%s is being crafted already",
    "log.cannot": "Cannot craft %s", "log.lacks": "Cannot craft %s without more %s",

    "problem.line": "Line %s: %s", "problem.blank": "Fill in every field", "problem.long": "A job can have %s letters at most",
    "problem.schedule": "\"%s\" is no time. Start with every 10 seconds do, every day at 6:30 do, when computer starts do or when signal lever1 do",
    "problem.when": "\"%s\" cannot start a job. Write when computer starts, or when signal and a host",
    "problem.unit": "\"%s\" is no unit. Use ticks, seconds, hours, days or weeks",
    "problem.too_fast": "A job cannot run more often than every %s ticks",
    "problem.day": "\"%s\" is no day of the week. Days are 1 to 7", "problem.time": "\"%s\" is no time of day. Write one such as 6:30 or 18:00",
    "problem.second": "Only the first line says when. \"%s\" needs a job of its own",
    "problem.else": "This else belongs to no if", "problem.no_end": "An if has no end", "problem.after_end": "The job ended before \"%s\". Remove an end, or start another job",
    "problem.deep": "Conditions can lie %s deep at most", "problem.extra": "The line should end before \"%s\"",
    "problem.command": "There is no command \"%s\". Use move, craft, keep, signal, echo, warn or if",
    "problem.thing": "\"%s\" is no item. Write an id such as iron_ingot, a tag such as #ingots, or *",
    "problem.unknown": "There is nothing called %s",
    "problem.exact": "\"%s\" could be many things. Crafting needs one item",
    "problem.number": "\"%s\" is no amount from 1 to 1000000",
    "problem.host": "\"%s\" cannot be the name of a host", "problem.side": "\"%s\" is no side. Use top, bottom, north, south, east or west",
    "problem.same": "Both ends are %s",
    "problem.compare": "Expected <, >, <=, >=, = or != instead of \"%s\"", "problem.on_off": "Expected on or off instead of \"%s\"",
    "problem.text": "Write something after %s",
    "problem.expected.from": "Expected \"from\" instead of \"%s\"", "problem.expected.to": "Expected \"to\" instead of \"%s\"",
    "problem.expected.in": "Expected \"in\" instead of \"%s\"", "problem.expected.then": "Expected \"then\" instead of \"%s\"",
    "problem.expected.starts": "Expected \"starts\" instead of \"%s\"", "problem.expected.day": "Expected \"day\" instead of \"%s\"",
    "problem.ends.word": "The line ends too early. \"%s\" comes next",
    "problem.ends.schedule": "Start with a time", "problem.ends.when": "Write computer starts, or signal and a host, after \"%s\"",
    "problem.ends.every": "Write how often after \"%s\", such as 10 seconds", "problem.ends.unit": "Write ticks, seconds, hours, days or weeks after \"%s\"",
    "problem.ends.day": "Write a day from 1 to 7 after \"%s\"", "problem.ends.time": "Write a time such as 6:30 after \"%s\"",
    "problem.ends.command": "The line needs a command after \"%s\"", "problem.ends.host": "Write the name of a host or store after \"%s\"",
    "problem.ends.thing": "Write an item after \"%s\"", "problem.ends.compare": "Write a comparison after \"%s\", such as < 64",
    "problem.ends.number": "Write a number after \"%s\"", "problem.ends.on_off": "Write on or off after \"%s\"",
}.items():
    text(f"siliconics.tasks.{key}", value)

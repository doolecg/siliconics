package dev.siliconics.core.cron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.siliconics.core.cron.Typing.Edited;
import dev.siliconics.core.cron.Typing.Next;
import dev.siliconics.core.cron.Typing.Slot;
import java.util.List;
import org.junit.jupiter.api.Test;

class TypingTest {
    private static Next line(String line) {
        String text = "# note\nevery 5 seconds do\n  " + line;
        return Typing.next(text, text.length());
    }
    private static void words(Next next, String... words) {
        assertEquals(Slot.NONE, next.slot());
        assertEquals(List.of(words), next.words());
    }
    private static Next first(String line) { return Typing.next(line, line.length()); }

    @Test void startsWithATime() {
        words(first(""), "every", "when");
        words(first("every 5 "), "ticks", "seconds", "hours", "days", "weeks");
        words(first("every 5 seconds "), "do");
        words(first("every day "), "at", "do");
        words(first("every day at "));
        words(first("every day at 6:30 "), "do");
        words(first("every week "), "on", "at", "do");
        words(first("every week on "), "day");
        words(first("every week on day "));
        words(first("every week on day 3 "), "at", "do");
        words(first("when computer "), "starts");
        assertEquals(Slot.HOST, first("when signal ").slot());
        words(first("when message "));
        words(first("when message restock "), "do");
    }

    @Test void knowsWhatAStepNeeds() {
        assertTrue(line("").words().contains("move"));
        assertEquals("mo", line("mo").typed());
        assertEquals(new Next(Slot.ITEM, List.of("fluid"), "iron"), line("move 64 iron"));
        assertEquals(Slot.ITEM, line("move ").slot());
        words(line("move 64 iron_ingot "), "from");
        assertEquals(Slot.PLACE, line("move 64 iron_ingot from ").slot());
        words(line("move 64 iron_ingot from store "), "to");
        assertEquals(new Next(Slot.PLACE, List.of(), "che"), line("move iron_ingot from store to che"));
        assertEquals(Slot.FLUID, line("move 1000 fluid wa").slot());
        assertEquals(Slot.ITEM, line("craft 8 ").slot());
        words(line("craft 8 torch "));
        assertEquals(Slot.PLACE, line("keep 8 torch in ").slot());
        assertEquals(Slot.HOST, line("signal ").slot());
        words(line("signal lamp1 "), "on", "off");
        assertEquals(Slot.CONTACT, line("send ").slot());
        assertEquals("iro", line("mail iro").typed());
        words(line("send ironfarm "));
        words(line("echo move "));
        words(line("# move "));
    }

    @Test void knowsWhatAConditionNeeds() {
        assertEquals(Slot.ITEM, line("if ").slot());
        words(line("if coal "), "in");
        assertEquals(Slot.PLACE, line("if coal in ").slot());
        words(line("if coal in store "), "<", ">", "<=", ">=", "=", "!=");
        words(line("if coal in store < "));
        words(line("if coal in store < 8 "), "then");
        words(line("if coal < 8 "), "then");
        words(line("if failed "), "then");
        assertEquals(Slot.HOST, line("if signal ").slot());
        words(line("if signal lever1 on "), "then");
    }

    @Test void looksOnlyAtTheLineOfTheCursor() {
        String text = "every hour do\n  move 8 co from store\nend";
        assertEquals(new Next(Slot.ITEM, List.of("fluid"), "co"), Typing.next(text, text.indexOf("co") + 2));
    }

    @Test void setsLinesIn() {
        String text = "every hour do\n  if failed then";
        assertEquals("\n    ", Typing.lineBreak(text, text.length()));
        assertEquals("\n  ", Typing.lineBreak(text, 13));
        Edited e = Typing.align(text + "\n    end", text.length() + 8);
        assertEquals(text + "\n  end", e.text());
        assertEquals(e.text().length(), e.cursor());
    }

    @Test void addsStepsWhereTheyCanStand() throws Problem {
        String text = "every 10 seconds do\nend";
        // The cursor starts at the very end, below which nothing can come.
        Edited one = Typing.insert(text, text.length(), "if iron_ingot in store < 64 then");
        assertEquals("every 10 seconds do\n  if iron_ingot in store < 64 then\n    \n  end\nend", one.text());
        Edited two = Typing.insert(one.text(), one.cursor(), "warn Low on iron");
        assertEquals("every 10 seconds do\n  if iron_ingot in store < 64 then\n    warn Low on iron\n  end\nend", two.text());
        Edited three = Typing.insert(two.text(), two.text().length(), "craft 8 torch");
        assertEquals("every 10 seconds do\n  if iron_ingot in store < 64 then\n    warn Low on iron\n  end\n  craft 8 torch\nend", three.text());
        assertEquals(three.text(), Task.parse(three.text()).orElseThrow().script());
        Edited top = Typing.insert(text, 0, "echo Hi");
        assertEquals("every 10 seconds do\n  echo Hi\nend", top.text());
        assertEquals(top.text().indexOf("Hi") + 2, top.cursor());
    }
}

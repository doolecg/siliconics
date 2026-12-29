package dev.siliconics.core.cron;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TaskTest {
    private static final String WHOLE = """
            every 2 days at 6:30 do
              # in the morning
              move 64 iron_ingot from store to chest1:top
              if failed then
                warn Out of iron
              else
                move all #ingots from chest1 to store
                if signal lever1 off then
                  signal lamp1 on
                end
              end
              if fluid water in tank1 >= 4000 then
                craft 8 create:shaft
              end
              keep 16 torch in chest1
              mail 10.0.1.42 Out of coal, at the north smelter
              send ironfarm restock_2
              echo done
            end""";

    private static Task read(String script) throws Problem { return Task.parse(script).orElseThrow(); }
    private static void fails(String key, int line, String script) {
        Problem p = assertThrows(Problem.class, () -> Task.parse(script), script);
        assertEquals(key, p.key());
        assertEquals(line, p.line(), script);
    }
    private static Task.When when(String line) throws Problem { return Task.trigger(line); }

    @Test void writesWhatItReads() throws Problem {
        assertEquals(WHOLE, read(WHOLE).script());
        assertEquals(read(WHOLE), read(read(WHOLE).script()));
    }

    @Test void readsItemsWithANumber() throws Problem {
        assertEquals("minecraft:wool:14", crafted("wool:14"));
        assertEquals("minecraft:wool:14", crafted("minecraft:wool:14"));
        assertEquals("create:shaft:2", crafted("create:shaft:2"));
        assertEquals("create:shaft", crafted("create:shaft"));
        assertEquals("c:ingots", crafted("#ingots"));
        fails("thing", 2, "every second do\nmove 1 minecraft:wool:red from store to chest1");
        fails("thing", 2, "every second do\nmove 1 #wool:14:3 from store to chest1");
    }
    private static String crafted(String item) throws Problem {
        String line = "every second do\nmove 1 " + item + " from store to chest1";
        return ((Task.Move) ((Task.Do) read(line).steps().getFirst()).command()).what().name();
    }

    @Test void readsTimes() throws Problem {
        assertEquals(10, ((Task.Every) when("every 10 ticks do")).period());
        assertEquals(20, ((Task.Every) when("every second do")).period());
        assertEquals(3_000, ((Task.Every) when("every 3 hours")).period());
        // Six in the morning is tick 0, and a day has 24,000.
        assertEquals(0, ((Task.Every) when("every day at 6 do")).first());
        assertEquals(6_000 + 2 * 24_000, ((Task.Every) when("every week on day 3 at 12:00 do")).first());
        assertEquals(7 * 24_000, ((Task.Every) when("every week do")).period());
        assertInstanceOf(Task.Boot.class, when("when computer starts do"));
        assertEquals(new Task.Lit("lever1"), when("when signal Lever1 do"));
        assertEquals(new Task.Heard("restock"), when("when message Restock do"));
        assertEquals("when message restock do", Task.line(when("when message restock")));
    }

    @Test void knowsTheClock() {
        assertEquals(new Clock.Moment(1, 6, 0), Clock.at(0));
        assertEquals(new Clock.Moment(2, 0, 0), Clock.at(18_000));
        assertEquals(2, Clock.at(7 * 24_000).week());
        assertEquals(1, Clock.at(7 * 24_000).dayOfWeek());
        assertEquals(24_000, Clock.next(0, 0, 24_000));
        assertEquals(0, Clock.next(-1, 0, 24_000));
        for (int m = 0; m < 60; m++) assertEquals(new Clock.Moment(1, 7, m), Clock.at(Clock.tick(7, m)));
    }

    @Test void theLastEndMayBeLeftOut() throws Problem { assertEquals(1, read("every second do\necho hello").steps().size()); }
    @Test void notesAloneAreNoTask() throws Problem { assertTrue(Task.parse("\n# later\n").isEmpty()); }

    @Test void saysWhatIsWrongAndWhere() {
        fails("schedule", 1, "move 1 stick from store to a");
        fails("unit", 1, "every monday do");
        fails("too_fast", 1, "every tick do");
        fails("time", 1, "every day at 25:00 do");
        fails("day", 1, "every week on day 8 do");
        fails("command", 3, "every second do\n\nmvoe 1 stick from store to a\nend");
        fails("no_end", 2, "every second do\nif worked then");
        fails("else", 2, "every second do\nelse\nend");
        fails("after_end", 3, "every second do\nend\necho late");
        fails("expected.to", 2, "every second do\nmove 1 stick from store into a\nend");
        fails("extra", 2, "every second do\ncraft 1 stick now\nend");
        fails("second", 2, "every second do\nevery second do\nend");
        fails("same", 2, "every second do\nmove stick from a to a");
        fails("exact", 2, "every second do\ncraft 1 #planks");
        fails("ends.contact", 2, "every second do\nmail");
        fails("text", 2, "every second do\nmail alex");
        fails("address", 2, "every second do\nmail 10.0.0.300 hello");
        fails("contact", 2, "every second do\nmail store hello");
        fails("ends.message", 2, "every second do\nsend alex");
        fails("message", 2, "every second do\nsend alex go!");
        fails("message", 1, "when message " + "a".repeat(33) + " do");
        fails("extra", 2, "every second do\nsend alex go now");
        fails("deep", 8, "every second do" + "\nif worked then".repeat(8));
    }

    @Test void runsOneSideOfACondition() throws Problem {
        List<Program.Op> ops = Program.of(read("every second do\nif worked then\necho a\nelse\necho b\nend\necho c\nend"));
        assertEquals(5, ops.size());
        assertEquals(3, ((Program.Unless) ops.get(0)).to());
        assertEquals(4, ((Program.Jump) ops.get(2)).to());
        // Without an else it goes straight on.
        assertEquals(2, ((Program.Unless) Program.of(read("every second do\nif worked then\necho a\nend\necho c")).get(0)).to());
    }

    @Test void changesSteps() throws Problem {
        Task t = read("every second do\nif worked then\necho a\nend\necho c\nend");
        t = Edit.insert(t, List.of(0, 1, 0), Task.step("echo b"));
        t = Edit.replace(t, List.of(0), Task.step("if failed then"));
        t = Edit.move(t, List.of(1), -1);
        assertEquals("every second do\n  echo c\n  if failed then\n    echo a\n  else\n    echo b\n  end\nend", t.script());
        assertEquals(Task.step("echo b"), Edit.at(t, List.of(1, 1, 0)));
        t = Edit.remove(t, List.of(1, 0, 0));
        assertFalse(t.script().contains("echo a"));
    }
}

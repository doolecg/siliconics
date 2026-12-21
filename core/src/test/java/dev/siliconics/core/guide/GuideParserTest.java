package dev.siliconics.core.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.siliconics.core.guide.GuideBlock.Bullets;
import dev.siliconics.core.guide.GuideBlock.Heading;
import dev.siliconics.core.guide.GuideBlock.Paragraph;
import dev.siliconics.core.guide.GuideBlock.Picture;
import dev.siliconics.core.guide.GuideBlock.Recipe;
import dev.siliconics.core.guide.GuideBlock.Scene;
import dev.siliconics.core.guide.GuideBlock.Table;
import java.util.List;
import org.junit.jupiter.api.Test;

class GuideParserTest {
    private static final String HEAD = """
            ---
            title: Cables
            icon: cat5e_cable
            category: network
            order: 10
            items: cat5e_cable, minecraft:redstone
            ---
            """;

    private static GuidePage parse(String body) { return GuideParser.parse("cables.md", HEAD + body); }

    @Test void parsesEveryElement() {
        GuidePage page = parse("""
                ## Laying **it**
                A cable joins two ports, see [the switch page](page:switches)
                and [the switch](item:switch_8). {item:crimper}

                - first
                - second **thing**
                  carried on

                1. one
                2. two

                {recipe:cat5e_cable}
                {recipeid:insulation_from_wool}
                {picture:block/switch_8 64x32}
                {scene:first_cable}

                | Cable | Speed |
                |---|---|
                | Cat5e | 1 Gb |
                """);
        assertEquals("Cables", page.title());
        assertEquals("siliconics:cat5e_cable", page.icon());
        assertEquals("network", page.category());
        assertEquals(10, page.order());
        assertEquals(List.of("siliconics:cat5e_cable", "minecraft:redstone"), page.items());
        List<GuideBlock> blocks = page.blocks();
        assertEquals(new Heading(2, List.of(Span.text("Laying ", false), Span.text("it", true))), blocks.get(0));
        assertEquals(new Paragraph(List.of(Span.text("A cable joins two ports, see ", false), Span.page("the switch page", "switches", false), Span.text(" and ", false),
                Span.item("the switch", "siliconics:switch_8", false), Span.text(". ", false), Span.icon("siliconics:crimper"))), blocks.get(1));
        assertEquals(new Bullets(false, List.of(List.of(Span.text("first", false)), List.of(Span.text("second ", false), Span.text("thing", true), Span.text(" carried on", false)))), blocks.get(2));
        assertEquals(new Bullets(true, List.of(List.of(Span.text("one", false)), List.of(Span.text("two", false)))), blocks.get(3));
        assertEquals(new Recipe(false, "siliconics:cat5e_cable"), blocks.get(4));
        assertEquals(new Recipe(true, "siliconics:insulation_from_wool"), blocks.get(5));
        assertEquals(new Picture("siliconics:textures/block/switch_8.png", 64, 32), blocks.get(6));
        assertEquals(new Scene("first_cable"), blocks.get(7));
        assertEquals(new Table(List.of(List.of(cell("Cable"), cell("Speed")), List.of(cell("Cat5e"), cell("1 Gb")))), blocks.get(8));
        assertEquals(9, blocks.size());
        assertTrue(page.plainText().contains("A cable joins two ports"));
    }

    private static List<Span> cell(String text) { return List.of(Span.text(text, false)); }

    /** Line 8 is the first line of the body. */
    @Test void keepsAScriptAsItIs() {
        GuidePage page = parse("Like this:\n```\n# Stock\nif a < 4 then\n  move *\nend\n```\nDone.\n");
        assertEquals(new GuideBlock.Code(List.of("# Stock", "if a < 4 then", "  move *", "end")), page.blocks().get(1));
        assertEquals(3, page.blocks().size());
    }

    private static void refuses(String body, int line, String what) {
        GuideSyntaxException e = assertThrows(GuideSyntaxException.class, () -> parse(body));
        assertTrue(e.getMessage().startsWith("cables.md:" + line + ": "), e.getMessage());
        assertTrue(e.getMessage().contains(what), e.getMessage());
    }

    @Test void unknownElementNamesTheLine() {
        refuses("Fine.\n\n{video:x}\n", 10, "video");
        refuses("### Too deep\n", 8, "heading");
        refuses("Fine.\nSome `code here.\n", 9, "`");
        refuses("Fine.\n```\nmove\n", 9, "```");
        refuses("> A quote\n", 8, ">");
        refuses("An *italic* word\n", 8, "*");
        refuses("A **bold word\n", 8, "**");
        refuses("A [link](https://example.org)\n", 8, "page:");
        refuses("A [broken link\n", 8, "[");
        refuses("![image](x.png)\n", 8, "![");
        refuses("<br>\n", 8, "<");
        refuses("* star list\n", 8, "*");
        refuses("| a | b |\n|---|---|\n| only one |\n", 10, "columns");
        refuses("| a | b |\n| c | d |\n", 9, "|---|");
        refuses("{recipe:cat5e_cable} and words\n", 8, "own line");
        refuses("{picture:block/switch_8 wide}\n", 8, "size");
        refuses("Words {item:}\n", 8, "item");
    }

    @Test void frontMatterIsStrict() {
        assertThrows(GuideSyntaxException.class, () -> GuideParser.parse("a.md", "No front matter"));
        GuideSyntaxException missing = assertThrows(GuideSyntaxException.class, () -> GuideParser.parse("a.md", "---\ntitle: A\nicon: hdd\norder: 1\n---\n"));
        assertTrue(missing.getMessage().contains("category"), missing.getMessage());
        GuideSyntaxException unknown = assertThrows(GuideSyntaxException.class, () -> GuideParser.parse("a.md", "---\ntitle: A\ncolour: red\n---\n"));
        assertTrue(unknown.getMessage().startsWith("a.md:3: "), unknown.getMessage());
        GuideSyntaxException order = assertThrows(GuideSyntaxException.class, () -> GuideParser.parse("a.md", "---\ntitle: A\norder: first\n---\n"));
        assertTrue(order.getMessage().startsWith("a.md:3: "), order.getMessage());
    }

    @Test void windowsLineEndingsReadTheSame() {
        assertEquals(parse("One\ntwo\n\n- a\n"), GuideParser.parse("cables.md", (HEAD + "One\ntwo\n\n- a\n").replace("\n", "\r\n")));
    }

    @Test void searchRanksTitleAboveText() {
        GuidePage cables = parse("Use a switch to split a run.\n");
        GuidePage switches = GuideParser.parse("switches.md", "---\ntitle: Switches\nicon: switch_8\ncategory: network\norder: 2\nitems: switch_8\n---\nPorts.\n");
        java.util.Map<String, GuidePage> pages = new java.util.LinkedHashMap<>();
        pages.put("cables", cables);
        pages.put("switches", switches);
        java.util.function.Function<String, String> names = id -> id.equals("siliconics:switch_8") ? "8-port Switch" : id.equals("siliconics:cat5e_cable") ? "Cat5e Cable" : id;
        assertEquals(List.of("switches", "cables"), GuideSearch.find(pages, "SWITCH", names));
        assertEquals(List.of("switches"), GuideSearch.find(pages, "8-port", names));
        assertEquals(List.of("cables"), GuideSearch.find(pages, "cat5e split", names));
        assertEquals(List.of(), GuideSearch.find(pages, "quantum", names));
        assertEquals(List.of("cables", "switches"), GuideSearch.find(pages, "  ", names));
    }
}

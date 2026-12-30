package dev.siliconics.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.comms.Comms;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.core.comms.Mail;
import dev.siliconics.core.cron.Clock;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.cron.Typing;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/** Mail to and from other computers, and the names this one knows them by. */
final class CommsApp extends App {
    private enum View { INBOX, WRITE, COMPUTERS, CONTACTS }
    /** A line of the two lists, and the strip that asks for a link. */
    private static final int ROW = 14, STRIP = Layout.STATUS;
    /** The room the longest address takes. */
    private static final int ADDRESS = 90;

    private View view = View.INBOX;
    private int scroll, textScroll, bar;
    /** The message that is open, which the server may not have sent yet, or 0. */
    private long chosen;
    /** What is typed, kept while the window is laid out again. */
    private String to = "", text = "", name = "", address = "";
    /** The address of the computer that is marked in the list. */
    private String marked = "";
    private @Nullable Suggest suggest;
    private @Nullable TextField field;
    /** Where the keys go after the click that opened this view, because a button keeps them once it was pressed. */
    private @Nullable GuiEventListener typing;
    private @Nullable MultiLineEditBox box;
    /** The answers of the server that were there already when this view opened. */
    private int heard = -1;
    private boolean sending;

    /** Where the lists and boxes of this view start and how high they are. */
    private int bodyY, bodyH, listW;

    CommsApp(DesktopScreen os) { super(os); }

    @Override Component figure() { return Component.literal(menu.address); }

    // ------------------------------------------------------------------ widgets
    private UiButton tab(Component label, Runnable press) {
        int wide = font.width(label) + 10;
        UiButton made = os.put(bar, y, wide, Layout.BUTTON, label, press);
        bar += wide + Layout.SPLIT;
        return made;
    }
    private void show(View next) {
        view = next;
        scroll = 0;
        heard = menu.answers;
        os.rebuild();
    }
    private Component inboxTab() { return menu.unread == 0 ? Text.of("comms.inbox") : Text.of("comms.inbox.new", menu.unread); }
    private boolean asked() { return view == View.INBOX && !menu.asks.isEmpty(); }

    @Override void build() {
        suggest = null;
        if (heard < 0) heard = menu.answers;
        bar = x;
        tab(inboxTab(), () -> show(View.INBOX)).on(() -> view == View.INBOX).label(this::inboxTab);
        tab(Text.of("comms.write"), () -> show(View.WRITE)).on(() -> view == View.WRITE);
        tab(Text.of("comms.computers"), () -> show(View.COMPUTERS)).on(() -> view == View.COMPUTERS).tip(() -> List.of(Text.of("comms.computers.tip")));
        tab(Text.of("comms.contacts"), () -> show(View.CONTACTS)).on(() -> view == View.CONTACTS);
        tab(Text.of("os.app.settings"), () -> os.show(DesktopMenu.App.SETTINGS)).tip(() -> List.of(Text.of("comms.settings.tip")));
        bodyY = y + Layout.BUTTON + Layout.GAP + (asked() ? STRIP + Layout.GAP : 0);
        bodyH = y + h - Layout.BUTTON - Layout.GAP - bodyY;
        switch (view) {
            case INBOX -> inbox();
            case WRITE -> write();
            case COMPUTERS -> computers();
            case CONTACTS -> contacts();
        }
    }

    private void inbox() {
        listW = w * 2 / 5;
        if (asked()) {
            DesktopMenu.Ask first = menu.asks.getFirst();
            Component yes = Text.of("comms.ask.accept"), no = Text.of("comms.ask.decline");
            int yesW = font.width(yes) + 10, noW = font.width(no) + 10, top = y + Layout.BUTTON + Layout.GAP + (STRIP - Layout.BUTTON) / 2, right = x + w - 2;
            os.put(right - noW, top, noW, Layout.BUTTON, no, () -> answer(first, false)).usable(first::mine);
            os.put(right - noW - Layout.SPLIT - yesW, top, yesW, Layout.BUTTON, yes, () -> answer(first, true)).usable(first::mine);
        }
        bar = x;
        int foot = y + h - Layout.BUTTON;
        foot(foot, "comms.reply", this::reply).usable(() -> open() != null && !server());
        foot(foot, "comms.save", this::save).usable(() -> open() != null && !server() && !open().address().isEmpty());
        foot(foot, "comms.block", () -> { if (menu.disk != null) menu.send(DesktopMenu.BLOCK, buf -> { buf.writeUUID(menu.disk); buf.writeVarLong(chosen); }); })
                .usable(() -> open() != null && !server() && !menu.reading.own() && !open().player().isEmpty()).tip(() -> List.of(Text.of("comms.block.tip")));
        foot(foot, "comms.delete", this::delete).danger().usable(() -> open() != null);
    }
    private UiButton foot(int top, String words, Runnable press) {
        Component label = Text.of(words);
        int wide = font.width(label) + 12;
        UiButton made = os.put(bar, top, wide, Layout.BUTTON, label, press);
        bar += wide + Layout.SPLIT;
        return made;
    }

    private void write() {
        int label = font.width(Text.of("comms.to")) + Layout.GAP, room = Math.min(w - label, 180);
        field = os.type(x + label, bodyY, room, Text.of("comms.to"));
        field.setMaxLength(64);
        field.setHint(Text.of("comms.to.hint"));
        field.setValue(to);
        field.setResponder(typed -> {
            to = typed;
            offer();
        });
        box = os.add(MultiLineEditBox.builder().setX(os.left() + x + 1).setY(os.top() + textY() + 1).setTextColor(Theme.TEXT).setCursorColor(Theme.GOLD).setShowBackground(false)
                .setShowDecorations(false).setPlaceholder(Text.of("comms.text.hint").copy().withColor(Theme.MUTED)).build(font, w - 2, textH() - 2, Text.of("comms.text")));
        box.setCharacterLimit(Comms.LENGTH.get());
        box.setValue(text);
        box.setValueListener(typed -> text = typed);
        Component send = Text.of("comms.send");
        int wide = font.width(send) + 24;
        os.put(x + w - wide, y + h - Layout.BUTTON, wide, Layout.BUTTON, send, this::send).usable(() -> menu.disk != null && !sending && !to.isBlank() && !text.isBlank());
        typing = to.isEmpty() ? field : box;
        os.focus(typing);
        if (to.isEmpty()) offer();
    }
    /** Lists whom the message can go to, by what is typed so far. */
    private void offer() {
        suggest = Suggest.of(new Typing.Next(Typing.Slot.CONTACT, List.of(), to.strip().toLowerCase(Locale.ROOT)), List.of(), menu.contacts, menu.near, word -> { field.setValue(word); suggest = null; }, font,
                field.getX(), field.getY() - 1, field.getBottom() + 1, os.width - 2, os.height - 2);
    }
    private int textY() { return bodyY + Layout.BUTTON + Layout.GAP; }
    private int textH() { return bodyH - Layout.BUTTON - Layout.GAP; }

    private void computers() {
        listW = w;
        bar = x;
        int foot = y + h - Layout.BUTTON;
        foot(foot, "comms.write", () -> { to = known(marked); show(View.WRITE); }).usable(() -> near() != null);
        foot(foot, "comms.save", () -> {
            name = Task.host(near().name());
            address = marked;
            show(View.CONTACTS);
        }).usable(() -> near() != null && !menu.contacts.containsValue(marked));
    }
    /** The computer that is marked, as long as there is a way to it. */
    private Comms.@Nullable Near near() {
        for (Comms.Near c : menu.near) if (c.address().equals(marked)) return c;
        return null;
    }

    private void contacts() {
        listW = w;
        Component add = Text.of("comms.contact.save"), write = Text.of("comms.write"), remove = Text.of("comms.contact.remove");
        int addW = font.width(add) + 12, writeW = font.width(write) + 12, removeW = font.width(remove) + 12, foot = y + h - Layout.BUTTON;
        int room = w - addW - writeW - removeW - 3 * Layout.SPLIT - 2 * Layout.SPLIT, nameW = room / 2;
        TextField first = os.type(x, foot, nameW, Text.of("comms.contact.name.field"));
        first.setMaxLength(32);
        first.setHint(Text.of("comms.contact.name.field"));
        first.setValue(name);
        first.setResponder(typed -> name = typed);
        TextField second = os.type(x + nameW + Layout.SPLIT, foot, room - nameW, Text.of("comms.contact.address.field"));
        second.setMaxLength(32);
        second.setHint(Text.of("comms.contact.address.field"));
        second.setValue(address);
        second.setResponder(typed -> address = typed);
        int left = x + w - removeW;
        os.put(left, foot, removeW, Layout.BUTTON, remove, () -> { contact(name, ""); name = address = ""; os.rebuild(); }).danger().usable(() -> menu.contacts.containsKey(Task.host(name)));
        left -= Layout.SPLIT + writeW;
        os.put(left, foot, writeW, Layout.BUTTON, write, () -> { to = Task.host(name); show(View.WRITE); }).usable(() -> menu.contacts.containsKey(Task.host(name)));
        left -= Layout.SPLIT + addW;
        os.put(left, foot, addW, Layout.BUTTON, add, () -> contact(name, address)).usable(() -> !name.isBlank() && !address.isBlank() && !address.strip().equals(menu.contacts.get(Task.host(name))));
    }

    // ------------------------------------------------------------------ what the buttons do
    /** The message that is open, once it has come. */
    private @Nullable Mail open() { return menu.reading != null && menu.reading.mail().id() == chosen ? menu.reading.mail() : null; }
    private boolean server() { return chosen < 0; }

    private void choose(long id) {
        chosen = id;
        textScroll = 0;
        heard = menu.answers;
        if (menu.disk != null) menu.send(DesktopMenu.READ, buf -> { buf.writeUUID(menu.disk); buf.writeVarLong(id); });
    }
    private void delete() {
        if (menu.disk != null) menu.send(DesktopMenu.DELETE, buf -> { buf.writeUUID(menu.disk); buf.writeVarLong(chosen); });
        // On to the next one down, as long as there is one.
        int at = -1;
        for (int i = 0; i < menu.letters.size(); i++) if (menu.letters.get(i).id() == chosen) at = i;
        chosen = 0;
        if (at >= 0 && at + 1 < menu.letters.size()) choose(menu.letters.get(at + 1).id());
    }
    /** The name this computer has for an address, or the address. */
    private String known(String at) {
        for (Map.Entry<String, String> c : menu.contacts.entrySet()) if (c.getValue().equals(at)) return c.getKey();
        return at;
    }
    private void reply() {
        to = known(open().address());
        text = "";
        show(View.WRITE);
    }
    private void save() {
        Mail from = open();
        name = Task.host(from.job() == 0 || from.computer().isEmpty() ? from.player() : from.computer());
        address = from.address();
        show(View.CONTACTS);
    }
    private void send() {
        sending = true;
        menu.send(DesktopMenu.MAIL, buf -> { buf.writeUUID(menu.disk); buf.writeUtf(to.strip(), 64); buf.writeUtf(text, DesktopMenu.TEXT); });
    }
    private void contact(String as, String at) { if (menu.disk != null) menu.send(DesktopMenu.CONTACT, buf -> { buf.writeUUID(menu.disk); buf.writeUtf(Task.host(as), 32); buf.writeUtf(at, 32); }); }
    private void answer(DesktopMenu.Ask ask, boolean yes) { if (menu.disk != null) menu.send(DesktopMenu.ANSWER, buf -> { buf.writeUUID(menu.disk); buf.writeVarInt(ask.id()); buf.writeBoolean(yes); }); }

    /** What the buttons of the last layout were made for, so that a change lays them out again. */
    private record Shown(int unread, List<DesktopMenu.Ask> asks) {}
    private @Nullable Shown shown;
    @Override void tick() {
        typing = null;
        Shown now = new Shown(menu.unread, menu.asks);
        boolean first = shown == null, news = !now.equals(shown);
        shown = now;
        if (sending && menu.answers != heard) {
            sending = false;
            if (menu.answeredWell) {
                text = "";
                os.rebuild();
            }
        } else if (news && !first && view == View.INBOX) os.rebuild();
    }

    // ------------------------------------------------------------------ keys and mouse
    private int count() {
        return switch (view) {
            case CONTACTS -> menu.contacts.size();
            case COMPUTERS -> menu.near.size();
            default -> menu.letters.size();
        };
    }
    private int seen() { return Math.max(1, (bodyH - 4) / ROW); }

    @Override boolean key(KeyEvent event) {
        if (suggest != null) {
            if (event.isEscape()) {
                suggest = null;
                return true;
            }
            if (!event.isConfirmation() && suggest.key(event, true)) return true;
        }
        if (view == View.WRITE && event.isConfirmation() && os.getFocused() instanceof EditBox) {
            if (suggest != null) suggest.take();
            os.focus(box);
            return true;
        }
        if (view == View.CONTACTS && event.isConfirmation() && os.getFocused() instanceof EditBox && !name.isBlank() && !address.isBlank()) {
            contact(name, address);
            return true;
        }
        return false;
    }
    @Override boolean clicked(MouseButtonEvent event) {
        if (suggest != null) {
            if (suggest.over(event.x(), event.y())) {
                suggest.click(event.y());
                return true;
            }
            suggest = null;
        } else if (view == View.WRITE && field.isMouseOver(event.x(), event.y())) offer();
        if (view == View.WRITE || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        for (int i = 0; i < seen() && i + scroll < count(); i++) {
            if (!os.at(x + 2, bodyY + 2 + i * ROW, listW - 4, ROW)) continue;
            if (view == View.INBOX) choose(menu.letters.get(i + scroll).id());
            else if (view == View.COMPUTERS) marked = menu.near.get(i + scroll).address();
            else {
                name = List.copyOf(menu.contacts.keySet()).get(i + scroll);
                address = menu.contacts.get(name);
                os.rebuild();
            }
            return true;
        }
        return false;
    }
    @Override void clickedElsewhere() {
        if (typing != null) os.focus(typing);
        typing = null;
    }
    @Override boolean scrolled(double mx, double my, double scrollX, double scrollY) {
        int by = -(int) Math.signum(scrollY);
        if (suggest != null && suggest.over(mx, my)) suggest.scroll(scrollY);
        else if (view != View.WRITE && os.at(x, bodyY, listW, bodyH)) scroll = Math.clamp(scroll + by, 0, Math.max(0, count() - seen()));
        else if (view == View.INBOX) textScroll = Math.max(0, textScroll + by);
        else return false;
        return true;
    }

    // ------------------------------------------------------------------ drawing
    /** The time of a message of today, or the day of an older one. */
    private Component time(long tick) {
        Clock.Moment m = Clock.at(tick);
        return m.day() == Clock.at(menu.clock).day() ? Component.literal(String.format(Locale.ROOT, "%02d:%02d", m.hour(), m.minute())) : Text.of("comms.day", m.day());
    }
    private boolean answered() { return menu.answers != heard && !menu.answer.getString().isEmpty(); }

    @Override void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        switch (view) {
            case INBOX -> drawInbox(g);
            case WRITE -> drawWrite(g);
            case COMPUTERS -> drawComputers(g);
            case CONTACTS -> drawContacts(g);
        }
    }

    private void row(GuiGraphicsExtractor g, int top, boolean on, boolean under) {
        if (!on && !under) return;
        g.fill(x + 2, top, x + listW - 2, top + ROW, on ? Theme.PLATE : Theme.HEADER);
        if (on) g.fill(x + 2, top, x + 4, top + ROW, Theme.WARN);
    }
    private void bar(GuiGraphicsExtractor g, int right, int top, int high, int all, int seen, int from) {
        if (all <= seen) return;
        int length = Math.max(6, high * seen / all), at = top + (high - length) * from / (all - seen);
        g.fill(right - 2, at, right, at + length, Theme.DIM);
    }

    private void drawInbox(GuiGraphicsExtractor g) {
        if (asked()) {
            int top = y + Layout.BUTTON + Layout.GAP;
            DesktopMenu.Ask a = menu.asks.getFirst();
            Theme.row(g, x, top, w, STRIP, Theme.WARN, false);
            Component words = menu.asks.size() == 1 ? Text.of("comms.ask", a.owner(), a.address()) : Text.of("comms.ask.more", a.owner(), a.address(), menu.asks.size() - 1);
            int room = w - Layout.PAD - 2 - 3 * Layout.SPLIT - 20 - font.width(Text.of("comms.ask.accept")) - font.width(Text.of("comms.ask.decline")) - Layout.GAP;
            Theme.text(g, font, Theme.fit(font, words, room), x + Layout.PAD + 2, top + 5, Theme.GOLD);
            if (os.at(x, top, room, STRIP)) {
                List<Component> lines = new ArrayList<>(List.of(words));
                if (!a.name().isEmpty()) lines.add(Text.of("comms.ask.name", a.name()));
                lines.add(Text.of("comms.ask.tip"));
                if (!a.mine()) lines.add(Text.of("refused.rewire"));
                os.say(g, lines);
            }
        }
        Theme.draw(g, "inset", x, bodyY, listW, bodyH);
        List<DesktopMenu.Letter> all = menu.letters;
        scroll = Math.clamp(scroll, 0, Math.max(0, all.size() - seen()));
        for (int i = 0; i < seen() && i + scroll < all.size(); i++) {
            DesktopMenu.Letter l = all.get(i + scroll);
            int top = bodyY + 2 + i * ROW, words = top + (ROW - 8) / 2;
            boolean on = l.id() == chosen, under = os.at(x + 2, top, listW - 4, ROW), fresh = !l.read() && !on;
            row(g, top, on, under);
            if (fresh) Theme.led(g, Theme.Level.OK, x + 6, top + (ROW - 6) / 2);
            Component time = time(l.time());
            Theme.textRight(g, font, time, x + listW - 6, words, Theme.MUTED);
            Theme.text(g, font, Theme.fit(font, from(l.id(), l.from()), listW - 15 - 6 - font.width(time) - Layout.GAP), x + 15, words, on || fresh ? Theme.TEXT : Theme.DIM);
        }
        bar(g, x + listW - 1, bodyY + 1, bodyH - 2, all.size(), seen(), scroll);
        drawMail(g, x + listW + Layout.GAP, w - listW - Layout.GAP);
    }
    private static Component from(long id, String name) { return id < 0 ? Text.of("comms.server") : name.isEmpty() ? Text.of("comms.nobody") : Component.literal(name); }

    private void drawMail(GuiGraphicsExtractor g, int left, int wide) {
        Theme.draw(g, "inset", left, bodyY, wide, bodyH);
        int in = left + Layout.PAD, room = wide - 2 * Layout.PAD, top = bodyY + Layout.PAD;
        Mail m = open();
        if (m == null) {
            Component hint = answered() ? menu.answer : Text.of(menu.letters.isEmpty() ? "comms.empty" : chosen == 0 ? "comms.choose" : "comms.loading");
            os.lines(g, in, top, room, Math.max(1, (bodyH - 2 * Layout.PAD) / Layout.LINE), hint, answered() && !menu.answeredWell ? Theme.WARN : Theme.DIM);
            return;
        }
        Component when = JobWords.clock(m.time());
        Theme.textRight(g, font, when, in + room, top, Theme.MUTED);
        Theme.text(g, font, Theme.fit(font, from(m.id(), m.job() == 0 ? m.player() : m.computer().isEmpty() ? m.address() : m.computer()), room - font.width(when) - Layout.GAP), in, top, Theme.GOLD);
        g.fill(in, top + 10, in + room, top + 11, Theme.EDGE);
        int body = top + 14, foot = bodyY + bodyH - Layout.PAD - 8;
        // Drawn as it is, so that nothing in it can be clicked or takes on a colour.
        List<FormattedCharSequence> lines = font.split(Component.literal(m.text()), room - 3);
        int fits = Math.max(1, (foot - Layout.GAP - body) / Layout.LINE);
        textScroll = Math.clamp(textScroll, 0, Math.max(0, lines.size() - fits));
        for (int i = 0; i < fits && i + textScroll < lines.size(); i++) g.text(font, lines.get(i + textScroll), in, body + i * Layout.LINE, Theme.TEXT, true);
        bar(g, left + wide - 1, body, fits * Layout.LINE, lines.size(), fits, textScroll);
        Component said = answered() ? menu.answer : server() ? Text.of("comms.by.server") : m.job() > 0 ? Text.of("comms.by.job", m.job(), m.player().isEmpty() ? Text.of("comms.nobody") : m.player(), m.address())
                : Text.of("comms.by.player", m.computer().isEmpty() ? m.address() : Text.of("comms.at", m.computer(), m.address()));
        Theme.text(g, font, Theme.fit(font, said, room), in, foot, answered() ? menu.answeredWell ? Theme.OK : Theme.WARN : Theme.MUTED);
        if (os.at(in, foot, room, 9) && font.width(said) > room) os.say(g, List.of(said));
    }

    private void drawWrite(GuiGraphicsExtractor g) {
        Theme.text(g, font, Text.of("comms.to"), x + 1, bodyY + 3, Theme.DIM);
        Theme.draw(g, "inset", x, textY(), w, textH());
        int foot = y + h - Layout.BUTTON + 3, room = w - font.width(Text.of("comms.send")) - 24 - Layout.GAP;
        Component count = Text.of("comms.letters", text.length(), Comms.LENGTH.get());
        Component said = answered() ? menu.answer : Comms.LOG.get() ? Text.of("comms.logged") : count;
        os.lines(g, x + 1, foot, room, 1, said, answered() ? menu.answeredWell ? Theme.OK : Theme.WARN : Theme.MUTED);
    }

    private void drawComputers(GuiGraphicsExtractor g) {
        Theme.draw(g, "inset", x, bodyY, w, bodyH);
        List<Comms.Near> all = menu.near;
        scroll = Math.clamp(scroll, 0, Math.max(0, all.size() - seen()));
        if (all.isEmpty()) os.lines(g, x + Layout.PAD, bodyY + Layout.PAD, w - 2 * Layout.PAD, 3, Text.of("comms.computers.none"), Theme.DIM);
        for (int i = 0; i < seen() && i + scroll < all.size(); i++) {
            Comms.Near c = all.get(i + scroll);
            int top = bodyY + 2 + i * ROW, words = top + (ROW - 8) / 2;
            row(g, top, c.address().equals(marked), os.at(x + 2, top, listW - 4, ROW));
            Component at = Component.literal(c.address()), where = c.here() ? Component.empty() : Text.of("comms.computers.linked");
            int right = x + w - 6 - ADDRESS, room = right - x - 8 - Layout.GAP - (c.here() ? 0 : font.width(where) + Layout.GAP);
            Theme.textRight(g, font, at, x + w - 6, words, Theme.DIM);
            Theme.textRight(g, font, where, right, words, Theme.MUTED);
            Theme.text(g, font, Theme.fit(font, c.name().isEmpty() ? Text.of("comms.computers.unnamed") : Component.literal(c.name()), room), x + 8, words, c.name().isEmpty() ? Theme.MUTED : Theme.TEXT);
        }
        bar(g, x + listW - 1, bodyY + 1, bodyH - 2, all.size(), seen(), scroll);
    }

    private void drawContacts(GuiGraphicsExtractor g) {
        Theme.draw(g, "inset", x, bodyY, w, bodyH);
        List<Map.Entry<String, String>> all = List.copyOf(menu.contacts.entrySet());
        scroll = Math.clamp(scroll, 0, Math.max(0, all.size() - seen()));
        if (all.isEmpty()) os.lines(g, x + Layout.PAD, bodyY + Layout.PAD, w - 2 * Layout.PAD, 2, Text.of("comms.contacts.none"), Theme.DIM);
        for (int i = 0; i < seen() && i + scroll < all.size(); i++) {
            var c = all.get(i + scroll);
            int top = bodyY + 2 + i * ROW, words = top + (ROW - 8) / 2;
            boolean on = c.getKey().equals(name);
            row(g, top, on, os.at(x + 2, top, listW - 4, ROW));
            Component at = Component.literal(c.getValue());
            Theme.textRight(g, font, at, x + w - 6, words, Theme.DIM);
            Theme.text(g, font, Theme.fit(font, Component.literal(c.getKey()), w - 16 - font.width(at) - Layout.GAP), x + 8, words, Theme.TEXT);
        }
        bar(g, x + listW - 1, bodyY + 1, bodyH - 2, all.size(), seen(), scroll);
        if (!answered()) return;
        // Over the foot of the list, so that the fields below keep their place.
        int top = bodyY + bodyH - Layout.LINE - 3;
        g.fill(x + 1, top, x + w - 1, bodyY + bodyH - 1, Theme.HEADER);
        Theme.text(g, font, Theme.fit(font, menu.answer, w - 2 * Layout.PAD), x + Layout.PAD, top + 2, menu.answeredWell ? Theme.OK : Theme.WARN);
    }

    @Override void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (suggest == null) return;
        g.pose().pushMatrix();
        g.pose().translate(-os.left(), -os.top());
        suggest.draw(g, font, mouseX + os.left(), mouseY + os.top());
        g.pose().popMatrix();
    }
}

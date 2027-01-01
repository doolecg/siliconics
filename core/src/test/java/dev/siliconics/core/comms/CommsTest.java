package dev.siliconics.core.comms;

import dev.siliconics.core.Seq;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CommsTest {
    private static final UUID HOST = new UUID(1, 1), ALEX = new UUID(1, 2), SAM = new UUID(1, 3);

    private static Mail from(UUID who, String text) { return new Mail(0, who, "name", "", "10.0.0.1", 0, 5, text, false); }
    private static List<String> texts(Mailbox box) { return box.mails().stream().map(Mail::text).toList(); }

    @Test void addressesReadBack() {
        for (long number : new long[] {0, 7, 300, 70_000, 16_777_215}) assertEquals(number, Address.number(Address.text(number)));
        for (String wrong : new String[] {"10.0.0", "10.0.0.256", "11.0.0.1", "10.0.0.1.2", "base", "", "10.0.0.-1"}) assertEquals(-1, Address.number(wrong), wrong);
        assertTrue(Address.like("10.300.1.1") && !Address.like("base1"));
    }

    @Test void levels() {
        assertTrue(Level.OWNER.allows(true, false, false) && !Level.OWNER.allows(false, true, true));
        assertTrue(Level.USERS.allows(false, true, false) && Level.USERS.allows(true, false, false) && !Level.USERS.allows(false, false, true));
        assertTrue(Level.EVERYONE.allows(false, false, false));
        assertTrue(Level.ADMIN.allows(false, false, true) && !Level.ADMIN.allows(true, true, false));
    }

    @Test void limits() {
        Limiter<String> l = new Limiter<>();
        for (int i = 0; i < 60; i++) assertTrue(l.take("a", 60, 100), "send " + i);
        assertFalse(l.take("a", 60, 100));
        assertTrue(l.take("b", 60, 100), "another sender has its own limit");
        assertFalse(l.take("a", 60, 119));
        assertTrue(l.take("a", 60, 120), "one a second");
        int sent = 0;
        for (long t = 5_000; t < 5_000 + 1_200; t++) if (l.take("a", 60, t)) sent++;
        assertTrue(sent >= 60 && sent <= 120, sent + " in a minute");
        assertFalse(l.take("c", 0, 100));
    }

    @Test void fullInboxDropsWhatWasRead() {
        Mailbox box = new Mailbox();
        for (int i = 0; i < 4; i++) assertTrue(box.add(from(HOST, "m" + i), HOST, 4));
        assertFalse(box.add(from(HOST, "late"), HOST, 4), "all of it is unread");
        assertEquals(4, box.unread());
        assertTrue(box.read(box.mails().get(2).id()));
        assertFalse(box.read(box.mails().get(2).id()), "it was read already");
        assertTrue(box.add(from(HOST, "late"), HOST, 4));
        assertEquals(List.of("m0", "m1", "m3", "late"), texts(box));
    }

    @Test void oneSenderFillsAQuarter() {
        Mailbox box = new Mailbox();
        assertTrue(box.add(from(ALEX, "a1"), HOST, 8) && box.add(from(ALEX, "a2"), HOST, 8));
        assertFalse(box.add(from(ALEX, "a3"), HOST, 8));
        assertTrue(box.add(from(SAM, "s1"), HOST, 8), "another sender still gets through");
        box.read(box.mails().get(0).id());
        assertTrue(box.add(from(ALEX, "a3"), HOST, 8));
        assertEquals(List.of("a2", "s1", "a3"), texts(box));
        for (int i = 0; i < 5; i++) assertTrue(box.add(from(HOST, "h" + i), HOST, 8), "the owner has no share");
    }

    @Test void smallerInboxShrinks() {
        Mailbox box = new Mailbox();
        for (int i = 0; i < 8; i++) box.add(from(HOST, "m" + i), HOST, 8);
        box.mails().forEach(m -> box.read(m.id()));
        assertTrue(box.add(from(HOST, "new"), HOST, 3));
        assertEquals(List.of("m6", "m7", "new"), texts(box));
    }

    @Test void idsAreNotUsedAgain() {
        Mailbox box = new Mailbox();
        box.put(new Mail(9, HOST, "", "", "", 0, 0, "old", true));
        box.add(from(HOST, "new"), HOST, 8);
        assertEquals(10, Seq.last(box.mails()).id());
        assertTrue(box.delete(9) && !box.delete(9));
        assertNull(box.mail(9));
    }

    @Test void contactsAndAddresses() {
        Mailbox box = new Mailbox();
        assertTrue(box.blank());
        box.contacts().put("ironfarm", "10.0.4.2");
        assertEquals("10.0.4.2", box.address("ironfarm"));
        assertEquals("10.0.0.9", box.address("10.0.0.9"));
        assertNull(box.address("elsewhere"));
        assertFalse(box.blank());
    }

    @Test void aWordWaitsOnce() {
        Mailbox box = new Mailbox();
        for (int i = 0; i < 10; i++) box.signal(2, "restock", ALEX);
        box.signal(2, "restock", SAM);
        assertEquals(new Mailbox.Waiting("restock", List.of(ALEX, SAM)), box.waiting().get(2));
        box.signal(2, "other", SAM);
        assertEquals(List.of(SAM), box.waiting().get(2).from());
    }

    @Test void forgetsOldAnnouncements() {
        Mailbox box = new Mailbox();
        box.heard().addAll(Set.of(1L, 2L));
        box.keepOnly(Set.of(2L, 3L));
        assertEquals(Set.of(2L), box.heard());
    }
}

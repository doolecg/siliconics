package dev.siliconics.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessTest {
    private static final UUID OWNER = new UUID(0, 1), FRIEND = new UUID(0, 2), STRANGER = new UUID(0, 3);

    /** A player granted every right but one is refused that one. */
    private static void refuses(Right missing) {
        Access access = Access.ownedBy(OWNER).withPlayer(FRIEND, EnumSet.complementOf(EnumSet.of(missing)));
        for (Right right : Right.values()) {
            assertEquals(right != missing, access.allows(FRIEND, null, right), right.name());
            assertFalse(access.allows(STRANGER, null, right), right.name());
        }
    }

    @Test void refusesView() { refuses(Right.VIEW); }
    @Test void refusesInsert() { refuses(Right.INSERT); }
    @Test void refusesTake() { refuses(Right.TAKE); }
    @Test void refusesCraft() { refuses(Right.CRAFT); }
    @Test void refusesRewire() { refuses(Right.REWIRE); }
    @Test void refusesManage() { refuses(Right.MANAGE); }

    @Test void ownerCannotLockSelfOut() {
        Access access = Access.ownedBy(OWNER).withPlayer(OWNER, Set.of()).withEveryone(Set.of());
        for (Right right : Right.values()) assertTrue(access.allows(OWNER, null, right));
    }
    @Test void teamAndEveryoneGrantsAddUp() {
        Access access = Access.ownedBy(OWNER).withEveryone(Set.of(Right.VIEW))
                .withTeam("red", Set.of(Right.TAKE)).withPlayer(FRIEND, Set.of(Right.INSERT));
        assertTrue(access.allows(FRIEND, "red", Right.VIEW));
        assertTrue(access.allows(FRIEND, "red", Right.TAKE));
        assertTrue(access.allows(FRIEND, "red", Right.INSERT));
        assertFalse(access.allows(STRANGER, "blue", Right.TAKE));
        assertTrue(access.allows(STRANGER, null, Right.VIEW));
    }
    @Test void emptyGrantRemovesThePlayer() {
        Access access = Access.ownedBy(OWNER).withPlayer(FRIEND, Set.of(Right.TAKE)).withPlayer(FRIEND, Set.of());
        assertEquals(Access.ownedBy(OWNER), access);
    }
    @Test void laterChangesToTheCallersSetsDoNotChangeAccess() {
        Set<Right> rights = new HashSet<>(Set.of(Right.VIEW));
        Access access = new Access(OWNER, Map.of(FRIEND, rights), Map.of(), Set.of());
        rights.add(Right.TAKE);
        assertFalse(access.allows(FRIEND, null, Right.TAKE));
    }
}

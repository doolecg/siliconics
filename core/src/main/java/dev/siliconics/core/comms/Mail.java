package dev.siliconics.core.comms;

import java.util.UUID;

/**
 * One message in an inbox.
 *
 * @param owner who wrote it, or who placed the computer whose job did
 * @param player the name of that player
 * @param computer the name of the computer it came from, or empty if it has none
 * @param address the address of that computer
 * @param job the job that sent it, from 1, or 0 for a person
 * @param time by the clock of the world
 */
public record Mail(long id, UUID owner, String player, String computer, String address, int job, long time, String text, boolean read) {
    Mail seen() { return new Mail(id, owner, player, computer, address, job, time, text, true); }
}

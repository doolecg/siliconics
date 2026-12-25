package dev.siliconics.core.comms;

/** Whose messages a computer takes. */
public enum Level {
    OWNER, USERS, EVERYONE, ADMIN;

    /**
     * @param owner whether the sender placed the computer
     * @param user whether the sender has any right on its network
     * @param operator whether the sender runs the server
     */
    public boolean allows(boolean owner, boolean user, boolean operator) {
        return switch (this) {
            case OWNER -> owner;
            case USERS -> owner || user;
            case EVERYONE -> true;
            case ADMIN -> operator;
        };
    }
}

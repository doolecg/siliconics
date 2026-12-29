package dev.siliconics.forge;

/** What only a client can do. A dedicated server has this one, which does nothing. */
public class Sides {
    /** Before anything is registered. */
    public void setUp() {}
    /** After every item and block of every mod is there. */
    public void ready() {}
    /** Runs this on the client's own thread. */
    public void onClient(Runnable what) {}
    public void open(ForgeNetwork.Open window) {}
}

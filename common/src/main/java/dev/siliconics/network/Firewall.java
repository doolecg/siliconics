package dev.siliconics.network;

/** A device that slows down anyone who breaks into its network. */
public interface Firewall {
    /** 0 for none. The tiers of every firewall in a network add up. */
    int firewallTier();
}

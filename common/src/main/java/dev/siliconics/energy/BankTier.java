package dev.siliconics.energy;

import dev.siliconics.Config;

/** The kinds of battery bank. Both figures are for one block and grow with every block that joins. */
public enum BankTier {
    BASIC(Energy.BANK_FE, Energy.BANK_RATE), ADVANCED(Energy.ADVANCED_BANK_FE, Energy.ADVANCED_BANK_RATE);

    final Config.Option<Long> fe, rate;

    BankTier(Config.Option<Long> fe, Config.Option<Long> rate) { this.fe = fe; this.rate = rate; }
}

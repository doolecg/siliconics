package dev.siliconics.client.security;

import dev.siliconics.client.ClientReg;
import dev.siliconics.security.Security;

/** The screens of rights and break-ins. */
public final class SecurityScreens {
    private SecurityScreens() {}

    public static void register() {
        ClientReg.screen(Security.ACCESS_MENU, AccessScreen::new);
        ClientReg.screen(Security.HACK_MENU, HackScreen::new);
    }
}

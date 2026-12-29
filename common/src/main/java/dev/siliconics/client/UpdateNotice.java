package dev.siliconics.client;

import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.Updates;
import dev.siliconics.mc.ClickEvent;
import dev.siliconics.mc.ClientPlayers;
import dev.siliconics.mc.Component;
import dev.siliconics.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.TextFormatting;

/** Says in chat, once in each world a player joins, that a newer version is out. */
final class UpdateNotice {
    private static boolean asked, told;

    private UpdateNotice() {}

    static void tick() {
        if (!Updates.CHECK.get()) return;
        if (!asked) {
            asked = true;
            Updates.ask();
        }
        var player = Minecraft.getMinecraft().player;
        if (player == null) told = false;
        else if (!told && Updates.found() != null) {
            told = true;
            ClientPlayers.sendSystemMessage(player, line(Updates.found()));
        }
    }

    private static Component line(Updates.Update update) {
        Component link = Text.of("update.get").copy().withStyle(s -> s.withColor(TextFormatting.GOLD).withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, update.page())));
        return Text.of("update.out", update.version(), Platform.GET.version(Siliconics.ID)).copy().append(" ").append(link);
    }
}

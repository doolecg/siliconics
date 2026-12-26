package dev.siliconics.client;

import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.Updates;
import dev.siliconics.platform.Platform;
import java.net.URI;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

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
        var player = Minecraft.getInstance().player;
        if (player == null) told = false;
        else if (!told && Updates.found() != null) {
            told = true;
            player.sendSystemMessage(line(Updates.found()));
        }
    }

    private static Component line(Updates.Update update) {
        Component link = Text.of("update.get").copy().withStyle(s -> s.withColor(ChatFormatting.GOLD).withUnderlined(true).withClickEvent(new ClickEvent.OpenUrl(URI.create(update.page()))));
        return Text.of("update.out", update.version(), Platform.GET.version(Siliconics.ID)).copy().append(" ").append(link);
    }
}

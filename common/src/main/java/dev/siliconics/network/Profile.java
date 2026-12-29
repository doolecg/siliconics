package dev.siliconics.network;

import com.mojang.brigadier.CommandDispatcher;
import dev.siliconics.Hooks;
import dev.siliconics.Text;
import dev.siliconics.mc.CommandSourceStack;
import dev.siliconics.mc.Commands;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The command {@code /siliconics profile}: what each network costs the server. */
public final class Profile {
    private static final int SHOWN = 10, DEVICES = 3;

    private Profile() {}

    public static void register() { Hooks.COMMANDS.add(Profile::commands); }

    private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("siliconics").requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("profile").executes(c -> show(c.getSource()))));
    }

    private static int show(CommandSourceStack source) {
        Networks networks = Networks.of(source.getServer());
        List<Network> all = networks.running().stream().sorted(Comparator.comparingLong((Network n) -> -networks.cost(n))).toList();
        source.sendSuccess(() -> Text.of("profile.total", ms(networks.cost()), Text.count(all.size()), Text.count(networks.loaded().size())), false);
        for (Network n : all.subList(0, Math.min(SHOWN, all.size()))) {
            NetDevice first = n.devices().getFirst();
            Component where = Component.literal(Levels.dimension(first.level()).location() + " " + Positions.toShortString(first.host.getPos()));
            source.sendSuccess(() -> Text.of("profile.network", where, ms(networks.cost(n)), Text.count(n.devices().size()), Text.count(n.index().types()), Text.percent(n.speed())), false);
            // The one bad setup is usually a device or a card in it, so the dearest are named.
            for (NetDevice d : n.devices().stream().filter(d -> d.cost() > 0).sorted(Comparator.comparingLong((NetDevice d) -> -d.cost())).limit(DEVICES).toList()) {
                Component busiest = d.busiest();
                Component at = Component.literal(Positions.toShortString(d.pos()));
                source.sendSuccess(() -> Text.of("profile.device", d.name(), at, ms(d.cost()), busiest == null ? Component.empty() : busiest), false);
            }
        }
        return all.size();
    }

    private static String ms(long nanos) { return String.format(Locale.UK, "%.3f", nanos / 1e6); }
}

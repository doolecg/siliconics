package dev.siliconics.shots;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.core.CableType;
import dev.siliconics.platform.Faces;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Plays a script in a new flat world and saves pictures, so that screens and models can be checked without a person at the keyboard.
 * The script is the file named by the system property {@code shots}. Steps: see {@link #step}.
 */
@Mod(value = "siliconics_shots", dist = Dist.CLIENT)
public final class Shots {
    private final Deque<String> steps = new ArrayDeque<>();
    private Minecraft mc;
    private final File out = new File(System.getProperty("shots.out", "."));
    private final List<BlockPos> fed = new java.util.concurrent.CopyOnWriteArrayList<>();
    private int wait = 40;
    private boolean started, entering;
    private String failed;

    public Shots() throws Exception {
        String script = System.getProperty("shots");
        if (script == null) return;
        for (String line : Files.readAllLines(Path.of(script))) if (!line.isBlank() && !line.startsWith("#")) steps.add(line.strip());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        // A narrow view from far off draws blocks with almost no perspective, like a plain render of the model; the game's
        // own setting stops at 30 degrees.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov e) -> { if (fov > 0) e.setFOV((float) fov); });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> {
            long now = System.nanoTime();
            if (counting != null) frames.add(now - frame);
            frame = now;
        });
    }

    /** How long each frame took while a {@code frames} step counts them, from the end of one to the end of the next. */
    private final List<Long> frames = new ArrayList<>();
    private long frame;
    private String counting;
    private float pan;
    private void counted() {
        List<Long> all = frames.stream().sorted().toList();
        double sum = all.stream().mapToLong(Long::longValue).sum() / 1e6;
        System.out.printf(java.util.Locale.ROOT, "FRAMES %-24s %6d frames, %7.1f a second, middle %.3f, 99%% %.3f, worst %.3f ms, over 25 ms: %d%n", counting, all.size(), all.size() * 1000 / sum,
                all.get(all.size() / 2) / 1e6, all.get(all.size() * 99 / 100) / 1e6, all.getLast() / 1e6, all.stream().filter(n -> n > 25_000_000).count());
        counting = null;
        pan = 0;
    }

    private double fov = -1;
    private boolean muted;
    private final List<net.minecraft.client.resources.sounds.SoundInstance> heard = new ArrayList<>();
    private int told;

    private void tick() {
        // Mods are made before the game itself is ready.
        mc = Minecraft.getInstance();
        // Nobody wants to hear the music of a game that only takes pictures.
        // This version starts no sound at volume 0. To count sounds, run with ALSOFT_DRIVERS=null: full volume into no device.
        if (!muted) { muted = true; mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set("null".equals(System.getenv("ALSOFT_DRIVERS")) ? 1.0 : 0.0); }
        if (started && mc.player != null && mc.level != null) server(p -> { for (BlockPos at : fed) if (p.level().getBlockEntity(at) instanceof Faces.Energy e) e.energyAt(null).insert(Long.MAX_VALUE / 4, true); });
        if (pan != 0 && mc.player != null) mc.player.turn(pan / 0.15, 0);
        if (wait-- > 0) return;
        if (counting != null) counted();
        if (!started) {
            if (!(mc.screen instanceof TitleScreen title)) return;
            // practice: only as the first step, to go to the practice world by way of its button
            if (steps.peek().equals("practice")) {
                steps.poll();
                wait = 100;
                steps.addFirst("shot practice_title");
                started = entering = true;
                return;
            }
            started = true;
            wait = 60;
            String name = steps.peek().startsWith("world ") ? steps.poll().substring(6) : "shots";
            LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, net.minecraft.world.Difficulty.NORMAL, true, new net.minecraft.world.level.GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("shots_" + System.currentTimeMillis(), settings, new WorldOptions(1L, false, false),
                    r -> r.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), title);
            return;
        }
        if (entering) {
            if (steps.peek().startsWith("shot ")) {
                wait = 5;
                try { step(steps.poll()); } catch (Exception e) { throw new IllegalStateException(e); }
                return;
            }
            entering = false;
            wait = 60;
            String words = net.minecraft.network.chat.Component.translatable("siliconics.practice.button").getString();
            for (var w : mc.screen.children()) {
                if (!(w instanceof net.minecraft.client.gui.components.AbstractWidget b) || !b.getMessage().getString().equals(words)) continue;
                mouse();
                mc.screen.mouseClicked(b.getX() + b.getWidth() / 2.0, b.getY() + b.getHeight() / 2.0, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
                return;
            }
            throw new IllegalStateException("no button " + words + " on the title screen");
        }
        if (mc.player == null || mc.level == null) return;
        if (failed != null) {
            System.out.println("SHOTS FAILED: " + failed);
            mc.stop();
            return;
        }
        String step = steps.poll();
        if (step == null) {
            System.out.println("SHOTS DONE");
            mc.stop();
            return;
        }
        wait = 2;
        try {
            step(step);
        } catch (Exception e) {
            failed = step + ": " + e;
            e.printStackTrace(System.out);
        }
    }

    private void step(String line) throws Exception {
        String[] a = line.split(" +");
        switch (a[0]) {
            // world <name>: only as the first step, to call the world something else
            // wait <ticks>
            case "wait" -> wait = Integer.parseInt(a[1]);
            // frames <name> <ticks> [degrees to turn each tick]: counts frames without a limit on them
            case "frames" -> {
                mc.options.enableVsync().set(false);
                mc.options.framerateLimit().set(260);
                mc.getWindow().updateVsync(false);
                wait = Integer.parseInt(a[2]);
                pan = a.length > 3 ? f(a[3]) : 0;
                frames.clear();
                frame = System.nanoTime();
                counting = a[1];
            }
            // kinds <x> <y> <z> <number>: as many named things into the storage that this machine reaches
            case "kinds" -> server(p -> {
                var d = ((dev.siliconics.network.DeviceHost) p.level().getBlockEntity(pos(a, 1))).deviceAt(Direction.UP, 0);
                var keys = dev.siliconics.Keys.in(p.level().registryAccess());
                long in = 0;
                for (int i = 0; i < Integer.parseInt(a[4]); i++) {
                    var s = stack(i % 2 == 0 ? "minecraft:paper" : "minecraft:iron_pickaxe", 1);
                    s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("kind " + i));
                    in += d.network().insert(null, 0, keys.of(s), 1, true);
                }
                System.out.println("KINDS " + in);
            });
            // noscreen: back to the game from whatever is open
            case "noscreen" -> mc.setScreen(null);
            case "fov" -> fov = a[1].equals("off") ? -1 : Double.parseDouble(a[1]);
            // cmd <command>: run as the player with full permissions
            case "cmd" -> server(p -> p.level().getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(net.minecraft.commands.Commands.LEVEL_OWNERS), line.substring(4)));
            // look <x> <y> <z> <yaw> <pitch>: stand with the eyes here, flying
            case "look" -> server(p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), d(a[1]), d(a[2]) - p.getEyeHeight(), d(a[3]), java.util.Set.of(), f(a[4]), f(a[5]));
            });
            // place <x> <y> <z> <facing> <item> [player]: as a player would, so that machines have an owner
            case "place" -> server(p -> {
                var stack = stack(a[5], 1);
                var block = ((net.minecraft.world.item.BlockItem) stack.getItem()).getBlock();
                var state = block.defaultBlockState();
                for (var prop : state.getProperties()) if (prop.getName().equals("facing")) state = facing(state, prop, a[4]);
                p.level().setBlockAndUpdate(pos(a, 1), state);
                block.setPlacedBy(p.level(), pos(a, 1), state, p, stack);
                if (a.length > 6) {
                    remember(p, a[6]);
                    ((dev.siliconics.network.Owned) p.level().getBlockEntity(pos(a, 1))).owner(player(a[6]));
                }
            });
            // put <x> <y> <z> <slot> <item> [count]
            case "put" -> server(p -> {
                Object at = p.level().getBlockEntity(pos(a, 1));
                if (!(at instanceof net.minecraft.world.Container) && at instanceof dev.siliconics.block.MachineEntity m) at = m.deviceAt(Direction.UP, 0);
                ((net.minecraft.world.Container) at).setItem(Integer.parseInt(a[4]), stack(a[5], a.length > 6 ? Integer.parseInt(a[6]) : 1));
            });
            // store <x> <y> <z> <item or fluid> <id> <amount>: into the storage of the network this block is in
            case "store" -> server(p -> {
                var network = ((dev.siliconics.block.MachineEntity) p.level().getBlockEntity(pos(a, 1))).deviceAt(Direction.UP, 0).network();
                network.insert(null, 0, new dev.siliconics.core.ResKey(dev.siliconics.core.ResKey.Kind.valueOf(a[4].toUpperCase()), a[5], ""), Long.parseLong(a[6]), true);
            });
            // module <x> <y> <z> <slot> <item>: into the module slots of a machine
            case "module" -> server(p -> ((dev.siliconics.block.MachineEntity) p.level().getBlockEntity(pos(a, 1))).upgrades().setItem(Integer.parseInt(a[4]), stack(a[5], 1)));
            // stick <x> <y> <z> <slot> <maker or -> <result> <count> <input> <count>...: a recipe stick for a memory reader or a fabricator
            case "stick" -> server(p -> {
                var keys = dev.siliconics.Keys.in(p.registryAccess());
                List<dev.siliconics.core.craft.Ingredient> inputs = new ArrayList<>();
                for (int i = 8; i < a.length; i += 2) inputs.add(new dev.siliconics.core.craft.Ingredient(List.of(keys.of(stack(a[i], 1))), Integer.parseInt(a[i + 1])));
                var result = new dev.siliconics.core.ResAmount(keys.of(stack(a[6], 1)), Integer.parseInt(a[7]));
                var written = dev.siliconics.automation.RecipeStick.write(new dev.siliconics.core.craft.Recipe(a[6], result, inputs, List.of(), a[5].equals("-") ? "" : a[5], a[5].equals("-")));
                var at = p.level().getBlockEntity(pos(a, 1));
                (at instanceof dev.siliconics.automation.MemoryReader r ? r.sticks() : ((dev.siliconics.automation.Fabricator) at).stick()).setItem(Integer.parseInt(a[4]), written);
            });
            // feed <x> <y> <z>: keep this block full of energy from now on
            case "feed" -> fed.add(pos(a, 1));
            // lay <type> <colour or -1> <x> <y> <z> <side> <x> <y> <z> <side>: a cable between sides of two blocks
            case "lay" -> server(p -> {
                String problem = Laying.lay(p, CableType.valueOf(a[1].toUpperCase()), Integer.parseInt(a[2]),
                        new LayState(p.level().dimension(), List.of(point(a, 3), point(a, 7))));
                if (problem != null) throw new IllegalStateException(problem + " on: " + line);
            });
            // join <type> <colour or -1> <x> <y> <z> <side> <x> <y> <z>: a cable from the side of a block to the cable in another block
            case "join" -> server(p -> {
                var cable = (dev.siliconics.cable.CableEntity) p.level().getBlockEntity(pos(a, 7));
                var end = new LayState.Point(pos(a, 7), Optional.empty(), 0, Optional.of(cable.strands().getFirst().run()));
                String problem = Laying.lay(p, CableType.valueOf(a[1].toUpperCase()), Integer.parseInt(a[2]), new LayState(p.level().dimension(), List.of(point(a, 3), end)));
                if (problem != null) throw new IllegalStateException(problem);
            });
            // bridge <x> <y> <z> <x> <y> <z>: one network without a cable, for two quantum ports
            case "bridge" -> server(p -> {
                var n = dev.siliconics.network.Networks.of(p.level().getServer());
                var one = (dev.siliconics.quantum.QuantumPort) p.level().getBlockEntity(pos(a, 1));
                var two = (dev.siliconics.quantum.QuantumPort) p.level().getBlockEntity(pos(a, 4));
                dev.siliconics.far.Bridges.join(n, n.newRunId(), one.device(), two.device(), 100);
            });
            // lead <x> <y> <z> <from> <to>: a thin lead between two places of a rack, -1 being its own sockets
            case "lead" -> server(p -> {
                String problem = ((dev.siliconics.rack.RackEntity) p.level().getBlockEntity(pos(a, 1))).lead(p, Integer.parseInt(a[4]), Integer.parseInt(a[5]), CableType.CAT6A);
                if (problem != null) throw new IllegalStateException(problem);
            });
            // loud: the game is heard, without its music, for a run that is recorded
            case "loud" -> {
                mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(1.0);
                mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC).set(0.0);
            }
            // option <path> <true or false>: a setting, for this run only
            case "option" -> dev.siliconics.Config.all().stream().filter(o -> o.path.equals(a[1])).forEach(o -> set(o, Boolean.parseBoolean(a[2])));
            // stranger <x> <y> <z>: the network of this machine belongs to someone else
            case "stranger" -> server(p -> {
                var device = ((dev.siliconics.block.MachineEntity) p.level().getBlockEntity(pos(a, 1))).deviceAt(Direction.UP, 0);
                dev.siliconics.network.Networks.of(p.level().getServer()).setAccess(device.id(), dev.siliconics.core.security.Access.ownedBy(java.util.UUID.nameUUIDFromBytes(new byte[] {1})));
            });
            // mail <x> <y> <z> <job> <time> <player> <computer or -> <address> <text>: a message in the inbox of this computer, "/" being a new line
            case "mail" -> server(p -> {
                var mail = computer(p, a).os().mail();
                String text = line.split(" +", 10)[9].replace(" / ", "\n");
                mail.add(new dev.siliconics.core.comms.Mail(0, player(a[6]), a[6], a[7].equals("-") ? "" : a[7].replace('_', ' '), a[8], Integer.parseInt(a[4]), Long.parseLong(a[5]), text, false), p.getUUID(), 50);
            });
            // contact <x> <y> <z> <name> <address>
            case "contact" -> server(p -> computer(p, a).os().mail().contacts().put(a[4], a[5]));
            // name <x> <y> <z> <words>
            case "name" -> server(p -> computer(p, a).rename(line.split(" +", 5)[4]));
            // block <x> <y> <z> <player>
            case "block" -> server(p -> computer(p, a).os().mail().blocked().put(player(a[4]), a[4]));
            // job <x> <y> <z> <number> <text>: the words of a job, "/" being a new line
            case "job" -> server(p -> computer(p, a).tasks().write(Integer.parseInt(a[4]) - 1, line.split(" +", 6)[5].replace(" / ", "\n")));
            // ask <x> <y> <z> <x> <y> <z> <player>: a stranger asks the second dish for a link that only carries messages
            case "ask" -> server(p -> {
                var n = dev.siliconics.network.Networks.of(p.level().getServer());
                remember(p, a[7]);
                long to = device(p, a, 4);
                dev.siliconics.comms.CommsData.of(p.level().getServer()).add(new dev.siliconics.comms.CommsData.Request(n.newRunId(), true, device(p, a, 1), to, dev.siliconics.core.comms.Address.text(to), player(a[7]), System.currentTimeMillis()));
            });
            // letters <x> <y> <z> <x> <y> <z>: a link between two dishes that only carries messages
            case "letters" -> server(p -> dev.siliconics.comms.CommsData.of(p.level().getServer()).add(new dev.siliconics.comms.CommsData.MessageLink(
                    dev.siliconics.network.Networks.of(p.level().getServer()).newRunId(), true, device(p, a, 1), device(p, a, 4))));
            // key <key> <scancode>: GLFW numbers, press a key as the window would, so that other mods hear it too
            case "key" -> mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), Integer.parseInt(a[1]), Integer.parseInt(a[2]), 1, 0);
            // inventory: the player's own, in survival
            case "inventory" -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            // controls: the game's list of keys
            case "controls" -> mc.setScreen(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(null, mc.options));
            // hold <item> [count]
            case "hold" -> server(p -> p.setItemInHand(InteractionHand.MAIN_HAND, stack(a[1], a.length > 2 ? Integer.parseInt(a[2]) : 1)));
            // use <x> <y> <z> <side> [sneak]: click the middle of a side with the held item
            case "use" -> server(p -> {
                Direction side = Direction.byName(a[4]);
                p.setShiftKeyDown(a.length > 5);
                Vec3 at = Vec3.atCenterOf(pos(a, 1)).relative(side, 0.5);
                p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(at, side, pos(a, 1), false));
                p.setShiftKeyDown(false);
            });
            // useitem: right click in the air with the held item, as the client does
            case "useitem" -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            // useair: click with the held item on nothing
            case "useair" -> server(p -> p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND));
            // hover <x> <y>: move the pointer, in window coordinates of the open screen's panel
            case "hover" -> pointer(a);
            // click <x> <y> [button]
            case "click" -> {
                pointer(a);
                int button = a.length > 3 ? Integer.parseInt(a[3]) : 0;
                mc.screen.mouseClicked(scaledX(), scaledY(), button);
                if (mc.screen != null) mc.screen.mouseReleased(scaledX(), scaledY(), button);
            }
            // press <x> <y> [button], release <x> <y> [button]: the left button if none is given, as the window would, so that other mods hear it too; a hover between them drags
            case "press", "release" -> {
                pointer(a);
                var button = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
                button.setAccessible(true);
                button.invoke(mc.mouseHandler, mc.getWindow().getWindow(), a.length > 3 ? Integer.parseInt(a[3]) : com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,
                        a[0].equals("press") ? com.mojang.blaze3d.platform.InputConstants.PRESS : com.mojang.blaze3d.platform.InputConstants.RELEASE, 0);
            }
            // search <words>: what the recipe viewer's list is narrowed to
            case "search" -> dev.siliconics.client.terminal.RecipeViewer.Slot.current.search(line.substring(7));
            // type <text>
            case "type" -> line.substring(5).chars().forEach(c -> mc.screen.charTyped((char) c, 0));
            // example <stage>: a part of the example world
            case "example" -> server(p -> new dev.siliconics.practice.Stations(p).stage(a[1]));
            // page <id>: open the guidebook at a page
            // chapter <number>: start a chapter of the practice world
            case "chapter" -> dev.siliconics.Packets.sendToServer(mc.player.registryAccess(), dev.siliconics.practice.Practice.CHANNEL, buf -> { buf.writeVarInt(dev.siliconics.practice.Practice.START); buf.writeVarInt(Integer.parseInt(a[1])); });
            case "scene" -> dev.siliconics.client.guide.GuideClient.show(stack(a[1], 1));
            case "page" -> dev.siliconics.client.guide.GuideClient.open(a[1]);
            // scroll <x> <y> <notches>
            case "scroll" -> { pointer(a); mc.screen.mouseScrolled(scaledX(), scaledY(), 0, Double.parseDouble(a[3])); }
            // close: shut the open screen
            case "close" -> mc.player.closeContainer();
            // hud <on|off>
            case "hud" -> { mc.options.hideGui = !a[1].equals("on"); }
            // card <x> <y> <z> <side> <type> <mode>: a card in the plate on that side of a block
            case "card" -> server(p -> {
                Direction side = Direction.byName(a[4]);
                var plate = (dev.siliconics.automation.PortPlate) ((dev.siliconics.cable.CableEntity) p.level().getBlockEntity(pos(a, 1).relative(side))).part(side.getOpposite());
                var card = stack(a[5] + "_card", 1);
                dev.siliconics.automation.CardItem.set(card, dev.siliconics.automation.CardSettings.DEFAULT.withMode(dev.siliconics.automation.Mode.valueOf(a[6])));
                if (!plate.fit(card)) throw new IllegalStateException("no fit on: " + line);
            });
            // listen: from now on keep every sound of the mod that starts
            // A loop is announced again and again while it plays, for the subtitles.
            case "listen" -> mc.getSoundManager().addListener((sound, set, range) -> { if (sound.getLocation().getNamespace().equals("siliconics") && !heard.contains(sound)) heard.add(sound); });
            // sounds <words>: write down which of them play now, and how many started since the last time
            case "sounds" -> {
                System.out.println("SOUNDS " + line.substring(7) + ": " + (heard.size() - told) + " started " + heard.subList(told, heard.size()).stream().map(o -> o.getLocation().getPath()).toList() + ", playing " + heard.stream().filter(mc.getSoundManager()::isActive)
                        .map(o -> o.getLocation().getPath() + String.format(java.util.Locale.ROOT, "@%.1f vol %.2f", o.getX(), o.getVolume())).toList());
                told = heard.size();
            }
            // wires <words>: count the blocks of cable round the player that this game draws otherwise than the server has them
            case "wires" -> {
                var draw = dev.siliconics.cable.CableEntity.class.getDeclaredMethod("draw");
                draw.setAccessible(true);
                java.util.Map<BlockPos, List<dev.siliconics.cable.Strand>> seen = new java.util.HashMap<>();
                List<BlockPos> stale = new ArrayList<>();
                int cx = mc.player.blockPosition().getX() >> 4, cz = mc.player.blockPosition().getZ() >> 4;
                for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) for (var e : mc.level.getChunk(x, z).getBlockEntities().values()) {
                    if (!(e instanceof dev.siliconics.cable.CableEntity c)) continue;
                    seen.put(c.getBlockPos(), List.copyOf(c.strands()));
                    if (!c.boxes().equals(draw.invoke(c))) stale.add(c.getBlockPos());
                }
                server(p -> {
                    int all = 0, lost = 0;
                    for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) for (var e : p.level().getChunk(x, z).getBlockEntities().values()) {
                        if (!(e instanceof dev.siliconics.cable.CableEntity c)) continue;
                        all++;
                        if (!List.copyOf(c.strands()).equals(seen.get(c.getBlockPos()))) lost++;
                    }
                    System.out.println("WIRES " + line.substring(6) + ": " + all + " blocks, " + lost + " without their cables, " + stale.size() + " drawn wrong " + stale);
                });
            }
            // drawn <x y z>: stops if the block there has no face to draw, so that it cannot be seen
            case "drawn" -> {
                var model = mc.getBlockRenderer().getBlockModel(mc.level.getBlockState(pos(a, 1)));
                var known = mc.level.getModelDataManager().getAt(pos(a, 1));
                var data = model.getModelData(mc.level, pos(a, 1), mc.level.getBlockState(pos(a, 1)), known == null ? net.neoforged.neoforge.client.model.data.ModelData.EMPTY : known);
                int faces = model.getQuads(mc.level.getBlockState(pos(a, 1)), null, net.minecraft.util.RandomSource.create(1), data, null).size();
                for (Direction d : Direction.values()) faces += model.getQuads(mc.level.getBlockState(pos(a, 1)), d, net.minecraft.util.RandomSource.create(1), data, null).size();
                if (faces == 0) throw new IllegalStateException(mc.level.getBlockState(pos(a, 1)) + " is not drawn");
            }
            // shot <name>
            case "shot" -> {
                out.mkdirs();
                Screenshot.grab(out, a[1] + ".png", mc.getMainRenderTarget(), c -> {});
                System.out.println("SHOT " + a[1] + " screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName()));
            }
            default -> throw new IllegalArgumentException("unknown step");
        }
    }

    private interface Job { void run(ServerPlayer p) throws Exception; }
    @SuppressWarnings("unchecked")
    private static void set(dev.siliconics.Config.Option<?> option, boolean to) { ((dev.siliconics.Config.Option<Boolean>) option).bind(() -> to); }

    /** So that windows can show a player who is not there by name. */
    private static void remember(ServerPlayer p, String name) {
        p.level().getServer().getProfileCache().add(new com.mojang.authlib.GameProfile(player(name), name));
    }
    private static java.util.UUID player(String name) { return java.util.UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    private static long device(ServerPlayer p, String[] a, int i) { return ((dev.siliconics.block.MachineEntity) p.level().getBlockEntity(pos(a, i))).deviceAt(Direction.UP, 0).id(); }
    private static dev.siliconics.computer.Computer computer(ServerPlayer p, String[] a) { return (dev.siliconics.computer.Computer) ((dev.siliconics.block.MachineEntity) p.level().getBlockEntity(pos(a, 1))).deviceAt(Direction.UP, 0); }

    private void server(Job job) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            try {
                job.run(server.getPlayerList().getPlayer(mc.player.getUUID()));
            } catch (Exception e) {
                e.printStackTrace(System.out);
                failed = String.valueOf(e);
            }
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static net.minecraft.world.level.block.state.BlockState facing(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.state.properties.Property prop, String name) {
        Optional<Comparable> value = prop.getValue(name);
        return value.isPresent() ? (net.minecraft.world.level.block.state.BlockState) state.setValue(prop, value.get()) : state;
    }
    private static double d(String s) { return Double.parseDouble(s); }
    private static float f(String s) { return Float.parseFloat(s); }
    private static BlockPos pos(String[] a, int i) { return new BlockPos(Integer.parseInt(a[i]), Integer.parseInt(a[i + 1]), Integer.parseInt(a[i + 2])); }
    private static LayState.Point point(String[] a, int i) {
        Direction side = Direction.byName(a[i + 3]);
        return new LayState.Point(pos(a, i).relative(side), Optional.of(side.getOpposite()), 0.5);
    }
    private static net.minecraft.world.item.ItemStack stack(String item, int count) {
        var id = net.minecraft.resources.ResourceLocation.parse(item.contains(":") ? item : "siliconics:" + item);
        return new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IllegalArgumentException("no item " + id)), count);
    }

    private double scaledX() { return mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth(); }
    private double scaledY() { return mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight(); }
    /** The game takes no click while the last thing touched was a key, and somebody may be typing. */
    private void mouse() { mc.setLastInputType(net.minecraft.client.InputType.MOUSE); }
    private void pointer(String[] a) {
        mouse();
        double left = 0, top = 0;
        if (mc.screen instanceof dev.siliconics.client.ui.SyncedScreen<?> s) { left = s.window().getX(); top = s.window().getY(); }
        var w = mc.getWindow();
        // s<number> 0 is the middle of that slot of the open window.
        var slot = a[1].startsWith("s") ? mc.player.containerMenu.getSlot(Integer.parseInt(a[1].substring(1))) : null;
        double x = (left + (slot != null ? slot.x + 8 : d(a[1]))) * w.getScreenWidth() / w.getGuiScaledWidth(), y = (top + (slot != null ? slot.y + 8 : d(a[2]))) * w.getScreenHeight() / w.getGuiScaledHeight();
        // The first call may only take the pointer's place, so it is told twice.
        try {
            var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
            move.setAccessible(true);
            move.invoke(mc.mouseHandler, w.getWindow(), x, y);
            move.invoke(mc.mouseHandler, w.getWindow(), x, y);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}

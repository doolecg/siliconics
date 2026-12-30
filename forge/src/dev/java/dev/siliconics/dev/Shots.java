package dev.siliconics.dev;

import dev.siliconics.automation.Automation;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.core.CableType;
import dev.siliconics.mc.AbstractContainerScreen;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Flat;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Screen;
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.Faces;
import dev.siliconics.wifi.Wifi;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandSenderWrapper;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.MouseHelper;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Plays a script in a new flat world and saves pictures, so that screens and models can be checked without a person at the keyboard.
 * The script is the file named by the system property {@code shots}. Steps: see {@link #step}. Scripts of newer lines work too: their
 * ground lies at -61, and every height below 0 is moved up to the ground of a flat world here. This is never in the released jar.
 */
@Mod(modid = "siliconics_shots", name = "Siliconics Shots", version = "1", clientSideOnly = true, dependencies = "required-after:siliconics")
public final class Shots {
    private final Deque<String> steps = new ArrayDeque<>();
    private Minecraft mc;
    private final File out = new File(System.getProperty("shots.out", "."));
    private final List<BlockPos> fed = new java.util.concurrent.CopyOnWriteArrayList<>();
    private int wait = 40;
    private boolean started, entering;
    private String failed;

    @Mod.EventHandler public void setUp(FMLPreInitializationEvent event) throws IOException {
        String script = System.getProperty("shots");
        if (script == null) return;
        for (String line : Files.readAllLines(Paths.get(script))) if (!line.trim().isEmpty() && !line.startsWith("#")) steps.add(line.trim());
        MinecraftForge.EVENT_BUS.register(this);
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent e) { if (e.phase == TickEvent.Phase.END) tick(); }
    // A narrow view from far off draws blocks with almost no perspective, like a plain render of the model.
    @SubscribeEvent public void view(EntityViewRenderEvent.FOVModifier e) { if (fov > 0) e.setFOV((float) fov); }
    /** The game asks its window for the pointer in every frame, and that knows only the real one. */
    @SubscribeEvent public void frame(TickEvent.RenderTickEvent e) { if (e.phase == TickEvent.Phase.START && pointed) aim(); }

    /** The pointer belongs to whoever sits at the computer: a game that plays a script never catches or moves it. */
    private static final class HandsOff extends MouseHelper {
        @Override public void grabMouseCursor() {}
        @Override public void ungrabMouseCursor() {}
        @Override public void mouseXYChange() { deltaX = deltaY = 0; }
    }

    private double fov = -1;
    private boolean muted;
    private final List<ISound> heard = new ArrayList<>();
    private int told;

    private void tick() {
        // Mods are made before the game itself is ready.
        mc = Minecraft.getMinecraft();
        // Nobody wants to hear the music of a game that only takes pictures.
        if (!muted) { muted = true; mc.mouseHelper = new HandsOff(); mc.gameSettings.setSoundLevel(SoundCategory.MASTER, 0); mc.gameSettings.pauseOnLostFocus = false; }
        if (started && mc.player != null && mc.world != null) server(p -> { for (BlockPos at : fed) if (p.world.getTileEntity(at) instanceof Faces.Energy e) e.energyAt(null).insert(Long.MAX_VALUE / 4, true); });
        if (wait-- > 0) return;
        if (!started) {
            if (!(mc.currentScreen instanceof GuiMainMenu)) return;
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
            // join <host> <port>: only as the first step, to play on a server that is running
            if (steps.peek().startsWith("join ")) {
                String[] to = steps.poll().split(" ");
                mc.displayGuiScreen(new net.minecraft.client.multiplayer.GuiConnecting(mc.currentScreen, mc, to[1], Integer.parseInt(to[2])));
                return;
            }
            String name = steps.peek().startsWith("world ") ? steps.poll().substring(6) : "shots";
            mc.launchIntegratedServer("shots_" + System.currentTimeMillis(), name, new WorldSettings(1, GameType.CREATIVE, false, false, WorldType.FLAT).enableCommands());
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
            String words = Component.translatable("siliconics.practice.button").getString();
            List<GuiButton> buttons = ReflectionHelper.getPrivateValue(GuiScreen.class, mc.currentScreen, "buttonList", "field_146292_n");
            for (GuiButton b : new ArrayList<>(buttons)) if (b.id == -731_900) { clicked(b.x + b.width / 2, b.y + b.height / 2, 0); return; }
            throw new IllegalStateException("no button " + words + " on the title screen");
        }
        if (mc.player == null || mc.world == null) return;
        if (failed != null) {
            System.out.println("SHOTS FAILED: " + failed);
            failed = null;
            // The scripts after it are still worth playing.
            while (!steps.isEmpty() && !steps.peek().equals("fresh")) steps.poll();
        }
        String step = steps.poll();
        if (step == null) {
            System.out.println("SHOTS DONE");
            mc.shutdown();
            return;
        }
        wait = 2;
        // fresh: the next script begins, in a world of its own
        if (step.equals("fresh")) {
            fed.clear();
            fov = -1;
            pointed = held = false;
            wait = 20;
            started = false;
            mc.world.sendQuittingDisconnectingPacket();
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
            return;
        }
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
            case "fov" -> fov = a[1].equals("off") ? -1 : Double.parseDouble(a[1]);
            // cmd <command>: run as the player with full permissions
            case "cmd" -> server(p -> command(p, line.substring(4)));
            // look <x> <y> <z> <yaw> <pitch>: stand with the eyes here, flying
            case "look" -> server(p -> {
                p.capabilities.isFlying = true;
                p.sendPlayerAbilities();
                p.connection.setPlayerLocation(d(a[1]), up(d(a[2])) - p.getEyeHeight(), d(a[3]), f(a[4]), f(a[5]));
            });
            // place <x> <y> <z> <facing> <item> [player]: as a player would, so that machines have an owner
            case "place" -> server(p -> {
                var stack = stack(a[5], 1);
                var block = ((ItemBlock) stack.getItem()).getBlock();
                IBlockState state = block.getDefaultState();
                for (IProperty<?> prop : state.getPropertyKeys()) if (prop.getName().equals("facing")) state = facing(state, prop, a[4]);
                p.world.setBlockState(pos(a, 1), state);
                block.onBlockPlacedBy(p.world, pos(a, 1), state, p, stack);
                if (a.length > 6) {
                    remember(p, a[6]);
                    ((dev.siliconics.network.Owned) p.world.getTileEntity(pos(a, 1))).owner(player(a[6]));
                }
            });
            // put <x> <y> <z> <slot> <item> [count]
            case "put" -> server(p -> {
                Object at = p.world.getTileEntity(pos(a, 1));
                if (!(at instanceof IInventory) && at instanceof dev.siliconics.block.MachineEntity m) at = m.deviceAt(EnumFacing.UP, 0);
                ((IInventory) at).setInventorySlotContents(Integer.parseInt(a[4]), stack(a[5], a.length > 6 ? Integer.parseInt(a[6]) : 1));
            });
            // module <x> <y> <z> <slot> <item>: into the module slots of a machine
            case "module" -> server(p -> ((dev.siliconics.block.MachineEntity) p.world.getTileEntity(pos(a, 1))).upgrades().setInventorySlotContents(Integer.parseInt(a[4]), stack(a[5], 1)));
            // stick <x> <y> <z> <slot> <maker or -> <result> <count> <input> <count>...: a recipe stick for a memory reader or a fabricator
            case "stick" -> server(p -> {
                var keys = dev.siliconics.Keys.in(RegistryAccess.GAME);
                List<dev.siliconics.core.craft.Ingredient> inputs = new ArrayList<>();
                for (int i = 8; i < a.length; i += 2) inputs.add(new dev.siliconics.core.craft.Ingredient(List.of(keys.of(stack(a[i], 1))), Integer.parseInt(a[i + 1])));
                var result = new dev.siliconics.core.ResAmount(keys.of(stack(a[6], 1)), Integer.parseInt(a[7]));
                var written = dev.siliconics.automation.RecipeStick.write(new dev.siliconics.core.craft.Recipe(a[6], result, inputs, List.of(), a[5].equals("-") ? "" : a[5], a[5].equals("-")));
                var at = p.world.getTileEntity(pos(a, 1));
                (at instanceof dev.siliconics.automation.MemoryReader r ? r.sticks() : ((dev.siliconics.automation.Fabricator) at).stick()).setInventorySlotContents(Integer.parseInt(a[4]), written);
            });
            // feed <x> <y> <z>: keep this block full of energy from now on
            case "feed" -> fed.add(pos(a, 1));
            // lay <type> <colour or -1> <x> <y> <z> <side> <x> <y> <z> <side>: a cable between sides of two blocks
            case "lay" -> server(p -> {
                String problem = Laying.lay(p, CableType.valueOf(a[1].toUpperCase()), Integer.parseInt(a[2]),
                        new LayState(Levels.dimension(p.world), List.of(point(a, 3), point(a, 7))));
                if (problem != null) throw new IllegalStateException(problem + " on: " + line);
            });
            // join <type> <colour or -1> <x> <y> <z> <side> <x> <y> <z>: a cable from the side of a block to the cable in another block
            case "join" -> server(p -> {
                var cable = (dev.siliconics.cable.CableEntity) p.world.getTileEntity(pos(a, 7));
                var end = new LayState.Point(pos(a, 7), Optional.empty(), 0, Optional.of(cable.strands().getFirst().run()));
                String problem = Laying.lay(p, CableType.valueOf(a[1].toUpperCase()), Integer.parseInt(a[2]), new LayState(Levels.dimension(p.world), List.of(point(a, 3), end)));
                if (problem != null) throw new IllegalStateException(problem);
            });
            // bridge <x> <y> <z> <x> <y> <z>: entangle two quantum ports, so that a cluster has an elsewhere
            case "bridge" -> server(p -> {
                var n = dev.siliconics.network.Networks.of(p.server);
                var one = (dev.siliconics.quantum.QuantumPort) p.world.getTileEntity(pos(a, 1));
                var two = (dev.siliconics.quantum.QuantumPort) p.world.getTileEntity(pos(a, 4));
                dev.siliconics.far.Bridges.join(n, n.newRunId(), one.device(), two.device(), 100);
            });
            // lead <x> <y> <z> <from> <to>: a thin lead between two places of a rack, -1 being its own sockets
            case "lead" -> server(p -> {
                String problem = ((dev.siliconics.rack.RackEntity) p.world.getTileEntity(pos(a, 1))).lead(p, Integer.parseInt(a[4]), Integer.parseInt(a[5]), CableType.CAT6A);
                if (problem != null) throw new IllegalStateException(problem);
            });
            // loud: the game is heard, without its music, for a run that is recorded
            case "loud" -> {
                mc.gameSettings.setSoundLevel(SoundCategory.MASTER, 1);
                mc.gameSettings.setSoundLevel(SoundCategory.MUSIC, 0);
            }
            // option <path> <true or false>: a setting, for this run only
            case "option" -> dev.siliconics.Config.all().stream().filter(o -> o.path.equals(a[1])).forEach(o -> set(o, Boolean.parseBoolean(a[2])));
            // stranger <x> <y> <z>: the network of this machine belongs to someone else
            case "stranger" -> server(p -> {
                var device = ((dev.siliconics.block.MachineEntity) p.world.getTileEntity(pos(a, 1))).deviceAt(EnumFacing.UP, 0);
                dev.siliconics.network.Networks.of(p.server).setAccess(device.id(), dev.siliconics.core.security.Access.ownedBy(java.util.UUID.nameUUIDFromBytes(new byte[] {1})));
            });
            // mail <x> <y> <z> <job> <time> <player> <computer or -> <address> <text>: a message in the inbox of this computer, "/" being a new line
            case "mail" -> server(p -> {
                var mail = computer(p, a).os().mail();
                String text = line.split(" +", 10)[9].replace(" / ", "\n");
                mail.add(new dev.siliconics.core.comms.Mail(0, player(a[6]), a[6], a[7].equals("-") ? "" : a[7].replace('_', ' '), a[8], Integer.parseInt(a[4]), Long.parseLong(a[5]), text, false), p.getUniqueID(), 50);
            });
            // contact <x> <y> <z> <name> <address>
            case "contact" -> server(p -> computer(p, a).os().mail().contacts().put(a[4], a[5]));
            // block <x> <y> <z> <player>
            case "block" -> server(p -> computer(p, a).os().mail().blocked().put(player(a[4]), a[4]));
            // job <x> <y> <z> <number> <text>: the words of a job, "/" being a new line
            case "job" -> server(p -> computer(p, a).tasks().write(Integer.parseInt(a[4]) - 1, line.split(" +", 6)[5].replace(" / ", "\n")));
            // ask <x> <y> <z> <x> <y> <z> <player>: a stranger asks the second dish for a link that only carries messages
            case "ask" -> server(p -> {
                var n = dev.siliconics.network.Networks.of(p.server);
                remember(p, a[7]);
                long to = device(p, a, 4);
                dev.siliconics.comms.CommsData.of(p.server).add(new dev.siliconics.comms.CommsData.Request(n.newRunId(), true, device(p, a, 1), to, dev.siliconics.core.comms.Address.text(to), player(a[7]), System.currentTimeMillis()));
            });
            // letters <x> <y> <z> <x> <y> <z>: a link between two dishes that only carries messages
            case "letters" -> server(p -> dev.siliconics.comms.CommsData.of(p.server).add(new dev.siliconics.comms.CommsData.MessageLink(
                    dev.siliconics.network.Networks.of(p.server).newRunId(), true, device(p, a, 1), device(p, a, 4))));
            // key <key> <scancode>: numbers of newer lines, see KEYS
            case "key" -> key(KEYS.getOrDefault(a[1], 0));
            // inventory: the player's own, in survival
            case "inventory" -> mc.displayGuiScreen(new GuiInventory(mc.player));
            // hold <item> [count]
            case "hold" -> server(p -> p.setHeldItem(EnumHand.MAIN_HAND, stack(a[1], a.length > 2 ? Integer.parseInt(a[2]) : 1)));
            // use <x> <y> <z> <side> [sneak]: click the middle of a side with the held item
            case "use" -> server(p -> {
                EnumFacing side = EnumFacing.byName(a[4]);
                p.setSneaking(a.length > 5);
                p.interactionManager.processRightClickBlock(p, p.world, p.getHeldItemMainhand(), EnumHand.MAIN_HAND, pos(a, 1), side, 0.5f + side.getXOffset() * 0.5f, 0.5f + side.getYOffset() * 0.5f, 0.5f + side.getZOffset() * 0.5f);
                p.setSneaking(false);
            });
            // useitem: right click in the air with the held item, as the client does
            case "useitem" -> mc.playerController.processRightClick(mc.player, mc.world, EnumHand.MAIN_HAND);
            // useair: click with the held item on nothing
            case "useair" -> server(p -> p.interactionManager.processRightClick(p, p.world, p.getHeldItemMainhand(), EnumHand.MAIN_HAND));
            // hover <x> <y>: move the pointer, in window coordinates of the open screen's panel
            case "hover" -> pointer(a);
            // click <x> <y> [button]
            case "click" -> {
                pointer(a);
                int button = a.length > 3 ? Integer.parseInt(a[3]) : 0;
                clicked((int) x, (int) y, button);
                if (mc.currentScreen != null) released((int) x, (int) y, button);
            }
            // press <x> <y>, release <x> <y>: the left button; a hover between them drags
            case "press" -> { pointer(a); clicked((int) x, (int) y, 0); held = true; }
            case "release" -> { pointer(a); released((int) x, (int) y, 0); held = false; }
            // jei <x> <y> down|up: the left button at a place of the whole picture, for the item list of JEI, which listens before the screen does
            case "jei" -> {
                x = d(a[1]);
                y = d(a[2]);
                pointed = true;
                aim();
                if (a[3].equals("move")) return;
                boolean down = a[3].equals("down");
                ReflectionHelper.setPrivateValue(Mouse.class, null, 0, "eventButton");
                ReflectionHelper.setPrivateValue(Mouse.class, null, down, "eventState");
                boolean taken = MinecraftForge.EVENT_BUS.post(new net.minecraftforge.client.event.GuiScreenEvent.MouseInputEvent.Pre(mc.currentScreen));
                System.out.println("SHOTS: JEI " + (taken ? "took" : "left") + " the click");
                ReflectionHelper.setPrivateValue(Mouse.class, null, -1, "eventButton");
            }
            // screen <name>: a screen of the game that lists something of ours
            case "screen" -> mc.displayGuiScreen(switch (a[1]) {
                case "controls" -> new net.minecraft.client.gui.GuiControls(null, mc.gameSettings);
                case "options" -> new net.minecraft.client.gui.GuiOptions(null, mc.gameSettings);
                case "advancements" -> new net.minecraft.client.gui.advancements.GuiScreenAdvancements(mc.player.connection.getAdvancementManager());
                case "stats" -> new net.minecraft.client.gui.achievement.GuiStats(null, mc.player.getStatFileWriter());
                case "creative" -> new net.minecraft.client.gui.inventory.GuiContainerCreative(mc.player);
                case "config" -> net.minecraftforge.fml.client.FMLClientHandler.instance().getGuiFactoryFor(net.minecraftforge.fml.common.Loader.instance().getIndexedModList().get("siliconics")).createConfigGui(null);
                default -> throw new IllegalArgumentException("no screen " + a[1]);
            });
            // modlist: the list of mods, with ours picked out
            case "modlist" -> {
                var list = new net.minecraftforge.fml.client.GuiModList(null);
                mc.displayGuiScreen(list);
                List<net.minecraftforge.fml.common.ModContainer> all = ReflectionHelper.getPrivateValue(net.minecraftforge.fml.client.GuiModList.class, list, "mods");
                for (int i = 0; i < all.size(); i++) if (all.get(i).getModId().equals("siliconics")) list.selectModIndex(i);
            }
            // say <words>: in the chat, where a server also takes commands
            case "say" -> mc.player.sendChatMessage(line.substring(4));
            // rightclick <x> <y> <z> <side>: as the player's own mouse does it, also on a server
            case "rightclick" -> {
                BlockPos at = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
                mc.playerController.processRightClickBlock(mc.player, mc.world, at, EnumFacing.byName(a[4]), new net.minecraft.util.math.Vec3d(at).add(0.5, 0.5, 0.5), EnumHand.MAIN_HAND);
            }
            // setting <path>: writes the value this side works with
            case "setting" -> dev.siliconics.Config.all().stream().filter(o -> o.path.equals(a[1])).forEach(o -> System.out.println("SHOTS: " + o.path + " = " + o.get()));
            // recipes <item>, uses <item>: the pages of JEI
            case "recipes" -> Jei.show(stack(a[1], 1), true);
            case "uses" -> Jei.show(stack(a[1], 1), false);
            // search <words>: what the recipe viewer's list is narrowed to
            case "search" -> dev.siliconics.client.terminal.RecipeViewer.Slot.current.search(line.substring(7));
            // type <text>
            case "type" -> line.substring(5).chars().forEach(c -> typed((char) c, 0));
            // example <stage>: a part of the example world
            case "example" -> server(p -> new dev.siliconics.practice.Stations(p).stage(a[1]));
            // page <id>: open the guidebook at a page
            // chapter <number>: start a chapter of the practice world
            case "chapter" -> dev.siliconics.Packets.sendToServer(RegistryAccess.GAME, dev.siliconics.practice.Practice.CHANNEL, buf -> { buf.writeVarInt(dev.siliconics.practice.Practice.START); buf.writeVarInt(Integer.parseInt(a[1])); });
            case "scene" -> dev.siliconics.client.guide.GuideClient.show(stack(a[1], 1));
            case "page" -> dev.siliconics.client.guide.GuideClient.open(a[1]);
            // scroll <x> <y> <notches>
            case "scroll" -> {
                pointer(a);
                if (mc.currentScreen instanceof AbstractContainerScreen<?> own) own.mouseScrolled(x, y, 0, d(a[3]));
                else if (mc.currentScreen instanceof Screen own) own.mouseScrolled(x, y, 0, d(a[3]));
            }
            // close: shut the open screen
            case "close" -> mc.player.closeScreen();
            // hud <on|off>
            case "hud" -> { mc.gameSettings.hideGUI = !a[1].equals("on"); }
            // card <x> <y> <z> <side> <type> <mode>: a card in the plate on that side of a block
            case "card" -> server(p -> {
                EnumFacing side = EnumFacing.byName(a[4]);
                var plate = (dev.siliconics.automation.PortPlate) ((dev.siliconics.cable.CableEntity) p.world.getTileEntity(pos(a, 1).offset(side))).part(side.getOpposite());
                var card = stack(a[5] + "_card", 1);
                dev.siliconics.automation.CardItem.set(card, dev.siliconics.automation.CardSettings.DEFAULT.withMode(dev.siliconics.automation.Mode.valueOf(a[6])));
                if (!plate.fit(card)) throw new IllegalStateException("no fit on: " + line);
            });
            // listen: from now on keep every sound of the mod that starts
            // A loop is announced again and again while it plays, for the subtitles.
            case "listen" -> mc.getSoundHandler().addListener((sound, set) -> { if (sound.getSoundLocation().getNamespace().equals("siliconics") && !heard.contains(sound)) heard.add(sound); });
            // sounds <words>: write down which of them play now, and how many started since the last time
            case "sounds" -> {
                System.out.println("SOUNDS " + line.substring(7) + ": " + (heard.size() - told) + " started " + heard.subList(told, heard.size()).stream().map(o -> o.getSoundLocation().getPath()).toList() + ", playing "
                        + heard.stream().filter(mc.getSoundHandler()::isSoundPlaying).map(o -> o.getSoundLocation().getPath() + String.format(java.util.Locale.ROOT, "@%.1f vol %.2f", o.getXPosF(), o.getVolume())).toList());
                told = heard.size();
            }
            // wires <words>: count the blocks of cable round the player that this game draws otherwise than the server has them
            case "wires" -> {
                var draw = dev.siliconics.cable.CableEntity.class.getDeclaredMethod("draw");
                draw.setAccessible(true);
                java.util.Map<BlockPos, List<dev.siliconics.cable.Strand>> seen = new java.util.HashMap<>();
                List<BlockPos> stale = new ArrayList<>();
                int cx = mc.player.getPosition().getX() >> 4, cz = mc.player.getPosition().getZ() >> 4;
                for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) for (var e : mc.world.getChunk(x, z).getTileEntityMap().values()) {
                    if (!(e instanceof dev.siliconics.cable.CableEntity c)) continue;
                    seen.put(c.getPos(), List.copyOf(c.strands()));
                    if (!c.boxes().equals(draw.invoke(c))) stale.add(c.getPos());
                }
                server(p -> {
                    int all = 0, lost = 0;
                    for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) for (var e : p.world.getChunk(x, z).getTileEntityMap().values()) {
                        if (!(e instanceof dev.siliconics.cable.CableEntity c)) continue;
                        all++;
                        if (!List.copyOf(c.strands()).equals(seen.get(c.getPos()))) lost++;
                    }
                    System.out.println("WIRES " + line.substring(6) + ": " + all + " blocks, " + lost + " without their cables, " + stale.size() + " drawn wrong " + stale);
                });
            }
            // shot <name>
            case "shot" -> {
                out.mkdirs();
                ScreenShotHelper.saveScreenshot(out, a[1] + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                System.out.println("SHOT " + a[1] + " screen=" + (mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName()));
            }
            default -> throw new IllegalArgumentException("unknown step");
        }
    }

    private interface Job { void run(EntityPlayerMP p) throws Exception; }
    @SuppressWarnings("unchecked")
    private static void set(dev.siliconics.Config.Option<?> option, boolean to) { ((dev.siliconics.Config.Option<Boolean>) option).bind(() -> to); }

    /** So that windows can show a player who is not there by name. */
    private static void remember(EntityPlayerMP p, String name) {
        p.server.getPlayerProfileCache().addEntry(new com.mojang.authlib.GameProfile(player(name), name));
    }
    private static java.util.UUID player(String name) { return java.util.UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    private static long device(EntityPlayerMP p, String[] a, int i) { return ((dev.siliconics.block.MachineEntity) p.world.getTileEntity(pos(a, i))).deviceAt(EnumFacing.UP, 0).id(); }
    private static dev.siliconics.computer.Computer computer(EntityPlayerMP p, String[] a) { return (dev.siliconics.computer.Computer) ((dev.siliconics.block.MachineEntity) p.world.getTileEntity(pos(a, 1))).deviceAt(EnumFacing.UP, 0); }

    private void server(Job job) {
        var server = mc.getIntegratedServer();
        // On a server of others there is nothing to reach into.
        if (server == null) return;
        server.addScheduledTask(() -> {
            try {
                job.run(server.getPlayerList().getPlayerByUUID(mc.player.getUniqueID()));
            } catch (Exception e) {
                e.printStackTrace(System.out);
                failed = String.valueOf(e);
            }
        });
    }

    /** The commands that scripts of newer lines use most, by the names those have for blocks and items. */
    private void command(EntityPlayerMP p, String line) throws net.minecraft.nbt.NBTException {
        String[] a = line.split(" +");
        switch (a[0]) {
            case "fill" -> {
                IBlockState to = block(a[7]);
                BlockPos from = pos(a, 1), till = pos(a, 4);
                String how = a.length > 8 ? a[8] : "";
                for (BlockPos at : BlockPos.getAllInBox(from, till)) {
                    boolean outside = at.getX() == from.getX() || at.getX() == till.getX() || at.getY() == from.getY() || at.getY() == till.getY() || at.getZ() == from.getZ() || at.getZ() == till.getZ();
                    if (how.equals("replace") && a.length > 9 && p.world.getBlockState(at).getBlock() != block(a[9]).getBlock()) continue;
                    if (how.equals("outline") && !outside) continue;
                    p.world.setBlockState(at, how.equals("hollow") && !outside ? net.minecraft.init.Blocks.AIR.getDefaultState() : to, 2);
                }
            }
            case "setblock" -> {
                String what = line.split(" +", 5)[4];
                p.world.setBlockState(pos(a, 1), block(what), 3);
                if (what.contains("{")) merge(p, pos(a, 1), what.substring(what.indexOf('{')));
            }
            // data merge block x y z {...}
            case "data" -> merge(p, pos(a, 3), line.split(" +", 7)[6]);
            case "gamemode" -> p.setGameType(GameType.parseGameTypeWithDefault(a[1], GameType.CREATIVE));
            case "give" -> p.inventory.addItemStackToInventory(stack(a[2], a.length > 3 ? Integer.parseInt(a[3]) : 1));
            case "tp" -> p.connection.setPlayerLocation(d(a[2]), up(d(a[3])), d(a[4]), f(a[5]), f(a[6]));
            // item replace block x y z container.n with item [count]
            // item replace entity @s hotbar.n with item [count]
            case "item" -> {
                if (a[2].equals("entity")) { p.inventory.setInventorySlotContents(slot(p, a[4]), stack(a[6], a.length > 7 ? Integer.parseInt(a[7]) : 1)); return; }
                ((IInventory) p.world.getTileEntity(pos(a, 3))).setInventorySlotContents(Integer.parseInt(a[6].substring(10)), stack(a[8], a.length > 9 ? Integer.parseInt(a[9]) : 1));
            }
            default -> {
                for (String[] name : RULES) line = line.replace(name[0], name[1]);
                // Its answer in the chat would be in the picture.
                p.server.getEntityWorld().getGameRules().setOrCreateGameRule("sendCommandFeedback", "false");
                p.server.getCommandManager().executeCommand(new CommandSenderWrapper(p, null, null, null, p, false) { @Override public boolean canUseCommand(int level, String name) { return true; } }, line);
            }
        }
    }
    /** The place in the player's inventory for the names newer lines use. */
    private static int slot(EntityPlayerMP p, String name) {
        return switch (name) {
            case "weapon", "weapon.mainhand" -> p.inventory.currentItem;
            case "weapon.offhand" -> 40;
            case "armor.feet" -> 36;
            case "armor.legs" -> 37;
            case "armor.chest" -> 38;
            case "armor.head" -> 39;
            default -> Integer.parseInt(name.substring(name.indexOf('.') + 1)) + (name.startsWith("inventory.") ? 9 : 0);
        };
    }
    /** Writes over what a block entity holds; the things in a chest go by their newer names. */
    private static void merge(EntityPlayerMP p, BlockPos at, String text) throws net.minecraft.nbt.NBTException {
        net.minecraft.tileentity.TileEntity on = p.world.getTileEntity(at);
        NBTTagCompound tag = JsonToNBT.getTagFromJson(text);
        if (on instanceof IInventory chest && tag.hasKey("Items")) {
            for (net.minecraft.nbt.NBTBase one : tag.getTagList("Items", 10)) {
                NBTTagCompound item = (NBTTagCompound) one;
                ItemStack stack = Flat.stack(item.getString("id"), Math.max(1, item.getInteger("count")));
                if (!stack.isEmpty()) chest.setInventorySlotContents(item.getByte("Slot"), stack);
            }
            return;
        }
        NBTTagCompound all = on.writeToNBT(new NBTTagCompound());
        all.merge(tag);
        on.readFromNBT(all);
        on.markDirty();
        p.world.notifyBlockUpdate(at, p.world.getBlockState(at), p.world.getBlockState(at), 3);
    }
    private static final String[][] RULES = {{"time set midnight", "time set 18000"}, {"advance_time", "doDaylightCycle"}, {"spawn_mobs", "doMobSpawning"}, {"advance_weather", "doWeatherCycle"}, {"send_command_feedback", "sendCommandFeedback"}, {"@e[type=slime]", "@e[type=minecraft:slime]"},
            {"@e[type=item]", "@e[type=minecraft:item]"}};
    private static IBlockState block(String id) {
        int tag = id.indexOf('{');
        IBlockState s = Flat.parse(tag < 0 ? id : id.substring(0, tag));
        if (s == null) throw new IllegalArgumentException("no block " + id);
        return s;
    }

    static <T extends Comparable<T>> IBlockState facing(IBlockState state, IProperty<T> prop, String name) {
        T value = prop.parseValue(name).orNull();
        return value == null ? state : state.withProperty(prop, value);
    }
    private static double d(String s) { return Double.parseDouble(s); }
    private static float f(String s) { return Float.parseFloat(s); }
    private static double up(double y) { return y < 0 ? y + 64 : y; }
    private static BlockPos pos(String[] a, int i) { return new BlockPos(Integer.parseInt(a[i]), (int) up(Integer.parseInt(a[i + 1])), Integer.parseInt(a[i + 2])); }
    private static LayState.Point point(String[] a, int i) {
        EnumFacing side = EnumFacing.byName(a[i + 3]);
        return new LayState.Point(pos(a, i).offset(side), Optional.of(side.getOpposite()), 0.5);
    }
    private static ItemStack stack(String item, int count) {
        if (item.equals("minecraft:air")) return ItemStack.EMPTY;
        int with = item.indexOf('[');
        String id = with < 0 ? item : item.substring(0, with);
        ItemStack found = Flat.stack(id.contains(":") ? id : "siliconics:" + id, count);
        if (found.isEmpty()) throw new IllegalArgumentException("no item " + item);
        if (with > 0) data(found, item.substring(with + 1, item.length() - 1));
        return found;
    }
    /** One value of our own on an item, as name=value. */
    private static void data(ItemStack stack, String text) {
        String name = text.substring(0, text.indexOf('=')), value = text.substring(text.indexOf('=') + 1);
        if (name.equals("siliconics:portable_energy")) { Stacks.set(stack, Wifi.ENERGY.get(), Integer.parseInt(value)); return; }
        if (name.equals("siliconics:cell_used")) { Stacks.set(stack, dev.siliconics.whole.Wholes.CELL_USED.get(), Long.parseLong(value.replace("L", ""))); return; }
        List<ItemStack> in = new ArrayList<>();
        try {
            for (net.minecraft.nbt.NBTBase one : JsonToNBT.getTagFromJson("{in:" + value + "}").getTagList("in", 10)) {
                NBTTagCompound item = ((NBTTagCompound) one).getCompoundTag("item");
                in.add(stack(item.getString("id"), Math.max(1, item.getInteger("count"))));
            }
        } catch (net.minecraft.nbt.NBTException e) { throw new IllegalArgumentException(text, e); }
        Stacks.set(stack, switch (name) {
            case "siliconics:card_holder" -> Automation.HELD.get();
            case "siliconics:card_modules" -> Automation.MODULES.get();
            default -> throw new IllegalArgumentException("no value " + name);
        }, ItemContainerContents.fromItems(in));
    }

    // ------------------------------------------------------------------ hands on the open screen, which hears them only through methods of its own
    private static final Map<String, Integer> KEYS = Map.of("257", Keyboard.KEY_RETURN, "258", Keyboard.KEY_TAB, "259", Keyboard.KEY_BACK, "264", Keyboard.KEY_DOWN, "72", Keyboard.KEY_H, "82", Keyboard.KEY_R, "85", Keyboard.KEY_U);
    private double x, y;
    private boolean pointed, held;

    /** The names these have in the released game. */
    private static final Map<String, String> REAL = Map.of("mouseClicked", "func_73864_a", "mouseReleased", "func_146286_b", "keyTyped", "func_73869_a", "mouseClickMove", "func_146273_a");
    private static final boolean DEVELOPMENT = (Boolean) net.minecraft.launchwrapper.Launch.blackboard.get("fml.deobfuscatedEnvironment");
    private static void call(GuiScreen on, String name, Class<?>[] takes, Object... with) {
        for (Class<?> c = on.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(DEVELOPMENT ? name : REAL.get(name), takes);
                m.setAccessible(true);
                m.invoke(on, with);
                return;
            } catch (NoSuchMethodException next) {
                // It is further up.
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("no " + name);
    }
    private static final Class<?>[] THREE = {int.class, int.class, int.class};
    private void clicked(int x, int y, int button) { call(mc.currentScreen, "mouseClicked", THREE, x, y, button); }
    private void released(int x, int y, int button) { call(mc.currentScreen, "mouseReleased", THREE, x, y, button); }
    private void typed(char c, int key) { call(mc.currentScreen, "keyTyped", new Class<?>[] {char.class, int.class}, c, key); }
    private void key(int key) {
        if (key == 0) throw new IllegalArgumentException("unknown key");
        if (mc.currentScreen != null) typed(key == Keyboard.KEY_H ? 'h' : key == Keyboard.KEY_R ? 'r' : key == Keyboard.KEY_U ? 'u' : '\0', key);
        else KeyBinding.onTick(key);
    }
    private void pointer(String[] a) {
        double left = 0, top = 0;
        if (mc.currentScreen instanceof dev.siliconics.client.ui.SyncedScreen<?> s) { left = s.window().getX(); top = s.window().getY(); }
        x = left + d(a[1]);
        y = top + d(a[2]);
        pointed = true;
        aim();
        if (held) call(mc.currentScreen, "mouseClickMove", new Class<?>[] {int.class, int.class, int.class, long.class}, (int) x, (int) y, 0, 0L);
    }
    /** Tells the window's own record where the pointer is, and leaves the real one alone. */
    private void aim() {
        int scale = new ScaledResolution(mc).getScaleFactor();
        try {
            for (String[] one : new String[][] {{"x", String.valueOf((int) (x * scale))}, {"y", String.valueOf(mc.displayHeight - 1 - (int) (y * scale))},
                    {"event_x", String.valueOf((int) (x * scale))}, {"event_y", String.valueOf(mc.displayHeight - 1 - (int) (y * scale))}}) {
                Field f = Mouse.class.getDeclaredField(one[0]);
                f.setAccessible(true);
                f.setInt(null, Integer.parseInt(one[1]));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
    /** Only touched when JEI is there. */
    private static final class Jei {
        static void show(ItemStack what, boolean made) {
            var runtime = mezz.jei.Internal.getRuntime();
            runtime.getRecipesGui().show(runtime.getRecipeRegistry().createFocus(made ? mezz.jei.api.recipe.IFocus.Mode.OUTPUT : mezz.jei.api.recipe.IFocus.Mode.INPUT, what));
        }
    }
}

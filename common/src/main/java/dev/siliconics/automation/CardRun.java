package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.automation.MachineSetup.Blocking;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.core.Maths;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.sim.CardClock;
import dev.siliconics.core.sim.SimSettings;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.MachineSettings;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** What one card slot of a plate does, and what it remembers between runs. */
final class CardRun {
    private final PortPlate plate;
    final int slot;
    /** The tick of the next run. 0 to run at once. */
    long due;
    /** Whether the card had something to do at its last run. */
    boolean working;
    /** What kept the card from moving anything at its last run. */
    Why why = Why.NOTHING;

    private ItemStack of = ItemStack.EMPTY;
    private static final int MOST_TRIED = 16;

    private int delay;
    /** Where in a long list of partners the next run begins. */
    private int asked;
    private double credit;
    /** Sense and receiving cards: what they give the block. */
    private int signal;
    /** Sending cards: what they read at the block. */
    private int input;
    private @Nullable PlateStore store;

    CardRun(PortPlate plate, int slot) {
        this.plate = plate;
        this.slot = slot;
    }

    /** Time this card used in the window being counted and in the last one, in nanoseconds. For the profile command. */
    long spent, cost;
    void window() {
        cost = spent;
        spent = 0;
    }

    ItemStack card() { return plate.card(slot); }
    CardSettings settings() { return CardItem.settings(card()); }
    @Nullable CardKind kind() { return card().getItem() instanceof CardItem c ? c.kind : null; }
    boolean is(CardKind kind, Mode mode) { return kind() == kind && settings().mode() == mode; }
    NetDevice device() { return plate.device(); }
    /** The port whose cable this card keeps to. */
    int port() { return PortPlate.port(slot / PortPlate.CARDS); }
    /** The block this card works on. */
    GlobalPos at() { return block(plate.level(), plate.target()); }
    /** The block whose things this card sees, which is another one where a link stands in for it. Null while that cannot be reached. */
    @Nullable GlobalPos seen() {
        if (!plate.level().isLoaded(plate.target()) || !(plate.level().getBlockEntity(plate.target()) instanceof Faces.Proxy link)) return at();
        Faces.Target far = link.proxyAt(plate.side(settings()));
        return far == null ? null : block(far.level(), far.pos());
    }
    private static GlobalPos block(ServerLevel level, BlockPos at) {
        // Both halves of a double chest show all of it, so they count as one block.
        BlockState state = level.isLoaded(at) ? level.getBlockState(at) : null;
        if (state != null && state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = at.relative(ChestBlock.getConnectedDirection(state));
            if (other.compareTo(at) < 0) at = other;
        }
        return GlobalPos.of(level.dimension(), at);
    }
    private @Nullable CardRule rule;
    private CardRule rule() {
        ItemStack card = card();
        if (rule == null || !rule.of(card)) rule = new CardRule(card);
        return rule;
    }
    /** The only keys this card moves, or null if its filter lets more through than it names. */
    @Nullable Set<ResKey> samples() { return rule().names(); }

    void clear() {
        of = ItemStack.EMPTY;
        delay = 0;
        quota = until = 0;
        credit = 0;
        signal = input = 0;
        store = null;
        working = false;
        why = Why.NOTHING;
        pulsed = searching = false;
        seen = null;
        next = fruitless = 0;
        served = null;
        sent = null;
        noSettingAt = NEVER;
    }

    /** Whether the redstone setting lets the card work now. */
    boolean enabled() {
        CardSettings.Redstone rule = settings().redstone();
        if (rule == CardSettings.Redstone.IGNORED || plate.cable.getLevel() == null) return true;
        return (plate.inputSignal() > 0) == (rule == CardSettings.Redstone.NEEDS);
    }

    private long askedAt = Long.MIN_VALUE;
    private @Nullable Network askedIn;
    private @Nullable Mode askedFor;
    private boolean may;
    /** Whether whoever placed the plate may do by hand what the card does. Asked once a second, as many cards look at each other in every run. */
    boolean may() {
        long now = device().networks().now();
        Mode mode = settings().mode();
        if (askedIn == device().network() && askedFor == mode && of == card() && now >= askedAt && now - askedAt < 20) return may;
        askedAt = now;
        askedIn = device().network();
        askedFor = mode;
        boolean stuff = kind() != null && switch (kind()) {
            case ITEM, FLUID -> mode != Mode.SENSE && mode != Mode.ACCESS;
            case WORLD -> mode != Mode.SENSE;
            case MACHINE -> true;
            default -> false;
        };
        boolean one = kind() != CardKind.MACHINE;
        return may = !stuff || (one && mode == Mode.EXPORT || device().networks().ownerAllows(device(), Right.INSERT))
                && (one && mode == Mode.IMPORT || device().networks().ownerAllows(device(), Right.TAKE));
    }

    int signal() {
        CardKind kind = kind();
        if (kind == null || of != card()) return 0;
        boolean gives = kind == CardKind.REDSTONE ? settings().mode() == Mode.EXPORT : settings().mode() == Mode.SENSE;
        return gives ? signal : 0;
    }

    void run(Network network, long now) {
        // What was remembered belongs to the card that was here before.
        if (of != card()) {
            clear();
            of = card();
        }
        CardKind kind = kind();
        if (kind == null) return;
        SimSettings sim = device().networks().sim();
        boolean moved = false, busy = false, goesOn = false, rest = false;
        working = false;
        why = Why.NOTHING;
        if (!enabled()) { signal = input = 0; why = Why.PAUSED; }
        else if (!may()) why = Why.NO_RIGHT;
        else switch (kind) {
            case REDSTONE -> { redstone(network); busy = true; }
            case ITEM, FLUID -> {
                switch (settings().mode()) {
                    case SENSE -> { sense(); working = true; }
                    case STORE -> moved = rescan(network);
                    case ACCESS -> {
                        working = true;
                        if (!ownerMay(Right.TAKE) && !ownerMay(Right.INSERT)) why = Why.NO_RIGHT;
                    }
                    default -> {
                        goesOn = now < until && quota > 0;
                        if (!goesOn && !spend(network)) busy = true;
                        else {
                            if (!goesOn) { quota = rate(); until = now + sim.cardBusyTicks(); }
                            long holds = network.holds();
                            moved = settings().mode() == Mode.IMPORT ? take(network) : settings().mode() == Mode.EXPORT ? give(network) : stock(network);
                            rest = moved && quota > 0 && network.holds() != holds && now + 1 < until;
                        }
                    }
                }
            }
            case POWER -> {
                switch (settings().mode()) {
                    case SENSE -> { sense(); working = true; }
                    case IMPORT -> {
                        working = plate.drawn(settings()) != null;
                        if (!working) why = Why.NO_BLOCK;
                    }
                    default -> {
                        if (!spend(network)) busy = true;
                        else moved = energy(network);
                    }
                }
            }
            case WORLD -> {
                if (settings().mode() == Mode.SENSE) { look(); busy = true; }
                else if (!spend(network)) busy = true;
                else moved = settings().mode() == Mode.IMPORT ? breakBlock(network) : settings().mode() == Mode.EXPORT ? placeBlock(network) : useBlock(network);
            }
            case MACHINE -> {
                working = !recipes().isEmpty();
                if (working && plate.level().getGameTime() - noSettingAt < NO_SETTING_SHOWN) why = Why.NO_SETTING;
                if (working && settings().machine().pull() == MachineSetup.Pull.ALWAYS) {
                    if (!spend(network)) busy = true;
                    else moved = empty(network);
                }
            }
        }
        working |= moved || busy;
        if (moved || working && why == Why.NOTHING) why = Why.WORKED;
        // A stored block is only read again now and then, to catch what was changed by hand.
        if ((kind == CardKind.ITEM || kind == CardKind.FLUID) && settings().mode() == Mode.STORE) delay = sim.cardIdleTicks();
        else {
            delay = rest ? 1 : goesOn ? (int) (until - now) : CardClock.next(delay, moved || busy, sim);
            // The limit of a power card is for each tick, and so are the limits of most blocks it works on.
            if (kind == CardKind.POWER && (moved || busy)) delay = 1;
            else if ((moved || busy) && kind != CardKind.ITEM && kind != CardKind.FLUID) delay = Math.max(1, delay - CardItem.count(card(), Automation.SPEED_MODULE.get()) * Automation.SPEED_TICKS.get());
        }
        due = now + delay;
        if (kind == CardKind.MACHINE && settings().machine().blocking() == Blocking.PULSE) {
            // A signal beside the machine does not reach the plate as a block update, so the card has to look for it.
            pulse();
            due = now + 2;
        }
    }

    /** A network short of CPU or RAM skips runs, so that the amount moved over time falls with its speed. */
    private boolean spend(Network network) {
        credit = Math.min(1, credit) + network.speed();
        if (credit < 1 - 1e-9) { why = Why.SLOW; return false; }
        credit -= 1;
        return true;
    }

    /** A link that was full in this tick is the likelier reason, as the network does not say which move it held back. */
    private Why stuck(Network network, Why otherwise) { return network.linkFull() ? Why.LINK_FULL : otherwise; }

    /**
     * What the last run may still move, and the tick in which the next one begins. A slow drive or cable takes a large run in
     * parts, one in each tick between.
     */
    private long quota, until;
    /** What one run may move: items, thousandths of a bucket or FE. */
    private long rate() { return kind() == CardKind.POWER ? CardItem.fePerTick(card()) : CardItem.perRun(card()); }
    private long unit() { return kind() == CardKind.FLUID ? 1_000 : 1; }

    // ------------------------------------------------------------------ items and fluids
    private @Nullable ResourcePort port(Platform.Neighbour at) { return kind() == CardKind.FLUID ? at.fluids() : at.items(); }
    /** A fluid card also moves chemicals. A world card moves blocks and the fluids that lie about in the world. */
    private boolean suits(ResKey key) { return (key.kind() == ResKey.Kind.ITEM) != (kind() == CardKind.FLUID) || kind() == CardKind.WORLD && key.kind() == ResKey.Kind.FLUID; }
    private boolean passes(ResKey key) { return suits(key) && !RecipeFiles.is(key) && rule().passes(key); }

    private boolean meets(CardRun other) {
        int mine = settings().vlan(), theirs = other.settings().vlan();
        return mine == 0 || theirs == 0 || mine == theirs;
    }

    /** Whether this card may move straight to or from another one, if there is a way between them. The move itself finds that out, since a route is dear to look for. */
    private boolean pairs(CardRun other, Mode mode) {
        // The book is as old as the network, and a card may have changed in this very tick.
        return other != this && other.is(kind(), mode) && other.enabled() && other.may() && meets(other);
    }

    /**
     * Offers work to one partner after another until one run's worth has moved. Partners with nothing to give or no room
     * cost time too, so a run asks only some of them and the next run goes on from there.
     *
     * @param move takes a partner and the amount left, and gives back what moved
     */
    private long share(List<CardRun> partners, Mode mode, long max, BiFunction<CardRun, Long, Long> move) {
        long left = max;
        int tried = 0, size = partners.size(), first = size <= MOST_TRIED ? 0 : asked % size;
        for (int i = 0; i < size && left > 0; i++) {
            CardRun other = partners.get((first + i) % size);
            if (!pairs(other, mode)) continue;
            long moved = move.apply(other, left);
            left -= moved;
            if (moved == 0 && ++tried >= MOST_TRIED) { asked = first + i + 1; return max - left; }
        }
        asked = 0;
        return max - left;
    }

    /** The block and the kind of thing that had their turn last, for a card that goes round. */
    private @Nullable CardRun served;
    private @Nullable ResKey sent;

    /** Begins after the one that had its turn last, or mixes them. */
    private <T> List<T> turned(List<T> all, @Nullable T last) {
        CardSettings.Order order = settings().order();
        if (order == CardSettings.Order.FIRST || all.size() < 2) return all;
        List<T> out = new ArrayList<>(all);
        if (order == CardSettings.Order.RANDOM) for (int i = out.size() - 1; i > 0; i--) Collections.swap(out, i, plate.level().getRandom().nextInt(i + 1));
        else Collections.rotate(out, -(out.indexOf(last) + 1));
        return out;
    }
    /** The same for blocks, which take turns only with others of their priority. */
    private List<CardRun> byTurn(List<CardRun> partners) {
        if (settings().order() == CardSettings.Order.FIRST) return partners;
        List<CardRun> out = new ArrayList<>(partners.size());
        for (int from = 0, to; from < partners.size(); from = to) {
            int rank = partners.get(from).settings().priority();
            for (to = from + 1; to < partners.size() && partners.get(to).settings().priority() == rank; ) to++;
            out.addAll(turned(partners.subList(from, to), served));
        }
        return out;
    }

    private boolean take(Network network) {
        ResourcePort mine = port(plate.neighbour(settings()));
        if (mine == null) { why = Why.NO_BLOCK; return false; }
        long max = quota, left = max, unit = unit();
        int vlan = settings().vlan();
        Set<ResKey> here = new LinkedHashSet<>();
        boolean[] any = {false};
        mine.each((key, n) -> { any[0] = true; if (passes(key)) here.add(key); });
        if (here.isEmpty()) { why = any[0] ? Why.FILTER : Why.NOTHING; return false; }
        left -= share(byTurn(CardBook.of(network).exports(kind(), here)), Mode.EXPORT, left, (other, wanted) -> {
            // The same block on both ends would shuffle its own contents for ever.
            if (other.at().equals(at())) return 0L;
            ResourcePort theirs = other.port(other.plate.neighbour(other.settings()));
            if (theirs == null || here.stream().noneMatch(key -> other.passes(key) && theirs.insert(key, wanted, false) > 0)) { why = Why.TARGET_FULL; return 0L; }
            long can = Math.min(wanted, network.allow(device(), port(), other.device(), other.port(), vlan, (wanted + unit - 1) / unit) * unit);
            if (can <= 0) {
                why = network.reaches(device(), port(), other.device(), other.port(), vlan) ? Why.LINK_FULL : Why.NO_ROUTE;
                return 0L;
            }
            long moved = mine.move(theirs, key -> passes(key) && other.passes(key), can);
            network.use(device(), port(), other.device(), other.port(), vlan, (moved + unit - 1) / unit);
            if (moved > 0) served = other;
            return moved;
        });
        if (left > 0) {
            long room = left;
            left -= PlateStore.closed(plate, () -> mine.take(this::passes, room, (key, n, commit) -> network.insert(device(), port(), vlan, key, n, commit)));
        }
        network.worked((max - left + unit - 1) / unit);
        quota = left;
        if (left == max && why == Why.NOTHING) why = stuck(network, Why.TARGET_FULL);
        return left < max;
    }

    /** The keys a card could move out of storage: its samples, or everything stored that its filter lets through. */
    private Set<ResKey> wanted(Network network) {
        Set<ResKey> out = new LinkedHashSet<>();
        Set<ResKey> samples = samples();
        if (samples != null) {
            for (ResKey key : samples) if (suits(key) && network.count(key) > 0) out.add(key);
        } else {
            network.index().each((key, n) -> { if (n > 0 && passes(key)) out.add(key); });
        }
        return out;
    }

    private long fill(Network network, ResourcePort into, ResKey key, long max) {
        int vlan = settings().vlan();
        return PlateStore.closed(plate, () -> into.fill(key, max, (k, n, commit) -> network.extract(device(), port(), vlan, k, n, commit)));
    }

    private boolean give(Network network) {
        ResourcePort mine = port(plate.neighbour(settings()));
        if (mine == null) { why = Why.NO_BLOCK; return false; }
        long max = quota, left = max, unit = unit();
        boolean tried = false;
        if (samples() == null) left -= giveAny(network, mine, max);
        else for (ResKey key : turned(List.copyOf(wanted(network)), sent)) {
            if (left <= 0) break;
            tried = true;
            long moved = fill(network, mine, key, left);
            if (moved > 0) sent = key;
            left -= moved;
        }
        network.worked((max - left + unit - 1) / unit);
        quota = left;
        if (left == max && !searching) {
            if (samples() == null) { if (why == Why.NOTHING && !network.kinds().isEmpty()) why = stuck(network, Why.TARGET_FULL); }
            else why = tried ? stuck(network, Why.TARGET_FULL) : Why.NOTHING;
        }
        return left < max || searching;
    }

    /** How many kinds a card without samples looks at in one run, and how many of them it tries to put in. */
    private static final int MOST_SEEN = 1_024, MOST_PUT = 48;
    /** Where in the list of kinds the next run goes on, how many it went through without success, and whether some are left. */
    private int next, fruitless;
    private boolean searching;

    /** Goes through everything stored a part at a time, because a full chest refuses each of ten thousand kinds one by one. */
    private long giveAny(Network network, ResourcePort into, long max) {
        List<ResKey> kinds = network.kinds();
        int size = kinds.size(), put = 0;
        long left = max;
        CardSettings.Order order = settings().order();
        if (order == CardSettings.Order.RANDOM && fruitless == 0 && size > 0) next = plate.level().getRandom().nextInt(size);
        for (int i = 0; i < Math.min(size, MOST_SEEN) && put < MOST_PUT && left > 0; i++) {
            ResKey key = kinds.get(next % size);
            long moved = 0;
            if (network.count(key) > 0 && passes(key)) {
                put++;
                moved = fill(network, into, key, left);
                left -= moved;
            }
            // The same kind again next time, as long as some of it goes in and the card does not go round.
            if (moved == 0 || order != CardSettings.Order.FIRST) next = (next + 1) % size;
            fruitless = moved > 0 ? 0 : fruitless + 1;
        }
        searching = left == max && fruitless < size;
        if (!searching) fruitless = 0;
        // Kinds are stored, and the filter lets none of them through, which is not the same as having nothing.
        if (put == 0 && size > 0 && left == max) why = Why.FILTER;
        return max - left;
    }

    private boolean stock(Network network) {
        ResourcePort mine = port(plate.neighbour(settings()));
        CardSettings s = settings();
        // Without samples there is nothing to keep an amount of.
        if (mine == null) { why = Why.NO_BLOCK; return false; }
        if (s.deny()) { why = Why.FILTER; return false; }
        CardRule rule = rule();
        long max = quota, left = max, unit = unit();
        int vlan = s.vlan();
        long[] have = new long[rule.wants()];
        mine.each((key, n) -> {
            int want = suits(key) ? rule.want(key) : -1;
            if (want >= 0) have[want] += n;
        });
        // Most of what a tag or a fuzzy sample stands for is found by going through the whole index, so that is done once for all of them.
        Map<Integer, List<ResKey>> stored = null;
        boolean tried = false;
        for (int i = 0; i < have.length && left > 0; i++) {
            int want = i;
            if (have[i] < s.amount()) {
                long missing = Math.min(left, s.amount() - have[i]);
                if (stored == null) {
                    stored = new HashMap<>();
                    for (ResKey key : wanted(network)) stored.computeIfAbsent(rule.want(key), k -> new ArrayList<>()).add(key);
                }
                for (ResKey key : stored.getOrDefault(want, List.of())) {
                    if (missing <= 0) break;
                    tried = true;
                    long moved = fill(network, mine, key, missing);
                    missing -= moved;
                    left -= moved;
                }
            } else if (have[i] > s.amount()) {
                long over = Math.min(left, have[i] - s.amount());
                tried = true;
                left -= PlateStore.closed(plate, () -> mine.take(key -> suits(key) && rule.want(key) == want, over, (key, n, commit) -> network.insert(device(), port(), vlan, key, n, commit)));
            }
        }
        network.worked((max - left + unit - 1) / unit);
        quota = left;
        if (left == max) why = tried ? stuck(network, Why.TARGET_FULL) : Why.NOTHING;
        return left < max;
    }

    private void sense() {
        long[] have = {0};
        if (kind() == CardKind.POWER) {
            EnergyPort at = plate.neighbour(settings()).energy();
            if (at != null) have[0] = at.stored();
        } else {
            ResourcePort mine = port(plate.neighbour(settings()));
            if (mine != null) mine.each((key, n) -> { if (passes(key)) have[0] += n; });
        }
        signal = have[0] >= settings().amount() ? 15 : 0;
    }

    // ------------------------------------------------------------------ storage
    /** Offers the block to the network, unless another card there does so already. */
    void mount(@Nullable Network network, List<Mount> out) {
        CardKind kind = kind();
        if (network == null || (kind != CardKind.ITEM && kind != CardKind.FLUID) || settings().mode() != Mode.STORE || !may() || CardBook.of(network).store(this) != this) return;
        if (store == null || of != card()) {
            clear();
            of = card();
            store = new PlateStore(this, plate, () -> port(plate.neighbour(settings())), Automation.ITEMS_MOST.get());
        }
        out.add(new Mount(plate.device(), store, settings().priority(), settings().take(), this::passes, settings().vlan(), port(), false));
    }

    /** Whether this card still offers all of that store to the cables that another card keeps to. One with a filter does not, and what it leaves out is for other cards. */
    boolean offers(PlateStore offered, Network network, CardRun other) {
        return store == offered && of == card() && plate.device().network() == network && settings().mode() == Mode.STORE
                && (settings().vlan() == 0 || settings().vlan() == other.settings().vlan()) && rule().open() && may() && !plate.stopped(this);
    }

    private boolean rescan(Network network) {
        if (store == null || network.mounts().stream().noneMatch(m -> m.store() == store)) return false;
        working = store.online();
        if (!working) why = Why.NO_BLOCK;
        return store.rescan(network);
    }

    // ------------------------------------------------------------------ access
    /** A pipe that goes through every slot of a chest of ten thousand kinds would hold up the tick. */
    private static final int OFFERED = 512;
    /** What was moved and what is held for a pipe, which share the rate of the card. {@code used} above the rate is paid off in later ticks. */
    private long usedAt = -1, used, held, offeredAt = -1;
    private List<ResKey> offered = List.of();
    /**
     * What may still be moved in this tick although the speed has been used since. A pipe asks with a simulated call and acts
     * later: it may put into its target before it takes from the source, or ask about every slot before it moves any. What it
     * was told must hold, or items are doubled. {@code back} is what moved one way and so may move the other, for pipes that
     * take first and put back what did not go, so that nothing is lost.
     */
    private final Held told = new Held(), back = new Held();

    /** What pipes have been promised and not yet taken or put, for all cards of a network. */
    static final class Held {
        final Map<ResKey, Long> in = new HashMap<>(), out = new HashMap<>();
        Map<ResKey, Long> of(boolean put) { return put ? in : out; }
    }
    static Held held(Network network) { return network.memo(Held.class, n -> new Held()); }

    private boolean ownerMay(Right right) { return device().networks().allows(plate.cable.owner(), device().id(), right); }

    /** The network, if this card may serve a pipe on it now. */
    private @Nullable Network serves(Right right) {
        Network network = device().network();
        return network != null && ownerMay(right) ? network : null;
    }

    private long allowance(Network network) {
        long each = (long) Math.ceil(rate() * network.speed());
        if (usedAt != network.now()) {
            used = Math.max(0, used - each * (network.now() - usedAt));
            usedAt = network.now();
            told.in.clear();
            told.out.clear();
            back.in.clear();
            back.out.clear();
        }
        return Math.max(0, each - used - held);
    }

    /**
     * @param ours for another mod's storage network, see {@link dev.siliconics.platform.Faces.Access#own}
     * @param whole for a block that moves packages, see {@link dev.siliconics.platform.Faces.Access#whole}
     */
    List<ResKey> offered(boolean ours, boolean whole) {
        Network network = serves(Right.TAKE);
        if (network == null) return List.of();
        if (ours) return network.kinds().stream().filter(key -> passes(key) && network.ownCount(key) > 0).toList();
        if (whole) return network.kinds().stream().filter(key -> passes(key) && network.count(key) > 0).toList();
        if (offeredAt != network.now()) {
            offeredAt = network.now();
            Set<ResKey> samples = samples();
            offered = (samples != null ? samples.stream() : network.kinds().stream())
                    .filter(key -> passes(key) && network.count(key) > 0).limit(OFFERED).toList();
        }
        return offered;
    }

    long stored(ResKey key, boolean ours) {
        Network network = serves(Right.TAKE);
        return network == null || !passes(key) ? 0 : Math.max(0, (ours ? network.ownCount(key) : network.count(key)) - held(network).out.getOrDefault(key, 0L));
    }

    @Nullable Object state() {
        Network network = serves(Right.TAKE);
        return network == null ? List.of() : held(network).out.isEmpty() ? List.of(network, network.index().revision(), rule()) : null;
    }

    void each(boolean ours, BiConsumer<ResKey, Long> seen) {
        Network network = serves(Right.TAKE);
        if (network == null) return;
        // Looked up once and not for each of ten thousand kinds.
        Map<ResKey, Long> promised = held(network).out;
        List<Mount> left = ours ? network.foreign() : List.of();
        CardRule rule = rule();
        network.index().each((key, all) -> {
            if (!suits(key) || RecipeFiles.is(key) || !rule.passes(key)) return;
            long n = all - promised.getOrDefault(key, 0L);
            for (Mount m : left) n -= m.store().count(key);
            if (n > 0) seen.accept(key, n);
        });
    }

    long can(ResKey key, long amount, boolean in, boolean ours, boolean whole) {
        Network network = serves(in ? Right.INSERT : Right.TAKE);
        if (network == null || amount <= 0 || !passes(key)) return 0;
        long promised = held(network).of(in).getOrDefault(key, 0L);
        int vlan = settings().vlan();
        LongSupplier ask = () -> PlateStore.closed(plate, () -> in ? network.insert(device(), port(), vlan, key, promised + amount, false, ours)
                : network.extract(device(), port(), vlan, key, promised + amount, false, ours));
        if (whole) return Maths.clamp(network.atOnce(ask) - promised, 0, amount);
        long can = ask.getAsLong();
        long free = Math.max(0, Math.min(Math.min(amount, can - promised), allowance(network)));
        long sure = Math.min(amount, told.of(in).getOrDefault(key, 0L) + back.of(in).getOrDefault(key, 0L) - promised);
        if (sure > free) {
            // Neither the links nor the speed of the drives count here, only what there is and what there is room for.
            long there = PlateStore.closed(plate, () -> in ? network.insert(null, 0, vlan, key, promised + sure, false, ours)
                    : network.extract(null, 0, vlan, key, promised + sure, false, ours));
            free = Math.max(free, Math.min(sure, there - promised));
        }
        if (free > 0) told.of(in).merge(key, free, Math::max);
        return free;
    }

    void hold(ResKey key, long amount, boolean in) {
        held = Math.max(0, held + amount);
        Network network = device().network();
        if (network != null) hold(network, key, amount, in);
    }
    static void hold(Network network, ResKey key, long amount, boolean in) {
        held(network).of(in).compute(key, (k, had) -> {
            long now = (had == null ? 0 : had) + amount;
            return now <= 0 ? null : now;
        });
    }

    void move(ResKey key, long amount, boolean in, boolean ours, boolean whole) {
        hold(key, -amount, in);
        Network network = device().network();
        if (network == null) {
            if (in) plate.keep(key, amount);
            return;
        }
        allowance(network);
        if (!whole) used += amount;
        long returned = Math.min(amount, back.of(in).getOrDefault(key, 0L));
        back.of(in).merge(key, -returned, Long::sum);
        told.of(in).computeIfPresent(key, (k, n) -> Math.max(0, n - (amount - returned)));
        back.of(!in).merge(key, amount, Long::sum);
        int vlan = settings().vlan();
        LongSupplier run = () -> PlateStore.closed(plate, () -> in ? network.insert(device(), port(), vlan, key, amount, true, ours)
                : network.extract(device(), port(), vlan, key, amount, true, ours));
        long done = whole ? network.atOnce(run) : run.getAsLong();
        // The pipe has acted on the promise, so the rest moves whatever the links carry: it was counted when it was held.
        if (done < amount) {
            long rest = amount - done;
            done += PlateStore.closed(plate, () -> in ? network.insert(null, 0, vlan, key, rest, true, ours) : network.extract(null, 0, vlan, key, rest, true, ours));
        }
        if (in && done < amount) plate.keep(key, amount - done);
        network.worked((done + unit() - 1) / unit());
    }

    // ------------------------------------------------------------------ power
    private long chargedAt = -1, charged;
    /** FE this card may still move in this tick, whether another card or a power cable asks for it. */
    long charge() {
        long now = device().networks().now();
        if (chargedAt != now) {
            chargedAt = now;
            charged = 0;
        }
        return Math.max(0, rate() - charged);
    }
    void charge(long moved) { charged += moved; }

    private boolean energy(Network network) {
        EnergyPort mine = plate.neighbour(settings()).energy();
        if (mine == null) { why = Why.NO_BLOCK; return false; }
        boolean moved = energyMoved(network, mine);
        if (!moved) why = Why.NO_POWER;
        return moved;
    }

    private boolean energyMoved(Network network, EnergyPort mine) {
        long max = charge();
        if (settings().mode() == Mode.EXPORT) return pull(network, mine, max) > 0;
        long have = mine.stored(), amount = settings().amount();
        if (have < amount) return pull(network, mine, Math.min(max, amount - have)) > 0;
        return share(CardBook.of(network).cards(CardKind.POWER, Mode.EXPORT), Mode.EXPORT, Math.min(max, have - amount), (other, left) -> {
            EnergyPort theirs = other.plate.neighbour(other.settings()).energy();
            return theirs == null ? 0L : send(network, mine, theirs, other, left);
        }) > 0;
    }

    /** Draws energy from the blocks whose cards import it. */
    private long pull(Network network, EnergyPort mine, long max) {
        return share(CardBook.of(network).cards(CardKind.POWER, Mode.IMPORT), Mode.IMPORT, max, (other, left) -> {
            EnergyPort theirs = other.plate.drawn(other.settings());
            return theirs == null ? 0L : send(network, theirs, mine, other, left);
        });
    }

    /** FE that take as much of a link as one item. Plates take nothing faster than Cat6a, which this lets carry all the best card moves and some items beside it. */
    private static final long FE_PER_ITEM = 20_000;
    private long send(Network network, EnergyPort from, EnergyPort to, CardRun other, long max) {
        int vlan = settings().vlan();
        max = Math.min(max, other.charge());
        long can = Math.min(max, network.allow(device(), port(), other.device(), other.port(), vlan, items(max)) * FE_PER_ITEM);
        if (can <= 0) return 0;
        long moved = EnergyPort.move(from, to, can);
        charge(moved);
        other.charge(moved);
        network.use(device(), port(), other.device(), other.port(), vlan, items(moved));
        // One move to the CPU, however much it is. Only the cable has to carry all of it.
        network.worked(1);
        return moved;
    }
    private static long items(long fe) { return (fe + FE_PER_ITEM - 1) / FE_PER_ITEM; }

    // ------------------------------------------------------------------ redstone
    private void redstone(Network network) {
        long channel = settings().amount();
        if (settings().mode() == Mode.IMPORT) {
            int now = plate.inputSignal();
            if (now == input) return;
            input = now;
            CardBook.of(network).cards(CardKind.REDSTONE, Mode.EXPORT).forEach(other -> {
                if (other.is(CardKind.REDSTONE, Mode.EXPORT) && other.settings().amount() == channel) {
                    other.due = 0;
                    other.device().wake(1);
                }
            });
            return;
        }
        int[] out = {0};
        CardBook.of(network).cards(CardKind.REDSTONE, Mode.IMPORT).forEach(other -> {
            if (other.is(CardKind.REDSTONE, Mode.IMPORT) && other.settings().amount() == channel && other.of == other.card()
                    && meets(other) && network.reaches(device(), port(), other.device(), other.port(), settings().vlan())) out[0] = Math.max(out[0], other.input);
        });
        signal = out[0];
    }

    // ------------------------------------------------------------------ world
    private static final int BUCKET = 1_000;

    /** Stores items that came out of the world. What does not fit drops in front of the plate. */
    private void keep(Network network, List<ItemStack> items) {
        Keys keys = Keys.in(plate.level().registryAccess());
        for (ItemStack item : items) {
            if (item.isEmpty()) continue;
            ResKey key = keys.of(item);
            long left = item.getCount() - (key == null ? 0 : network.insert(device(), port(), settings().vlan(), key, item.getCount(), true));
            if (left > 0) Block.popResource(plate.level(), plate.target(), item.copyWithCount((int) left));
        }
    }

    private boolean breakBlock(Network network) {
        ServerLevel level = plate.level();
        BlockPos at = plate.target();
        UUID owner = plate.cable.owner();
        if (owner == null) { why = Why.NO_RIGHT; return false; }
        if (!level.isLoaded(at)) return false;
        BlockState state = level.getBlockState(at);
        if (state.liquid()) return pump(network, state, owner);
        if (state.isAir() || state.getBlock() instanceof CableBlock || state.getDestroySpeed(level, at) < 0) return false;
        // The card mines as a diamond pickaxe would.
        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) return false;
        List<ItemStack> drops = Block.getDrops(state, level, at, level.getBlockEntity(at), null, tool).stream().filter(s -> !s.isEmpty()).toList();
        Keys keys = Keys.in(level.registryAccess());
        int vlan = settings().vlan();
        for (ItemStack drop : drops) {
            ResKey key = keys.of(drop);
            if (key == null || !passes(key)) { why = Why.FILTER; return false; }
            if (network.insert(device(), port(), vlan, key, drop.getCount(), false) < drop.getCount()) { why = stuck(network, Why.TARGET_FULL); return false; }
        }
        if (!Platform.GET.mayBreak(level, at, owner)) { why = Why.NO_RIGHT; return false; }
        // A chest spills what it holds as it goes, and that is stored as well.
        boolean[] gone = {false};
        List<ItemStack> spilled = Platform.GET.catching(() -> gone[0] = level.destroyBlock(at, false));
        keep(network, spilled);
        if (!gone[0]) return false;
        keep(network, drops);
        network.worked(1);
        return true;
    }

    /** Takes in the fluid in front of the plate. One that would fill up again by itself is never used up. */
    private boolean pump(Network network, BlockState state, UUID owner) {
        ServerLevel level = plate.level();
        BlockPos at = plate.target();
        FluidState fluid = state.getFluidState();
        ResKey key = fluid.isSource() ? Keys.in(level.registryAccess()).of(fluid.getType(), DataComponentPatch.EMPTY) : null;
        if (key == null || !passes(key)) return false;
        int vlan = settings().vlan();
        if (endless(level, at, fluid)) {
            long in = network.insert(device(), port(), vlan, key, BUCKET * rate(), true);
            network.worked((in + BUCKET - 1) / BUCKET);
            return in > 0;
        }
        if (!(state.getBlock() instanceof BucketPickup source) || network.insert(device(), port(), vlan, key, BUCKET, false) < BUCKET || !Platform.GET.mayBreak(level, at, owner)) return false;
        if (source.pickupBlock(level, at, state).isEmpty()) return false;
        network.insert(device(), port(), vlan, key, BUCKET, true);
        network.worked(1);
        return true;
    }

    /** The rule by which the game refills a spring: two more of the same beside it. */
    private static boolean endless(ServerLevel level, BlockPos at, FluidState fluid) {
        boolean refills = fluid.is(FluidTags.WATER) ? level.getGameRules().getBoolean(GameRules.RULE_WATER_SOURCE_CONVERSION) : fluid.is(FluidTags.LAVA) && level.getGameRules().getBoolean(GameRules.RULE_LAVA_SOURCE_CONVERSION);
        if (!refills) return false;
        int sources = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            FluidState beside = level.getFluidState(at.relative(d));
            if (beside.isSource() && beside.getType() == fluid.getType()) sources++;
        }
        return sources >= 2;
    }

    private boolean placeBlock(Network network) {
        ServerLevel level = plate.level();
        BlockPos at = plate.target();
        UUID owner = plate.cable.owner();
        // Placing needs samples: a card must not build with whatever the network happens to hold.
        if (owner == null) { why = Why.NO_RIGHT; return false; }
        if (rule().broad()) { why = Why.FILTER; return false; }
        if (!level.isLoaded(at) || !level.getBlockState(at).canBeReplaced()) { why = Why.TARGET_FULL; return false; }
        Keys keys = Keys.in(level.registryAccess());
        int vlan = settings().vlan();
        for (ResKey key : wanted(network)) {
            if (key.kind() == ResKey.Kind.FLUID) {
                if (!pour(network, key, owner)) continue;
                network.worked(1);
                return true;
            }
            if (!(Keys.item(key) instanceof BlockItem) || network.extract(device(), port(), vlan, key, 1, true) < 1) continue;
            ItemStack stack = keys.stack(key, 1);
            boolean placed = false;
            try {
                placed = Platform.GET.place(level, at, plate.direction(), stack, owner);
            } catch (RuntimeException e) {
                Siliconics.LOG.error("Placing {} at {} failed", key.id(), at, e);
            }
            // Whatever was not used up goes back, also when the block of another mod throws.
            keep(network, List.of(stack));
            if (!placed) continue;
            network.worked(1);
            return true;
        }
        return false;
    }

    private boolean pour(Network network, ResKey key, UUID owner) {
        ServerLevel level = plate.level();
        BlockPos at = plate.target();
        Fluid fluid = Keys.fluid(key);
        if (fluid == null || level.getFluidState(at).isSource() || !(java.util.Optional.of(fluid.getBucket()).filter(i -> i != net.minecraft.world.item.Items.AIR).orElse(null) instanceof BucketItem bucket)) return false;
        int vlan = settings().vlan();
        if (network.extract(device(), port(), vlan, key, BUCKET, false) < BUCKET || !Platform.GET.mayBreak(level, at, owner) || !bucket.emptyContents(null, level, at, null)) return false;
        network.extract(device(), port(), vlan, key, BUCKET, true);
        return true;
    }

    /** Clicks the block with a sample from storage, or with an empty hand if the card has no samples. */
    private boolean useBlock(Network network) {
        ServerLevel level = plate.level();
        BlockPos at = plate.target();
        UUID owner = plate.cable.owner();
        if (owner == null) { why = Why.NO_RIGHT; return false; }
        if (settings().deny() || !level.isLoaded(at) || level.getBlockState(at).isAir() || level.getBlockState(at).getBlock() instanceof CableBlock) { why = Why.NO_BLOCK; return false; }
        if (rule().open()) return click(network, ItemStack.EMPTY, owner);
        if (rule().broad()) { why = Why.FILTER; return false; }
        Keys keys = Keys.in(level.registryAccess());
        for (ResKey key : wanted(network)) {
            if (key.kind() != ResKey.Kind.ITEM || network.extract(device(), port(), settings().vlan(), key, 1, true) < 1) continue;
            if (click(network, keys.stack(key, 1), owner)) return true;
        }
        return false;
    }
    private boolean click(Network network, ItemStack with, UUID owner) {
        List<List<ItemStack>> held = new ArrayList<>(1);
        List<ItemStack> dropped;
        try {
            dropped = Platform.GET.catching(() -> held.add(Platform.GET.use(plate.level(), plate.target(), plate.direction().getOpposite(), with, owner)));
        } catch (RuntimeException e) {
            // The sample has already left storage, and a block of another mod that throws must not keep it or stop the tick.
            Siliconics.LOG.error("Using a block at {} failed", plate.target(), e);
            keep(network, List.of(with));
            return false;
        }
        List<ItemStack> after = held.get(0);
        keep(network, dropped);
        keep(network, after == null ? List.of(with) : after);
        if (after != null) network.worked(1);
        return after != null;
    }

    /** What was in front of the plate at the last look. */
    private @Nullable BlockState seen;

    /** Sets the signal from what is in front of the plate. */
    private void look() {
        ServerLevel level = plate.level();
        BlockPos at = plate.target();
        if (!level.isLoaded(at)) return;
        BlockState state = level.getBlockState(at);
        signal = switch (Sight.of(settings())) {
            case BLOCK -> !state.isAir() && matches(state) ? 15 : 0;
            case LEVEL -> state.hasAnalogOutputSignal() ? state.getAnalogOutputSignal(level, at) : 0;
            case GROWN -> grown(state) ? 15 : 0;
            case CHANGE -> seen != null && seen != state && (matches(state) || matches(seen)) ? 15 : 0;
            case CREATURES -> count(level.getEntitiesOfClass(LivingEntity.class, new AABB(at), e -> e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand)).size());
            case PLAYERS -> count(level.getEntitiesOfClass(Player.class, new AABB(at), e -> e.isAlive() && !e.isSpectator()).size());
            case ITEMS -> {
                Keys keys = Keys.in(level.registryAccess());
                yield count(level.getEntitiesOfClass(ItemEntity.class, new AABB(at), e -> (Object) keys.of(e.getItem()) instanceof ResKey key && passes(key)).stream().mapToInt(e -> e.getItem().getCount()).sum());
            }
        };
        seen = state;
        working = true;
    }
    private static int count(int n) { return Math.min(15, n); }
    private static boolean grown(BlockState state) {
        for (Property<?> p : state.getProperties()) {
            if (p instanceof IntegerProperty age && age.getName().equals("age")) return state.getValue(age).equals(Collections.max(age.getPossibleValues()));
        }
        return false;
    }
    /** Whether the filter lets this block through, by the item it is or the fluid it is made of. */
    private boolean matches(BlockState state) {
        if (rule().open()) return true;
        Keys keys = Keys.in(plate.level().registryAccess());
        ResKey key = state.liquid() ? keys.of(state.getFluidState().getType(), DataComponentPatch.EMPTY) : keys.of(new ItemStack(state.getBlock()));
        return key != null && passes(key);
    }

    // ------------------------------------------------------------------ machines
    List<Recipe> recipes() { return kind() == CardKind.MACHINE && enabled() && may() ? known() : List.of(); }

    /** What the recipes were read from, all of which is replaced and never changed in place, and what came of it. */
    private record Read(ItemStack card, @Nullable Object sticks, @Nullable Object modules, String group, List<Recipe> shared, List<RecipeFiles.File> files, List<Recipe> recipes, Set<ResKey> makes) {}
    private @Nullable Read read;

    /** The recipes of the card whether or not redstone lets it work. Asked for by every job in every tick, so they are kept. */
    List<Recipe> known() {
        ItemStack card = card();
        if (kind() != CardKind.MACHINE) return List.of();
        Object sticks = card.get(Automation.STICKS.get());
        Object modules = card.get(Automation.MODULES.get());
        String group = settings().maker();
        Network network = device().network();
        List<RecipeFiles.File> files = network == null || group.isBlank() ? List.of() : RecipeFiles.of(network);
        List<Recipe> shared = network == null || group.isBlank() ? List.of() : CardBook.of(network).group(group);
        if (read == null || read.card != card || read.sticks != sticks || read.modules != modules || !read.group.equals(group) || read.shared != shared || read.files != files) {
            List<Recipe> recipes = List.copyOf(apart(read(group, shared, files)));
            Set<ResKey> makes = new HashSet<>();
            for (Recipe r : recipes) {
                makes.add(r.result().key());
                r.extras().forEach(e -> makes.add(e.key()));
            }
            read = new Read(card, sticks, modules, group, shared, files, recipes, makes);
        }
        return read.recipes;
    }
    /** With a circuit module the machine is set to a recipe's number, so that number is no ingredient and is never planned for. */
    private Set<Recipe> apart(Set<Recipe> recipes) {
        if (CardItem.count(card(), Automation.CIRCUIT_MODULE.get()) == 0 || plate.cable.getLevel() == null) return recipes;
        Keys keys = Keys.in(plate.level().registryAccess());
        MachineSettings settings = Platform.GET.settings();
        Set<Recipe> out = new LinkedHashSet<>();
        for (Recipe r : recipes) out.add(r.apart(key -> key.kind() == ResKey.Kind.ITEM ? settings.number(keys.stack(key, 1)) : 0));
        return out;
    }
    private Set<Recipe> read(String group, List<Recipe> shared, List<RecipeFiles.File> files) {
        Set<Recipe> out = new LinkedHashSet<>();
        for (ItemStack stick : CardItem.sticks(card())) {
            Recipe r = RecipeStick.read(stick);
            if (r != null && !r.fabricated()) out.add(group.isBlank() ? r : new Recipe(r.id(), r.result(), r.inputs(), r.extras(), group, false));
        }
        // Cards of one group share their sticks, so that the work can go to whichever machine is free.
        for (Recipe r : shared) out.add(new Recipe(r.id(), r.result(), r.inputs(), r.extras(), group, false));
        for (RecipeFiles.File f : files) {
            Recipe r = f.recipe();
            if (!r.fabricated() && r.maker().equalsIgnoreCase(group)) out.add(new Recipe(r.id(), r.result(), r.inputs(), r.extras(), group, false));
        }
        return out;
    }

    /** What has gone in and not come back yet, for a card that waits for the results of one set before it sends the next. */
    final Map<ResKey, Long> owed = new LinkedHashMap<>();
    /** Whether there was a signal, and whether it has come on since the last set went in. */
    private boolean lit, pulsed;

    void pulse() {
        if (kind() != CardKind.MACHINE || settings().machine().blocking() != Blocking.PULSE) return;
        boolean now = plate.inputSignal() > 0;
        pulsed |= now && !lit;
        lit = now;
    }
    void returned(ResKey key, long n) { owed.computeIfPresent(key, (k, left) -> left <= n ? null : left - n); }

    /** The sides of the machine that are used one way. Without a say from the player: in at the top as from a hopper, out at the bottom. */
    private List<Platform.Neighbour> sides(Predicate<MachineSetup.Use> used) {
        CardSettings s = settings();
        List<Platform.Neighbour> out = new ArrayList<>();
        for (Direction d : ORDER) if (used.test(s.machine().use(d, s.side()))) out.add(plate.neighbour(d));
        return out;
    }
    private static final List<Direction> ORDER = List.of(Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN);
    private static List<ResourcePort> items(List<Platform.Neighbour> sides) { return sides.stream().map(Platform.Neighbour::items).filter(Objects::nonNull).toList(); }
    private static List<ResourcePort> fluids(List<Platform.Neighbour> sides) { return sides.stream().map(Platform.Neighbour::fluids).filter(Objects::nonNull).toList(); }

    /**
     * Puts in up to {@code most} runs at once, all their ingredients together, and returns how many went in. With
     * blocking on, the machine gets one run at a time, as blocking is there to keep runs apart.
     */
    private long sentAt = -1;
    private static final long NEVER = -1_000_000;
    /** A waiting job tries again all the time, so the reason goes soon after the last job that needs a setting. */
    private static final int NO_SETTING_SHOWN = 100;
    /** When a send last asked for a setting and found nowhere to set it. */
    private long noSettingAt = NEVER;

    long send(Recipe recipe, long most) {
        if (kind() != CardKind.MACHINE || most <= 0) return 0;
        List<Recipe> mine = recipes();
        MachineSetup setup = settings().machine();
        if (!setup.push()) return 0;
        // A recipe that wants a circuit from storage and one that has the machine set to it are different ways, so both ends must agree.
        Recipe own = mine.stream().filter(r -> r.id().equals(recipe.id()) && r.maker().equalsIgnoreCase(recipe.maker()) && r.asks() == recipe.asks()).findFirst().orElse(null);
        if (own == null) return 0;
        List<Platform.Neighbour> entries = sides(MachineSetup.Use::in);
        List<ResourcePort> items = items(entries), fluids = fluids(entries);
        if (items.isEmpty() && fluids.isEmpty() || blocked(setup.blocking(), mine, items, fluids)) return 0;
        long runs = setup.blocking() == Blocking.OFF ? most : 1;
        MachineSettings.Dial dial = null;
        int was = 0;
        if (own.setting() != Recipe.LEAVE) {
            dial = Platform.GET.settings().dial(plate.level(), plate.target());
            if (dial != null && !dial.usable()) dial = null;
            // Only a recipe that wants a number needs somewhere to set it.
            if (dial == null && own.setting() > 0) {
                noSettingAt = plate.level().getGameTime();
                return 0;
            }
            if (dial != null && (was = dial.get()) == own.setting()) dial = null;
            // Ingredients that still wait were sent for the old number, and would be worked with the new one.
            if (dial != null && (items.stream().anyMatch(p -> holdsIngredient(mine, p, null)) || fluids.stream().anyMatch(p -> holdsIngredient(mine, null, p)))) return 0;
            if (dial != null) dial.set(own.setting());
        }
        // A full machine takes fewer runs: halving finds how many in a few tries rather than one try a run.
        for (; runs > 0; runs /= 2) {
            long n = runs;
            List<ResAmount> in = recipe.inputs().stream().map(i -> new ResAmount(i.options().get(0), i.count() * n)).toList();
            if ((items.isEmpty() ? fluids : items).get(0).fillAll(items, fluids, in)) break;
        }
        if (runs <= 0) {
            if (dial != null) dial.set(was);
            return 0;
        }
        pulsed = false;
        sentAt = plate.level().getGameTime();
        if (setup.blocking() == Blocking.RESULTS) {
            long n = runs;
            owed.merge(recipe.result().key(), recipe.result().amount() * n, Long::sum);
            recipe.extras().forEach(e -> owed.merge(e.key(), e.amount() * n, Long::sum));
            plate.cable.setChanged();
        }
        return runs;
    }

    private boolean blocked(Blocking rule, List<Recipe> mine, List<ResourcePort> items, List<ResourcePort> fluids) {
        return switch (rule) {
            case OFF -> false;
            case PULSE -> !pulsed;
            case INGREDIENTS -> items.stream().anyMatch(p -> holdsIngredient(mine, p, null)) || fluids.stream().anyMatch(p -> holdsIngredient(mine, null, p));
            case EMPTY -> {
                List<Platform.Neighbour> used = sides(u -> u != MachineSetup.Use.OFF);
                yield items(used).stream().anyMatch(CardRun::holdsAny) || fluids(used).stream().anyMatch(CardRun::holdsAny);
            }
            case RESULTS -> {
                // The job notes what it waits for only once the send is over, so a send in this tick says nothing yet.
                if (!owed.isEmpty() && sentAt == plate.level().getGameTime()) yield true;
                // What no job waits for any more, as after a job was called off, is not worth holding up the machine.
                Network network = device().network();
                owed.keySet().removeIf(key -> network == null || !network.jobs().awaits(key));
                yield !owed.isEmpty();
            }
        };
    }
    private static boolean holdsAny(ResourcePort port) {
        boolean[] any = {false};
        port.each((key, n) -> any[0] |= n > 0);
        return any[0];
    }

    /** Takes whatever is finished into storage, leaving what a job waits for to that job. */
    private boolean empty(Network network) {
        List<Recipe> mine = recipes();
        Predicate<ResKey> done = key -> !network.jobs().awaits(key) && mine.stream().noneMatch(r -> r.inputs().stream().anyMatch(i -> i.options().contains(key)));
        List<Platform.Neighbour> exits = sides(MachineSetup.Use::out);
        return drain(network, items(exits), done, rate()) + drain(network, fluids(exits), done, rate() * Automation.FLUID.get()) > 0;
    }
    private long drain(Network network, List<ResourcePort> from, Predicate<ResKey> done, long max) {
        long[] left = {max};
        for (ResourcePort port : from) {
            if (left[0] <= 0) break;
            left[0] -= PlateStore.closed(plate, () -> port.take(done, left[0], (key, n, commit) -> {
                long in = network.insert(device(), port(), 0, key, n, commit);
                if (commit) {
                    network.jobs().stored(key, in);
                    returned(key, in);
                }
                return in;
            }));
        }
        return max - left[0];
    }

    private static boolean holdsIngredient(List<Recipe> recipes, @Nullable ResourcePort items, @Nullable ResourcePort fluids) {
        for (Recipe r : recipes) {
            for (Ingredient i : r.inputs()) {
                for (ResKey key : i.options()) {
                    ResourcePort port = key.kind() == ResKey.Kind.ITEM ? items : fluids;
                    if (port != null && port.count(key) > 0) return true;
                }
            }
        }
        return false;
    }

    long collect(ResKey key, long max) {
        if (kind() != CardKind.MACHINE || settings().machine().pull() == MachineSetup.Pull.NEVER) return 0;
        // A card at rest offers nothing. Asking for its recipes also brings what they make up to date.
        if (recipes().isEmpty() || !read.makes.contains(key)) return 0;
        long got = 0;
        List<Platform.Neighbour> exits = sides(MachineSetup.Use::out);
        for (ResourcePort out : key.kind() == ResKey.Kind.ITEM ? items(exits) : fluids(exits)) if (got < max) got += out.extract(key, max - got, true);
        returned(key, got);
        return got;
    }
}

package dev.siliconics.computer;

import dev.siliconics.mc.Lookups;
import net.minecraft.world.level.Level;
import dev.siliconics.core.Seq;
import dev.siliconics.mc.GameCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.Store;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.nas.Nas;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Storage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.UUIDUtil;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;

/** A drive. What it holds is saved with the world under its id, so the item itself stays small. */
public final class DriveItem extends HardwareItem {
    /** One of the things a drive holds most of. */
    public record Held(Component name, long count, boolean fluid) {
        static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(net.minecraft.util.ExtraCodecs.COMPONENT.fieldOf("name").forGetter(Held::name),
                Codec.LONG.fieldOf("count").forGetter(Held::count), Codec.BOOL.optionalFieldOf("fluid", false).forGetter(Held::fluid)).apply(i, Held::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Held> STREAM = StreamCodec.composite(GameCodecs.TEXT_STREAM, Held::name,
                ByteBufCodecs.VAR_LONG, Held::count, ByteBufCodecs.BOOL, Held::fluid, Held::new);
    }

    private static final int LISTED = 5;

    /**
     * The id of a drive that has been used, and what its tooltip says until it is next fitted.
     *
     * @param array the level of the array it is part of, or empty. What an array holds is spread over all its drives, so the
     *              figures are then those of the whole array.
     */
    public record Label(UUID id, long usedKb, long types, double health, boolean failed, String array, List<Held> most) {
        static final Codec<Label> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Label::id), Codec.LONG.optionalFieldOf("used", 0L).forGetter(Label::usedKb), Codec.LONG.optionalFieldOf("types", 0L).forGetter(Label::types),
                Codec.DOUBLE.optionalFieldOf("health", 1.0).forGetter(Label::health), Codec.BOOL.optionalFieldOf("failed", false).forGetter(Label::failed),
                Codec.STRING.optionalFieldOf("array", "").forGetter(Label::array), Held.CODEC.listOf().optionalFieldOf("most", List.of()).forGetter(Label::most)).apply(i, Label::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Label> STREAM = StreamCodec.composite(GameCodecs.UUID_STREAM, Label::id, ByteBufCodecs.VAR_LONG, Label::usedKb,
                ByteBufCodecs.VAR_LONG, Label::types, ByteBufCodecs.DOUBLE, Label::health, ByteBufCodecs.BOOL, Label::failed,
                ByteBufCodecs.STRING_UTF8, Label::array, Held.STREAM.apply(ByteBufCodecs.list()), Label::most, Label::new);

        public static Label of(Vault vault, RegistryAccess registries, UUID id, Drive d) {
            RaidArray array = d.inArray() ? vault.array(d.membership().array()) : null;
            Store of = array == null ? d : array;
            List<Map.Entry<ResKey, Long>> most = new ArrayList<>();
            long[] types = {0};
            of.each((key, count) -> {
                types[0]++;
                if (most.size() == LISTED && Seq.last(most).getValue() >= count) return;
                if (most.size() == LISTED) Seq.removeLast(most);
                most.add(Map.entry(key, count));
                most.sort(Map.Entry.<ResKey, Long>comparingByValue().reversed());
            });
            Keys keys = Keys.in(registries);
            return new Label(id, of.usedKb(), types[0], Math.round(d.health() * 100) / 100.0, d.state() == Drive.State.FAILED,
                    array == null ? "" : array.level().name().toLowerCase(Locale.ROOT),
                    most.stream().map(e -> new Held(keys.name(e.getKey()), e.getValue(), e.getKey().kind() != ResKey.Kind.ITEM)).toList());
        }
    }

    public DriveItem(Item.Properties properties) { super(properties); }

    /** A blank drive stacks. One that has been used has its own id and does not. */
    public static @Nullable UUID id(ItemStack stack) { Label l = stack.get(Hardware.DRIVE_LABEL.get()); return l == null ? null : l.id; }

    /** Whether nothing is lost with this item: it is no drive, or one without contents, jobs and array. */
    public static boolean empty(ItemStack stack) {
        Label l = stack.get(Hardware.DRIVE_LABEL.get());
        return !stack.has(Hardware.OS_LABEL.get()) && (l == null || l.usedKb == 0 && l.array.isEmpty());
    }

    @Override @SuppressWarnings("deprecation") public void onDestroyed(ItemEntity entity) {
        lost(entity);
        super.onDestroyed(entity);
    }
    /** Call when an item that lay about is gone for good. What a drive held becomes something a backup can bring back. */
    public static void lost(ItemEntity entity) {
        if (!(entity.getItem().getItem() instanceof DriveItem)) return;
        UUID id = id(entity.getItem());
        if (entity.level() instanceof ServerLevel level) {
            Storage storage = Networks.of(level.getServer()).storage();
            Drive d = id == null ? null : storage.vault().drive(id);
            // A drive that is mounted means the destroyed item was only a copy of it.
            if (d != null && d.host() == null) {
                storage.vault().destroyDrive(id);
                storage.setDirty();
                Nas.lost(level.getServer(), id);
            }
            UUID os = OsLabel.id(entity.getItem());
            OsDrives all = OsDrives.of(level.getServer());
            OsDisk disk = os == null ? null : all.disks().disk(os);
            if (disk != null && disk.host() == 0) {
                all.disks().remove(os);
                all.setDirty();
            }
        }
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        PartSpec p = Part.of(Lookups.of(context), stack);
        // An endless drive has nothing to say about what is on it.
        Label l = p != null && p.source() != null ? null : stack.get(Hardware.DRIVE_LABEL.get());
        OsLabel os = stack.get(Hardware.OS_LABEL.get());
        if (os != null) {
            lines.accept(Text.of("os.drive").copy().withStyle(ChatFormatting.GOLD));
            lines.accept(Text.of("os.address", os.address()).copy().withStyle(ChatFormatting.GRAY));
            lines.accept(Text.of("os.holds", os.jobs(), os.mails()).copy().withStyle(ChatFormatting.GRAY));
            lines.accept(Text.of("os.not_storage").copy().withStyle(ChatFormatting.DARK_GRAY));
        } else if (l != null) {
            if (l.failed) lines.accept(Text.of("drive.failed").copy().withStyle(ChatFormatting.RED));
            else lines.accept(Text.of("drive.health", Text.percent(l.health)).copy().withStyle(l.health > 0.5 ? ChatFormatting.GREEN : l.health > 0.2 ? ChatFormatting.YELLOW : ChatFormatting.RED));
            if (!l.array.isEmpty()) lines.accept(Text.of("drive.member", Text.of("nas.level." + l.array)).copy().withStyle(ChatFormatting.GRAY));
            lines.accept(Text.of(l.array.isEmpty() ? "drive.stored" : "drive.array_stored", Text.size(l.usedKb), Text.count(l.types)).copy().withStyle(ChatFormatting.GRAY));
            for (Held h : l.most) {
                String count = h.fluid ? Text.number(h.count / 1_000.0) + " B" : Text.count(h.count);
                lines.accept(Text.of("drive.holds", count, h.name).copy().withStyle(ChatFormatting.DARK_GRAY));
            }
            if (l.types > l.most.size() && !l.most.isEmpty()) lines.accept(Text.of("drive.more", Text.count(l.types - l.most.size())).copy().withStyle(ChatFormatting.DARK_GRAY));
        }
        super.appendHoverText(stack, context, tooltip, flag);
        if (os == null && p != null && Computer.canBeOs(p) && OsLabel.refusal(stack) == null) lines.accept(Text.of("os.can_be").copy().withStyle(ChatFormatting.DARK_GRAY));
    }
}

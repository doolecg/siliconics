package dev.siliconics.client.sound;

import dev.siliconics.Packets;
import dev.siliconics.Text;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.guide.GuideClient;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.mc.ClientPlayers;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.InputConstants;
import dev.siliconics.mc.KeyMapping;
import dev.siliconics.mc.Positions;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;

/** The client side of {@link Sounds}: plays what the server starts, the loops and the clicks of our screens. */
public final class SoundClient {
    private static final KeyMapping SILENCE = new KeyMapping("key.siliconics.silence", InputConstants.NONE, GuideClient.CATEGORY);

    /** A one-shot sound at a block: one that plays, or one that is asked for and has no {@code sound} yet. */
    private record Shot(Sounds.Cue cue, BlockPos pos, float pitch, int due, ISound sound) {}
    private static final List<Shot> PLAYING = new ArrayList<>(), ASKED = new ArrayList<>();
    private static int age;

    private SoundClient() {}

    public static void init() {
        ClientReg.KEYS.add(SILENCE);
        ClientReg.TICK.add(SoundClient::tick);
        ClientReg.TICK.add(HumManager::tick);
        Packets.onClient("sound", buf -> {
            Sounds.Cue cue = Sounds.byName(buf.readUtf());
            BlockPos pos = buf.readBlockPos();
            if (cue != null) play(cue, pos, 1);
        });
    }

    /** Turns every sound of the mod off or on again, for this player. */
    public static void silence() { Sounds.SILENT.set(!Sounds.SILENT.get()); }

    /** Asks for a sound at a block. It starts with the next tick, so that of many blocks that ask at once only the nearest is heard. */
    static void play(Sounds.Cue cue, BlockPos pos, float pitch) { ASKED.add(new Shot(cue, pos, pitch, age + cue.delay(), null)); }

    private static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            PLAYING.clear();
            ASKED.clear();
            return;
        }
        while (SILENCE.consumeClick()) {
            silence();
            ClientPlayers.displayClientMessage(mc.player, Text.of(Sounds.SILENT.get() ? "sound.off" : "sound.on"), true);
        }
        if (mc.isGamePaused()) return;
        age++;
        PLAYING.removeIf(s -> !mc.getSoundHandler().isSoundPlaying(s.sound));
        List<Shot> due = ASKED.stream().filter(s -> s.due <= age).toList();
        if (due.isEmpty()) return;
        ASKED.removeAll(due);
        // What plays comes first, so it goes on unless a block nearer than its own makes the same sound.
        List<Hums.Wish<Shot>> wishes = new ArrayList<>();
        for (List<Shot> shots : List.of(PLAYING, due)) {
            for (Shot s : shots) wishes.add(new Hums.Wish<>(s, Math.sqrt(Positions.atCenterOf(s.pos).squareDistanceTo(Entities.getEyePosition(mc.player))), s.cue.range()));
        }
        for (Shot s : Hums.nearest(wishes, wishes.size(), Shot::cue)) if (s.sound == null) start(mc, s);
    }

    /** 1.12.2 lets every sound fade over the same 16 blocks. What is to carry less far is made softer, so that it is silent at the end of its own range. */
    static float reaches(double x, double y, double z, int range) {
        var player = Minecraft.getMinecraft().player;
        if (player == null || range >= FADES) return 1;
        double far = Math.sqrt(Entities.getEyePosition(player).squareDistanceTo(x, y, z));
        return far >= range ? 0 : (float) ((1 - far / range) / (1 - far / FADES));
    }
    private static final int FADES = 16;

    private static void start(Minecraft mc, Shot shot) {
        float volume = (float) Sounds.volume(shot.cue.volume());
        if (volume <= 0 || !mc.world.isBlockLoaded(shot.pos)) return;
        PLAYING.removeIf(s -> {
            if (s.cue == shot.cue) mc.getSoundHandler().stopSound(s.sound);
            return s.cue == shot.cue;
        });
        var sound = new PositionedSoundRecord(shot.cue.event().get(), SoundCategory.BLOCKS, volume * reaches(shot.pos.getX() + 0.5, shot.pos.getY() + 0.5, shot.pos.getZ() + 0.5, shot.cue.range()), shot.pitch, shot.pos);
        mc.getSoundHandler().playSound(sound);
        PLAYING.add(new Shot(shot.cue, shot.pos, shot.pitch, shot.due, sound));
    }

    /** The key press of a button in one of our screens. It comes from the screen, not from a place in the world. */
    public static void type() {
        var player = Minecraft.getMinecraft().player;
        if (player != null && player.openContainer instanceof SyncedMenu menu && menu.muted()) return;
        float volume = (float) Sounds.volume(Sounds.Volume.INTERFACE);
        if (volume <= 0) return;
        Minecraft.getMinecraft().getSoundHandler().playSound(new PositionedSoundRecord(Sounds.TYPE.event().get().getSoundName(), SoundCategory.BLOCKS, volume, 1, false, 0, ISound.AttenuationType.NONE, 0, 0, 0));
    }
}

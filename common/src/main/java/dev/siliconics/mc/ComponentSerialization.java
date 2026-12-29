package dev.siliconics.mc;

import com.google.gson.JsonParseException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.handler.codec.DecoderException;
import java.io.IOException;
import net.minecraft.util.text.ITextComponent;

/** How texts are saved and sent: the game's own JSON for them. */
public final class ComponentSerialization {
    private ComponentSerialization() {}

    public static final Codec<Component> CODEC = Codec.STRING.comapFlatMap(json -> {
        try {
            ITextComponent read = ITextComponent.Serializer.jsonToComponent(json);
            return read == null ? DataResult.error(() -> "Not a text: " + json) : DataResult.success(Component.of(read));
        } catch (JsonParseException e) {
            return DataResult.error(() -> "Not a text: " + e.getMessage());
        }
    }, c -> ITextComponent.Serializer.componentToJson(c.vanilla()));
    public static final StreamCodec<RegistryFriendlyByteBuf, Component> STREAM_CODEC = StreamCodec.of((buf, c) -> buf.writeTextComponent(c.vanilla()), buf -> {
        try {
            return Component.of(buf.readTextComponent());
        } catch (IOException e) {
            throw new DecoderException(e);
        }
    });
    public static final StreamCodec<RegistryFriendlyByteBuf, Component> TRUSTED_STREAM_CODEC = STREAM_CODEC;
}

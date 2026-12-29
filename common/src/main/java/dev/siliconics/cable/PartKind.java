package dev.siliconics.cable;

import dev.siliconics.Reg;
import dev.siliconics.core.Side;
import dev.siliconics.mc.ItemProperties;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.item.Item;

/** A kind of thing that fastens to one side of a cable block, such as a port plate or a screen. */
public record PartKind(String id, BiFunction<CableEntity, Side, CablePart> make, Reg.Entry<? extends Item> item) {
    private static final Map<String, PartKind> ALL = new LinkedHashMap<>();

    /** Registers the kind and the item that places it. Call during feature registration. */
    public static PartKind add(String id, BiFunction<CableEntity, Side, CablePart> make) { return add(id, make, PartItem::new); }

    /** The same, for a part whose item places it by rules of its own. */
    public static PartKind add(String id, BiFunction<CableEntity, Side, CablePart> make, BiFunction<ItemProperties, Supplier<PartKind>, ? extends Item> item) {
        PartKind[] kind = new PartKind[1];
        kind[0] = new PartKind(id, make, Reg.item(id, p -> item.apply(p, () -> kind[0])));
        ALL.put(id, kind[0]);
        return kind[0];
    }

    public static PartKind byId(String id) { return ALL.get(id); }
    public static java.util.Collection<PartKind> all() { return ALL.values(); }
}

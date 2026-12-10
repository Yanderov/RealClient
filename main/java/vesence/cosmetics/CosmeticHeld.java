package vesence.cosmetics;

/** Implemented by ItemRenderState through a mixin: the skin that replaces this held item, if any. */
public interface CosmeticHeld {
    void vesence$setCosmetic(CosmeticItem item);
}

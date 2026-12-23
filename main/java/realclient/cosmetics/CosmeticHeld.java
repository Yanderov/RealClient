package realclient.cosmetics;

/** Implemented by ItemRenderState through a mixin: the skin that replaces this held item, if any. */
public interface CosmeticHeld {
    void realclient$setCosmetic(CosmeticItem item);
}

package realclient.cosmetics;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/** The texture the vanilla cape renderer shows for a worn cosmetic cape. */
public final class CosmeticCapes {
    private static final Map<String, Identifier[]> FRAMES = new HashMap<>();

    private CosmeticCapes() {
    }

    /** Null when no cosmetic cape is to be shown. */
    public static Identifier current() {
        CosmeticItem cape = Cosmetics.active("cape");
        if (cape == null) return null;
        if (cape.frames <= 1) return cape.texture();
        Identifier[] frames = FRAMES.computeIfAbsent(cape.textureHash(), hash -> split(cape));
        if (frames.length == 0) return null;
        long tick = System.currentTimeMillis() / 50L;
        return frames[(int) ((tick / Math.max(1, cape.ticks)) % frames.length)];
    }

    private static Identifier[] split(CosmeticItem cape) {
        String path = "assets/realclient/cosmetics/pack/tex/" + cape.textureHash() + ".png";
        try (InputStream stream = CosmeticCapes.class.getClassLoader().getResourceAsStream(path)) {
            if (stream == null) return new Identifier[0];
            try (NativeImage strip = NativeImage.read(stream)) {
                int height = strip.getHeight() / cape.frames;
                Identifier[] out = new Identifier[cape.frames];
                for (int frame = 0; frame < cape.frames; frame++) {
                    NativeImage image = new NativeImage(strip.getWidth(), height, true);
                    for (int y = 0; y < height; y++) {
                        for (int x = 0; x < strip.getWidth(); x++) image.setColorArgb(x, y, strip.getColorArgb(x, frame * height + y));
                    }
                    Identifier id = Identifier.of("realclient", "cosmetics/cape/" + cape.textureHash() + "_" + frame);
                    MinecraftClient.getInstance().getTextureManager().registerTexture(id,
                            new NativeImageBackedTexture(id::toString, image));
                    out[frame] = id;
                }
                return out;
            }
        } catch (Exception error) {
            System.err.println("[Cosmetics] cape failed: " + error);
            return new Identifier[0];
        }
    }
}

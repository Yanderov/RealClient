package realclient.utils.render;

import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;

import java.util.HashMap;
import java.util.Map;

@Native
public class ResourceManager {

    private static final Map<String, Integer> textureCache = new HashMap<>();
    private static final String DEFAULT_NAMESPACE = "realclient";

    private final String path;
    private final String namespace;
    private final Identifier identifier;
    private int cachedGlId = -1;

    public ResourceManager(String path) {
        this(DEFAULT_NAMESPACE, normalizePath(path));
    }

    private static String normalizePath(String path) {
        if (path == null) return "";
        if (path.startsWith("realclient/")) {
            return path.substring("realclient/".length());
        }
        if (path.startsWith("minecraft/")) {
            return path.substring("minecraft/".length());
        }
        return path;
    }

    public ResourceManager(String namespace, String path) {
        this.namespace = namespace;
        this.path = path;
        this.identifier = Identifier.of(namespace, path);
    }

    @Exclude
    public int getGlId() {
        if (cachedGlId > 0) {
            if (GL11.glIsTexture(cachedGlId)) return cachedGlId;
            cachedGlId = -1;
        }

        String cacheKey = namespace + ":" + path;
        Integer cached = textureCache.get(cacheKey);
        if (cached != null && cached > 0) {
            if (GL11.glIsTexture(cached)) {
                cachedGlId = cached;
                return cached;
            }
            textureCache.remove(cacheKey);
        }

        int glId = loadTexture();
        if (glId > 0) {
            cachedGlId = glId;
            textureCache.put(cacheKey, glId);
        }

        return glId;
    }

    @Exclude
    private int loadTexture() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null) {
                return 0;
            }

            AbstractTexture texture = mc.getTextureManager().getTexture(identifier);
            if (texture == null) {
                return 0;
            }

            GpuTextureView view = texture.getGlTextureView();
            if (view == null) {
                return 0;
            }

            GpuTexture gpuTexture = view.texture();
            if (gpuTexture instanceof GlTexture glTexture) {
                return glTexture.getGlId();
            }
        } catch (Exception e) {
            System.err.println("Failed to load texture: " + namespace + ":" + path);
            e.printStackTrace();
        }

        return 0;
    }

    @Exclude
    public Identifier getIdentifier() {
        return identifier;
    }

    @Exclude
    public String getPath() {
        return path;
    }

    @Exclude
    public String getNamespace() {
        return namespace;
    }

    @Exclude
    public boolean isLoaded() {
        return getGlId() > 0;
    }

    @Exclude
    public void invalidateCache() {
        cachedGlId = -1;
        String cacheKey = namespace + ":" + path;
        textureCache.remove(cacheKey);
    }

    @Exclude
    public static void clearCache() {
        textureCache.clear();
    }

    public static int getCacheSize() {
        return textureCache.size();
    }

    @Override
    @Exclude
    public String toString() {
        return "ResourceManager{" +
                "namespace='" + namespace + '\'' +
                ", path='" + path + '\'' +
                ", loaded=" + isLoaded() +
                '}';
    }
}

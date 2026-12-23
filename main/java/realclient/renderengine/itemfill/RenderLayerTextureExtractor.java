package realclient.renderengine.itemfill;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.util.Identifier;

public final class RenderLayerTextureExtractor {
    private static Field renderSetupField;
    private static Field texturesField;

    private RenderLayerTextureExtractor() {
    }

    public static Identifier getTexture(RenderLayer layer) {
        if (layer == null) return null;
        try {
            if (renderSetupField == null) {
                for (Field field : RenderLayer.class.getDeclaredFields()) {
                    if (field.getType() == RenderSetup.class) {
                        field.setAccessible(true);
                        renderSetupField = field;
                        break;
                    }
                }
            }

            if (renderSetupField == null) return null;
            RenderSetup setup = (RenderSetup) renderSetupField.get(layer);
            if (setup == null) return null;

            if (texturesField == null) {
                for (Field field : RenderSetup.class.getDeclaredFields()) {
                    if (Map.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        texturesField = field;
                        break;
                    }
                }
            }

            if (texturesField == null) return null;
            Map<?, ?> textures = (Map<?, ?>) texturesField.get(setup);
            Object sampler = textures == null ? null : textures.get("Sampler0");
            if (sampler == null) return null;

            for (Method method : sampler.getClass().getDeclaredMethods()) {
                if (method.getReturnType() == Identifier.class && method.getParameterCount() == 0) {
                    method.setAccessible(true);
                    return (Identifier) method.invoke(sampler);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return null;
    }
}

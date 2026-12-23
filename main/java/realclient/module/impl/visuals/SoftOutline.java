package realclient.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Block outlines for the ESPs: camera-facing ribbons with feathered sides (smooth edges without multisampling),
 * a width that stays about the same on screen at any distance, a muted colour and normal alpha blending
 * instead of the additive one that made them glare.
 */
@Environment(EnvType.CLIENT)
final class SoftOutline {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "soft_outline"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());
    static final RenderLayer LAYER = RenderLayer.of("soft_outline",
            RenderSetup.builder(PIPELINE).expectedBufferSize(8192).translucent().build());

    private static final int[][] EDGES = {
            {0, 1}, {1, 3}, {3, 2}, {2, 0}, {4, 5}, {5, 7}, {7, 6}, {6, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};

    private SoftOutline() {
    }

    /** Box given relative to the camera; {@code width} is a multiplier of the default thickness. */
    static void box(VertexConsumer buffer, Matrix4f matrix, float x0, float y0, float z0,
                    float x1, float y1, float z1, int rgb, float alpha, float width) {
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        float gray = r * 0.3F + g * 0.55F + b * 0.15F;
        r += (gray - r) * 0.25F;
        g += (gray - g) * 0.25F;
        b += (gray - b) * 0.25F;
        for (int[] edge : EDGES) {
            Vector3f from = corner(edge[0], x0, y0, z0, x1, y1, z1);
            Vector3f to = corner(edge[1], x0, y0, z0, x1, y1, z1);
            ribbon(buffer, matrix, from, to, r, g, b, alpha, width);
        }
    }

    /** One soft line between two camera-relative points. */
    static void line(VertexConsumer buffer, Matrix4f matrix, Vector3f from, Vector3f to, int rgb, float alpha, float width) {
        ribbon(buffer, matrix, from, to, ((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F,
                (rgb & 0xFF) / 255.0F, alpha, width);
    }

    private static Vector3f corner(int index, float x0, float y0, float z0, float x1, float y1, float z1) {
        return new Vector3f((index & 1) == 0 ? x0 : x1, (index & 2) == 0 ? y0 : y1, (index & 4) == 0 ? z0 : z1);
    }

    private static void ribbon(VertexConsumer buffer, Matrix4f matrix, Vector3f from, Vector3f to,
                               float r, float g, float b, float alpha, float width) {
        Vector3f direction = new Vector3f(to).sub(from).normalize();
        Vector3f toCamera = new Vector3f(from).add(to).mul(-0.5F);
        float distance = toCamera.length();
        Vector3f side = new Vector3f(direction).cross(toCamera);
        if (side.lengthSquared() < 1.0E-8F) side.set(direction).cross(0.0F, 1.0F, 0.0F);
        if (side.lengthSquared() < 1.0E-8F) side.set(direction).cross(1.0F, 0.0F, 0.0F);
        side.normalize();
        float half = Math.max(0.006F, distance * 0.0019F) * width;
        float core = half * 0.35F;
        strip(buffer, matrix, from, to, side, -core, core, r, g, b, alpha, alpha);
        strip(buffer, matrix, from, to, side, core, half, r, g, b, alpha, 0.0F);
        strip(buffer, matrix, from, to, side, -core, -half, r, g, b, alpha, 0.0F);
    }

    private static void strip(VertexConsumer buffer, Matrix4f matrix, Vector3f from, Vector3f to, Vector3f side,
                              float inner, float outer, float r, float g, float b, float innerAlpha, float outerAlpha) {
        buffer.vertex(matrix, from.x + side.x * inner, from.y + side.y * inner, from.z + side.z * inner).color(r, g, b, innerAlpha);
        buffer.vertex(matrix, to.x + side.x * inner, to.y + side.y * inner, to.z + side.z * inner).color(r, g, b, innerAlpha);
        buffer.vertex(matrix, to.x + side.x * outer, to.y + side.y * outer, to.z + side.z * outer).color(r, g, b, outerAlpha);
        buffer.vertex(matrix, from.x + side.x * outer, from.y + side.y * outer, from.z + side.z * outer).color(r, g, b, outerAlpha);
    }
}

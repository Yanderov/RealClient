package vesence.module.impl.visuals;

import java.util.HashMap;
import java.util.Map;
import java.util.Arrays;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import vesence.Vesence;

@Environment(EnvType.CLIENT)
public final class SkinLayers3DFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final float UNIT = 1.0F / 16.0F;
    private static final float TEXEL = 0.01F / 64.0F;
    private final Map<Identifier, int[]> skinCache = new HashMap<>();
    private final Map<Identifier, SkinGeometry> geometryCache = new HashMap<>();
    private final Quaternionf partRotation = new Quaternionf();

    public SkinLayers3DFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (Vesence.get == null || Vesence.get.manager == null) return;

        if (CustomModels.shouldRender(state)) return;
        SkinLayers3D module = Vesence.get.manager.get(SkinLayers3D.class);
        if (module == null || !module.enable || client.world == null) return;
        if (!(client.world.getEntityById(state.id) instanceof AbstractClientPlayerEntity player)
                || !module.shouldRenderFor(player)) return;

        var skin = player.getSkin();
        Identifier texture = skin.body().id();
        int[] pixels = getPixels(texture);
        if (pixels == null) return;

        PlayerEntityModel model = getContextModel();
        RenderLayer layer = RenderLayers.entityTranslucent(texture);
        boolean slim = skin.model() == PlayerSkinType.SLIM;
        float thickness = module.thickness.get().floatValue() * UNIT;
        SkinGeometry geometry = getGeometry(texture, pixels, slim, thickness);

        if (state.hatVisible) submitPart(matrices, queue, layer, geometry.hat, model.getRootPart(), model.head, light);
        if (state.jacketVisible) submitPart(matrices, queue, layer, geometry.jacket, model.getRootPart(), model.body, light);
        if (state.rightSleeveVisible) submitPart(matrices, queue, layer, geometry.rightSleeve, model.getRootPart(), model.rightArm, light);
        if (state.leftSleeveVisible) submitPart(matrices, queue, layer, geometry.leftSleeve, model.getRootPart(), model.leftArm, light);
        if (state.rightPantsLegVisible) submitPart(matrices, queue, layer, geometry.rightPants, model.getRootPart(), model.rightLeg, light);
        if (state.leftPantsLegVisible) submitPart(matrices, queue, layer, geometry.leftPants, model.getRootPart(), model.leftLeg, light);
    }

    private void submitPart(MatrixStack matrices, OrderedRenderCommandQueue queue, RenderLayer layer,
                            CompiledPart geometry, ModelPart root, ModelPart part, int light) {
        matrices.push();
        applyPartTransform(matrices, root);
        applyPartTransform(matrices, part);
        queue.submitCustom(matrices, layer, (entry, out) ->
                geometry.render(out, entry.getPositionMatrix(), light));
        matrices.pop();
    }

    private int[] getPixels(Identifier texture) {
        int[] cached = skinCache.get(texture);
        if (cached != null) return cached;
        AbstractTexture loaded = MinecraftClient.getInstance().getTextureManager().getTexture(texture);
        if (!(loaded instanceof NativeImageBackedTexture dynamic) || dynamic.getImage() == null) return null;
        NativeImage image = dynamic.getImage();
        if (image.getWidth() != 64 || image.getHeight() != 64) return null;
        int[] pixels = image.copyPixelsArgb();
        skinCache.put(texture, pixels);
        if (skinCache.size() > 256) {
            skinCache.clear();
            geometryCache.clear();
        }
        return pixels;
    }

    private SkinGeometry getGeometry(Identifier texture, int[] pixels, boolean slim, float thickness) {
        int thicknessBits = Float.floatToIntBits(thickness);
        SkinGeometry cached = geometryCache.get(texture);
        if (cached != null && cached.slim == slim && cached.thicknessBits == thicknessBits) {
            return cached;
        }
        SkinGeometry geometry = new SkinGeometry(pixels, slim, thickness, thicknessBits);
        geometryCache.put(texture, geometry);
        if (geometryCache.size() > 256) {
            geometryCache.clear();
            geometryCache.put(texture, geometry);
        }
        return geometry;
    }

    private static CompiledPart compilePart(int[] pixels, int x, int y, int z, int width, int height,
                                            int depth, int textureX, int textureY, float thickness) {
        GeometryBuilder builder = new GeometryBuilder();
        face(builder, pixels, textureX + depth, textureY + depth, width, height, x, y, z - .25F, 1, 0, 0, 0, 1, 0, 0, 0, -1, thickness, 1);
        face(builder, pixels, textureX + depth + width + depth, textureY + depth, width, height, x + width, y, z + depth + .25F, -1, 0, 0, 0, 1, 0, 0, 0, 1, thickness, .85F);
        face(builder, pixels, textureX + depth + width, textureY + depth, depth, height, x + width + .25F, y, z, 0, 0, 1, 0, 1, 0, 1, 0, 0, thickness, .9F);
        face(builder, pixels, textureX, textureY + depth, depth, height, x - .25F, y, z + depth, 0, 0, -1, 0, 1, 0, -1, 0, 0, thickness, .8F);
        face(builder, pixels, textureX + depth, textureY, width, depth, x, y - .25F, z + depth, 1, 0, 0, 0, 0, -1, 0, -1, 0, thickness, 1);
        face(builder, pixels, textureX + depth + width, textureY, width, depth, x, y + height + .25F, z, 1, 0, 0, 0, 0, 1, 0, 1, 0, thickness, .65F);
        return builder.build();
    }

    private static void face(GeometryBuilder builder, int[] pixels, int tx, int ty, int columns, int rows,
                             float ox, float oy, float oz, float ux, float uy, float uz,
                             float vx, float vy, float vz, float nx, float ny, float nz,
                             float thickness, float shade) {
        for (int py = 0; py < rows; py++) for (int px = 0; px < columns; px++) {
            if (!opaque(pixels, tx + px, ty + py)) continue;
            float ax = ox + ux * px + vx * py, ay = oy + uy * px + vy * py, az = oz + uz * px + vz * py;
            float bx = ax + ux, by = ay + uy, bz = az + uz, cx = bx + vx, cy = by + vy, cz = bz + vz, dx = ax + vx, dy = ay + vy, dz = az + vz;
            float aX = ax + nx * thickness, aY = ay + ny * thickness, aZ = az + nz * thickness, bX = bx + nx * thickness, bY = by + ny * thickness, bZ = bz + nz * thickness, cX = cx + nx * thickness, cY = cy + ny * thickness, cZ = cz + nz * thickness, dX = dx + nx * thickness, dY = dy + ny * thickness, dZ = dz + nz * thickness;
            float u0 = (tx + px) / 64F + TEXEL, v0 = (ty + py) / 64F + TEXEL, u1 = (tx + px + 1) / 64F - TEXEL, v1 = (ty + py + 1) / 64F - TEXEL;
            builder.quad(aX, aY, aZ, bX, bY, bZ, cX, cY, cZ, dX, dY, dZ, u0, v0, u1, v1, nx, ny, nz, shade);
            if (!opaque(pixels, tx + px - 1, ty + py)) builder.quad(ax, ay, az, dx, dy, dz, dX, dY, dZ, aX, aY, aZ, u0, v0, u1, v1, -ux, -uy, -uz, shade * .72F);
            if (!opaque(pixels, tx + px + 1, ty + py)) builder.quad(bx, by, bz, bX, bY, bZ, cX, cY, cZ, cx, cy, cz, u0, v0, u1, v1, ux, uy, uz, shade * .78F);
            if (!opaque(pixels, tx + px, ty + py - 1)) builder.quad(ax, ay, az, aX, aY, aZ, bX, bY, bZ, bx, by, bz, u0, v0, u1, v1, -vx, -vy, -vz, shade * .9F);
            if (!opaque(pixels, tx + px, ty + py + 1)) builder.quad(dx, dy, dz, cx, cy, cz, cX, cY, cZ, dX, dY, dZ, u0, v0, u1, v1, vx, vy, vz, shade * .6F);
        }
    }

    private static boolean opaque(int[] pixels, int x, int y) { return x >= 0 && y >= 0 && x < 64 && y < 64 && (pixels[x + y * 64] >>> 24) > 16; }

    private static final class SkinGeometry {
        private final boolean slim;
        private final int thicknessBits;
        private final CompiledPart hat;
        private final CompiledPart jacket;
        private final CompiledPart rightSleeve;
        private final CompiledPart leftSleeve;
        private final CompiledPart rightPants;
        private final CompiledPart leftPants;

        private SkinGeometry(int[] pixels, boolean slim, float thickness, int thicknessBits) {
            this.slim = slim;
            this.thicknessBits = thicknessBits;
            this.hat = compilePart(pixels, -4, -8, -4, 8, 8, 8, 32, 0, thickness);
            this.jacket = compilePart(pixels, -4, 0, -2, 8, 12, 4, 16, 32, thickness);
            this.rightSleeve = compilePart(pixels, slim ? -2 : -3, -2, -2, slim ? 3 : 4, 12, 4, 40, 32, thickness);
            this.leftSleeve = compilePart(pixels, -1, -2, -2, slim ? 3 : 4, 12, 4, 48, 48, thickness);
            this.rightPants = compilePart(pixels, -2, 0, -2, 4, 12, 4, 0, 32, thickness);
            this.leftPants = compilePart(pixels, -2, 0, -2, 4, 12, 4, 0, 48, thickness);
        }
    }

    private static final class CompiledPart {
        private static final int STRIDE = 9;
        private final float[] vertices;

        private CompiledPart(float[] vertices) {
            this.vertices = vertices;
        }

        private void render(VertexConsumer out, Matrix4f matrix, int light) {
            for (int i = 0; i < vertices.length; i += STRIDE) {
                float shade = vertices[i + 8];
                out.vertex(matrix, vertices[i], vertices[i + 1], vertices[i + 2])
                        .color(shade, shade, shade, 1)
                        .texture(vertices[i + 3], vertices[i + 4])
                        .overlay(OverlayTexture.DEFAULT_UV)
                        .light(light)
                        .normal(vertices[i + 5], vertices[i + 6], vertices[i + 7]);
            }
        }
    }

    private static final class GeometryBuilder {
        private float[] values = new float[4096];
        private int size;

        private void quad(float x0, float y0, float z0, float x1, float y1, float z1,
                          float x2, float y2, float z2, float x3, float y3, float z3,
                          float u0, float v0, float u1, float v1,
                          float nx, float ny, float nz, float shade) {
            vertex(x0, y0, z0, u0, v0, nx, ny, nz, shade);
            vertex(x1, y1, z1, u1, v0, nx, ny, nz, shade);
            vertex(x2, y2, z2, u1, v1, nx, ny, nz, shade);
            vertex(x3, y3, z3, u0, v1, nx, ny, nz, shade);
        }

        private void vertex(float x, float y, float z, float u, float v,
                            float nx, float ny, float nz, float shade) {
            ensureCapacity(CompiledPart.STRIDE);
            values[size++] = x * UNIT;
            values[size++] = y * UNIT;
            values[size++] = z * UNIT;
            values[size++] = u;
            values[size++] = v;
            values[size++] = nx;
            values[size++] = ny;
            values[size++] = nz;
            values[size++] = shade;
        }

        private void ensureCapacity(int additional) {
            if (size + additional > values.length) {
                values = Arrays.copyOf(values, Math.max(values.length * 2, size + additional));
            }
        }

        private CompiledPart build() {
            return new CompiledPart(Arrays.copyOf(values, size));
        }
    }

    private void applyPartTransform(MatrixStack stack, ModelPart part) { stack.translate(part.originX * UNIT, part.originY * UNIT, part.originZ * UNIT); if (part.roll != 0 || part.yaw != 0 || part.pitch != 0) stack.multiply(partRotation.identity().rotateZYX(part.roll, part.yaw, part.pitch)); if (part.xScale != 1 || part.yScale != 1 || part.zScale != 1) stack.scale(part.xScale, part.yScale, part.zScale); }
}

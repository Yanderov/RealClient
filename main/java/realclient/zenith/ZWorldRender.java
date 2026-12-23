package realclient.zenith;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import realclient.event.render.EventRender3D;
import realclient.module.impl.misc.StructureHelper;

/** Filled world-space boxes for the modules ported from Zenith (WorldRenderUtil.drawBox replacement). */
public final class ZWorldRender {
    private static BufferAllocator allocator;
    private static final List<Entry> QUEUE = new ArrayList<>();

    private ZWorldRender() {
    }

    public static int multiplyAlpha(int argb, float factor) {
        int alpha = Math.max(0, Math.min(255, Math.round(((argb >>> 24) & 0xFF) * factor)));
        return (alpha << 24) | (argb & 0xFFFFFF);
    }

    public static void queue(Box box, int argb) {
        QUEUE.add(new Entry(box, argb));
    }

    /** Draws and clears the queued boxes with the matrices of the current 3D render event. */
    public static void flush(EventRender3D event) {
        if (QUEUE.isEmpty()) {
            return;
        }
        try {
            if (allocator == null) {
                allocator = new BufferAllocator(65536);
            }
            Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
            Matrix4f matrix = event.getMatrixStack().peek().getPositionMatrix();
            VertexConsumerProvider.Immediate immediate = VertexConsumerProvider.immediate(allocator);
            VertexConsumer quads = immediate.getBuffer(StructureHelper.SH_QUADS_LAYER);
            for (Entry entry : QUEUE) {
                fill(quads, matrix, entry.box.offset(-cam.x, -cam.y, -cam.z), entry.argb);
            }
            immediate.draw();
        } finally {
            QUEUE.clear();
        }
    }

    private static void fill(VertexConsumer b, Matrix4f m, Box box, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0F;
        float r = ((argb >> 16) & 0xFF) / 255.0F;
        float g = ((argb >> 8) & 0xFF) / 255.0F;
        float bl = (argb & 0xFF) / 255.0F;
        float x0 = (float) box.minX, y0 = (float) box.minY, z0 = (float) box.minZ;
        float x1 = (float) box.maxX, y1 = (float) box.maxY, z1 = (float) box.maxZ;
        quad(b, m, r, g, bl, a, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(b, m, r, g, bl, a, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(b, m, r, g, bl, a, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(b, m, r, g, bl, a, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(b, m, r, g, bl, a, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(b, m, r, g, bl, a, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(VertexConsumer b, Matrix4f m, float r, float g, float bl, float a,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        b.vertex(m, ax, ay, az).color(r, g, bl, a);
        b.vertex(m, bx, by, bz).color(r, g, bl, a);
        b.vertex(m, cx, cy, cz).color(r, g, bl, a);
        b.vertex(m, dx, dy, dz).color(r, g, bl, a);
    }

    private record Entry(Box box, int argb) {
    }
}

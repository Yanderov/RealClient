package realclient.utils.other;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ProjectionCompositionTest {
    @Test
    void composedProjectionMatchesLegacyTwoStageTransform() {
        Matrix4f world = new Matrix4f()
                .rotateX(0.31f).rotateY(-0.67f).translate(1.2f, -0.4f, 2.1f);
        Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(80), 16f / 9f, 0.05f, 512f);
        Matrix4f composed = new Matrix4f(projection).mul(world);
        int[] viewport = {0, 0, 2560, 1440};
        Random random = new Random(0x51AD3L);

        for (int i = 0; i < 1_000; i++) {
            float x = random.nextFloat() * 40f - 20f;
            float y = random.nextFloat() * 20f - 10f;
            float z = -1f - random.nextFloat() * 200f;
            Vector4f transformed = new Vector4f(x, y, z, 1f).mul(world);
            Vector3f legacy = projection.project(
                    transformed.x, transformed.y, transformed.z, viewport, new Vector3f());
            Vector3f optimized = composed.project(x, y, z, viewport, new Vector3f());

            assertEquals(legacy.x, optimized.x, 0.05f, () -> "x legacy=" + legacy.x + " optimized=" + optimized.x);
            assertEquals(legacy.y, optimized.y, 0.05f, () -> "y legacy=" + legacy.y + " optimized=" + optimized.y);
            assertEquals(legacy.z, optimized.z, 0.00001f, () -> "z legacy=" + legacy.z + " optimized=" + optimized.z);
        }
    }
}

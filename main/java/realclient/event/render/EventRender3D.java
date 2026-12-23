package realclient.event.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import realclient.event.Event;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

@Environment(EnvType.CLIENT)
public class EventRender3D extends Event {
   private final MatrixStack matrixStack;
   private final float tickDelta;
   private final Matrix4f projectionMatrix;
   private final Matrix4f renderProjectionMatrix;
   private final Quaternionf cameraRotation;
   private final Vec3d cameraPos;

   public EventRender3D(MatrixStack matrixStack, float tickDelta) {
      this.matrixStack = matrixStack;
      this.tickDelta = tickDelta;
      this.projectionMatrix = new Matrix4f();
      this.renderProjectionMatrix = new Matrix4f();
      this.cameraRotation = new Quaternionf();
      this.cameraPos = Vec3d.ZERO;
   }

   public EventRender3D(MatrixStack matrixStack, float tickDelta, Matrix4f projectionMatrix, Camera camera) {
      this(matrixStack, tickDelta, projectionMatrix, projectionMatrix, camera);
   }

   public EventRender3D(MatrixStack matrixStack, float tickDelta, Matrix4f projectionMatrix,
                        Matrix4f renderProjectionMatrix, Camera camera) {
      this(matrixStack, tickDelta, projectionMatrix, renderProjectionMatrix, camera, true);
   }

   private EventRender3D(MatrixStack matrixStack, float tickDelta, Matrix4f projectionMatrix,
                         Matrix4f renderProjectionMatrix, Camera camera, boolean snapshot) {
      this.matrixStack = matrixStack;
      this.tickDelta = tickDelta;
      this.projectionMatrix = snapshot ? new Matrix4f(projectionMatrix) : projectionMatrix;
      this.renderProjectionMatrix = snapshot ? new Matrix4f(renderProjectionMatrix) : renderProjectionMatrix;
      this.cameraRotation = snapshot ? new Quaternionf(camera.getRotation()) : camera.getRotation();
      this.cameraPos = camera.getCameraPos();
   }

   public static EventRender3D borrowed(MatrixStack matrixStack, float tickDelta,
                                        Matrix4f projectionMatrix, Matrix4f renderProjectionMatrix,
                                        Camera camera) {
      return new EventRender3D(matrixStack, tickDelta, projectionMatrix,
              renderProjectionMatrix, camera, false);
   }

   public MatrixStack getMatrixStack() {
      return this.matrixStack;
   }

   public float getTickDelta() {
      return this.tickDelta;
   }

   public Matrix4f getProjectionMatrix() {
      return new Matrix4f(this.projectionMatrix);
   }

   public Matrix4f projectionMatrixView() {
      return this.projectionMatrix;
   }

   public Matrix4f getRenderProjectionMatrix() {
      return new Matrix4f(this.renderProjectionMatrix);
   }

   public Matrix4f renderProjectionMatrixView() {
      return this.renderProjectionMatrix;
   }

   public Quaternionf getCameraRotation() {
      return new Quaternionf(this.cameraRotation);
   }

   public Quaternionf cameraRotationView() {
      return this.cameraRotation;
   }

   public Vec3d getCameraPos() {
      return this.cameraPos;
   }
}

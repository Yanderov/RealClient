package realclient.renderengine.providers;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

@Environment(EnvType.CLIENT)
public final class GlState {

   private static final int TEXTURE_UNIT_COUNT = 16;
   private static final ThreadLocal<ArrayDeque<Snapshot>> SNAPSHOT_POOL =
         ThreadLocal.withInitial(ArrayDeque::new);
   private static final ThreadLocal<ArrayDeque<Snapshot>> ACTIVE_SNAPSHOTS =
         ThreadLocal.withInitial(ArrayDeque::new);
   private GlState() {
   }

   public static GlState.Snapshot push() {
      return push(TEXTURE_UNIT_COUNT);
   }

   public static GlState.Snapshot push(int textureUnitCount) {
      return push(textureUnitCount, true);
   }

   public static GlState.Snapshot pushShaderPass(int textureUnitCount) {
      return push(textureUnitCount, false);
   }

   private static GlState.Snapshot push(int textureUnitCount, boolean fullState) {
      long measurement = realclient.utils.debug.FreezeWatchdog.measureEnter();
      ArrayDeque<Snapshot> pool = SNAPSHOT_POOL.get();
      GlState.Snapshot s = pool.pollFirst();
      if (s == null) s = new GlState.Snapshot();
      s.returnedToPool = false;
      s.textureUnitCount = Math.max(1, Math.min(TEXTURE_UNIT_COUNT, textureUnitCount));
      s.fullState = fullState;
      MemoryStack stack = MemoryStack.stackPush();

      try {
         IntBuffer buf4 = stack.mallocInt(4);
         IntBuffer buf1 = stack.mallocInt(1);
         s.framebuffer = GL11.glGetInteger(36006);
         s.drawFramebuffer = GL11.glGetInteger(36006);
         s.readFramebuffer = GL11.glGetInteger(36010);
         GL11.glGetIntegerv(2978, buf4);
         s.viewport[0] = buf4.get(0);
         s.viewport[1] = buf4.get(1);
         s.viewport[2] = buf4.get(2);
         s.viewport[3] = buf4.get(3);
         s.scissorEnabled = GL11.glIsEnabled(3089);
         GL11.glGetIntegerv(3088, buf4);
         s.scissorBox[0] = buf4.get(0);
         s.scissorBox[1] = buf4.get(1);
         s.scissorBox[2] = buf4.get(2);
         s.scissorBox[3] = buf4.get(3);

         if (fullState) {
            s.stencilTestEnabled = GL11.glIsEnabled(2960);
            s.stencilFunc = GL11.glGetInteger(2962);
            s.stencilRef = GL11.glGetInteger(2967);
            s.stencilValueMask = GL11.glGetInteger(2963);
            s.stencilWriteMask = GL11.glGetInteger(2968);
            s.stencilFail = GL11.glGetInteger(2964);
            s.stencilDepthFail = GL11.glGetInteger(2965);
            s.stencilDepthPass = GL11.glGetInteger(2966);
         }
         s.depthTestEnabled = GL11.glIsEnabled(2929);
         s.cullFaceEnabled = GL11.glIsEnabled(2884);
         s.blendEnabled = GL11.glIsEnabled(3042);
         if (fullState) s.framebufferSrgbEnabled = GL11.glIsEnabled(36281);
         GL11.glGetIntegerv(32969, buf1);
         s.blendSrcRGB = buf1.get(0);
         GL11.glGetIntegerv(32968, buf1);
         s.blendDstRGB = buf1.get(0);
         GL11.glGetIntegerv(32971, buf1);
         s.blendSrcAlpha = buf1.get(0);
         GL11.glGetIntegerv(32970, buf1);
         s.blendDstAlpha = buf1.get(0);
         s.program = GL11.glGetInteger(35725);
         s.vao = GL11.glGetInteger(34229);
         s.arrayBuffer = GL11.glGetInteger(34964);

         s.elementArrayBuffer = s.vao != 0 ? GL11.glGetInteger(34965) : 0;
         s.activeTexture = GL11.glGetInteger(34016);

         s.texture2D = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
         for (int unit = 0; unit < s.textureUnitCount; unit++) {
            GL13.glActiveTexture(33984 + unit);
            s.texture2DPerUnit[unit] = GL11.glGetInteger(32873);
            s.samplerPerUnit[unit] = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
         }
         if (fullState) {
            s.unpackAlignment = GL11.glGetInteger(3317);
            s.readBuffer = GL11.glGetInteger(3074);
            s.drawBuffer = GL11.glGetInteger(3073);
         }
         ByteBuffer cm = stack.malloc(4);
         GL11.glGetBooleanv(3107, cm);
         s.colorMaskR = cm.get(0) != 0;
         s.colorMaskG = cm.get(1) != 0;
         s.colorMaskB = cm.get(2) != 0;
         s.colorMaskA = cm.get(3) != 0;
         if (fullState) {
            ByteBuffer dm = stack.malloc(1);
            GL11.glGetBooleanv(2930, dm);
            s.depthMask = dm.get(0) != 0;
         }
      } catch (Throwable var7) {
         if (stack != null) {
            try {
               stack.close();
            } catch (Throwable var6) {
               var7.addSuppressed(var6);
            }
         }

         recycle(s);

         throw var7;
      }

      if (stack != null) {
         stack.close();
      }

      ACTIVE_SNAPSHOTS.get().offerFirst(s);
      realclient.utils.debug.FreezeWatchdog.measureExit(
            fullState ? "glstate.push.full" : "glstate.push.shader", measurement);
      return s;
   }

   public static void pop(GlState.Snapshot s) {
      if (s != null) {
         long measurement = realclient.utils.debug.FreezeWatchdog.measureEnter();
         try {
            GL20.glUseProgram(s.program);
            GL30.glBindVertexArray(s.vao);
            GL15.glBindBuffer(34962, s.arrayBuffer);

            if (s.vao != 0) {
               GL15.glBindBuffer(34963, s.elementArrayBuffer);
            }
            for (int unit = 0; unit < s.textureUnitCount; unit++) {
               GL13.glActiveTexture(33984 + unit);
               GL11.glBindTexture(3553, s.texture2DPerUnit[unit]);
               GL33.glBindSampler(unit, s.samplerPerUnit[unit]);
            }
            GL13.glActiveTexture(s.activeTexture);
            if (s.fullState) GL11.glPixelStorei(3317, s.unpackAlignment);
            setEnabled(3089, s.scissorEnabled);
            if (s.fullState) {
               setEnabled(2960, s.stencilTestEnabled);
               GL11.glStencilMask(s.stencilWriteMask);
               GL11.glStencilFunc(s.stencilFunc, s.stencilRef, s.stencilValueMask);
               GL11.glStencilOp(s.stencilFail, s.stencilDepthFail, s.stencilDepthPass);
            }
            setEnabled(2929, s.depthTestEnabled);
            setEnabled(2884, s.cullFaceEnabled);
            setEnabled(3042, s.blendEnabled);
            if (s.fullState) setEnabled(36281, s.framebufferSrgbEnabled);
            GL14.glBlendFuncSeparate(s.blendSrcRGB, s.blendDstRGB, s.blendSrcAlpha, s.blendDstAlpha);
            GL11.glColorMask(s.colorMaskR, s.colorMaskG, s.colorMaskB, s.colorMaskA);
            if (s.fullState) GL11.glDepthMask(s.depthMask);
            GL11.glViewport(s.viewport[0], s.viewport[1], s.viewport[2], s.viewport[3]);
            GL11.glScissor(s.scissorBox[0], s.scissorBox[1], s.scissorBox[2], s.scissorBox[3]);
            GL30.glBindFramebuffer(36160, s.framebuffer);
            GL30.glBindFramebuffer(36009, s.drawFramebuffer);
            GL30.glBindFramebuffer(36008, s.readFramebuffer);
            if (s.fullState) {
               GL11.glReadBuffer(s.readBuffer);
               GL11.glDrawBuffer(s.drawBuffer);
            }
         } finally {
            releaseWithoutRestore(s);
            realclient.utils.debug.FreezeWatchdog.measureExit(
                  s.fullState ? "glstate.pop.full" : "glstate.pop.shader", measurement);
         }
      }
   }

   static void releaseWithoutRestore(GlState.Snapshot snapshot) {
      if (snapshot == null) {
         return;
      }
      ACTIVE_SNAPSHOTS.get().removeFirstOccurrence(snapshot);
      recycle(snapshot);
   }

   public static void forgetTexture2D(int textureId) {
      if (textureId <= 0) return;
      for (Snapshot snapshot : ACTIVE_SNAPSHOTS.get()) {
         for (int unit = 0; unit < snapshot.textureUnitCount; unit++) {
            if (snapshot.texture2DPerUnit[unit] == textureId) {
               snapshot.texture2DPerUnit[unit] = 0;
            }
         }
         if (snapshot.texture2D == textureId) {
            snapshot.texture2D = 0;
         }
      }

      int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
      for (int unit = 0; unit < TEXTURE_UNIT_COUNT; unit++) {
         GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
         if (GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) == textureId) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
         }
      }
      GL13.glActiveTexture(activeTexture);
   }

   public static void sanitizeTextureBindings() {
      int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
      for (int unit = 0; unit < TEXTURE_UNIT_COUNT; unit++) {
         GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
         int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
         if (texture != 0 && !GL11.glIsTexture(texture)) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
         }
      }
      GL13.glActiveTexture(activeTexture);
   }

   static void recycle(GlState.Snapshot snapshot) {
      if (snapshot != null && !snapshot.returnedToPool) {
         snapshot.returnedToPool = true;
         SNAPSHOT_POOL.get().offerFirst(snapshot);
      }
   }

   private static void setEnabled(int cap, boolean enabled) {
      if (enabled) {
         GL11.glEnable(cap);
      } else {
         GL11.glDisable(cap);
      }
   }

   @Environment(EnvType.CLIENT)
   public static final class Snapshot {
      public int framebuffer;
      public int drawFramebuffer;
      public int readFramebuffer;
      public final int[] viewport = new int[4];
      public boolean scissorEnabled;
      public final int[] scissorBox = new int[4];
      public boolean stencilTestEnabled;
      public int stencilFunc;
      public int stencilRef;
      public int stencilValueMask;
      public int stencilWriteMask;
      public int stencilFail;
      public int stencilDepthFail;
      public int stencilDepthPass;
      public boolean depthTestEnabled;
      public boolean cullFaceEnabled;
      public boolean blendEnabled;
      public boolean framebufferSrgbEnabled;
      public int blendSrcRGB;
      public int blendDstRGB;
      public int blendSrcAlpha;
      public int blendDstAlpha;
      public boolean colorMaskR;
      public boolean colorMaskG;
      public boolean colorMaskB;
      public boolean colorMaskA;
      public boolean depthMask;
      public int program;
      public int vao;
      public int arrayBuffer;
      public int elementArrayBuffer;
      public int activeTexture;
      public int texture2D;
      public final int[] texture2DPerUnit = new int[TEXTURE_UNIT_COUNT];
      public final int[] samplerPerUnit = new int[TEXTURE_UNIT_COUNT];
      private int textureUnitCount = TEXTURE_UNIT_COUNT;
      private boolean fullState = true;
      public int unpackAlignment;
      public int readBuffer;
      public int drawBuffer;
      private boolean returnedToPool;
   }
}

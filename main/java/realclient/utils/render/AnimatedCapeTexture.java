package realclient.utils.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import realclient.mixin.AbstractTextureAccessor;
import realclient.renderengine.GlContextManager;

import java.io.InputStream;

public final class AnimatedCapeTexture {

    private static final int FRAME_COUNT    = 150;
    private static final int FRAME_DELAY_MS = 45;
    private static final String SPRITE_PATH = "assets/realclient/textures/cape/cape_animated.png";

    private static final int CAPE_W = 1280;
    private static final int CAPE_H = 640;

    private static final int DST_X = 0;
    private static final int DST_Y = 0;
    private static final int DST_W = 438;
    private static final int DST_H = 340;

    private static final Identifier ANIMATED_CAPE_ID = Identifier.of("realclient", "cape/animated");

    private static volatile NativeImage[] cpuFrames;
    private static NativeImageBackedTexture dynamicTexture;
    private static int dynamicTextureId;
    private static int uploadedFrame = -1;
    private static long dynamicContextGeneration = Long.MIN_VALUE;

    private static volatile boolean framesReady   = false;
    private static volatile boolean loadingStarted = false;
    private static volatile boolean failed         = false;
    private static volatile int loadGeneration;

    private static int  currentFrame  = 0;
    private static long lastFrameTime = 0;

    private static GpuSampler linearSampler;

    private AnimatedCapeTexture() {}

    public static Identifier getCurrentFrame() {
        if (failed) {
            return null;
        }
        if (!framesReady) {

            if (!loadingStarted) {
                startBackgroundLoad();
            }
            return null;
        }

        long now = System.currentTimeMillis();
        if (now - lastFrameTime >= FRAME_DELAY_MS) {
            currentFrame = (currentFrame + 1) % FRAME_COUNT;
            lastFrameTime = now;
        }
        uploadCurrentFrame(currentFrame);
        return dynamicTextureId != 0 ? ANIMATED_CAPE_ID : null;
    }

    private static void startBackgroundLoad() {
        loadingStarted = true;
        int generation = loadGeneration;
        Thread worker = new Thread(() -> {
            try (InputStream stream = AnimatedCapeTexture.class.getClassLoader()
                    .getResourceAsStream(SPRITE_PATH)) {
                if (stream == null) {
                    failed = true;
                    return;
                }

                NativeImage spriteSheet = NativeImage.read(stream);
                int srcFrameH = spriteSheet.getHeight() / FRAME_COUNT;
                int srcFrameW = spriteSheet.getWidth();

                NativeImage[] frames = new NativeImage[FRAME_COUNT];
                for (int i = 0; i < FRAME_COUNT; i++) {
                    int frameOffsetY = i * srcFrameH;
                    NativeImage capeFrame = new NativeImage(DST_W, DST_H, true);

                    for (int dx = 0; dx < DST_W; dx++) {
                        for (int dy = 0; dy < DST_H; dy++) {
                            float srcX = ((float) dx + 0.5f) / DST_W * srcFrameW - 0.5f;
                            float srcY = ((float) dy + 0.5f) / DST_H * srcFrameH - 0.5f;
                            int color = sampleBilinear(spriteSheet, srcX, srcY, frameOffsetY, srcFrameW, srcFrameH);
                            capeFrame.setColorArgb(dx, dy, color);
                        }
                    }

                    frames[i] = capeFrame;
                }

                spriteSheet.close();
                if (generation != loadGeneration) {
                    for (NativeImage frame : frames) {
                        if (frame != null) frame.close();
                    }
                    return;
                }
                cpuFrames = frames;
                framesReady = true;
            } catch (Throwable t) {
                failed = true;
            }
        }, "RealClient-CapeLoader");
        worker.setDaemon(true);
        worker.setPriority(Thread.NORM_PRIORITY - 1);
        worker.start();
    }

    private static void uploadCurrentFrame(int i) {
        if (uploadedFrame == i) {
            return;
        }
        NativeImage[] frames = cpuFrames;
        if (frames == null || frames[i] == null) {
            return;
        }
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            long contextGeneration = GlContextManager.getContextGeneration();
            if (dynamicContextGeneration != contextGeneration) {
                if (dynamicTexture != null) {
                    try { mc.getTextureManager().destroyTexture(ANIMATED_CAPE_ID); } catch (Throwable ignored) {}
                }
                dynamicTexture = null;
                dynamicTextureId = 0;
                uploadedFrame = -1;
                dynamicContextGeneration = contextGeneration;
            }
            if (dynamicTexture == null || dynamicTextureId == 0) {
                if (linearSampler == null) {
                    linearSampler = RenderSystem.getSamplerCache().get(
                            AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                            FilterMode.LINEAR, FilterMode.LINEAR, false);
                }
                NativeImage image = new NativeImage(CAPE_W, CAPE_H, true);
                dynamicTexture = new NativeImageBackedTexture(() -> "realclient_cape_animated", image);
                try {
                    ((AbstractTextureAccessor) (Object) dynamicTexture).realclient$setSampler(linearSampler);
                } catch (Throwable ignored) {}
                mc.getTextureManager().registerTexture(ANIMATED_CAPE_ID, dynamicTexture);
                if (dynamicTexture.getGlTexture() instanceof GlTexture glTexture) {
                    dynamicTextureId = glTexture.getGlId();
                }
            }

            if (dynamicTextureId == 0) {
                return;
            }

            if (dynamicTexture.getImage() == null || dynamicTexture.getGlTexture() == null) {
                return;
            }

            RenderSystem.getDevice().createCommandEncoder().writeToTexture(
                    dynamicTexture.getGlTexture(),
                    frames[i],
                    0,
                    0,
                    DST_X,
                    DST_Y,
                    DST_W,
                    DST_H,
                    0,
                    0);
            uploadedFrame = i;
        } catch (Throwable t) {

        }
    }

    private static int sampleBilinear(NativeImage img, float fx, float fy,
                                      int frameOffsetY, int frameW, int frameH) {
        int x0 = (int) Math.floor(fx);
        int y0 = (int) Math.floor(fy);
        float wx = fx - x0;
        float wy = fy - y0;

        int x0c = clamp(x0, 0, frameW - 1);
        int x1c = clamp(x0 + 1, 0, frameW - 1);
        int y0c = clamp(y0, 0, frameH - 1);
        int y1c = clamp(y0 + 1, 0, frameH - 1);

        int c00 = img.getColorArgb(x0c, frameOffsetY + y0c);
        int c10 = img.getColorArgb(x1c, frameOffsetY + y0c);
        int c01 = img.getColorArgb(x0c, frameOffsetY + y1c);
        int c11 = img.getColorArgb(x1c, frameOffsetY + y1c);

        return lerpArgb(lerpArgb(c00, c10, wx), lerpArgb(c01, c11, wx), wy);
    }

    private static int lerpArgb(int a, int b, float t) {
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        int oa = Math.round(aa + (ba - aa) * t);
        int or = Math.round(ar + (br - ar) * t);
        int og = Math.round(ag + (bg - ag) * t);
        int ob = Math.round(ab + (bb - ab) * t);
        return (oa << 24) | (or << 16) | (og << 8) | ob;
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static void reset() {
        loadGeneration++;

        NativeImage[] frames = cpuFrames;
        if (frames != null) {
            for (NativeImage img : frames) {
                if (img != null) {
                    try {
                        img.close();
                    } catch (Throwable ignored) {}
                }
            }
        }
        cpuFrames = null;
        if (dynamicTexture != null) {
            try {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(ANIMATED_CAPE_ID);
            } catch (Throwable ignored) {
                try { dynamicTexture.close(); } catch (Throwable ignoredClose) {}
            }
        }
        dynamicTexture = null;
        dynamicTextureId = 0;
        uploadedFrame = -1;
        dynamicContextGeneration = Long.MIN_VALUE;
        framesReady = false;
        loadingStarted = false;
        failed = false;
        currentFrame  = 0;
        lastFrameTime = 0;
    }
}

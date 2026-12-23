package realclient.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import realclient.mixin.AbstractTextureAccessor;
import realclient.mixin.NativeImageAccessor;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Environment(EnvType.CLIENT)
public final class VideoBackground {

    private static final int DECODER_THREADS = 3;

    private static final int BUFFER_AHEAD = 6;
    private static final double DEFAULT_FPS = 30.0;

    private static final Map<String, VideoBackground> CACHE = new ConcurrentHashMap<>();

    private final String dir;
    private final String key;
    private final Identifier texId;

    private volatile boolean started = false;
    private volatile boolean ready = false;
    private volatile boolean failed = false;

    private volatile int count;
    private volatile int w, h;
    private long frameDurationNanos;
    private String[] framePaths;

    private final Map<Integer, NativeImage> buffer = new ConcurrentHashMap<>();
    private final Set<Integer> failedFrames = ConcurrentHashMap.newKeySet();
    private final AtomicInteger decodeCursor = new AtomicInteger(0);
    private volatile int playHead = 0;

    private boolean shownAny = false;
    private long startNanos = -1L;
    private long nextDueNanos = 0L;
    private long lastProgressNanos = 0L;
    private volatile long lastFrameRequestNanos = System.nanoTime();
    private final Object activityMonitor = new Object();
    private NativeImageBackedTexture dynamicTexture;
    private int textureWidth;
    private int textureHeight;

    private static GpuSampler linearSampler;

    private VideoBackground(String dir) {
        this.dir = dir.endsWith("/") ? dir.substring(0, dir.length() - 1) : dir;
        this.key = this.dir.replaceAll("[^a-zA-Z0-9_]", "_").toLowerCase(Locale.ROOT);
        this.texId = Identifier.of("realclient", "menu_video/" + key + ".png");
    }

    public static VideoBackground of(String framesDir) {
        VideoBackground v = CACHE.get(framesDir);
        if (v == null) {
            v = new VideoBackground(framesDir);
            VideoBackground prev = CACHE.putIfAbsent(framesDir, v);
            if (prev != null) return prev;
        }
        return v;
    }

    public int getWidth()  { return w; }
    public int getHeight() { return h; }

    public Identifier currentFrameId() {
        lastFrameRequestNanos = System.nanoTime();
        synchronized (activityMonitor) {
            activityMonitor.notifyAll();
        }
        if (failed) return null;
        if (!started) start();
        if (!ready) return null;

        long now = System.nanoTime();
        if (startNanos < 0L) { startNanos = now; nextDueNanos = now; lastProgressNanos = now; }

        if (!shownAny || now >= nextDueNanos) {

            while (failedFrames.remove(playHead)) { buffer.remove(playHead); playHead++; }

            NativeImage img = buffer.remove(playHead);
            if (img != null) {
                uploadFrame(playHead, img);
                playHead++;
                lastProgressNanos = now;
                nextDueNanos += frameDurationNanos;
                if (now - nextDueNanos > frameDurationNanos * 4L) nextDueNanos = now + frameDurationNanos;
            } else if (now - lastProgressNanos > 1_000_000_000L) {

                playHead++;
                lastProgressNanos = now;
                nextDueNanos = now + frameDurationNanos;
            }
        }
        return shownAny ? texId : null;
    }

    private void uploadFrame(int absIdx, NativeImage img) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.getTextureManager() == null) { img.close(); return; }
            if (linearSampler == null) {
                linearSampler = RenderSystem.getSamplerCache().get(
                        AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, false);
            }
            if (dynamicTexture == null || textureWidth != img.getWidth() || textureHeight != img.getHeight()) {
                final int fi = absIdx;
                NativeImageBackedTexture texture =
                        new NativeImageBackedTexture(() -> "realclient_menu_video_" + key + "_" + fi, img);
                try {
                    ((AbstractTextureAccessor) (Object) texture).realclient$setSampler(linearSampler);
                } catch (Throwable ignored) {}
                mc.getTextureManager().registerTexture(texId, texture);
                dynamicTexture = texture;
                textureWidth = img.getWidth();
                textureHeight = img.getHeight();
                try { texture.getGlTextureView(); } catch (Throwable ignored) {}
            } else {

                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                int textureId = ((GlTexture) dynamicTexture.getGlTexture()).getGlId();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
                try {
                    dynamicTexture.setImage(img);
                    dynamicTexture.upload();
                } finally {
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
                    GlStateManager._bindTexture(previousTexture);

                    GL13.glActiveTexture(GL13.GL_TEXTURE0);
                    GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                }
            }
            shownAny = true;
        } catch (Throwable t) {
            try { img.close(); } catch (Throwable ignored) {}
        }
    }

    private synchronized void start() {
        if (started) return;

        try (InputStream is = res(dir + "/meta.txt")) {
            if (is == null) { failed = true; return; }
            String[] p = new String(is.readAllBytes()).trim().split("\\s+");
            int cnt = Integer.parseInt(p[0]);
            double fps = p.length > 1 ? Double.parseDouble(p[1]) : DEFAULT_FPS;
            if (cnt <= 0) { failed = true; return; }
            if (fps <= 0) fps = DEFAULT_FPS;
            this.count = cnt;
            this.framePaths = new String[cnt];
            for (int i = 0; i < cnt; i++) this.framePaths[i] = buildFramePath(i);
            this.frameDurationNanos = Math.max(1L, (long) (1_000_000_000.0 / fps));
            if (p.length > 3) { this.w = Integer.parseInt(p[2]); this.h = Integer.parseInt(p[3]); }
        } catch (Throwable e) {
            System.err.println("[RealClient] VideoBackground meta load failed: " + e);
            failed = true;
            return;
        }
        started = true;
        ready = true;
        for (int i = 0; i < DECODER_THREADS; i++) {
            Thread t = new Thread(this::decodeLoop, "RealClient-VideoBg-" + key + "-" + i);
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        }
    }

    private void decodeLoop() {
        try {
            while (started) {
                int abs = decodeCursor.getAndIncrement();

                synchronized (activityMonitor) {
                    while (started && (abs - playHead >= BUFFER_AHEAD
                            || System.nanoTime() - lastFrameRequestNanos > 1_000_000_000L)) {
                        activityMonitor.wait();
                    }
                }
                if (!started) return;
                NativeImage img = decodeFrame(abs % count);
                if (img != null) {
                    if (w == 0) { w = img.getWidth(); h = img.getHeight(); }
                    buffer.put(abs, img);
                } else {
                    failedFrames.add(abs);
                }
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable e) {
            System.err.println("[RealClient] VideoBackground decode thread error: " + e);
        }
    }

    private NativeImage decodeFrame(int fileIdx) {
        String path = framePaths[fileIdx];
        byte[] bytes;
        try (InputStream is = res(path)) {
            if (is == null) return null;
            bytes = is.readAllBytes();
        } catch (Throwable t) {
            return null;
        }

        NativeImage stbImage = decodeFrameStb(bytes);
        if (stbImage != null) return stbImage;

        try {
            BufferedImage bi = ImageIO.read(new ByteArrayInputStream(bytes));
            if (bi == null) return null;
            int iw = bi.getWidth(), ih = bi.getHeight();
            int[] argb = bi.getRGB(0, 0, iw, ih, null, 0, iw);
            NativeImage img = new NativeImage(iw, ih, false);
            for (int y = 0; y < ih; y++) {
                int rowo = y * iw;
                for (int x = 0; x < iw; x++) {
                    img.setColorArgb(x, y, 0xFF000000 | (argb[rowo + x] & 0x00FFFFFF));
                }
            }
            return img;
        } catch (Throwable t) {
            return null;
        }
    }

    private static NativeImage decodeFrameStb(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return null;
        ByteBuffer encoded = MemoryUtil.memAlloc(bytes.length);
        ByteBuffer decoded = null;
        try {
            encoded.put(bytes).flip();
            int width;
            int height;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                IntBuffer channels = stack.mallocInt(1);
                decoded = STBImage.stbi_load_from_memory(encoded, w, h, channels, 4);
                if (decoded == null) return null;
                width = w.get(0);
                height = h.get(0);
            }
            if (width <= 0 || height <= 0) return null;
            NativeImage image = new NativeImage(width, height, false);
            long byteCount = Math.multiplyExact(Math.multiplyExact((long) width, height), 4L);
            MemoryUtil.memCopy(
                    MemoryUtil.memAddress(decoded),
                    ((NativeImageAccessor) (Object) image).getPointer(),
                    byteCount
            );
            return image;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (decoded != null) STBImage.stbi_image_free(decoded);
            MemoryUtil.memFree(encoded);
        }
    }

    private String buildFramePath(int fileIdx) {
        String value = Integer.toString(fileIdx);
        int padding = Math.max(0, 4 - value.length());
        StringBuilder path = new StringBuilder(dir.length() + value.length() + padding + 7);
        path.append(dir).append('/').append('f');
        for (int i = 0; i < padding; i++) path.append('0');
        return path.append(value).append(".jpg").toString();
    }

    private static InputStream res(String path) {
        InputStream is = VideoBackground.class.getClassLoader().getResourceAsStream(path);
        if (is == null) is = Thread.currentThread().getContextClassLoader().getResourceAsStream(path);
        return is;
    }
}

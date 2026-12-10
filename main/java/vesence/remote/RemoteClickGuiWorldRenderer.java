package vesence.remote;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import vesence.Vesence;
import vesence.module.Theme;
import vesence.module.api.Category;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.HueSetting;
import vesence.module.api.setting.impl.ListSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.RangeSliderSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.api.setting.impl.ThemeSetting;
import vesence.module.impl.misc.ClickGui;
import vesence.remote.ClickGuiPresenceService.GuiSnapshot;
import vesence.remote.ClickGuiPresenceService.AppearanceRow;
import vesence.remote.ClickGuiPresenceService.ModuleRow;
import vesence.remote.ClickGuiPresenceService.SettingRow;
import vesence.renderengine.providers.GlState;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.compact.CompactViewSwitcher;
import vesence.ui.clickgui.compact.CompactGuiRender;
import vesence.ui.clickgui.compact.CompactGuiScreen;
import vesence.utils.render.BorderRadius;
import vesence.utils.render.ColorUtil;

import java.awt.Color;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public final class RemoteClickGuiWorldRenderer {
    private static final RemoteClickGuiWorldRenderer INSTANCE = new RemoteClickGuiWorldRenderer();
    private static final long PANEL_STALE_MS = 25_000L;

    private static final long ANIMATED_REFRESH_MS = 125L;

    private static final float CROP_PADDING = 4.0F;

    private static final float MAX_TARGET_SCALE = 1.50F;
    private static final int MAX_TARGET_WIDTH = 1920;
    private static final int MAX_TARGET_HEIGHT = 1440;

    private final Map<UUID, Target> targets = new HashMap<>();
    private int framebuffer;
    private long lastFailureLogAt;

    private RemoteClickGuiWorldRenderer() {
    }

    public static RemoteClickGuiWorldRenderer getInstance() {
        return INSTANCE;
    }

    public void renderPending(MinecraftClient client, Renderer2D renderer) {
        if (client == null || renderer == null || client.getWindow() == null
                || client.world == null || client.player == null
                || client.player.age < 40
                || Vesence.get == null || Vesence.get.manager == null) return;
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        int scaledWidth = client.getWindow().getScaledWidth();
        int scaledHeight = client.getWindow().getScaledHeight();
        if (width <= 0 || height <= 0 || scaledWidth <= 0 || scaledHeight <= 0) return;

        long now = System.currentTimeMillis();
        List<GuiSnapshot> snapshots = ClickGuiPresenceService.getInstance().worldSnapshots();
        Set<UUID> alive = new HashSet<>();
        for (GuiSnapshot snapshot : snapshots) {

            boolean playerPresent = client.world != null
                    && client.world.getPlayers().stream().anyMatch(player ->
                            player.getUuid().equals(snapshot.playerUuid())
                                    || player.getGameProfile().name()
                                    .equalsIgnoreCase(snapshot.playerName()));
            if (!playerPresent) continue;
            alive.add(snapshot.playerUuid());
            Target target = targets.get(snapshot.playerUuid());
            if (target != null && !target.matchesFramebuffer(width, height)) {
                destroyTarget(client, target);
                targets.remove(snapshot.playerUuid());
                target = null;
            }
            if (target == null) {
                target = createTarget(client, snapshot.playerUuid(), width, height);
                if (target == null) continue;
                targets.put(snapshot.playerUuid(), target);
            }
            target.lastSeenAt = now;
            if (snapshot.pointerPulse() != target.pointerPulse) {
                target.pointerPulse = snapshot.pointerPulse();
                target.tapStartedAt = now;
            }
            target.pointerX = snapshot.pointerX();
            target.pointerY = snapshot.pointerY();
            target.pointerDown = snapshot.pointerDown();
            VisualKey visualKey = VisualKey.from(snapshot);

            if (target.panel != null && visualKey.equals(target.visualKey)
                    && now - target.renderedAt < ANIMATED_REFRESH_MS) continue;
            reconstruct(client, renderer, snapshot, target, visualKey,
                    scaledWidth, scaledHeight, now);
        }

        List<UUID> expired = targets.entrySet().stream()
                .filter(entry -> !alive.contains(entry.getKey())
                        && now - entry.getValue().lastSeenAt > PANEL_STALE_MS)
                .map(Map.Entry::getKey).toList();
        for (UUID uuid : expired) {
            destroyTarget(client, targets.remove(uuid));
        }
    }

    public WorldPanel panelFor(PlayerEntity player) {
        if (player == null) return null;
        Target target = targets.get(player.getUuid());
        if (target == null) {
            String name = player.getGameProfile().name();
            GuiSnapshot matched = ClickGuiPresenceService.getInstance().remoteSnapshots().stream()
                    .filter(value -> value.playerName().equalsIgnoreCase(name))
                    .findFirst().orElse(null);
            if (matched != null) target = targets.get(matched.playerUuid());
        }
        if (target == null || System.currentTimeMillis() - target.lastSeenAt > PANEL_STALE_MS) return null;
        return target.panel;
    }

    public TapState tapStateFor(PlayerEntity player) {
        if (player == null) return TapState.NONE;
        Target target = targets.get(player.getUuid());
        if (target == null) return TapState.NONE;
        long now = System.currentTimeMillis();
        float elapsed = Math.max(0.0F, Math.min(1.0F,
                (now - target.tapStartedAt) / 650.0F));
        float press = target.pointerPulse == 0L ? 0.0F
                : (float) Math.sin(elapsed * Math.PI);
        if (target.pointerDown) press = 1.0F;
        return new TapState(target.pointerX, target.pointerY, press);
    }

    public void reset() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            for (Target target : targets.values()) destroyTarget(client, target);
        }
        targets.clear();
        if (framebuffer != 0) {
            GL30.glDeleteFramebuffers(framebuffer);
            framebuffer = 0;
        }
    }

    private Target createTarget(MinecraftClient client, UUID uuid, int width, int height) {
        float targetScale = Math.min(MAX_TARGET_SCALE, Math.min(
                MAX_TARGET_WIDTH / (float) width,
                MAX_TARGET_HEIGHT / (float) height));
        int targetWidth = Math.max(1, Math.round(width * targetScale));
        int targetHeight = Math.max(1, Math.round(height * targetScale));
        TextureSlot[] slots = new TextureSlot[2];
        try {
            String compactUuid = uuid.toString().replace("-", "");
            for (int i = 0; i < slots.length; i++) {
                NativeImage image = new NativeImage(targetWidth, targetHeight, false);
                Identifier id = Identifier.of("vesence",
                        "remote/clickgui_world/" + compactUuid + "/" + i);
                NativeImageBackedTexture texture = null;
                try {
                    final int slotIndex = i;
                    texture = new NativeImageBackedTexture(
                            () -> "vesence_reconstructed_clickgui_" + uuid + "_" + slotIndex,
                            image);
                    client.getTextureManager().registerTexture(id, texture);
                    texture.upload();
                    if (!(texture.getGlTexture() instanceof GlTexture glTexture)) {
                        throw new IllegalStateException("ClickGUI texture is not OpenGL-backed");
                    }
                    int glId = glTexture.getGlId();
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D,
                            GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D,
                            GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                    slots[i] = new TextureSlot(id, texture, glId);
                } catch (Throwable failure) {
                    if (texture != null) {
                        try { client.getTextureManager().destroyTexture(id); }
                        catch (Throwable ignored) { }
                    } else {
                        try { image.close(); } catch (Throwable ignored) { }
                    }
                    throw failure;
                }
            }
            return new Target(slots, targetWidth, targetHeight, width, height);
        } catch (Throwable failure) {
            for (TextureSlot slot : slots) {
                if (slot == null) continue;
                try { client.getTextureManager().destroyTexture(slot.textureId); }
                catch (Throwable ignored) { }
            }
            logFailure("create", failure);
            return null;
        }
    }

    private void reconstruct(MinecraftClient client, Renderer2D renderer, GuiSnapshot snapshot,
                             Target target, VisualKey visualKey,
                             int scaledWidth, int scaledHeight, long now) {
        UiBackup backup = UiBackup.capture();
        GlState.Snapshot gl = null;
        boolean begun = false;
        boolean blurLayer = false;
        try {
            String presentationKey = snapshot.view() + "|" + snapshot.category()
                    + "|" + snapshot.selectedModule() + "|" + snapshot.searchText();
            boolean presentationChanged = !presentationKey.equals(target.presentationKey);
            applyRemote(snapshot, !target.initialized, presentationChanged);
            TextureSlot renderSlot = target.backSlot();
            if (framebuffer == 0) framebuffer = GL30.glGenFramebuffers();
            gl = GlState.push();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, renderSlot.glId, 0);
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER)
                    != GL30.GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("ClickGUI framebuffer is incomplete");
            }
            GL11.glViewport(0, 0, target.width, target.height);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColorMask(true, true, true, true);

            GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

            renderer.begin(target.width, target.height);
            begun = true;
            float pixelScale = target.width / (float) scaledWidth;
            renderer.pushScale(pixelScale);
            try {
                prepareGuiLayout(client, scaledWidth, scaledHeight);
                drawOpaqueGuiBacking(renderer);

                renderer.beginBlurLayer();
                blurLayer = true;
                CompactGuiScreen.remoteRender = true;
                try {
                    CompactGuiRender.render(renderer, -100_000, -100_000, 1.0F);
                } finally {
                    CompactGuiScreen.remoteRender = false;
                }
                renderer.endBlurLayer();
                blurLayer = false;
            } finally {
                if (blurLayer) {
                    try { renderer.endBlurLayer(); } catch (Throwable ignored) { }
                    blurLayer = false;
                }
                renderer.popTransform();
            }
            renderer.end();
            begun = false;

            float guiScale = (float) Math.max(0.0001, CompactGuiScreen.guiScale);
            float centerX = CompactGuiScreen.x + CompactGuiScreen.GUI_W * 0.5F;
            float centerY = CompactGuiScreen.y + CompactGuiScreen.GUI_H * 0.5F;
            float[] switcher = CompactViewSwitcher.switcherBounds();
            float logicalLeft = Math.min(CompactGuiScreen.x, switcher[0]) - CROP_PADDING;
            float logicalRight = Math.max(CompactGuiScreen.x + CompactGuiScreen.GUI_W,
                    switcher[0] + switcher[2]) + CROP_PADDING;
            float logicalTop = Math.min(CompactGuiScreen.y, switcher[1]) - CROP_PADDING;
            float logicalBottom = Math.max(CompactGuiScreen.y + CompactGuiScreen.GUI_H,
                    switcher[1] + switcher[3]) + CROP_PADDING;
            float left = centerX + (logicalLeft - centerX) * guiScale;
            float right = centerX + (logicalRight - centerX) * guiScale;
            float top = centerY + (logicalTop - centerY) * guiScale;
            float bottom = centerY + (logicalBottom - centerY) * guiScale;
            float pixelScaleY = target.height / (float) scaledHeight;
            left = clamp(left * pixelScale, 0.0F, target.width);
            right = clamp(right * pixelScale, 0.0F, target.width);
            top = clamp(top * pixelScaleY, 0.0F, target.height);
            bottom = clamp(bottom * pixelScaleY, 0.0F, target.height);
            float cropWidth = Math.max(1.0F, right - left);
            float cropHeight = Math.max(1.0F, bottom - top);

            target.presentationKey = presentationKey;
            target.initialized = true;

            publishStagedFrame(target, renderSlot);
            target.panel = new WorldPanel(target.frontSlot().textureId,
                    cropWidth / cropHeight,
                    left / target.width, 1.0F - top / target.height,
                    right / target.width, 1.0F - bottom / target.height,
                    now, snapshot.revision());
            target.visualKey = visualKey;
            target.renderedAt = now;
        } catch (Throwable failure) {
            if (begun) {
                try { renderer.end(); } catch (Throwable ignored) { }
            }
            logFailure("render", failure);
        } finally {
            if (gl != null) GlState.pop(gl);
            backup.restore();
        }
    }

    private static void applyRemote(GuiSnapshot snapshot, boolean initializePresentation,
                                    boolean presentationChanged) {
        Category category;
        try {
            category = Category.valueOf(snapshot.category().toUpperCase(Locale.ROOT));
        } catch (RuntimeException ignored) {
            category = Category.COMBAT;
        }
        Module selected = moduleByName(snapshot.selectedModule());
        Map<String, ModuleRow> moduleRows = new HashMap<>();
        for (ModuleRow row : snapshot.modules()) moduleRows.put(key(row.name()), row);
        for (Module module : Vesence.get.manager.getModules()) {
            ModuleRow row = moduleRows.get(key(module.name));
            if (row != null) module.enable = row.enabled();
        }
        Map<String, AppearanceRow> appearanceRows = new HashMap<>();
        for (AppearanceRow row : snapshot.appearance()) {
            appearanceRows.put(key(row.module()) + "\u0000" + key(row.name()), row);
        }
        for (Module module : Vesence.get.manager.getModules()) {
            for (Setting<?> setting : module.getSettings()) {
                AppearanceRow row = appearanceRows.get(
                        key(module.name) + "\u0000" + key(setting.name));
                if (row != null) applySetting(setting, row.value());
            }
        }
        if (selected != null) {
            Map<String, SettingRow> settingRows = new HashMap<>();
            for (SettingRow row : snapshot.settings()) settingRows.put(key(row.name()), row);
            for (Setting<?> setting : selected.getSettingsForGUI()) {
                SettingRow row = settingRows.get(key(setting.name));
                if (row != null) {
                    applySetting(setting, row.value());
                    applyExpanded(setting, row.expanded());
                }
            }
        }

        Map<Category, Float> categoryScrolls = new EnumMap<>(Category.class);
        for (Category value : Category.values()) categoryScrolls.put(value, 0.0F);
        categoryScrolls.put(category, snapshot.moduleScroll());
        CompactGuiScreen.restorePersistentState(category, snapshot.view(), selected,
                categoryScrolls, snapshot.moduleScroll(), snapshot.moduleScroll(),
                snapshot.settingsScroll());
        CompactGuiScreen.searchText = snapshot.searchText();
        CompactGuiScreen.searchActive = !snapshot.searchText().isBlank();
        CompactGuiScreen.searchSelectAll = false;
        ClickGui.guiScale.setValue(snapshot.guiScale());
        CompactGuiScreen.synchronizeRemotePresentation(
                initializePresentation, presentationChanged);

        CompactGuiScreen.stabilizeRemotePresentation();

        CompactGuiScreen.openAnim.set(1.0);
        CompactGuiScreen.openAnimY.set(1.0);
        CompactGuiScreen.snapGuiScale(snapshot.guiScale());
    }

    private static void prepareGuiLayout(MinecraftClient client, int scaledWidth, int scaledHeight) {
        CompactGuiScreen.updateGuiWidth();
        double requestedScale = ClickGui.guiScale.get();
        double fittedScale = CompactGuiScreen.fitScaleToViewport(
                requestedScale, scaledWidth, scaledHeight);
        CompactGuiScreen.setGuiScaleTarget(fittedScale);
        CompactGuiScreen.x = scaledWidth / 2.0F - CompactGuiScreen.GUI_W / 2.0F;
        CompactGuiScreen.y = CompactGuiScreen.getViewportSafeY(
                scaledHeight, CompactGuiScreen.guiScale);
    }

    private static void drawOpaqueGuiBacking(Renderer2D renderer) {
        float scale = (float) Math.max(0.0001, CompactGuiScreen.guiScale);
        float cx = CompactGuiScreen.x + CompactGuiScreen.GUI_W * 0.5F;
        float cy = CompactGuiScreen.y + CompactGuiScreen.GUI_H * 0.5F;
        renderer.pushScale(scale, cx, cy);
        try {
            float corner = CompactGuiScreen.getAnimatedCorner(ClickGui.getGuiCorner());
            drawOpaqueSurface(renderer,
                    CompactGuiScreen.x, CompactGuiScreen.y,
                    CompactGuiScreen.GUI_W, CompactGuiScreen.GUI_H, corner);

            float[] switcher = CompactViewSwitcher.switcherBounds();
            float switcherCorner = Math.min(ClickGui.getGuiCorner(), switcher[3] * 0.5F);
            drawOpaqueSurface(renderer,
                    switcher[0], switcher[1], switcher[2], switcher[3], switcherCorner);
        } finally {
            renderer.popTransform();
        }
    }

    private void publishStagedFrame(Target target, TextureSlot staging) {
        TextureSlot front = target.frontSlot();
        if (front == staging) throw new IllegalStateException("ClickGUI staging/front texture collision");
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
        GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, front.glId);
        while (GL11.glGetError() != GL11.GL_NO_ERROR) {

        }
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0,
                0, 0, 0, 0, target.width, target.height);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        int error = GL11.glGetError();
        if (error != GL11.GL_NO_ERROR) {
            throw new IllegalStateException("ClickGUI frame publish failed: GL error " + error);
        }
    }

    private static void drawOpaqueSurface(Renderer2D renderer, float x, float y,
                                          float width, float height, float corner) {
        int[] palette = Renderer2D.ColorUtil.getClientPalette(255);
        int neutral = ColorUtil.getColor(18, 23, 30, 255);
        int first = opaqueGlassColor(neutral,
                palette.length == 0 ? neutral : palette[0]);
        int second = opaqueGlassColor(neutral,
                palette.length < 2 ? first : palette[1]);
        int third = opaqueGlassColor(neutral,
                palette.length < 3 ? second : palette[2]);
        int fourth = ColorUtil.overCol(first, neutral, 0.35F);
        float safeCorner = Math.max(0.0F,
                Math.min(corner, Math.min(width, height) * 0.5F));

        if (ClickGui.isGuiSquircle()) {
            renderer.drawSquircleGradient(x, y, width, height,
                    ClickGui.getGuiSquirt(), BorderRadius.all(safeCorner),
                    first, second, third, fourth);
        } else {
            renderer.gradient(x, y, width, height, safeCorner,
                    first, second, third, fourth);
        }
    }

    private static int opaqueGlassColor(int neutral, int accent) {
        int darkAccent = ColorUtil.replAlpha(ColorUtil.multDark(accent, 0.22F), 255);
        return ColorUtil.replAlpha(ColorUtil.overCol(neutral, darkAccent, 0.46F), 255);
    }

    private static void applySetting(Setting<?> setting, String value) {
        try {
            if (setting instanceof BooleanSetting item) {
                item.set("ON".equalsIgnoreCase(value));
            } else if (setting instanceof ModeSetting item) {
                for (int i = 0; i < item.modes.size(); i++) {
                    if (item.modes.get(i).equalsIgnoreCase(value)) {
                        item.index = i;
                        item.currentMode = item.modes.get(i);
                        break;
                    }
                }
            } else if (setting instanceof SliderSetting item) {
                item.setValue(Double.parseDouble(value));
            } else if (setting instanceof RangeSliderSetting item) {
                String[] pieces = value.split("\\s+-\\s+", 2);
                if (pieces.length == 2) {
                    item.setFrom(Double.parseDouble(pieces[0]));
                    item.setTo(Double.parseDouble(pieces[1]));
                }
            } else if (setting instanceof ListSetting item) {
                item.selected.clear();
                for (String piece : splitValues(value)) {
                    item.list.stream().filter(option -> option.equalsIgnoreCase(piece))
                            .findFirst().ifPresent(item.selected::add);
                }
            } else if (setting instanceof MultiBooleanSetting item) {
                Set<String> enabled = new HashSet<>();
                for (String piece : splitValues(value)) enabled.add(key(piece));
                for (BooleanSetting child : item.settings) child.set(enabled.contains(key(child.name)));
            } else if (setting instanceof HueSetting item && value.startsWith("#")) {
                item.setColor(new Color(Integer.parseInt(value.substring(1), 16)));
            } else if (setting instanceof ThemeSetting item) {
                for (Theme theme : item.themes) {
                    if (theme.name().equalsIgnoreCase(value)) {

                        item.restoreRenderState(theme, theme, 1.0F);
                        break;
                    }
                }
            }
        } catch (RuntimeException ignored) {

        }
    }

    private static void applyExpanded(Setting<?> setting, boolean expanded) {
        if (setting instanceof ModeSetting item) item.opened = expanded;
        else if (setting instanceof MultiBooleanSetting item) item.opened = expanded;
        else if (setting instanceof HueSetting item) item.opened = expanded;
        else if (setting instanceof ListSetting item) item.opened = expanded;
    }

    private static List<String> splitValues(String value) {
        if (value == null || value.isBlank() || "OFF".equalsIgnoreCase(value)) return List.of();
        List<String> result = new ArrayList<>();
        for (String piece : value.split(",")) {
            String cleaned = piece.trim();
            if (!cleaned.isEmpty()) result.add(cleaned);
        }
        return result;
    }

    private static Module moduleByName(String name) {
        if (name == null || name.isBlank() || Vesence.get == null || Vesence.get.manager == null) return null;
        return Vesence.get.manager.getByName(name);
    }

    private void destroyTarget(MinecraftClient client, Target target) {
        if (target == null) return;
        for (TextureSlot slot : target.slots) {
            try { client.getTextureManager().destroyTexture(slot.textureId); }
            catch (Throwable ignored) { }
        }
    }

    private void logFailure(String stage, Throwable failure) {
        long now = System.currentTimeMillis();
        if (now - lastFailureLogAt < 2_000L) return;
        lastFailureLogAt = now;
        System.err.println("[RemoteClickGui] " + stage + " failed: "
                + failure.getClass().getSimpleName() + ": " + failure.getMessage());
    }

    private static String key(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private record VisualKey(String view, String category, String selectedModule,
                             String searchText,
                             List<ModuleRow> modules, List<SettingRow> settings,
                             List<AppearanceRow> appearance, float guiScale,
                             float moduleScroll, float settingsScroll) {
        private static VisualKey from(GuiSnapshot snapshot) {
            return new VisualKey(snapshot.view(), snapshot.category(),
                    snapshot.selectedModule(), snapshot.searchText(),
                    snapshot.modules(), snapshot.settings(), snapshot.appearance(),
                    snapshot.guiScale(), snapshot.moduleScroll(), snapshot.settingsScroll());
        }
    }

    private static final class Target {
        private final TextureSlot[] slots;
        private final int width;
        private final int height;
        private final int sourceWidth;
        private final int sourceHeight;
        private long lastSeenAt;
        private long renderedAt;
        private VisualKey visualKey;
        private WorldPanel panel;
        private String presentationKey = "";
        private boolean initialized;
        private long pointerPulse;
        private long tapStartedAt;
        private float pointerX = 0.5F;
        private float pointerY = 0.5F;
        private boolean pointerDown;

        private Target(TextureSlot[] slots, int width, int height,
                       int sourceWidth, int sourceHeight) {
            this.slots = slots;
            this.width = width;
            this.height = height;
            this.sourceWidth = sourceWidth;
            this.sourceHeight = sourceHeight;
        }

        private boolean matchesFramebuffer(int width, int height) {
            return sourceWidth == width && sourceHeight == height;
        }

        private TextureSlot backSlot() {
            return slots[1];
        }

        private TextureSlot frontSlot() {
            return slots[0];
        }
    }

    private record TextureSlot(Identifier textureId,
                               @SuppressWarnings("unused") NativeImageBackedTexture texture,
                               int glId) {
    }

    private record UiBackup(Category category, String view, Module selected,
                            Map<Category, Float> categoryScrolls, float themeScroll,
                            float clientScroll, float settingsScroll, double guiScale,
                            boolean blur, Map<Module, Boolean> modules,
                            List<Runnable> settings) {
        private static UiBackup capture() {
            CompactGuiScreen.captureCurrentProgress();
            Map<Category, Float> scrolls = new EnumMap<>(Category.class);
            for (Category category : Category.values()) {
                scrolls.put(category, CompactGuiScreen.getRememberedCategoryScroll(category));
            }
            Map<Module, Boolean> moduleStates = new HashMap<>();
            List<Runnable> settingRestores = new ArrayList<>();
            for (Module module : Vesence.get.manager.getModules()) {
                moduleStates.put(module, module.enable);
                for (Setting<?> setting : module.getSettings()) {
                    Runnable restore = settingRestore(setting);
                    if (restore != null) settingRestores.add(restore);
                }
            }
            return new UiBackup(CompactGuiScreen.getPersistentCategory(),
                    CompactGuiScreen.getPersistentView(), CompactGuiScreen.getPersistentModule(),
                    scrolls, CompactGuiScreen.getRememberedThemeScroll(),
                    CompactGuiScreen.getRememberedClientScroll(),
                    CompactGuiScreen.getPersistentSettingsScroll(), ClickGui.guiScale.get(),
                    ClickGui.blurGui.get(), moduleStates, settingRestores);
        }

        private void restore() {
            for (Map.Entry<Module, Boolean> entry : modules.entrySet()) {
                entry.getKey().enable = entry.getValue();
            }
            for (int i = settings.size() - 1; i >= 0; i--) settings.get(i).run();
            ClickGui.guiScale.setValue(guiScale);
            ClickGui.blurGui.set(blur);
            CompactGuiScreen.restorePersistentState(category, view, selected, categoryScrolls,
                    themeScroll, clientScroll, settingsScroll);
        }

        private static Runnable settingRestore(Setting<?> setting) {
            if (setting instanceof BooleanSetting item) {
                boolean old = item.get();
                return () -> item.set(old);
            }
            if (setting instanceof ModeSetting item) {
                String old = item.currentMode;
                int oldIndex = item.index;
                boolean opened = item.opened;
                return () -> { item.currentMode = old; item.index = oldIndex; item.opened = opened; };
            }
            if (setting instanceof SliderSetting item) {
                double old = item.get();
                return () -> item.setValue(old);
            }
            if (setting instanceof RangeSliderSetting item) {
                double from = item.getFrom();
                double to = item.getTo();
                return () -> { item.valueFrom = from; item.valueTo = to; };
            }
            if (setting instanceof ListSetting item) {
                List<String> old = List.copyOf(item.selected);
                boolean opened = item.opened;
                return () -> { item.selected.clear(); item.selected.addAll(old); item.opened = opened; };
            }
            if (setting instanceof MultiBooleanSetting item) {
                List<Boolean> old = item.settings.stream().map(BooleanSetting::get).toList();
                boolean opened = item.opened;
                return () -> {
                    for (int i = 0; i < item.settings.size() && i < old.size(); i++) {
                        item.settings.get(i).set(old.get(i));
                    }
                    item.opened = opened;
                };
            }
            if (setting instanceof HueSetting item) {
                float hue = item.current, saturation = item.saturation, brightness = item.brightness,
                        alpha = item.alpha;
                boolean opened = item.opened;
                return () -> { item.current = hue; item.saturation = saturation;
                    item.brightness = brightness; item.alpha = alpha; item.opened = opened; };
            }
            if (setting instanceof ThemeSetting item) {
                Theme old = item.get();
                Theme previous = item.getPrevious();
                float transition = item.getTransition();
                return () -> item.restoreRenderState(old, previous, transition);
            }
            return null;
        }
    }

    public record WorldPanel(Identifier texture, float aspectRatio,
                             float u0, float vTop, float u1, float vBottom,
                             long renderedAt, long revision) {
    }

    public record TapState(float pointerX, float pointerY, float press) {
        private static final TapState NONE = new TapState(0.5F, 0.5F, 0.0F);
    }
}

package realclient.cosmetics.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.cosmetics.CosmeticItem;
import realclient.cosmetics.Cosmetics;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.visuals.Attributes;
import realclient.module.impl.visuals.Cape;
import realclient.module.impl.visuals.CosmeticsModule;
import realclient.module.impl.visuals.CustomModels;
import realclient.module.impl.visuals.FoletSword;
import realclient.module.impl.visuals.pet.Pet;
import realclient.ui.PanelScreen;

/** The cosmetics menu: slots on the left, their items in the middle, yourself on the right. */
@Environment(EnvType.CLIENT)
public final class CosmeticsScreen extends PanelScreen {
    private static final float CELL_W = 61.0F;
    private static final float CELL_H = 68.0F;
    private static final int COLUMNS = 5;
    // Accent elements use the selected theme color via PanelScreen.accent().

    /** One tile: a catalog item or a skin of one of the older modules. */
    private interface Tile {
        String name();

        boolean worn();

        void toggle();

        default Identifier icon() {
            return null;
        }

        default ItemStack stack() {
            return ItemStack.EMPTY;
        }
    }

    private static String slot = "head";
    private static float turn = 25.0F;

    private final Field search = new Field("Search...", 40, c -> c >= 32 && c != 127, () -> this.gridScroll = 0.0F);
    private float slotScroll;
    private float gridScroll;
    private float slotX;
    private float gridX;
    private float gridY;
    private float gridH;
    private float previewX;
    private float previewY;
    private float previewW;
    private float previewH;
    private boolean binding;
    private String builtSlot;
    private List<Tile> tiles = List.of();
    private boolean scaleDragging;
    private float scaleX;
    private float scaleW;

    public CosmeticsScreen() {
        super("Cosmetics");
    }

    @Override
    protected float panelWidth() {
        return 710.0F;
    }

    @Override
    protected float panelHeight() {
        return 410.0F;
    }

    @Override
    protected void draw(float x, float y, int mx, int my) {
        text("Cosmetics", x + 12, y + 11, 10, WHITE);
        text("Click to wear or remove. Drag the model on the right to rotate.", x + 92, y + 13, 7, GRAY);
        float top = y + 30;
        float height = panelHeight() - 40;
        this.slotX = x + 10;
        drawSlots(x + 10, top, 118, height, mx, my);
        this.gridX = x + 136;
        float gridWidth = CELL_W * COLUMNS + 8;
        field(this.search, this.gridX, top, gridWidth, 17, mx, my);
        this.gridY = top + 22;
        this.gridH = height - 22;
        drawGrid(this.gridX, this.gridY, gridWidth, this.gridH, mx, my);
        this.previewX = this.gridX + gridWidth + 8;
        this.previewY = top;
        this.previewW = x + panelWidth() - 10 - this.previewX;
        // The preview takes the full height now: no buttons underneath it any more.
        // The size slider sits inside the preview at the bottom instead.
        this.previewH = height;
        drawPreview(mx, my);
    }

    /** A dot in the slot list: pack item worn there, or a module skin (pet/cape/character/Folet) active. */
    private static boolean slotOccupied(String key) {
        if (Cosmetics.worn(key) != null) return true;
        return switch (key) {
            case "attributes" -> {
                Attributes attributes = module(Attributes.class);
                yield attributes != null && attributes.enable
                        && (attributes.tail.get() || attributes.ears.get() || attributes.neck.get()
                        || attributes.nimbus.get() || attributes.wings.get() || attributes.chinaHat.get()
                        || attributes.naruto.get() || attributes.hasBackAttributeEnabled());
            }
            case "pet" -> {
                Pet pet = module(Pet.class);
                yield pet != null && pet.enable;
            }
            case "character" -> {
                CustomModels models = module(CustomModels.class);
                yield models != null && models.enable;
            }
            case "cape" -> {
                Cape cape = module(Cape.class);
                yield cape != null && cape.enable;
            }
            case "sword" -> {
                FoletSword swords = module(FoletSword.class);
                yield swords != null && swords.enable
                        && (!swords.swordSkin.is(FoletSword.NO_SKIN)
                        || !swords.tridentSkin.is(FoletSword.NO_SKIN)
                        || !swords.scytheSkin.is(FoletSword.NO_SKIN)
                        || !swords.throwableSkin.is(FoletSword.NO_SKIN));
            }
            case "axe" -> {
                FoletSword swords = module(FoletSword.class);
                yield swords != null && swords.enable && !swords.axeSkin.is(FoletSword.NO_SKIN);
            }
            case "mace" -> {
                FoletSword swords = module(FoletSword.class);
                yield swords != null && swords.enable && !swords.maceSkin.is(FoletSword.NO_SKIN);
            }
            case "spear" -> {
                FoletSword swords = module(FoletSword.class);
                yield swords != null && swords.enable
                        && (!swords.spearSkin.is(FoletSword.NO_SKIN)
                        || !swords.tridentSkin.is(FoletSword.NO_SKIN));
            }
            default -> false;
        };
    }

    private void drawSlots(float x, float y, float w, float h, int mx, int my) {
        rect(x, y, w, h, 6, accent(26));
        float row = 15.0F;
        this.slotScroll = MathHelper.clamp(this.slotScroll, Math.min(0.0F, h - 8 - Cosmetics.SLOTS.size() * row), 0.0F);
        beginClip(x, y + 4, w, h - 8);
        float rowY = y + 4 + this.slotScroll;
        for (var entry : Cosmetics.SLOTS.entrySet()) {
            if (rowY + row > y && rowY < y + h) {
                String key = entry.getKey();
                boolean current = key.equals(slot);
                if (current || hovered(mx, my, x + 4, rowY, w - 8, row - 1)) {
                    rect(x + 4, rowY, w - 8, row - 1, 3, current ? accent(52) : argb(255, 255, 255, 10));
                }
                if (slotOccupied(key)) rect(x + 8, rowY + 5, 3, 3, 1.5F, accent());
                text(entry.getValue(), x + 15, rowY + 3.5F, 7, current ? WHITE : GRAY);
                String count = Integer.toString(Cosmetics.items(key).size());
                text(count, x + w - 8 - textWidth(count, 6), rowY + 4, 6, DIM);
                hit(x + 4, rowY, w - 8, row - 1, () -> {
                    slot = key;
                    this.gridScroll = 0.0F;
                    this.search.set("");
                });
            }
            rowY += row;
        }
        endClip();
    }

    private void drawGrid(float x, float y, float w, float h, int mx, int my) {
        rect(x, y, w, h, 6, accent(26));
        if (!slot.equals(this.builtSlot)) {
            this.builtSlot = slot;
            this.tiles = tiles(slot);
        }
        String query = this.search.value.toString().trim().toLowerCase(Locale.ROOT);
        List<Tile> shown = query.isEmpty() ? this.tiles
                : this.tiles.stream().filter(tile -> tile.name().toLowerCase(Locale.ROOT).contains(query)).toList();
        if (shown.isEmpty()) {
            text("Nothing found", x + 10, y + 10, 7.5F, DIM);
            return;
        }
        int rows = (shown.size() + COLUMNS - 1) / COLUMNS;
        this.gridScroll = MathHelper.clamp(this.gridScroll, Math.min(0.0F, h - 8 - rows * CELL_H), 0.0F);
        beginClip(x, y + 4, w, h - 8);
        int first = Math.max(0, (int) (-this.gridScroll / CELL_H));
        int last = Math.min(rows, first + (int) (h / CELL_H) + 2);
        for (int index = first * COLUMNS; index < Math.min(shown.size(), last * COLUMNS); index++) {
            Tile tile = shown.get(index);
            float cellX = x + 4 + index % COLUMNS * CELL_W;
            float cellY = y + 4 + this.gridScroll + index / COLUMNS * CELL_H;
            boolean worn = tile.worn();
            boolean hover = hovered(mx, my, cellX, cellY, CELL_W - 3, CELL_H - 3);
            rect(cellX, cellY, CELL_W - 3, CELL_H - 3, 5, worn ? accent(44) : hover ? accent(30) : argb(255, 255, 255, 7));
            if (worn) outline(cellX, cellY, CELL_W - 3, CELL_H - 3, 5, accent());
            if (tile.icon() != null) {
                picture(tile.icon(), cellX + 5, cellY + 2, 48, 64);
                // The pack icons are larger than the tile: nearest sampling made them look blocky.
                smoothIcon(tile.icon());
            } else {
                item(tile.stack(), cellX + 21, cellY + 18);
            }
            String label = fit(tile.name(), 5.5F, CELL_W - 8);
            text(label, cellX + (CELL_W - 3 - textWidth(label, 5.5F)) / 2, cellY + CELL_H - 12, 5.5F, worn ? WHITE : GRAY);
            hit(cellX, cellY, CELL_W - 3, CELL_H - 3, tile::toggle);
        }
        endClip();
    }

    private void drawPreview(int mx, int my) {
        float x = this.previewX;
        float y = this.previewY;
        float w = this.previewW;
        rect(x, y, w, this.previewH, 6, accent(26));
        CosmeticItem item = Cosmetics.worn(slot);
        String caption = item != null ? item.name : "nothing worn";
        String shownCaption = fit(caption, 7, w - 10);
        float boxX = x + 2;
        float boxY = y + 4;
        float boxW = w - 4;
        float boxH = this.previewH - 44;
        overlay((context, zoom) -> drawPlayer(context, boxX * zoom, boxY * zoom, boxW * zoom, boxH * zoom));
        text(shownCaption, x + (w - textWidth(shownCaption, 7)) / 2, y + this.previewH - 40, 7, item != null ? WHITE : DIM);
        drawScaleSlider(x, y + this.previewH - 21, w, item, mx, my);
    }

    /** Size of the model worn in the selected slot; changes apply to that model only. */
    private void drawScaleSlider(float x, float y, float w, CosmeticItem item, int mx, int my) {
        boolean enabled = item != null && item.mesh() != null;
        float value = enabled ? Cosmetics.scaleOf(item) : 1.0F;
        float progress = (value - Cosmetics.MIN_SCALE) / (Cosmetics.MAX_SCALE - Cosmetics.MIN_SCALE);
        this.scaleX = x + 6.0F;
        this.scaleW = w - 12.0F;
        rect(x, y, w, 17, 4, argb(255, 255, 255, enabled && hovered(mx, my, x, y, w, 17) ? 16 : 9));
        text("Size", x + 6, y + 5, 7.5F, enabled ? WHITE : DIM);
        String shown = String.format(Locale.ROOT, "%.2fx", value);
        text(shown, x + w - 6 - textWidth(shown, 7.5F), y + 5, 7.5F, enabled ? accent() : DIM);
        float trackY = y + 13;
        rect(this.scaleX, trackY, this.scaleW, 2, 1, argb(255, 255, 255, 20));
        rect(this.scaleX, trackY, this.scaleW * progress, 2, 1, enabled ? accent() : DIM);
        rect(this.scaleX + this.scaleW * progress - 2.5F, trackY - 2, 5, 5, 2.5F, enabled ? WHITE : DIM);
        if (enabled) {
            hit(x, y, w, 17, () -> {
                this.scaleDragging = true;
                setScaleAt(item, mx);
            });
        }
    }

    private void setScaleAt(CosmeticItem item, float mx) {
        if (item == null) return;
        float progress = (mx - this.scaleX) / Math.max(1.0F, this.scaleW);
        progress = Math.max(0.0F, Math.min(1.0F, progress));
        Cosmetics.setScale(item.id, Cosmetics.MIN_SCALE + progress * (Cosmetics.MAX_SCALE - Cosmetics.MIN_SCALE));
    }

    private void drawPlayer(net.minecraft.client.gui.DrawContext context, float x, float y, float w, float h) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || w < 8 || h < 8) return;
        // a weapon tab shows the weapon in the hand even when the player holds something else
        ItemStack sample = Cosmetics.sampleStack(slot);
        PlayerInventory inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        ItemStack held = inventory.getStack(selected);
        boolean swap = !sample.isEmpty() && !slot.equals(Cosmetics.slotOf(held));
        if (swap) inventory.setStack(selected, sample);
        EntityRenderState state;
        try {
            state = mc.getEntityRenderDispatcher().getRenderer(player).getAndUpdateRenderState(player, 1.0F);
        } finally {
            if (swap) inventory.setStack(selected, held);
        }
        state.light = 15728880;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyYaw = 180.0F + turn;
            living.relativeHeadYaw = 0.0F;
            living.pitch = 0.0F;
            living.width = living.width / living.baseScale;
            living.height = living.height / living.baseScale;
            living.baseScale = 1.0F;
        }
        int size = Math.max(8, (int) (h / 3.2F));
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(new Quaternionf().rotateX(-0.12F));
        context.addEntity(state, size, new Vector3f(0.0F, state.height / 2.0F + 0.0625F, 0.0F), rotation,
                new Quaternionf().rotateX(-0.12F).conjugate(), (int) x, (int) y, (int) (x + w), (int) (y + h));
    }

    private void clearSlot() {
        Cosmetics.clear(slot);
        for (Tile tile : tiles(slot)) {
            if (tile.icon() == null && tile.worn()) tile.toggle();
        }
        // Module tiles of other tabs (e.g. Folet's trident skin for the spear tab) are not in this
        // tab's tile list; make sure their settings are cleared too.
        takeOffModuleSkins(slot);
    }

    private static <T extends realclient.module.api.Module> T module(Class<T> type) {
        return RealClient.get == null || RealClient.get.manager == null ? null : RealClient.get.manager.get(type);
    }

    /** Uses linear filtering for a cosmetic icon once its texture exists. */
    private static void smoothIcon(Identifier id) {
        try {
            net.minecraft.client.texture.AbstractTexture texture =
                    MinecraftClient.getInstance().getTextureManager().getTexture(id);
            if (texture == null) return;
            ((realclient.mixin.AbstractTextureAccessor) (Object) texture).realclient$setSampler(
                    com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
                            .getRepeated(com.mojang.blaze3d.textures.FilterMode.LINEAR));
        } catch (Throwable ignored) {
        }
    }

    private static void wear(CosmeticItem item) {
        Cosmetics.toggle(item);
        if (Cosmetics.worn(item.slot) == null) return;
        CosmeticsModule module = module(CosmeticsModule.class);
        if (module != null) module.show();
        takeOffModuleSkins(item.slot);
    }

    /** One thing per place: a pack item replaces whatever an older module shows there. */
    private static void takeOffModuleSkins(String slot) {
        FoletSword swords = module(FoletSword.class);
        if (slot.equals("pet")) {
            Pet pet = module(Pet.class);
            if (pet != null && pet.enable) pet.toggle();
        } else if (slot.equals("character")) {
            CustomModels models = module(CustomModels.class);
            if (models != null && models.enable) models.toggle();
        } else if (slot.equals("cape")) {
            Cape cape = module(Cape.class);
            if (cape != null && cape.enable) cape.toggle();
        } else if (swords != null) {
            if (slot.equals("sword")) select(swords.swordSkin, FoletSword.NO_SKIN);
            if (slot.equals("axe")) select(swords.axeSkin, FoletSword.NO_SKIN);
            if (slot.equals("mace")) select(swords.maceSkin, FoletSword.NO_SKIN);
            if (slot.equals("spear")) {
                // Tridents belong to the pack "spear" slot but to Folet's tridentSkin:
                // leaving it set makes the old Folet skin survive a freshly worn pack spear.
                select(swords.spearSkin, FoletSword.NO_SKIN);
                select(swords.tridentSkin, FoletSword.NO_SKIN);
            }
        }
    }

    private static List<Tile> tiles(String slot) {
        List<Tile> out = new ArrayList<>();
        addModuleTiles(slot, out);
        for (CosmeticItem item : Cosmetics.items(slot)) {
            out.add(new Tile() {
                public String name() {
                    return item.name;
                }

                public boolean worn() {
                    return Cosmetics.worn(item.slot) == item;
                }

                public void toggle() {
                    wear(item);
                }

                @Override
                public Identifier icon() {
                    return item.icon();
                }
            });
        }
        return out;
    }

    /** The skins that older modules draw themselves are chosen here too. */
    private static void addModuleTiles(String slot, List<Tile> out) {
        if (slot.equals("attributes")) {
            Attributes attributes = module(Attributes.class);
            if (attributes == null) return;
            java.util.function.Supplier<Boolean> anyOn = () -> attributes.tail.get() || attributes.ears.get()
                    || attributes.neck.get() || attributes.nimbus.get() || attributes.wings.get()
                    || attributes.chinaHat.get() || attributes.naruto.get()
                    || attributes.hasBackAttributeEnabled();
            realclient.module.api.setting.impl.BooleanSetting[] toggles = {
                    attributes.tail, attributes.ears, attributes.neck, attributes.nimbus,
                    attributes.wings, attributes.chinaHat, attributes.naruto
            };
            for (realclient.module.api.setting.impl.BooleanSetting toggle : toggles) {
                out.add(moduleTile(toggle.name, () -> attributes.enable && toggle.get(), () -> {
                    toggle.set(!toggle.get());
                    if (anyOn.get() && !attributes.enable) attributes.toggle();
                    if (!anyOn.get() && attributes.enable) attributes.toggle();
                    if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
                        realclient.RealClient.get.configManager.autoSave();
                    }
                }));
            }
            for (realclient.module.api.setting.impl.BooleanSetting back : attributes.backAttributes.settings) {
                out.add(moduleTile("Back: " + back.name, () -> attributes.enable && back.get(), () -> {
                    back.set(!back.get());
                    if (anyOn.get() && !attributes.enable) attributes.toggle();
                    if (!anyOn.get() && attributes.enable) attributes.toggle();
                    if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
                        realclient.RealClient.get.configManager.autoSave();
                    }
                }));
            }
        } else if (slot.equals("pet")) {
            Pet pet = module(Pet.class);
            if (pet == null) return;
            for (String type : pet.petType.modes) {
                out.add(moduleTile("Live: " + type, () -> pet.enable && pet.petType.is(type), () -> {
                    boolean worn = pet.enable && pet.petType.is(type);
                    if (!worn) Cosmetics.clear("pet");
                    select(pet.petType, type);
                    if (worn == pet.enable) pet.toggle();
                }));
            }
        } else if (slot.equals("character")) {
            CustomModels models = module(CustomModels.class);
            if (models != null) {
                out.add(moduleTile("Boykisser", () -> models.enable, () -> {
                    if (!models.enable) Cosmetics.clear("character");
                    models.toggle();
                }));
            }
        } else if (slot.equals("cape")) {
            Cape cape = module(Cape.class);
            if (cape == null) return;
            for (String mode : cape.mode.modes) {
                out.add(moduleTile("RealClient " + mode, () -> cape.enable && cape.mode.is(mode), () -> {
                    boolean worn = cape.enable && cape.mode.is(mode);
                    if (!worn) Cosmetics.clear("cape");
                    select(cape.mode, mode);
                    if (worn == cape.enable) cape.toggle();
                }));
            }
        } else if (slot.equals("sword") || slot.equals("axe") || slot.equals("mace") || slot.equals("spear")) {
            FoletSword swords = module(FoletSword.class);
            if (swords == null) return;
            for (String skin : FoletSword.WEAPONS) {
                String type = FoletSword.getTypeForSkin(skin);
                ModeSetting setting = switch (type) {
                    case "Топор" -> slot.equals("axe") ? swords.axeSkin : null;
                    case "Булава" -> slot.equals("mace") ? swords.maceSkin : null;
                    case "Копьё" -> slot.equals("spear") ? swords.spearSkin : null;
                    case "Трезубец" -> slot.equals("sword") ? swords.tridentSkin : null;
                    case "Коса" -> slot.equals("sword") ? swords.scytheSkin : null;
                    case "Метательное" -> slot.equals("sword") ? swords.throwableSkin : null;
                    default -> slot.equals("sword") ? swords.swordSkin : null;
                };
                if (setting == null) continue;
                String label = switch (type) {
                    case "Трезубец", "Коса", "Метательное" -> skin + " (" + type + ")";
                    default -> skin;
                };
                ItemStack preview = FoletSword.createPreviewStack(skin);
                out.add(new Tile() {
                    public String name() {
                        return label;
                    }

                    public boolean worn() {
                        return swords.enable && setting.is(skin);
                    }

                    public void toggle() {
                        if (worn()) {
                            select(setting, FoletSword.NO_SKIN);
                        } else {
                            // A pack skin worn in the same hand would cover this one. Tridents sit
                            // in the pack "spear" slot while their Folet skins live in this tab,
                            // so clear both slots or the old pack skin keeps hiding the new one.
                            Cosmetics.clear("sword");
                            Cosmetics.clear("spear");
                            // Only one custom weapon skin at a time: equipping any skin first
                            // clears every other Folet skin setting, so a regular sword skin
                            // can never stay selected together with a scythe/trident/throwable.
                            select(swords.swordSkin, FoletSword.NO_SKIN);
                            select(swords.scytheSkin, FoletSword.NO_SKIN);
                            select(swords.tridentSkin, FoletSword.NO_SKIN);
                            select(swords.throwableSkin, FoletSword.NO_SKIN);
                            select(swords.spearSkin, FoletSword.NO_SKIN);
                            select(swords.axeSkin, FoletSword.NO_SKIN);
                            select(swords.maceSkin, FoletSword.NO_SKIN);
                            select(setting, skin);
                            if (!swords.enable) swords.toggle();
                            if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
                                realclient.RealClient.get.configManager.autoSave();
                            }
                        }
                    }

                    @Override
                    public ItemStack stack() {
                        return preview;
                    }
                });
            }
        }
    }

    private static Tile moduleTile(String name, java.util.function.BooleanSupplier worn, Runnable toggle) {
        return new Tile() {
            public String name() {
                return name;
            }

            public boolean worn() {
                return worn.getAsBoolean();
            }

            public void toggle() {
                toggle.run();
            }

            @Override
            public ItemStack stack() {
                return new ItemStack(name.startsWith("RealClient") ? net.minecraft.item.Items.ELYTRA
                        : name.startsWith("Live") ? net.minecraft.item.Items.LEAD : net.minecraft.item.Items.PLAYER_HEAD);
            }
        };
    }

    private static void select(ModeSetting setting, String value) {
        for (int i = 0; i < setting.modes.size(); i++) {
            if (setting.modes.get(i).equals(value)) {
                setting.index = i;
                setting.currentMode = value;
                return;
            }
        }
    }

    @Override
    protected void scrolled(double mx, double my, double amount) {
        if (mx < this.gridX) this.slotScroll += (float) amount * 30;
        else if (mx < this.previewX) this.gridScroll += (float) amount * CELL_H;
        else turn += (float) amount * 20;
    }

    @Override
    protected void dragged(double mx, double my, double dx) {
        if (this.scaleDragging) {
            setScaleAt(Cosmetics.worn(slot), (float) mx);
        } else if (inside(mx, my, previewX, previewY, previewW, previewH)) {
            turn += (float) dx * 1.6F;
        }
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (this.scaleDragging) {
            this.scaleDragging = false;
            Cosmetics.saveScales();
        }
        return super.mouseReleased(click);
    }

    @Override
    public void removed() {
        Cosmetics.saveScales();
        super.removed();
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        CosmeticsModule module = module(CosmeticsModule.class);
        if (this.binding && module != null) {
            int key = input.key();
            if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) module.menuKey.set(-1);
            else if (key != GLFW.GLFW_KEY_ESCAPE) module.menuKey.set(key);
            this.binding = false;
            return true;
        }
        if (this.focused == null && module != null && input.key() == module.menuKey.key) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }
}

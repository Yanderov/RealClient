package realclient.module.impl.visuals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventScreenPre;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.utils.inventory.ShulkerContents;
import realclient.utils.inventory.ShulkerContentsCache;
import realclient.utils.other.Mathf;

@IModule(name = "Shulker Viewer", description = "Содержимое шалкеров", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class ShulkerViewer extends Module {
    private static final Identifier TOOLTIP_TEXTURE =
            Identifier.of("realclient", "textures/gui/shulker_box_tooltip.png");
    private static final int TEXTURE_SIZE = 256;

    private final BooleanSetting worldPreview = new BooleanSetting("Показывать в мире", true);
    private final BindSettings previewBind = new BindSettings("Клавиша предпросмотра", GLFW.GLFW_KEY_LEFT_ALT);
    private final List<ItemEntity> shulkerDrops = new ArrayList<>();
    private final Comparator<ItemEntity> farthestFirst =
            Comparator.comparingDouble((ItemEntity entity) -> entity.squaredDistanceTo(mc.player)).reversed();

    public ShulkerViewer() {
        addSettings(worldPreview, previewBind);
    }

    public static boolean renderInventoryPreview(DrawContext context, ItemStack stack, int mouseX, int mouseY) {
        ShulkerViewer viewer = getEnabledViewer();
        DefaultedList<ItemStack> items = ShulkerContents.fromStack(stack);
        if (viewer == null || !viewer.previewBind.isPressed() || !isShulker(stack)
                || !ShulkerContents.hasItems(items)) {
            return false;
        }

        MinecraftClient client = MinecraftClient.getInstance();

        Text title = stack.getName().copy().formatted(Formatting.WHITE);
        context.drawTooltip(client.textRenderer, title, mouseX, mouseY);

        int maxWidth = client.textRenderer.getWidth(title);
        int x = mouseX + 12;
        int y = mouseY - 12;
        int titleHeight = 8;
        if (x + maxWidth > context.getScaledWindowWidth()) {
            x -= 28 + maxWidth;
        }
        if (y + titleHeight + 6 > context.getScaledWindowHeight()) {
            y = context.getScaledWindowHeight() - titleHeight - 6;
        }

        int tint = shulkerColor(stack);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, TOOLTIP_TEXTURE,
                x - 4, y + titleHeight + 5, 0.0F, 0.0F,
                TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, tint);

        int startX = x + 4;
        int startY = y + titleHeight + 13;
        for (int index = 0; index < items.size(); index++) {
            ItemStack content = items.get(index);
            if (content.isEmpty()) {
                continue;
            }
            int slotX = startX + (index % 9) * 18;
            int slotY = startY + (index / 9) * 18;
            drawStack(context, content, slotX, slotY, 1.0F);
        }
        return true;
    }

    @EventInit
    private void onUpdate(EventUpdate event) {
        if (mc.world == null || mc.player == null) {
            return;
        }
        HitResult target = mc.crosshairTarget;
        if (target instanceof BlockHitResult blockHit && target.getType() == HitResult.Type.BLOCK
                && mc.world.getBlockState(blockHit.getBlockPos()).getBlock() instanceof ShulkerBoxBlock) {
            ShulkerContentsCache.setLastOpenedPos(blockHit.getBlockPos());
        }
    }

    @EventInit
    private void onRender2D(EventScreenPre event) {
        if (!worldPreview.get() || mc.world == null || mc.player == null || event.drawContext() == null) {
            return;
        }

        shulkerDrops.clear();
        for (Entity entity : realclient.renderengine.FrameEntityIndex.entities(mc.world)) {
            if (entity instanceof ItemEntity itemEntity && isShulker(itemEntity.getStack())) {
                shulkerDrops.add(itemEntity);
            }
        }
        shulkerDrops.sort(farthestFirst);

        DrawContext context = event.drawContext();
        float tickProgress = event.client().getRenderTickCounter().getTickProgress(true);
        for (ItemEntity itemEntity : shulkerDrops) {
            ItemStack drop = itemEntity.getStack();
            DefaultedList<ItemStack> items = ShulkerContents.fromStack(drop);
            if (!ShulkerContents.hasItems(items)) {
                items = ShulkerContentsCache.forDroppedEntity(itemEntity);
            }
            if (!ShulkerContents.hasItems(items)) {
                continue;
            }

            Vec3d screen = Mathf.worldSpaceToScreenSpace(itemEntity.getLerpedPos(tickProgress));
            if (screen.z <= 0.0 || screen.z >= 1.0
                    || !Double.isFinite(screen.x) || !Double.isFinite(screen.y)) {
                continue;
            }

            int panelX = (int) screen.x + 14;
            int panelY = (int) screen.y - 20;
            int tint = shulkerColor(drop);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, TOOLTIP_TEXTURE,
                    panelX, panelY, 0.0F, 0.0F,
                    129, 129, TEXTURE_SIZE, TEXTURE_SIZE,
                    TEXTURE_SIZE, TEXTURE_SIZE, tint);

            for (int index = 0; index < items.size(); index++) {
                ItemStack content = items.get(index);
                if (content.isEmpty()) {
                    continue;
                }
                float slotX = panelX + 4.0F + (index % 9) * 9.0F;
                float slotY = panelY + 4.0F + (index / 9) * 9.0F;
                drawStack(context, content, slotX, slotY, 0.5F);
            }
        }
    }

    private static void drawStack(DrawContext context, ItemStack stack, float x, float y, float scale) {
        if (stack.isEmpty()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(scale, scale);
        context.drawItem(stack, 0, 0);
        context.drawStackOverlay(client.textRenderer, stack, 0, 0);
        context.getMatrices().popMatrix();
    }

    private static ShulkerViewer getEnabledViewer() {
        if (RealClient.get == null || RealClient.get.manager == null) {
            return null;
        }
        ShulkerViewer viewer = RealClient.get.manager.get(ShulkerViewer.class);
        return viewer != null && viewer.enable ? viewer : null;
    }

    private static boolean isShulker(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }

    private static int shulkerColor(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock shulker
                && shulker.getColor() != null) {
            return 0xFF000000 | shulker.getColor().getEntityColor();
        }
        return 0xFF000000 | DyeColor.PURPLE.getEntityColor();
    }
}

package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.utils.chat.ClientChat;

/**
 * Arrow wheel (dimasik ArrowSwap): hold the key, pick an arrow type on the wheel, release - the chosen arrows
 * are moved into the slot the bow/crossbow shoots from next.
 */
@IModule(name = "ArrowSwap", description = "Колесо для свапа стрел в инвентаре", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class ArrowSwap extends Module {
   private final BindSettings swapKey = new BindSettings("Клавиша свапа", -1);
   private final ModeSetting mode = new ModeSetting("Режим", "Рейджовый", "Рейджовый", "Легитный");
   private boolean wasDown;
   private ItemStack pending = ItemStack.EMPTY;

   public ArrowSwap() {
      addSettings(new Setting[]{swapKey, mode});
   }

   static boolean isArrow(ItemStack stack) {
      return stack != null && (stack.isOf(Items.ARROW) || stack.isOf(Items.SPECTRAL_ARROW) || stack.isOf(Items.TIPPED_ARROW));
   }

   boolean isKeyDown() {
      return swapKey.isPressed();
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      if (mc.player == null || mc.interactionManager == null) return;
      boolean down = swapKey.isPressed();
      if (down && !wasDown && mc.currentScreen == null) {
         List<ItemStack> types = arrowTypes();
         if (types.size() > 1) {
            mc.setScreen(new WheelScreen(this, types));
         } else if (!types.isEmpty()) {
            ClientChat.info("ArrowSwap", "Only one arrow type in inventory");
         }
      }
      wasDown = down;

      // legit mode: do the swap a tick later with the inventory screen closed and no sprint
      if (!pending.isEmpty() && mc.currentScreen == null) {
         if (mode.is("Легитный") && mc.player.isSprinting()) {
            mc.player.setSprinting(false);
            return;
         }
         performSwap(pending);
         pending = ItemStack.EMPTY;
      }
   }

   /** Distinct arrow kinds in the inventory, the one that shoots next first. */
   private List<ItemStack> arrowTypes() {
      List<ItemStack> types = new ArrayList<>();
      for (int slot = 0; slot < 36; slot++) {
         ItemStack stack = mc.player.getInventory().getStack(slot);
         if (!isArrow(stack)) continue;
         boolean known = false;
         for (ItemStack type : types) {
            if (ItemStack.areItemsAndComponentsEqual(type, stack)) {
               known = true;
               break;
            }
         }
         if (!known) {
            ItemStack copy = stack.copy();
            copy.setCount(1);
            types.add(copy);
         }
         if (types.size() >= 6) break;
      }
      return types;
   }

   void choose(ItemStack type) {
      if (type == null || type.isEmpty()) return;
      if (mode.is("Легитный")) {
         pending = type;
      } else {
         performSwap(type);
      }
   }

   /** Slot the bow uses next (hotbar first, then main inventory), as player inventory index. */
   private int nextArrowSlot() {
      for (int slot = 0; slot < 36; slot++) {
         if (isArrow(mc.player.getInventory().getStack(slot))) return slot;
      }
      return -1;
   }

   private int findType(ItemStack type, int except) {
      for (int slot = 0; slot < 36; slot++) {
         if (slot == except) continue;
         ItemStack stack = mc.player.getInventory().getStack(slot);
         if (isArrow(stack) && ItemStack.areItemsAndComponentsEqual(stack, type)) return slot;
      }
      return -1;
   }

   private static int screenSlot(int inventorySlot) {
      return inventorySlot < 9 ? inventorySlot + 36 : inventorySlot;
   }

   private void performSwap(ItemStack type) {
      if (mc.player == null || mc.interactionManager == null || mc.player.currentScreenHandler.syncId != 0) return;
      int target = nextArrowSlot();
      if (target == -1) return;
      if (ItemStack.areItemsAndComponentsEqual(mc.player.getInventory().getStack(target), type)) return;
      int source = findType(type, target);
      if (source == -1) return;
      int syncId = mc.player.playerScreenHandler.syncId;
      mc.interactionManager.clickSlot(syncId, screenSlot(source), 0, SlotActionType.PICKUP, mc.player);
      mc.interactionManager.clickSlot(syncId, screenSlot(target), 0, SlotActionType.PICKUP, mc.player);
      mc.interactionManager.clickSlot(syncId, screenSlot(source), 0, SlotActionType.PICKUP, mc.player);
      ClientChat.info("ArrowSwap", "Arrows: " + type.getName().getString());
   }

   /** Radial picker; releasing the key (or clicking) picks the highlighted arrow type. */
   private static final class WheelScreen extends Screen {
      private final ArrowSwap module;
      private final List<ItemStack> types;
      private int hovered = -1;
      private boolean done;

      WheelScreen(ArrowSwap module, List<ItemStack> types) {
         super(Text.literal("ArrowSwap"));
         this.module = module;
         this.types = types;
      }

      @Override
      public boolean shouldPause() {
         return false;
      }

      @Override
      public void tick() {
         if (!done && !module.isKeyDown()) finish(true);
      }

      private void finish(boolean pick) {
         if (done) return;
         done = true;
         ItemStack choice = pick && hovered >= 0 && hovered < types.size() ? types.get(hovered) : ItemStack.EMPTY;
         this.close();
         module.choose(choice);
      }

      @Override
      public boolean mouseClicked(Click click, boolean doubled) {
         finish(click.button() == 0);
         return true;
      }

      @Override
      public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      }

      @Override
      public void render(DrawContext context, int mouseX, int mouseY, float delta) {
         int cx = this.width / 2;
         int cy = this.height / 2;
         int radius = 56;
         double dx = mouseX - cx;
         double dy = mouseY - cy;
         int count = types.size();
         hovered = -1;
         if (dx * dx + dy * dy > 14 * 14) {
            double angle = Math.atan2(dy, dx) + Math.PI / 2.0;
            if (angle < 0) angle += Math.PI * 2.0;
            hovered = (int) Math.floor((angle + Math.PI / count) / (Math.PI * 2.0 / count)) % count;
         }

         context.fill(cx - 3, cy - 3, cx + 3, cy + 3, 0xAAFFFFFF);
         for (int i = 0; i < count; i++) {
            double a = -Math.PI / 2.0 + i * (Math.PI * 2.0 / count);
            int ix = cx + (int) Math.round(Math.cos(a) * radius);
            int iy = cy + (int) Math.round(Math.sin(a) * radius);
            boolean sel = i == hovered;
            context.fill(ix - 14, iy - 14, ix + 14, iy + 14, sel ? 0xCC7A5CFF : 0x99101014);
            context.drawItem(types.get(i), ix - 8, iy - 8);
            int have = 0;
            for (int slot = 0; slot < 36; slot++) {
               ItemStack stack = module.mc.player.getInventory().getStack(slot);
               if (ArrowSwap.isArrow(stack) && ItemStack.areItemsAndComponentsEqual(stack, types.get(i))) have += stack.getCount();
            }
            context.drawCenteredTextWithShadow(this.textRenderer, String.valueOf(have), ix, iy + 16, 0xFFFFFFFF);
         }
         if (hovered >= 0) {
            context.drawCenteredTextWithShadow(this.textRenderer, types.get(hovered).getName(), cx, cy + radius + 34, 0xFFFFFFFF);
         }
      }
   }
}

package realclient.module.impl.misc;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.OpenScreenS2CPacket;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.event.player.EventInput;
import realclient.event.render.WorldRenderEvent;
import realclient.mixin.BossBarHudAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.ui.RWBindMenuScreen;
import realclient.utils.chat.ClientChat;
import realclient.utils.friends.FriendStorage;
import realclient.utils.network.NetworkUtils;
import realclient.utils.render.ColorUtil;

/**
 * ReallyWorld helper (the ReallyWorld part of zenith's ServerHelper): bind-activated server items with the
 * "stop first, swap silently, use, swap back" flow, menu closer, chat filter, /fix all after PvP and the
 * anti-flight radius.
 */
@IModule(name = "RWHelper", description = "Helper for ReallyWorld", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class RWHelper extends Module {
   private static final String MENU_TITLE = "ꈁꀀꈂꌁꈂꀁ§0ꈃꄀ";
   private static final float ANTI_FLY_RADIUS = 16.0F;
   private static final long FIX_DELAY_MS = 2000L;
   private static final long PVP_RECENT_MS = 250L;
   /** Ticks to keep standing still after the item has been used. */
   private static final int STAND_STILL_TICKS = 2;
   private static final Pattern BANNED = Pattern.compile(
         "(?<![\\p{L}\\d])(?:акриен(?:а|у|ом|е|чик)?|рич(?:а|у|ом|ей|е)?|ньюкод(?:ом|а|у|ами|ик|е)?|экспенсив(?:ом|а|у|ами|е)?|импакт(?:ом|а|у|ами|ик|е)?|экселлент(?:ом|а|у|ами|ик|е)?|экселент(?:ом|а|у|ами|ик)?|катлаван(?:ом|а|у|ами|чик)?|катлован(?:ом|а|у|ами|чик)?|целестиал(?:ом|а|у|ами|е)?|целк(?:ой|а|у|ами|очка|е)?|матикс(?:ом|а|у|ами|е)?|инерти(?:я|ей|ю|ями|е)?|эксп(?:а|ой|ою|у|уличка|е)?|флюгер(?:ом|а|у|ами)?|рикер(?:а|у|ом|очек)?|фанпе(?:й|ю|я|ем|е|йчик)?|вексайд(?:ом|а|у|ами|ик|е)?|нурсултан(?:а|у|е|ом|чик)?|нурик(?:а|у|ом|е)?|нурлан(?:а|у|ом|чик|е)?|векс(?:ом|у|а|ами|ик|е)?|релейк(?:ом|у|а|ами|е)?|арбуз(?:ом|а|у|ами|ик|е)?|вилд(?:ом|у|а|ами|ик|е)?|фантайм(?:е|а|у)?|холик(?:е|а|у)?|холиворлд(?:а|у|е)?|рокстар(?:ом|а|у|ами|чик|е)?|рогалик(?:а|у|ом|е)?|тандерхак(?:ом|у|и|ами|а|е)?|ликвидбаунс(?:а|у|ами|е)?|expensive|celestial|newcode|arbuz|akrien|nursultan|relake|wild|wurst|catlovan|excellent|rockstar|catlavan|impact|matix|inertia|wexside|wex|nurik|nurlan|rich|funpay|fluger|riker|funtime|holyworld|wwe|hvh|rogalik|thunderhack|liquidbounce)(?![\\p{L}\\d])",
         Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

   private final BooleanSetting closeMenu = new BooleanSetting("Close Menu", false)
         .description("Closes the ReallyWorld start server menu");
   private final BooleanSetting chatFilter = new BooleanSetting("Chat Filter", false)
         .description("Cancels messages with other client names");
   private final BooleanSetting autoFixAll = new BooleanSetting("/fix all after PvP", false)
         .description("Sends /fix all 2 seconds after PvP mode ends");
   private final BooleanSetting antiFlyRadius = new BooleanSetting("Anti-Fly Radius", false)
         .description("Draws the Anti-Flight radius while the item is in hand");
   private final ButtonSetting bindMenu = new ButtonSetting("Bind Menu",
         () -> RWBindMenuScreen.open(bindEntries()));

   private final List<HelperItem> helperItems = new ArrayList<>();
   private final List<PendingUse> pending = new ArrayList<>();
   private long lastPvpSeen;
   private boolean fixPending;
   private long fixStart;

   public RWHelper() {
      helperItems.add(new HelperItem(Items.FIREWORK_STAR, new BindSettings("Anti-Flight", -1), null));
      helperItems.add(new HelperItem(Items.FLOWER_BANNER_PATTERN, new BindSettings("XP Scroll", -1), null));
      helperItems.add(new HelperItem(Items.HEART_OF_THE_SEA, new BindSettings("Ender Trap", -1),
            slot -> slot.getStack().getName().getString().equals("Эндер Ловушка")));
      helperItems.add(new HelperItem(Items.HEART_OF_THE_SEA, new BindSettings("Trap", -1),
            slot -> slot.getStack().getName().getString().equals("Trap")));

      List<Setting> settings = new ArrayList<>(List.of(closeMenu, chatFilter, autoFixAll, antiFlyRadius, bindMenu));
      for (HelperItem item : helperItems) settings.add(item.bind);
      addSettings(settings.toArray(new Setting[0]));
   }

   /** Entries for the Dimasik-style binds menu (RWBindMenuScreen). */
   public List<RWBindMenuScreen.Entry> bindEntries() {
      List<RWBindMenuScreen.Entry> out = new ArrayList<>();
      for (HelperItem item : helperItems) {
         out.add(new RWBindMenuScreen.Entry(item.bind.name, new ItemStack(item.item), item.bind));
      }
      return out;
   }

   @Override
   public void onDisable() {
      pending.clear();
      fixPending = false;
      for (HelperItem item : helperItems) item.wasDown = false;
      super.onDisable();
   }

   // ---- binds: a use fires when the key is released ----

   private void pollBinds() {
      boolean idle = mc.currentScreen == null;
      for (HelperItem item : helperItems) {
         boolean down = idle && item.bind.isPressed();
         if (item.wasDown && !down && idle) useItem(item);
         item.wasDown = down;
      }
   }

   private void useItem(HelperItem helper) {
      Item item = helper.item;
      if (mc.player.getItemCooldownManager().getCooldownProgress(item.getDefaultStack(), 0.0F) > 0.0F) {
         ClientChat.warning("RWHelper", item.getName().getString() + " is on cooldown");
         return;
      }
      Slot slot = findSlot(item, helper.matcher);
      if (slot == null) {
         ClientChat.warning("RWHelper", item.getName().getString() + " not found");
         return;
      }
      if (pending.stream().anyMatch(p -> p.item == item && p.matcher == helper.matcher)) return;
      int hotbar = hotbarIndex(slot);
      if (hotbar >= 0) {
         pending.add(PendingUse.hotbar(item, helper.matcher, hotbar));
      } else {
         pending.add(PendingUse.inventory(item, helper.matcher));
      }
   }

   /** Highest-id slot of the player's own inventory that holds the item (offhand / hotbar are preferred). */
   private Slot findSlot(Item item, Predicate<Slot> matcher) {
      Slot best = null;
      for (Slot slot : mc.player.currentScreenHandler.slots) {
         if (slot.inventory instanceof PlayerInventory && slot.getStack().getItem() == item
               && (matcher == null || matcher.test(slot)) && (best == null || best.id < slot.id)) {
            best = slot;
         }
      }
      return best;
   }

   private int hotbarIndex(Slot slot) {
      if (mc.player.currentScreenHandler.slots.size() != 46) return -1;
      int value = slot.id - 36;
      return value >= 0 && value <= 8 ? value : -1;
   }

   private boolean canUseItems() {
      return mc.currentScreen == null && mc.player.currentScreenHandler == mc.player.playerScreenHandler
            && mc.player.playerScreenHandler.getCursorStack().isEmpty();
   }

   private void swapWithHotbar(Slot slot, int hotbarSlot) {
      mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, slot.id, hotbarSlot, SlotActionType.SWAP, mc.player);
   }

   private static boolean sameStack(ItemStack a, ItemStack b) {
      if (a.isEmpty() || b.isEmpty()) return a.isEmpty() && b.isEmpty();
      return a.isOf(b.getItem()) && (a.isDamageable() || ItemStack.areItemsAndComponentsEqual(a, b));
   }

   private Slot slotHolding(Slot remembered, ItemStack expected) {
      List<Slot> slots = mc.player.currentScreenHandler.slots;
      if (remembered == null) return null;
      Slot slot = null;
      if (remembered.id >= 0 && remembered.id < slots.size() && slots.get(remembered.id) == remembered) {
         slot = remembered;
      } else {
         for (Slot candidate : slots) {
            if (candidate.inventory == remembered.inventory && candidate.getIndex() == remembered.getIndex()) {
               slot = candidate;
               break;
            }
         }
      }
      return slot != null && sameStack(slot.getStack(), expected) ? slot : null;
   }

   private void useMainHand() {
      mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
   }

   private void closeInventoryPacket() {
      mc.player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(mc.player.currentScreenHandler.syncId));
   }

   // ---- events ----

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null || mc.world == null) return;
      pollBinds();
      tickPending();
      tickFixAll();
   }

   private void tickPending() {
      if (pending.isEmpty()) return;
      PendingUse use = pending.get(0);
      if (mc.player != use.player || mc.world != use.world || mc.getNetworkHandler() != use.handler || !mc.player.isAlive()) {
         pending.remove(0);
         return;
      }
      if (!canUseItems()) return;
      if (use.stopFirst && (mc.player.input.getMovementInput().y != 0.0F || mc.player.input.getMovementInput().x != 0.0F)) {
         return;
      }
      int age = mc.player.age;
      if (use.step < 2 && age - use.lastAge >= 1) {
         if (use.step == 0) {
            use.firstAction(this);
         } else {
            use.secondAction(this);
         }
         use.step++;
         use.lastAge = age;
      }
      if (use.step == 2 && (!use.stopFirst || age - use.lastAge >= STAND_STILL_TICKS)) {
         pending.remove(0);
      }
   }

   private void tickFixAll() {
      BossBarHudAccessor bars = (BossBarHudAccessor) mc.inGameHud.getBossBarHud();
      boolean pvp = false;
      for (BossBar bar : bars.getBossBars().values()) {
         String name = bar.getName().getString().toLowerCase();
         if (name.contains("pvp") || name.contains("пвп")) {
            pvp = true;
            break;
         }
      }
      long now = System.currentTimeMillis();
      if (pvp) lastPvpSeen = now;
      if (!autoFixAll.get()) {
         fixPending = false;
         return;
      }
      if (now - lastPvpSeen < PVP_RECENT_MS && lastPvpSeen != 0L) {
         fixPending = true;
         fixStart = now;
      } else if (fixPending && now - fixStart >= FIX_DELAY_MS) {
         fixPending = false;
         mc.player.networkHandler.sendChatCommand("fix all");
      }
   }

   /** While an item swap is waiting for the player to stop, the input is cleared. */
   @EventInit(4)
   public void onInput(EventInput event) {
      if (pending.isEmpty() || !pending.get(0).stopFirst) return;
      event.setForward(0.0F);
      event.setStrafe(0.0F);
      event.setJump(false);
      event.setSneak(false);
      event.setSprint(false);
      if (mc.player != null) mc.player.setSprinting(false);
   }

   @EventInit
   public void onPacket(EventPacket event) {
      if (mc.player == null) return;
      Packet<?> packet = event.getPacket();
      if (event.isSend() && chatFilter.get() && packet instanceof ChatMessageC2SPacket chat) {
         String message = chat.chatMessage();
         if (message != null && !message.startsWith(".") && BANNED.matcher(message).find()) {
            event.cancel();
            ClientChat.warning("RWHelper", "Forbidden RW word in message — sending cancelled");
         }
      } else if (event.isReceive() && closeMenu.get() && packet instanceof OpenScreenS2CPacket open
            && mc.player.age < 100 && open.getName().getString().contains(MENU_TITLE)) {
         event.cancel();
         int syncId = open.getSyncId();
         mc.execute(() -> {
            if (mc.getNetworkHandler() != null) {
               mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(syncId));
            }
         });
      }
   }

   @EventInit
   public void onWorldRender(WorldRenderEvent event) {
      if (!antiFlyRadius.get() || mc.player == null || mc.world == null) return;
      if (!mc.player.getMainHandStack().isOf(Items.FIREWORK_STAR) && !mc.player.getOffHandStack().isOf(Items.FIREWORK_STAR)) return;
      boolean enemyNear = mc.world.getPlayers().stream().anyMatch(other -> other != mc.player
            && !FriendStorage.isFriend(other.getName().getString()) && mc.player.distanceTo(other) <= ANTI_FLY_RADIUS);
      int color = enemyNear ? ColorUtil.getColor(40, 255, 180, 255) : ColorUtil.getColor(255, 70, 70, 255);
      float delta = event.worldRenderer().tickDelta();
      Vec3d center = new Vec3d(
            MathHelper.lerp(delta, mc.player.lastRenderX, mc.player.getX()),
            MathHelper.lerp(delta, mc.player.lastRenderY, mc.player.getY()) + 0.02,
            MathHelper.lerp(delta, mc.player.lastRenderZ, mc.player.getZ()));
      int segments = 90;
      Vec3d previous = null;
      for (int i = 0; i <= segments; i++) {
         double angle = Math.PI * 2.0 * i / segments;
         Vec3d point = center.add(Math.cos(angle) * ANTI_FLY_RADIUS, 0.0, Math.sin(angle) * ANTI_FLY_RADIUS);
         if (previous != null) event.worldRenderer().drawLine(previous, point, 2.0, color, true);
         previous = point;
      }
   }

   // ---- helpers ----

   private static final class HelperItem {
      final Item item;
      final BindSettings bind;
      final Predicate<Slot> matcher;
      boolean wasDown;

      HelperItem(Item item, BindSettings bind, Predicate<Slot> matcher) {
         this.item = item;
         this.bind = bind;
         this.matcher = matcher;
      }
   }

   /**
    * One item use. Hotbar item: select the slot silently, use, restore (no stopping).
    * Inventory item: stand still, swap it into the selected hotbar slot, close the inventory, use, swap back.
    */
   private static final class PendingUse {
      final Item item;
      final Predicate<Slot> matcher;
      final boolean stopFirst;
      final int hotbarSlot;
      final ClientPlayerEntity player = net.minecraft.client.MinecraftClient.getInstance().player;
      final Object world = net.minecraft.client.MinecraftClient.getInstance().world;
      final Object handler = net.minecraft.client.MinecraftClient.getInstance().getNetworkHandler();
      int step;
      int lastAge = net.minecraft.client.MinecraftClient.getInstance().player.age;
      // inventory path
      Slot swappedSlot;
      ItemStack displaced = ItemStack.EMPTY;
      int selected;

      private PendingUse(Item item, Predicate<Slot> matcher, boolean stopFirst, int hotbarSlot) {
         this.item = item;
         this.matcher = matcher;
         this.stopFirst = stopFirst;
         this.hotbarSlot = hotbarSlot;
      }

      static PendingUse hotbar(Item item, Predicate<Slot> matcher, int hotbarSlot) {
         return new PendingUse(item, matcher, false, hotbarSlot);
      }

      static PendingUse inventory(Item item, Predicate<Slot> matcher) {
         return new PendingUse(item, matcher, true, -1);
      }

      void firstAction(RWHelper helper) {
         Slot slot = helper.findSlot(item, matcher);
         if (!stopFirst) {
            if (slot != null && helper.hotbarIndex(slot) == hotbarSlot) {
               NetworkUtils.sendSilentPacket(new UpdateSelectedSlotC2SPacket(hotbarSlot));
               helper.useMainHand();
            }
            return;
         }
         if (slot == null) return;
         selected = mc.player.getInventory().getSelectedSlot();
         displaced = mc.player.getInventory().getStack(selected).copy();
         swappedSlot = slot;
         helper.swapWithHotbar(slot, selected);
         helper.closeInventoryPacket();
         helper.useMainHand();
      }

      void secondAction(RWHelper helper) {
         if (!stopFirst) {
            NetworkUtils.sendSilentPacket(new UpdateSelectedSlotC2SPacket(mc.player.getInventory().getSelectedSlot()));
            return;
         }
         Slot back = helper.slotHolding(swappedSlot, displaced);
         if (back != null) {
            helper.swapWithHotbar(back, selected);
            helper.closeInventoryPacket();
         }
      }
   }
}

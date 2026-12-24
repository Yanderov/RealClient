package realclient.module.impl.combat;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.text.Text;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.utils.notifications.Notifications;

/**
 * Dimasik RedBallExploit port (renamed to AntiTotem): after an enemy pops a totem,
 * swaps the "Шар крови" head into the offhand; waits for the server cooldown message,
 * then notifies "Шар крови перезарядился". Optional wait-for-swap-confirmation mode.
 */
@IModule(name = "AntiTotem", description = "Шар крови после тотема с перезарядкой и возвратом предмета", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AntiTotem extends Module {
    private static final Pattern SHAR_SKROVI_S = Pattern.compile("шар\\s+крови\\s*»\\s*перезарядка\\s+(\\d+)\\s*сек", 66);
    private final BooleanSetting zhdatPodtverzhdenieSvapa = new BooleanSetting("Ждать подтверждение свапа", false);
    private UUID uuid;
    private UUID currentUuid;
    private UUID lastUuid;
    private LivingEntity entity;
    private ItemStack stack = ItemStack.EMPTY;
    private long timestamp;
    private long elapsedMs;
    private long lastTickMs;
    private long startTimeMs;
    private Object obj;
    private Object object;
    private boolean enabled;
    private boolean active;
    private boolean running;
    private volatile int count;

    public AntiTotem() {
        this.addSettings(zhdatPodtverzhdenieSvapa);
    }

    private void dispatch(String text) {
        Notifications.add(text, "i", realclient.utils.render.text.FontRegistry.MON, realclient.utils.render.text.FontRegistry.SF_MEDIUM);
    }

    @EventInit
    public void onPacketReceive(EventPacket packetReceiveEvent) {
        if (packetReceiveEvent.getPacket() instanceof ScreenHandlerSlotUpdateS2CPacket slotPacket) {
            if (slotPacket.getSyncId() == 0 && slotPacket.getSlot() == 45 || slotPacket.getSyncId() == -2 && slotPacket.getSlot() == 40) {
                this.clearItemStack(slotPacket.getStack());
            }
        } else if (packetReceiveEvent.getPacket() instanceof InventoryS2CPacket contentPacket) {
            if (contentPacket.syncId() == 0 && contentPacket.contents().size() > 45) {
                this.clearItemStack(contentPacket.contents().get(45));
            }
        }

        if (packetReceiveEvent.getPacket() instanceof GameMessageS2CPacket chatPacket) {
            Matcher matcher = SHAR_SKROVI_S.matcher(chatPacket.content().getString().replaceAll("§.", ""));
            if (matcher.find()) {
                long time;
                try {
                    time = Long.parseLong(matcher.group(1));
                } catch (NumberFormatException ex) {
                    return;
                }
                long otherTime = Math.clamp(time, 0L, 89L) + 1L;
                ClientPlayNetworkHandler clientPacketListener = mc.getNetworkHandler();
                mc.execute(() -> {
                    if (this.enable && clientPacketListener == mc.getNetworkHandler()) {
                        this.applyTime(otherTime);
                    }
                });
            }
        }

        if (mc.world != null
            && packetReceiveEvent.getPacket() instanceof EntityStatusS2CPacket eventPacket
            && eventPacket.getStatus() == 35
            && eventPacket.getEntity(mc.world) instanceof PlayerEntity player) {
            UUID otherUuid = player.getUuid();
            ClientWorld level = mc.world;
            mc.execute(() -> this.applyUuid(otherUuid, level));
        }
    }

    private void applyUuid(UUID otherUuid, Object otherObj) {
        if (this.enable
            && mc.world == otherObj
            && this.isUuidValid(otherUuid)
            && mc.currentScreen == null
            && this.currentUuid == null
            && this.elapsedMs == 0L
            && System.nanoTime() >= this.timestamp) {
            if (this.lastUuid != null) {
                if (otherUuid.equals(this.lastUuid)) {
                    this.lastUuid = this.currentUuid = otherUuid;
                    this.lastTickMs = System.nanoTime() + 3000000000L;
                }
            } else {
                this.sendUuid(otherUuid, otherObj);
            }
        }
    }

    private void clearItemStack(ItemStack otherStack) {
        int index = this.count;
        ClientPlayNetworkHandler clientPacketListener = mc.getNetworkHandler();
        ClientWorld level = mc.world;
        ItemStack nextStack = otherStack.copy();
        mc.execute(() -> {
            if (this.enable
                && index == this.count
                && clientPacketListener == mc.getNetworkHandler()
                && level == this.obj
                && this.lastUuid != null
                && !this.stack.isEmpty()) {
                if (ItemStack.areEqual(nextStack, this.stack)) {
                    this.running = false;
                } else {
                    this.clear();
                }
            }
        });
    }

    private boolean select() {
        if (mc.player == null) {
            return false;
        }
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            if (isStackValid(mc.player.getInventory().getStack(i))) {
                return true;
            }
        }
        return false;
    }

    public void clearLiving(LivingEntity otherEntity) {
        if (this.enable) {
            if (this.obj != mc.world) {
                this.tick();
            }
            this.obj = mc.world;
            if (otherEntity != null && otherEntity != this.entity) {
                this.clear();
                this.entity = otherEntity;
                this.uuid = otherEntity.getUuid();
            }
        }
    }

    private static boolean isStackValid(ItemStack otherStack) {
        return otherStack.isOf(Items.PLAYER_HEAD) && otherStack.getName().getString().replaceAll("§.", "").strip().equalsIgnoreCase("Шар крови");
    }

    @Override
    public void onDisable() {
        this.tick();
        super.onDisable();
    }

    private boolean isUuidValid(UUID otherUuid) {
        if (mc.player == null || mc.world == null || mc.world != this.obj || otherUuid == null) {
            return false;
        }
        if (!otherUuid.equals(this.uuid)) {
            return false;
        }
        PlayerEntity player = mc.world.getPlayerByUuid(otherUuid);
        return player != null
            && player != mc.player
            && player.isAlive()
            && !player.isRemoved()
            && mc.world.getEntity(player.getUuid()) == player
            && mc.player.squaredDistanceTo(player) <= 225.0
            && player == this.entity;
    }

    private void applyTime(long time) {
        this.object = mc.getNetworkHandler();
        this.timestamp = System.nanoTime() + time * 1000000000L;
        this.enabled = true;
    }

    private void tick() {
        this.count++;
        this.entity = null;
        this.uuid = this.currentUuid = this.lastUuid = null;
        this.stack = ItemStack.EMPTY;
        this.obj = null;
        this.elapsedMs = 0L;
        this.active = this.running = false;
    }

    @Override
    public void onEnable() {
        if (!this.select()) {
            this.dispatch("В инвентаре нет головы «Шар крови»");
            this.enable = false;
            return;
        }
        super.onEnable();
        this.obj = mc.world;
        AttackAura aura = AttackAura.getInstance();
        this.clearLiving(aura == null ? null : aura.getTarget());
    }

    private void sendUuid(UUID otherUuid, Object otherObj) {
        if (!this.select()) {
            this.dispatch("Шар крови закончился");
            this.setState(false);
        } else {
            this.lastUuid = otherUuid;
            this.currentUuid = otherUuid;
            this.startTimeMs = System.nanoTime() + 3000000000L;
            this.lastTickMs = this.startTimeMs;
            this.active = true;
            int index = ++this.count;
            boolean flag = true;
            Runnable task = () -> {
                if (this.enable
                    && index == this.count
                    && mc.world == otherObj
                    && this.isUuidValid(this.lastUuid)
                    && mc.currentScreen == null
                    && System.nanoTime() >= this.timestamp) {
                    this.running = this.zhdatPodtverzhdenieSvapa.get() && !isStackValid(mc.player.getOffHandStack());
                    if (!swapToOffhand()) {
                        this.clear();
                    } else {
                        this.stack = mc.player.getOffHandStack().copy();
                        if (!flag) {
                            this.active = false;
                        }
                    }
                } else {
                    if (index == this.count) {
                        this.clear();
                    }
                }
            };
            task.run();
            this.active = false;
        }
    }

    /** Swaps the first "Шар крови" head (hotbar by the source count path) into the offhand. */
    private boolean swapToOffhand() {
        if (mc.player == null || mc.interactionManager == null) {
            return false;
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (isStackValid(stack)) {
                int slotId = i < 9 ? 36 + i : i + 9;
                int offhandSlotId = 45;
                mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slotId, 40, net.minecraft.screen.slot.SlotActionType.SWAP, mc.player);
                return true;
            }
        }
        return false;
    }

    private void clear() {
        this.count++;
        this.currentUuid = this.lastUuid = null;
        this.stack = ItemStack.EMPTY;
        this.active = this.running = false;
    }

    @EventInit
    public void onPlayerTick(EventUpdate event) {
        if (this.object != null && this.object != mc.getNetworkHandler()) {
            this.timestamp = 0L;
            this.enabled = false;
            this.object = null;
        }
        if (this.obj != mc.world) {
            this.tick();
            this.obj = mc.world;
        }
        if (this.entity != null
            && (mc.world == null || this.entity.isRemoved() || !this.entity.isAlive() || mc.world.getEntity(this.entity.getUuid()) != this.entity)) {
            this.entity = null;
            this.uuid = null;
        }
        long time = System.nanoTime();
        if (this.lastUuid != null) {
            boolean flag = !this.isUuidValid(this.lastUuid)
                || time < this.timestamp
                || (this.active || this.running) && time >= this.startTimeMs
                || !this.active && !isStackValid(mc.player.getOffHandStack());
            if (flag || this.currentUuid != null && (!this.isUuidValid(this.currentUuid) || time >= this.lastTickMs)) {
                this.clear();
            }
        }
        if (this.elapsedMs != 0L && time >= this.elapsedMs) {
            this.elapsedMs = 0L;
        }
        if (this.enabled && time >= this.timestamp && mc.player != null) {
            this.enabled = false;
            this.dispatch("Шар крови перезарядился");
        }
    }
}

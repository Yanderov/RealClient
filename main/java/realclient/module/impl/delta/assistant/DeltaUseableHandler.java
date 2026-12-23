package realclient.module.impl.delta.assistant;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BundleContentsComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.BundleItemSelectedC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;
import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.mixin.ClientPlayerInteractionManagerAccessor;
import realclient.module.impl.delta.DeltaWindHop;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.utils.rotation.impl.Rotation;
import realclient.utils.rotation.impl.FreeLookUtil;
import realclient.utils.rotation.impl.URotations;

import java.util.ArrayList;
import java.util.List;

/** Direct port of Delta's global FIFO UseableHandler. */
@Environment(EnvType.CLIENT)
public final class DeltaUseableHandler {
    public static final DeltaUseableHandler INSTANCE = new DeltaUseableHandler();

    private final List<Task> tasks = new ArrayList<>();

    private DeltaUseableHandler() {}

    public List<Task> tasks() {
        return tasks;
    }

    public int queuedTasks() {
        return tasks.size();
    }

    /** Delta RotationProcessor.e(): pending directional uses temporarily own Aura rotation. */
    public boolean claimsAuraRotation() {
        if (tasks.isEmpty()) return false;
        Task task = tasks.getFirst();
        return claimsAuraRotation(task.requested().getItem(), task.ticks());
    }

    static boolean claimsAuraRotation(net.minecraft.item.Item item, int ticks) {
        return claimsAuraRotation(ticks,
                item == Items.WIND_CHARGE,
                item == Items.ENDER_PEARL,
                item == Items.SNOWBALL,
                item == Items.SPLASH_POTION,
                item == Items.DRIED_KELP);
    }

    static boolean claimsAuraRotation(int ticks, boolean windCharge, boolean enderPearl,
                                      boolean snowball, boolean splashPotion, boolean driedKelp) {
        return ticks < 1 && (windCharge || enderPearl || snowball || splashPotion || driedKelp);
    }

    public void clear() {
        tasks.clear();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (tasks.isEmpty()) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.interactionManager == null
                || mc.player.networkHandler == null) {
            tasks.clear();
            return;
        }

        Task task = tasks.getFirst();
        int hotbar = find(task, true);
        int inventory = find(task, false);
        if (task.ticks() == -1 && hotbar == -1 && inventory == -1) {
            tasks.remove(task);
            return;
        }

        task.ticks(task.ticks() + 1);
        if (task.ticks() == 0) {
            task.selectedSlot(mc.player.getInventory().getSelectedSlot());
            if (hotbar != -1) {
                task.itemSlot(hotbar);
                if (hotbar != mc.player.getInventory().getSelectedSlot()) selectSlot(hotbar);
                return;
            }
            if (inventory != -1) {
                int bundle = bundleIndex(mc.player.getInventory().getStack(inventory), task);
                if (bundle != -1) {
                    mc.player.networkHandler.sendPacket(new BundleItemSelectedC2SPacket(
                            inventory < 9 ? 36 + inventory : inventory, bundle));
                }
                task.itemSlot(bundle == -1 || !mc.player.getMainHandStack().isEmpty()
                        ? inventory : task.itemSlot());
                DeltaInventoryHandler.INSTANCE.move(inventory,
                        mc.player.getInventory().getSelectedSlot(), 1);
            }
            return;
        }

        if (task.ticks() != 1) return;
        if (task.requested().isOf(Items.WIND_CHARGE) && shouldRotateWindCharge()) {
            float t = mc.player.age + mc.getRenderTickCounter().getTickProgress(false);
            float silent = (float) (Math.sin(t * 0.31F) * 6.600001001477404D
                    + Math.sin(t * 0.73F + 1.1F) * 0.3000001491338646D);
            NEWAttackAura aura = NEWAttackAura.getInstance();
            if (aura != null && aura.isEnabled() && aura.isDeltaCritPath()) {
                URotations.updateDeltaModeOne(
                        new Rotation(FreeLookUtil.freeYaw + silent, 90.0F + silent / 2.0F), 3);
                NEWAngleConnection.INSTANCE.beginDeltaWindUseRotationFromPlayer();
            } else {
                URotations.update(new Rotation(FreeLookUtil.freeYaw + silent, 90.0F + silent / 2.0F),
                        180.0F, 180.0F, 9, 3);
            }
        }

        use(task);
        if (mc.player.getInventory().getStack(task.itemSlot()).contains(DataComponentTypes.BUNDLE_CONTENTS)) {
            mc.player.getInventory().setStack(task.selectedSlot(), ItemStack.EMPTY);
            DeltaInventoryHandler.INSTANCE.move(task.itemSlot(), 36 + task.selectedSlot(), 1);
        } else if (task.itemSlot() > 8) {
            DeltaInventoryHandler.INSTANCE.move(task.selectedSlot(), task.itemSlot(), 1);
        } else if (task.selectedSlot() != mc.player.getInventory().getSelectedSlot()) {
            selectSlot(task.selectedSlot());
        }
        tasks.remove(task);
    }

    public void enqueue(ItemStack stack) {
        tasks.add(new Task(stack, null));
    }

    public void enqueue(DeltaPotion potion) {
        if (potion != null) tasks.add(new Task(potion.previewStack(), potion));
    }

    private static void selectSlot(int slot) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.player.getInventory().setSelectedSlot(slot);
    }

    private static void use(Task task) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ((ClientPlayerInteractionManagerAccessor) mc.interactionManager).invokeSendSequencedPacket(mc.world,
                sequence -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, sequence,
                        mc.player.getYaw(), mc.player.getPitch()));
    }

    private static int find(Task task, boolean hotbar) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int limit = hotbar ? 9 : 36;
        for (int i = 0; i < limit; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (matches(task, stack)) return i;
        }
        if (hotbar || task.potion() == null) return -1;
        for (int i = 0; i < 36; i++) {
            BundleContentsComponent contents = mc.player.getInventory().getStack(i)
                    .get(DataComponentTypes.BUNDLE_CONTENTS);
            if (contents == null) continue;
            for (int j = 0; j < contents.size(); j++) {
                if (matches(task, contents.get(j))) return i;
            }
        }
        return -1;
    }

    private static int bundleIndex(ItemStack bundleStack, Task task) {
        if (task.potion() == null) return -1;
        BundleContentsComponent contents = bundleStack.get(DataComponentTypes.BUNDLE_CONTENTS);
        if (contents == null) return -1;
        for (int i = 0; i < contents.size(); i++) {
            if (matches(task, contents.get(i))) return i;
        }
        return -1;
    }

    private static boolean matches(Task task, ItemStack stack) {
        return task.potion() == null
                ? stack != null && !stack.isEmpty() && stack.isOf(task.requested().getItem())
                : task.potion().matches(stack);
    }

    private static boolean shouldRotateWindCharge() {
        if (RealClient.get == null || RealClient.get.manager == null) return false;
        DeltaWindHop windHop = RealClient.get.manager.get(DeltaWindHop.class);
        return windHop != null && windHop.enable && windHop.shouldRotateHeadDown();
    }

    public static final class Task {
        private final ItemStack requested;
        private final DeltaPotion potion;
        private int selectedSlot;
        private int itemSlot;
        private int ticks = -1;

        private Task(ItemStack requested, DeltaPotion potion) {
            this.requested = requested;
            this.potion = potion;
        }

        public ItemStack requested() { return requested; }
        public DeltaPotion potion() { return potion; }
        public int selectedSlot() { return selectedSlot; }
        public void selectedSlot(int value) { selectedSlot = value; }
        public int itemSlot() { return itemSlot; }
        public void itemSlot(int value) { itemSlot = value; }
        public int ticks() { return ticks; }
        public void ticks(int value) { ticks = value; }
    }
}

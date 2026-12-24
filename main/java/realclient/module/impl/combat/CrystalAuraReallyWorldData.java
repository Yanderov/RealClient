package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import realclient.utils.swap.InventoryUtils;

/**
 * Yarn port of Dimasik's CrystalAuraReallyWorldData (per-owner slot swap tracking).
 * The server-side selected slot is tracked locally: {@code serverSlot} mirrors
 * NetworkHandlerSpec.readCount() from the source.
 */
@Environment(EnvType.CLIENT)
public final class CrystalAuraReallyWorldData {
    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final CrystalAuraReallyWorldData INSTANCE = new CrystalAuraReallyWorldData();

    private int count = -1;
    private int total = -1;
    private int limit = -1;
    private PlayerEntity player;
    private Object obj;
    private int serverSlot = -1;

    private CrystalAuraReallyWorldData() {
    }

    public static CrystalAuraReallyWorldData getINSTANCE() {
        return INSTANCE;
    }

    private void reset() {
        this.count = this.total = this.limit = -1;
        this.player = null;
        this.obj = null;
    }

    public void update() {
        update(this);
    }

    public boolean isValid(Object owner, Object nextOwner) {
        if (owner != null && nextOwner != null && this.obj == owner && mc.player != null && mc.player == this.player) {
            this.obj = nextOwner;
            return true;
        }
        return false;
    }

    public boolean isValid(Object owner, int index, boolean flag) {
        if (owner != null && mc.player != null && mc.interactionManager != null && index >= 0 && index <= 8) {
            if (this.player != mc.player) {
                this.reset();
            }
            int size = mc.player.getInventory().getSelectedSlot();
            int width = this.serverSlot;
            if (this.obj == null) {
                this.count = size;
            }
            this.obj = owner;
            this.player = mc.player;
            this.total = index;
            boolean active = size != index || width != index;
            if (active) {
                this.limit = mc.player.age;
                select(index);
            }
            return !flag || mc.player.age > this.limit;
        }
        return false;
    }

    public void update(Object owner) {
        if (owner != null && this.obj == owner) {
            if (this.count != -1
                    && mc.player != null
                    && mc.player == this.player
                    && mc.interactionManager != null
                    && mc.player.getInventory().getSelectedSlot() == this.total
                    && this.count != this.total) {
                select(this.count);
            }
            this.reset();
        }
    }

    public boolean isCountValid(int index, boolean flag) {
        return isValid(this, index, flag);
    }

    private void select(int index) {
        if (mc.player.getInventory().getSelectedSlot() != index) {
            mc.player.getInventory().setSelectedSlot(index);
        }
        if (this.serverSlot != index) {
            InventoryUtils.selectSlotSilent(index);
            this.serverSlot = index;
        }
    }

    public boolean isValid(Object owner) {
        return this.obj == owner && mc.player != null && mc.player == this.player;
    }
}

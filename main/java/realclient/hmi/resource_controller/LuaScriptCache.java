package realclient.hmi.resource_controller;

import realclient.hmi.LuaTestHMI;
import realclient.hmi.classes.KeyBindManager;
import realclient.hmi.patricles.Particle;
import realclient.hmi.patricles.ParticleManager;
import realclient.hmi.patricles.Texture;
import realclient.hmi.resource_controller.LuaScriptManager;
import realclient.hmi.script_wrappers.C;
import realclient.hmi.script_wrappers.Easings;
import realclient.hmi.script_wrappers.I;
import realclient.hmi.script_wrappers.JSItems;
import realclient.hmi.script_wrappers.JSTags;
import realclient.hmi.script_wrappers.M;
import realclient.hmi.script_wrappers.P;
import realclient.hmi.script_wrappers.S;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import net.minecraft.util.Hand;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.ToastManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.jse.CoerceJavaToLua;

public class LuaScriptCache {
    public static int swingSpeed = 9;
    private final Globals globals;
    private final LuaValue chunk;
    private boolean canRun = true;
    private final M mInstance = new M();
    private final I iInstance = new I();
    private final Texture textureInstance = new Texture();
    private final JSItems jsItemsInstance = new JSItems();
    private final JSTags jsTagsInstance = new JSTags();
    private final P pInstance = new P();
    private final Easings easingsInstance = new Easings();
    private final KeyBindManager keyBindManagerInstance = new KeyBindManager();
    private final S sInstance = new S();
    private final C cInstance = new C();
    private final ParticleManager particleManagerInstance = new ParticleManager();
    private final IdentityLuaValue matricesValue = new IdentityLuaValue();
    private final IdentityLuaValue registryValue = new IdentityLuaValue();
    private final IdentityLuaValue itemValue = new IdentityLuaValue();
    private final IdentityLuaValue playerValue = new IdentityLuaValue();
    private final IdentityLuaValue handValue = new IdentityLuaValue();
    private final IdentityLuaValue particlesValue = new IdentityLuaValue();
    private final IdentityLuaValue renderAsBlockValue = new IdentityLuaValue();

    public LuaScriptCache(String sourceCode) throws IOException {
        this.globals = LuaScriptManager.getInstance().sharedGlobals;
        this.globals.set("M", FastLuaObject.of(this.mInstance));
        this.globals.set("I", FastLuaObject.of(this.iInstance));
        this.globals.set("Texture", CoerceJavaToLua.coerce((Object)this.textureInstance));
        this.globals.set("Items", FastLuaObject.of(this.jsItemsInstance));
        this.globals.set("Tags", FastLuaObject.of(this.jsTagsInstance));
        this.globals.set("P", FastLuaObject.of(this.pInstance));
        this.globals.set("Easings", FastLuaObject.of(this.easingsInstance));
        this.globals.set("KeyBindManager", CoerceJavaToLua.coerce((Object)this.keyBindManagerInstance));
        this.globals.set("S", CoerceJavaToLua.coerce((Object)this.sInstance));
        this.globals.set("C", CoerceJavaToLua.coerce((Object)this.cInstance));
        this.globals.set("particleManager", CoerceJavaToLua.coerce((Object)this.particleManagerInstance));
        this.globals.set("swingSpeed", (LuaValue)LuaValue.valueOf((int)swingSpeed));
        this.chunk = this.globals.load(sourceCode);
    }

    private static final LuaValue KEY_matrices = LuaValue.valueOf("matrices");
    private static final LuaValue KEY_bl = LuaValue.valueOf("bl");
    private static final LuaValue KEY_registry = LuaValue.valueOf("registry");
    private static final LuaValue KEY_swingProgress = LuaValue.valueOf("swingProgress");
    private static final LuaValue KEY_offHandSwingProgress = LuaValue.valueOf("offHandSwingProgress");
    private static final LuaValue KEY_mainHandSwingProgress = LuaValue.valueOf("mainHandSwingProgress");
    private static final LuaValue KEY_item = LuaValue.valueOf("item");
    private static final LuaValue KEY_player = LuaValue.valueOf("player");
    private static final LuaValue KEY_hand = LuaValue.valueOf("hand");
    private static final LuaValue KEY_mainHand = LuaValue.valueOf("mainHand");
    private static final LuaValue KEY_deltaTime = LuaValue.valueOf("deltaTime");
    private static final LuaValue KEY_equipProgress = LuaValue.valueOf("equipProgress");
    private static final LuaValue KEY_mainHandSwitchEvent = LuaValue.valueOf("mainHandSwitchEvent");
    private static final LuaValue KEY_offHandSwitchEvent = LuaValue.valueOf("offHandSwitchEvent");
    private static final LuaValue KEY_swingOHand = LuaValue.valueOf("swingOHand");
    private static final LuaValue KEY_swingMHand = LuaValue.valueOf("swingMHand");
    private static final LuaValue KEY_interact = LuaValue.valueOf("interact");
    private static final LuaValue KEY_blockBreaking = LuaValue.valueOf("blockBreaking");
    private static final LuaValue KEY_particles = LuaValue.valueOf("particles");
    private static final LuaValue KEY_renderAsBlock = LuaValue.valueOf("renderAsBlock");
    private static final LuaValue KEY_hmiMainX = LuaValue.valueOf("hmiMainX");
    private static final LuaValue KEY_hmiMainY = LuaValue.valueOf("hmiMainY");
    private static final LuaValue KEY_hmiMainZ = LuaValue.valueOf("hmiMainZ");
    private static final LuaValue KEY_hmiOffX = LuaValue.valueOf("hmiOffX");
    private static final LuaValue KEY_hmiOffY = LuaValue.valueOf("hmiOffY");
    private static final LuaValue KEY_hmiOffZ = LuaValue.valueOf("hmiOffZ");
    private static final LuaValue KEY_hmiSwingStyle = LuaValue.valueOf("hmiSwingStyle");
    private static final LuaValue KEY_hmiMode = LuaValue.valueOf("hmiMode");
    private static final LuaValue KEY_hmiCrit = LuaValue.valueOf("hmiCrit");
    private static final LuaValue KEY_hmiInspectKey = LuaValue.valueOf("hmiInspectKey");

    /** Результат последнего пересчёта скрипта в покое для одной руки: матрицы, которые скрипт домножил к стеку. */
    private static final class IdleSlot {
        final org.joml.Matrix4f deltaPosition = new org.joml.Matrix4f();
        final org.joml.Matrix3f deltaNormal = new org.joml.Matrix3f();
        final org.joml.Matrix4f beforePosition = new org.joml.Matrix4f();
        final org.joml.Matrix3f beforeNormal = new org.joml.Matrix3f();
        long lastRunNanos;
        float accumulatedDelta;
        boolean valid;
        Object item;
        Object hand;
    }

    private final IdleSlot[] idleSlots = {new IdleSlot(), new IdleSlot()};

    public void execute(MatrixStack matrices, boolean bl, HashMap<String, Object> registry, float swingProgress, ItemStack item, AbstractClientPlayerEntity player, Hand hand, boolean mainHand, float deltaTime, float equipProgress, float mainHandSwingProgress, float offHandSwingProgress, boolean mainHandSwitchEvent, boolean offHandSwitchEvent, boolean swingMHand, boolean swingOHand, boolean interact, boolean blockBreaking, List<Particle> particles) {
        if (!this.canRun) {
            return;
        }
        float hz = realclient.module.impl.visuals.LivingHands.getScriptHz();
        IdleSlot slot = this.idleSlots[mainHand ? 0 : 1];
        slot.accumulatedDelta += deltaTime;
        boolean idle = hz < 239.5F && swingProgress == 0.0F && mainHandSwingProgress == 0.0F && offHandSwingProgress == 0.0F
                && equipProgress == 0.0F && !mainHandSwitchEvent && !offHandSwitchEvent && !swingMHand && !swingOHand
                && !interact && !blockBreaking && !player.isUsingItem() && slot.item == item && slot.hand == hand;
        long now = System.nanoTime();
        if (idle && slot.valid && now - slot.lastRunNanos < (long) (1.0E9F / hz)) {
            MatrixStack.Entry top = matrices.peek();
            top.getPositionMatrix().mul(slot.deltaPosition);
            top.getNormalMatrix().mul(slot.deltaNormal);
            return;
        }
        MatrixStack.Entry before = matrices.peek();
        if (idle) {
            slot.beforePosition.set(before.getPositionMatrix());
            slot.beforeNormal.set(before.getNormalMatrix());
            deltaTime = slot.accumulatedDelta;
        }
        slot.accumulatedDelta = 0.0F;
        slot.item = item;
        slot.hand = hand;
        slot.valid = false;
        try {
            this.globals.set(KEY_matrices, this.matricesValue.get(matrices));
            this.globals.set(KEY_bl, (LuaValue)LuaValue.valueOf((boolean)bl));
            this.globals.set(KEY_registry, this.registryValue.get(registry));
            this.globals.set(KEY_swingProgress, (LuaValue)LuaValue.valueOf((double)swingProgress));
            this.globals.set(KEY_offHandSwingProgress, (LuaValue)LuaValue.valueOf((double)offHandSwingProgress));
            this.globals.set(KEY_mainHandSwingProgress, (LuaValue)LuaValue.valueOf((double)mainHandSwingProgress));
            this.globals.set(KEY_item, this.itemValue.get(item));
            this.globals.set(KEY_player, this.playerValue.get(player));
            this.globals.set(KEY_hand, this.handValue.get(hand));
            this.globals.set(KEY_mainHand, (LuaValue)LuaValue.valueOf((boolean)mainHand));
            this.globals.set(KEY_deltaTime, (LuaValue)LuaValue.valueOf((double)deltaTime));
            this.globals.set(KEY_equipProgress, (LuaValue)LuaValue.valueOf((double)equipProgress));
            this.globals.set(KEY_mainHandSwitchEvent, (LuaValue)LuaValue.valueOf((boolean)mainHandSwitchEvent));
            this.globals.set(KEY_offHandSwitchEvent, (LuaValue)LuaValue.valueOf((boolean)offHandSwitchEvent));
            this.globals.set(KEY_swingOHand, (LuaValue)LuaValue.valueOf((boolean)swingOHand));
            this.globals.set(KEY_swingMHand, (LuaValue)LuaValue.valueOf((boolean)swingMHand));
            this.globals.set(KEY_interact, (LuaValue)LuaValue.valueOf((boolean)interact));
            this.globals.set(KEY_blockBreaking, (LuaValue)LuaValue.valueOf((boolean)blockBreaking));
            this.globals.set(KEY_particles, this.particlesValue.get(particles));
            this.globals.set(KEY_renderAsBlock, this.renderAsBlockValue.get(LuaTestHMI.renderAsBlock));
            this.globals.set(KEY_hmiMainX, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getMainX()));
            this.globals.set(KEY_hmiMainY, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getMainY()));
            this.globals.set(KEY_hmiMainZ, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getMainZ()));
            this.globals.set(KEY_hmiOffX, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getOffX()));
            this.globals.set(KEY_hmiOffY, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getOffY()));
            this.globals.set(KEY_hmiOffZ, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getOffZ()));
            this.globals.set(KEY_hmiSwingStyle, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getSwingStyle()));
            this.globals.set(KEY_hmiMode, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getAnimationMode()));
            this.globals.set(KEY_hmiCrit, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getCrit()));
            this.globals.set(KEY_hmiInspectKey, LuaValue.valueOf(realclient.module.impl.visuals.LivingHands.getInspectKey()));
            this.chunk.call();
            if (idle) {
                MatrixStack.Entry after = matrices.peek();
                if (after == before) {
                    slot.deltaPosition.set(slot.beforePosition).invert().mul(after.getPositionMatrix());
                    slot.deltaNormal.set(slot.beforeNormal).invert().mul(after.getNormalMatrix());
                    slot.lastRunNanos = now;
                    slot.valid = Float.isFinite(slot.deltaPosition.m00()) && Float.isFinite(slot.deltaPosition.m30())
                            && Float.isFinite(slot.deltaNormal.m00());
                }
            }
        }
        catch (Exception e) {
            System.err.println("[HoldMyItems] Lua runtime error: " + e.getMessage());
            SystemToast.show(MinecraftClient.getInstance().getToastManager(), SystemToast.Type.PACK_LOAD_FAILURE, Text.of("HMI Lua Runtime error!"), Text.of(e.getMessage()));
            this.canRun = false;
        }
    }

    private static final class IdentityLuaValue {
        private Object identity;
        private LuaValue value = LuaValue.NIL;
        private boolean initialized;

        private LuaValue get(Object next) {
            if (!initialized || identity != next) {
                identity = next;
                value = CoerceJavaToLua.coerce(next);
                initialized = true;
            }
            return value;
        }
    }
}

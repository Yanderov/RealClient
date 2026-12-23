package realclient.module.impl.combat.newreleon;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.api.Category;
import realclient.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWCameraPositionEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWChunkOcclusionEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWInputEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWPacketEvent;
import realclient.module.impl.combat.newreleon.setting.NEWBooleanSetting;
import realclient.module.impl.combat.newreleon.setting.NEWNumberSetting;

public final class NEWFreeCam extends NEWModule {
    private static final int NEW_FAKE_PLAYER_ENTITY_ID = -81374659;
    private static NEWFreeCam instance;

    private final NEWNumberSetting speedSetting = register(new NEWNumberSetting("Скорость", "Скорость свободной камеры.", 2.0, 0.5, 5.0, 0.1));
    private final NEWBooleanSetting freezeSetting = register(new NEWBooleanSetting("Заморозить", "Остановить игрока на месте.", false));

    public Vec3d pos;
    public Vec3d prevPos;
    private OtherClientPlayerEntity fakePlayerEntity;

    public NEWFreeCam() {
        super("Free Cam", "Свободная камера, отделённая от игрока.", Category.PLAYER);
        this.displayName = "Свободная Камера";
        instance = this;
    }

    public static boolean isActive() {
        return instance != null && instance.isEnabled();
    }

    public static NEWFreeCam getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        super.onEnable();
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d cameraPos = client.gameRenderer != null && client.gameRenderer.getCamera() != null
                ? client.gameRenderer.getCamera().getCameraPos()
                : client.player != null ? client.player.getEyePos() : Vec3d.ZERO;
        prevPos = pos = isFinite(cameraPos) ? cameraPos : Vec3d.ZERO;
        spawnFakePlayerEntity(client);
    }

    @Override
    public void onDisable() {
        resetRuntimeState();
        removeFakePlayerEntity(MinecraftClient.getInstance());
        super.onDisable();
    }

    @NEWSubscribeEvent
    private void onPacket(NEWPacketEvent event) {
        if (realclient.bots.BotContext.background()) return;
        if (event.getPacket() instanceof PlayerMoveC2SPacket && freezeSetting.getValue()) {
            event.setCancelled(true);
        } else if (event.getPacket() instanceof PlayerRespawnS2CPacket || event.getPacket() instanceof GameJoinS2CPacket) {
            setEnabled(false);
        }
    }

    @NEWSubscribeEvent
    private void onInput(NEWInputEvent event) {
        if (realclient.bots.BotContext.background()) return;
        if (pos == null) return;
        float speed = speedSetting.getFloat();
        double[] motion = NEWMoveUtil.calculateDirection(event.forward(), event.sideways(), speed);
        prevPos = pos;
        pos = pos.add(motion[0], event.getInput().jump() ? speed : event.getInput().sneak() ? -speed : 0.0D, motion[1]);
        event.inputNone();
    }

    @NEWSubscribeEvent
    private void onCameraPosition(NEWCameraPositionEvent event) {
        if (realclient.bots.BotContext.background()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isFinite(prevPos) || !isFinite(pos)) {
            Vec3d fallback = isFinite(event.getPos()) ? event.getPos() : client.player != null ? client.player.getEyePos() : Vec3d.ZERO;
            prevPos = fallback;
            pos = fallback;
        }
        if (isFinite(pos)) {
            float tickDelta = client.getRenderTickCounter() != null
                    ? MathHelper.clamp(client.getRenderTickCounter().getTickProgress(false), 0.0F, 1.0F)
                    : 1.0F;
            event.setPos(prevPos.lerp(pos, tickDelta));
        }
        if (client.options != null) client.options.setPerspective(Perspective.FIRST_PERSON);
    }

    @NEWSubscribeEvent
    private void onChunkOcclusion(NEWChunkOcclusionEvent event) {
        if (realclient.bots.BotContext.background()) return;
        event.setCancelled(true);
    }

    public boolean hasDetachedCameraState() {
        return isFinite(pos) || isFinite(prevPos) || fakePlayerEntity != null;
    }

    public void resetRuntimeState() {
        pos = null;
        prevPos = null;
    }

    private void spawnFakePlayerEntity(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        removeFakePlayerEntity(client);
        GameProfile profile = new GameProfile(UUID.randomUUID(), resolveProfileName(client.player.getGameProfile()));
        OtherClientPlayerEntity fake = new OtherClientPlayerEntity(client.world, profile);
        fake.setId(NEW_FAKE_PLAYER_ENTITY_ID);
        fake.copyPositionAndRotation(client.player);
        fake.setYaw(client.player.getYaw());
        fake.setPitch(client.player.getPitch());
        fake.setHeadYaw(client.player.getHeadYaw());
        fake.setSprinting(client.player.isSprinting());
        fake.setSneaking(client.player.isSneaking());
        fake.setPose(client.player.getPose());
        fake.setHealth(client.player.getHealth());
        fake.setAbsorptionAmount(client.player.getAbsorptionAmount());
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            fake.getInventory().setStack(i, client.player.getInventory().getStack(i).copy());
        }
        fake.getInventory().setSelectedSlot(client.player.getInventory().getSelectedSlot());
        client.world.addEntity(fake);
        fakePlayerEntity = fake;
    }

    private void removeFakePlayerEntity(MinecraftClient client) {
        if (client.world != null) {
            client.world.removeEntity(NEW_FAKE_PLAYER_ENTITY_ID, Entity.RemovalReason.DISCARDED);
            if (fakePlayerEntity != null && fakePlayerEntity.getId() != NEW_FAKE_PLAYER_ENTITY_ID) {
                client.world.removeEntity(fakePlayerEntity.getId(), Entity.RemovalReason.DISCARDED);
            }
        }
        if (fakePlayerEntity != null) fakePlayerEntity.discard();
        fakePlayerEntity = null;
    }

    private boolean isFinite(Vec3d vec) {
        return vec != null && Double.isFinite(vec.x) && Double.isFinite(vec.y) && Double.isFinite(vec.z);
    }

    private String resolveProfileName(GameProfile profile) {
        Object value = invokeProfileMethod(profile, "name");
        if (!(value instanceof String)) value = invokeProfileMethod(profile, "getName");
        return value instanceof String name ? name : "FreeCam";
    }

    private Object invokeProfileMethod(GameProfile profile, String methodName) {
        try {
            return GameProfile.class.getMethod(methodName).invoke(profile);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }
}

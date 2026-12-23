package realclient.module.impl.visuals;

import java.util.UUID;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.AttackEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;

@IModule(name = "HitSound", description = "Звук при ударе", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class HitSound extends Module {

    private static final float HIT_SOUND_MULTIPLIER = 6.0f;
    private static final float TOTEM_SOUND_MULTIPLIER = 1.0f;
    private static final float HIT_SOUND_PITCH = 1.08f;
    private static final float TOTEM_SOUND_PITCH = 1.0f;
    private static final long TOTEM_LINK_MS = 5000L;

    private static final SoundEvent MOAN_1 = SoundEvent.of(Identifier.of("realclient", "moan1"));
    private static final SoundEvent MOAN_2 = SoundEvent.of(Identifier.of("realclient", "moan2"));
    private static final SoundEvent MOAN_3 = SoundEvent.of(Identifier.of("realclient", "moan3"));
    private static final SoundEvent MOAN_4 = SoundEvent.of(Identifier.of("realclient", "moan4"));
    private static final SoundEvent METALLIC = SoundEvent.of(Identifier.of("realclient", "metallic"));
    private static final SoundEvent CRIME = SoundEvent.of(Identifier.of("realclient", "crime"));
    private static final SoundEvent KILL_KOLOKOLNIA = SoundEvent.of(Identifier.of("realclient", "kolokolnia_kill"));
    private static final SoundEvent KILL_LEGO = SoundEvent.of(Identifier.of("realclient", "lego_breaking"));
    private static final SoundEvent KILL_METAL_PIPE = SoundEvent.of(Identifier.of("realclient", "metal_pipe"));
    private static final SoundEvent TOTEM_POP_ENEMY = SoundEvent.of(Identifier.of("realclient", "playerping"));
    private static final SoundEvent TOTEM_POP_SELF = SoundEvent.of(Identifier.of("realclient", "welcome"));

    private static final java.util.Map<String, SoundEvent> EXTRA_SOUNDS = buildExtraSounds();

    private static java.util.Map<String, SoundEvent> buildExtraSounds() {
        java.util.Map<String, SoundEvent> map = new java.util.LinkedHashMap<>();
        put(map, "UwU", "hitsounds.uwu");
        put(map, "Bonk", "hitsounds.bonk");
        put(map, "Marker", "hitsounds.marker");
        put(map, "Blip", "don_blip");
        put(map, "Blip 2", "don_blip2");
        put(map, "Bodysplat", "don_bodysplat");
        put(map, "CoD", "don_cod");
        put(map, "CSS", "don_css");
        put(map, "HL2", "don_hl2");
        put(map, "ICQ", "don_icq");
        put(map, "Kaban", "don_kaban");
        put(map, "Neverlose", "don_neverlose");
        put(map, "Pickup", "don_pickup");
        put(map, "Pickup 2", "don_pickup2");
        put(map, "Quake", "don_quake");
        put(map, "Stalker", "don_stalker");
        put(map, "Steam", "don_steam");
        put(map, "Toolbox", "don_toolbox");
        put(map, "VK", "don_vk");
        put(map, "Warning", "don_warning");
        put(map, "WhatsApp", "don_whatsapp");
        put(map, "Frag SFX", "don_fragsfx");
        put(map, "Frag Strike", "don_frag_strike");
        put(map, "Frag Totem", "don_frag_totem");
        put(map, "Kawaii", "don_kawaii");
        put(map, "Nya", "don_nya");
        put(map, "Datebayo", "don_datebayo");
        put(map, "Strike SFX 2", "don_strikesf2");
        put(map, "Strike SFX 5", "don_strikesf5");
        put(map, "Tab (GUI)", "switchcategory");
        return map;
    }

    private static void put(java.util.Map<String, SoundEvent> map, String name, String id) {
        map.put(name, SoundEvent.of(Identifier.of("realclient", id)));
    }

    private static String[] hitSoundModes() {
        java.util.List<String> modes = new java.util.ArrayList<>(java.util.List.of("Moan", "Metallic", "Crime"));
        modes.addAll(EXTRA_SOUNDS.keySet());
        modes.add("Off");
        return modes.toArray(new String[0]);
    }

    public final ModeSetting type = new ModeSetting("Тип звука", "Moan", hitSoundModes());
    public final SliderSetting volume = new SliderSetting("Громкость", 80.0, 0.0, 100.0, 1.0);

    public final BooleanSetting killSoundEnabled = new BooleanSetting("Звук убийства", true);
    public final ModeSetting killSoundType = new ModeSetting("Тип звука убийства",
            "Kolokolnia", "Kolokolnia", "Lego", "Metal Pipe", "Random")
            .hidden(() -> !killSoundEnabled.get());
    public final SliderSetting killVolume = new SliderSetting("Громкость убийства", 80.0, 0.0, 100.0, 1.0)
            .hidden(() -> !killSoundEnabled.get());

    public final BooleanSetting enemyTotemVoice = new BooleanSetting("Озвучка снесения тотема", true);
    public final BooleanSetting selfTotemVoice = new BooleanSetting("Озвучка потери тотема", true);
    public final SliderSetting totemVolume = new SliderSetting("Громкость тотема", 90.0, 0.0, 100.0, 1.0);

    private int moanIndex = 1;
    private UUID lastAttackedPlayerId;
    private long lastAttackedPlayerAt;
    private SoundInstance lastHitSound;
    private SoundInstance lastTotemSound;
    private final SoundInstance[] selectionPreviewSounds = new SoundInstance[2];
    private String observedHitSoundType;

    private static final long KILL_TIMEOUT_MS = 6000L;
    private static final long UNLOAD_KILL_WINDOW_MS = 2500L;
    private static final double UNLOAD_KILL_RANGE_SQ = 49.0;

    private LivingEntity lastTarget;
    private boolean waitingForDeath;
    private double lastTargetDistanceSq;
    private long killWindowStart;

    public HitSound() {
        this.addSettings(new Setting[]{type, volume, killSoundEnabled, killSoundType, killVolume,
                enemyTotemVoice, selfTotemVoice, totemVolume});
    }

    @Override
    public void onEnable() {
        observedHitSoundType = type.get();
        super.onEnable();
        previewSelectedHitSoundTwice();
    }

    @EventInit
    public void onAttackEntity(AttackEvent event) {
        onAttack(event.getTarget());
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (event.isSend()) return;
        if (mc.world == null) return;
        if (event.getPacket() instanceof EntityStatusS2CPacket statusPacket) {
            if (statusPacket.getStatus() == 35) {
                Entity entity = statusPacket.getEntity(mc.world);
                if (entity instanceof PlayerEntity player) {
                    onTotemPop(player);
                }
            }
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (!type.get().equals(observedHitSoundType)) {
            observedHitSoundType = type.get();
            previewSelectedHitSoundTwice();
        }
        checkKills();
    }

    private void checkKills() {
        if (!killSoundEnabled.get()) return;
        if (mc.player == null || mc.world == null) return;

        if (mc.player.getHealth() <= 0.0F) {
            resetKillState();
            return;
        }
        if (!waitingForDeath || lastTarget == null) return;

        if (System.currentTimeMillis() - killWindowStart >= KILL_TIMEOUT_MS) {
            resetKillState();
            return;
        }

        Entity byId = mc.world.getEntityById(lastTarget.getId());
        boolean stillLoaded = byId == lastTarget;

        if (stillLoaded) {
            lastTargetDistanceSq = mc.player.squaredDistanceTo(lastTarget);
            boolean confirmedKill = lastTarget.isDead()
                    || lastTarget.getHealth() <= 0.0F
                    || lastTarget.deathTime > 0;
            if (confirmedKill) {
                resetKillState();
                onKill();
            }
        } else {
            boolean diedOnUnload = byId == null
                    && lastTargetDistanceSq <= UNLOAD_KILL_RANGE_SQ
                    && (System.currentTimeMillis() - killWindowStart) < UNLOAD_KILL_WINDOW_MS;
            resetKillState();
            if (diedOnUnload) {
                onKill();
            }
        }
    }

    private void resetKillState() {
        lastTarget = null;
        waitingForDeath = false;
        lastTargetDistanceSq = 0.0;
    }

    private void onAttack(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return;
        if (mc.player == null) return;
        if (mc.player.getHealth() <= 0.0F) return;

        lastTarget = living;
        waitingForDeath = true;
        lastTargetDistanceSq = mc.player.squaredDistanceTo(living);
        killWindowStart = System.currentTimeMillis();

        if (entity instanceof PlayerEntity player) {
            lastAttackedPlayerId = player.getUuid();
            lastAttackedPlayerAt = System.currentTimeMillis();
        }

        if (mc.getSoundManager() == null) return;
        if (type.is("Off")) return;

        float vol = ((float) (double) volume.get() / 100.0f) * HIT_SOUND_MULTIPLIER;
        if (vol <= 0f) return;

        SoundEvent sound = resolveHitSound(true);
        playHitSound(sound, HIT_SOUND_PITCH, vol);
    }

    private void onKill() {
        if (!killSoundEnabled.get()) return;
        if (mc.getSoundManager() == null) return;

        float vol = ((float) (double) killVolume.get() / 100.0f) * HIT_SOUND_MULTIPLIER;
        if (vol <= 0f) return;

        SoundEvent sound;
        if (killSoundType.is("Random")) {
            int randomIndex = (int) (Math.random() * 3);
            sound = switch (randomIndex) {
                case 1 -> KILL_LEGO;
                case 2 -> KILL_METAL_PIPE;
                default -> KILL_KOLOKOLNIA;
            };
        } else {
            sound = switch (killSoundType.get()) {
                case "Lego" -> KILL_LEGO;
                case "Metal Pipe" -> KILL_METAL_PIPE;
                default -> KILL_KOLOKOLNIA;
            };
        }
        playHitSound(sound, 1.0f, vol);
    }

    private void onTotemPop(PlayerEntity poppedPlayer) {
        if (mc.getSoundManager() == null || mc.player == null || poppedPlayer == null) return;

        float vol = ((float) (double) totemVolume.get() / 100.0f) * TOTEM_SOUND_MULTIPLIER;
        if (vol <= 0f) return;

        if (poppedPlayer == mc.player || poppedPlayer.getUuid().equals(mc.player.getUuid())) {
            if (selfTotemVoice.get()) playTotemSound(TOTEM_POP_SELF, vol);
            return;
        }
        if (!enemyTotemVoice.get()) return;
        if (lastAttackedPlayerId == null || !lastAttackedPlayerId.equals(poppedPlayer.getUuid())) return;
        if (System.currentTimeMillis() - lastAttackedPlayerAt > TOTEM_LINK_MS) return;
        playTotemSound(TOTEM_POP_ENEMY, vol);
    }

    private SoundEvent resolveHitSound(boolean rotateMoan) {
        String name = type.get();
        SoundEvent extra = EXTRA_SOUNDS.get(name);
        if (extra != null) return extra;
        return switch (name) {
            case "Metallic" -> METALLIC;
            case "Crime" -> CRIME;
            default -> rotateMoan ? nextMoan() : MOAN_1;
        };
    }

    private SoundEvent nextMoan() {
        SoundEvent sound = switch (moanIndex) {
            case 2 -> MOAN_2;
            case 3 -> MOAN_3;
            case 4 -> MOAN_4;
            default -> MOAN_1;
        };
        if (++moanIndex > 4) moanIndex = 1;
        return sound;
    }

    private void playTotemSound(SoundEvent sound, float vol) {
        SoundInstance instance = PositionedSoundInstance.ui(sound, TOTEM_SOUND_PITCH, vol);
        if (lastTotemSound != null) mc.getSoundManager().stop(lastTotemSound);
        lastTotemSound = instance;
        mc.getSoundManager().play(instance);
    }

    private void playHitSound(SoundEvent sound, float pitch, float vol) {
        if (mc.getSoundManager() == null) return;
        SoundInstance instance = PositionedSoundInstance.ui(sound, pitch, vol);
        if (lastHitSound != null) mc.getSoundManager().stop(lastHitSound);
        lastHitSound = instance;
        mc.getSoundManager().play(instance);
    }

    private void previewSelectedHitSoundTwice() {
        if (mc.getSoundManager() == null) return;

        stopSelectionPreviewSounds();
        if (type.is("Off")) return;

        float vol = ((float) (double) volume.get() / 100.0f) * HIT_SOUND_MULTIPLIER;
        if (vol <= 0.0f) return;

        SoundEvent sound = resolveHitSound(false);

        for (int i = 0; i < selectionPreviewSounds.length; i++) {
            SoundInstance instance = PositionedSoundInstance.ui(sound, HIT_SOUND_PITCH, vol);
            selectionPreviewSounds[i] = instance;
            mc.getSoundManager().play(instance);
        }
    }

    private void stopSelectionPreviewSounds() {
        if (mc.getSoundManager() == null) return;
        for (int i = 0; i < selectionPreviewSounds.length; i++) {
            SoundInstance instance = selectionPreviewSounds[i];
            if (instance != null) {
                mc.getSoundManager().stop(instance);
                selectionPreviewSounds[i] = null;
            }
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        resetKillState();
        lastAttackedPlayerId = null;
        moanIndex = 1;
        observedHitSoundType = null;
        if (lastHitSound != null && mc.getSoundManager() != null) {
            mc.getSoundManager().stop(lastHitSound);
            lastHitSound = null;
        }
        if (lastTotemSound != null && mc.getSoundManager() != null) {
            mc.getSoundManager().stop(lastTotemSound);
            lastTotemSound = null;
        }
        stopSelectionPreviewSounds();
    }
}

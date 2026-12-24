package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.Channel;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.utils.sound.OpenAlReverb;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Skycore DynamicSurroundings port (iw + xl + xn/xo subsets): all settings with
 * decoded defaults, exact reverb BFS scan (sky rays, smoothing 0.5, decay
 * formula), exact DDA obstruction scan, default material sound-group lists,
 * liquid eye-fluid gains with 0.5 smoothing, and per-source OpenAL EFX
 * filtering (lowpass obstruction/liquid gains + shared EAX reverb send) via a
 * SoundSystem tick mixin. Footstep accents are queued from vanilla step sounds;
 * equip sounds trigger on held-item change; fireflies and rain splashes spawn
 * vanilla particles under the xo conditions. Ambient loop selection
 * (xn inspect/select pools are string-encrypted in Skycore) is reduced to
 * cave-ambient details; EFX is the faithful part.
 */
@IModule(name = "DynamicSurroundings", description = "Standalone Dynamic Surroundings audio, ambience and environment effects for 26.2", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class DynamicSurroundings extends Module {

    private static DynamicSurroundings instance;

    private static final Set<BlockSoundGroup> LOW_REVERB = Set.of(
            BlockSoundGroup.WOOD, BlockSoundGroup.GRASS, BlockSoundGroup.LILY_PAD, BlockSoundGroup.WOOL,
            BlockSoundGroup.SNOW, BlockSoundGroup.POWDER_SNOW, BlockSoundGroup.SLIME, BlockSoundGroup.HONEY,
            BlockSoundGroup.WET_GRASS, BlockSoundGroup.SWEET_BERRY_BUSH, BlockSoundGroup.CROP, BlockSoundGroup.STEM,
            BlockSoundGroup.VINE, BlockSoundGroup.NETHER_WART, BlockSoundGroup.ROOTS, BlockSoundGroup.SHROOMLIGHT,
            BlockSoundGroup.WEEPING_VINES, BlockSoundGroup.CAVE_VINES, BlockSoundGroup.SPORE_BLOSSOM, BlockSoundGroup.AZALEA,
            BlockSoundGroup.FLOWERING_AZALEA, BlockSoundGroup.MOSS_CARPET, BlockSoundGroup.FLOWERBED, BlockSoundGroup.MOSS_BLOCK,
            BlockSoundGroup.BIG_DRIPLEAF, BlockSoundGroup.SMALL_DRIPLEAF, BlockSoundGroup.AZALEA_LEAVES, BlockSoundGroup.SCULK_SENSOR,
            BlockSoundGroup.SCULK_CATALYST, BlockSoundGroup.SCULK, BlockSoundGroup.SCULK_VEIN, BlockSoundGroup.SCULK_SHRIEKER,
            BlockSoundGroup.MANGROVE_ROOTS, BlockSoundGroup.MUDDY_MANGROVE_ROOTS, BlockSoundGroup.MUD, BlockSoundGroup.MUD_BRICKS,
            BlockSoundGroup.PACKED_MUD, BlockSoundGroup.BAMBOO_WOOD, BlockSoundGroup.NETHER_WOOD, BlockSoundGroup.CHERRY_WOOD,
            BlockSoundGroup.CHERRY_LEAVES, BlockSoundGroup.CHISELED_BOOKSHELF, BlockSoundGroup.SPONGE, BlockSoundGroup.WET_SPONGE);

    private static final Set<BlockSoundGroup> HIGH_REVERB = Set.of(
            BlockSoundGroup.STONE, BlockSoundGroup.METAL, BlockSoundGroup.GLASS, BlockSoundGroup.BASALT,
            BlockSoundGroup.NETHER_BRICKS, BlockSoundGroup.BONE, BlockSoundGroup.NETHERITE, BlockSoundGroup.ANCIENT_DEBRIS,
            BlockSoundGroup.LODESTONE, BlockSoundGroup.GILDED_BLACKSTONE, BlockSoundGroup.AMETHYST_BLOCK, BlockSoundGroup.TUFF,
            BlockSoundGroup.CALCITE, BlockSoundGroup.DRIPSTONE_BLOCK, BlockSoundGroup.POINTED_DRIPSTONE, BlockSoundGroup.COPPER,
            BlockSoundGroup.DEEPSLATE, BlockSoundGroup.DEEPSLATE_BRICKS, BlockSoundGroup.DEEPSLATE_TILES, BlockSoundGroup.POLISHED_DEEPSLATE);

    private final BooleanSetting ambience = new BooleanSetting("Ambient Soundscapes", true);
    private final SliderSetting ambienceVolume = new SliderSetting("Ambience Volume", 0.75, 0.0, 1.0, 0.05)
            .hidden(() -> !ambience.get());
    private final BooleanSetting details = new BooleanSetting("Wildlife and Cave Sounds", true);
    private final BooleanSetting footsteps = new BooleanSetting("Footstep Accents", true);
    private final BooleanSetting equipped = new BooleanSetting("Equip Sounds", true);
    private final BooleanSetting fireflies = new BooleanSetting("Fireflies", true);
    private final BooleanSetting rainSplashes = new BooleanSetting("Rain Splashes", true);
    private final BooleanSetting liquid = new BooleanSetting("Liquid Filter", true);
    private final SliderSetting waterGain = new SliderSetting("Water Volume", 0.8, 0.0, 1.0, 0.01)
            .hidden(() -> !liquid.get());
    private final SliderSetting waterGainHF = new SliderSetting("Water High Frequencies", 0.3, 0.0, 1.0, 0.01)
            .hidden(() -> !liquid.get());
    private final SliderSetting lavaGain = new SliderSetting("Lava Volume", 0.5, 0.0, 1.0, 0.01)
            .hidden(() -> !liquid.get());
    private final SliderSetting lavaGainHF = new SliderSetting("Lava High Frequencies", 0.1, 0.0, 1.0, 0.01)
            .hidden(() -> !liquid.get());
    private final BooleanSetting reverb = new BooleanSetting("Reverb Filter", true);
    private final SliderSetting reverbPercent = new SliderSetting("Reverb Amount", 1.0, 0.0, 2.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting maxBlocks = new SliderSetting("Reverb Scan Blocks", 1024.0, 64.0, 4096.0, 1.0)
            .hidden(() -> !reverb.get());
    private final BooleanSetting checkSky = new BooleanSetting("Check Sky Access", true);
    private final StringSetting dimensions = new StringSetting("Dimension Reverb", "minecraft:the_nether;1.0", 2048);
    private final BooleanSetting defaultMaterials = new BooleanSetting("Default Material Lists", true);
    private final StringSetting lowBlocks = new StringSetting("Low Reverb Blocks", "", 8192);
    private final StringSetting highBlocks = new StringSetting("High Reverb Blocks", "", 8192);
    private final SliderSetting density = new SliderSetting("Reverb Density", 0.2, 0.0, 1.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting diffusion = new SliderSetting("Reverb Diffusion", 0.6, 0.0, 1.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting gain = new SliderSetting("Reverb Gain", 0.15, 0.0, 1.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting gainHF = new SliderSetting("Reverb High Frequencies", 0.8, 0.0, 1.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting minDecay = new SliderSetting("Minimum Decay Time", 0.1, 0.1, 20.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting decayHF = new SliderSetting("Decay High Frequency Ratio", 0.7, 0.1, 2.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting airAbsorptionHF = new SliderSetting("Air Absorption High Frequencies", 0.99, 0.892, 1.0, 0.001)
            .hidden(() -> !reverb.get());
    private final SliderSetting reflectionsGainBase = new SliderSetting("Reflections Gain Base", 0.05, 0.0, 3.16, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting reflectionsGainMultiplier = new SliderSetting("Reflections Gain Multiplier", 0.05, 0.0, 3.16, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting reflectionsDelayMultiplier = new SliderSetting("Reflections Delay Multiplier", 0.025, 0.0, 0.3, 0.001)
            .hidden(() -> !reverb.get());
    private final SliderSetting lateGainBase = new SliderSetting("Late Reverb Gain Base", 1.26, 0.0, 10.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting lateGainMultiplier = new SliderSetting("Late Reverb Gain Multiplier", 0.1, 0.0, 10.0, 0.01)
            .hidden(() -> !reverb.get());
    private final SliderSetting lateDelayMultiplier = new SliderSetting("Late Reverb Delay Multiplier", 0.01, 0.0, 0.1, 0.001)
            .hidden(() -> !reverb.get());
    private final BooleanSetting obstruction = new BooleanSetting("Obstruction Filter", true);
    private final SliderSetting obstructionStep = new SliderSetting("Obstruction Per Block", 0.1, 0.0, 1.0, 0.01)
            .hidden(() -> !obstruction.get());
    private final SliderSetting obstructionMax = new SliderSetting("Maximum Obstruction", 0.98, 0.0, 0.98, 0.01)
            .hidden(() -> !obstruction.get());
    private final StringSetting heavyBlocks = new StringSetting("Heavy Obstruction Blocks",
            "minecraft:black_wool,minecraft:blue_wool,minecraft:brown_wool,minecraft:cyan_wool,minecraft:gray_wool,minecraft:green_wool,minecraft:light_blue_wool,minecraft:light_gray_wool,minecraft:lime_wool,minecraft:magenta_wool,minecraft:orange_wool,minecraft:pink_wool,minecraft:purple_wool,minecraft:red_wool,minecraft:white_wool,minecraft:yellow_wool,minecraft:sponge,minecraft:wet_sponge", 4096);
    private final StringSetting ignoredEvents = new StringSetting("Ignored Sound Events",
            "minecraft:music.creative,minecraft:music.credits,minecraft:music.dragon,minecraft:music.end,minecraft:music.game,minecraft:music.menu,minecraft:music.nether.basalt_deltas,minecraft:music.nether.nether_wastes,minecraft:music.nether.soul_sand_valley,minecraft:music.nether.crimson_forest,minecraft:music.nether.warped_forest,minecraft:music.under_water,minecraft:music.overworld.deep_dark,minecraft:music.overworld.dripstone_caves,minecraft:music.overworld.frozen_peaks,minecraft:music.overworld.grove,minecraft:music.overworld.jagged_peaks,minecraft:music.overworld.jungle_and_forest,minecraft:music.overworld.lush_caves,minecraft:music.overworld.meadow,minecraft:music.overworld.old_growth_taiga,minecraft:music.overworld.snowy_slopes,minecraft:music.overworld.stony_peaks,minecraft:music.overworld.swamp,minecraft:ui.button.click,minecraft:ui.toast.challenge_complete,minecraft:ui.toast.in,minecraft:ui.toast.out", 4096);

    private final Map<SoundInstance, Float> obstructions = new HashMap<>();
    private Set<Identifier> ignored = Set.of();
    private Set<Identifier> highObstruction = Set.of();
    private Set<Identifier> lowReverb = Set.of();
    private Set<Identifier> highReverb = Set.of();
    private Map<Identifier, Float> dimensionBase = Map.of();

    private String previousIgnore = "";
    private String previousHeavy = "";
    private String previousLow = "";
    private String previousHigh = "";
    private String previousDimension = "";

    private int scanTicks;
    private int soundTicks;
    private float prevSky;
    private float prevRoom;
    private float prevDecay;
    private float liquidGain = 1.0F;
    private float liquidGainHF = 1.0F;
    private OpenAlReverb.ReverbValues reverbValues = OpenAlReverb.ReverbValues.off();

    // soundscape (xn subset) state
    private record Accent(SoundEvent event, Vec3d origin, float gain) {
    }

    private final ArrayDeque<Accent> queuedAccents = new ArrayDeque<>();
    private Item lastHeldItem;
    private net.minecraft.client.world.ClientWorld soundscapeWorld;

    // visuals (xo subset) state
    private record Firefly(Vec3d pos, long birth, long life) {
    }

    private final List<Firefly> flies = new ArrayList<>();
    private int visualsTicks;
    private net.minecraft.client.world.ClientWorld visualsWorld;
    private final Random visualsRandom = new Random();

    public DynamicSurroundings() {
        instance = this;
        addSettings(ambience, ambienceVolume, details, footsteps, equipped, fireflies, rainSplashes, liquid,
                waterGain, waterGainHF, lavaGain, lavaGainHF, reverb, reverbPercent, maxBlocks, checkSky,
                dimensions, defaultMaterials, lowBlocks, highBlocks, density, diffusion, gain, gainHF,
                minDecay, decayHF, airAbsorptionHF, reflectionsGainBase, reflectionsGainMultiplier,
                reflectionsDelayMultiplier, lateGainBase, lateGainMultiplier, lateDelayMultiplier,
                obstruction, obstructionStep, obstructionMax, heavyBlocks, ignoredEvents);
        refreshLists();
    }

    public static DynamicSurroundings getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        resetWorld();
        refreshLists();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        OpenAlReverb.release();
        resetWorld();
        super.onDisable();
    }

    private void resetWorld() {
        obstructions.clear();
        queuedAccents.clear();
        flies.clear();
        lastHeldItem = null;
        scanTicks = 0;
        soundTicks = 0;
        liquidGain = 1.0F;
        liquidGainHF = 1.0F;
        prevSky = 0.0F;
        prevRoom = 0.0F;
        prevDecay = 0.0F;
        reverbValues = OpenAlReverb.ReverbValues.off();
    }

    @EventInit
    public void onTick(EventUpdate event) {
        refreshLists();
        if (mc.world == null || mc.player == null) {
            resetWorld();
            return;
        }

        if (!liquid.get()) {
            liquidGainHF = 1.0F;
            liquidGain = 1.0F;
        } else {
            updateLiquidGain();
        }

        if (!reverb.get()) {
            reverbValues = OpenAlReverb.ReverbValues.off();
            scanTicks = 0;
        } else {
            int previous = scanTicks;
            scanTicks = previous + 1;
            if (previous == 20) {
                scanTicks = 0;
                scanReverb(mc);
            }
        }

        if (!obstruction.get()) {
            obstructions.clear();
        }

        tickSoundscape(mc, ambience.get(), ambienceVolume.get().floatValue(), details.get(), footsteps.get(), equipped.get());
        tickVisuals(mc, fireflies.get(), rainSplashes.get());
    }

    private void updateLiquidGain() {
        if (mc.player == null || mc.world == null) return;
        var fluid = mc.world.getFluidState(BlockPos.ofFloored(mc.player.getEyePos()));
        float targetGain;
        float targetHF;
        if (fluid.isIn(FluidTags.WATER)) {
            targetGain = waterGain.get().floatValue();
            targetHF = waterGainHF.get().floatValue();
        } else if (fluid.isIn(FluidTags.LAVA)) {
            targetGain = lavaGain.get().floatValue();
            targetHF = lavaGainHF.get().floatValue();
        } else {
            targetGain = 1.0F;
            targetHF = 1.0F;
        }
        liquidGain = clamp((liquidGain + targetGain) * 0.5F, 0.0F, 1.0F);
        liquidGainHF = clamp((liquidGainHF + targetHF) * 0.5F, 0.0F, 1.0F);
    }

    // ---- sound application (SoundSystem mixin entry points) ----

    public void onSoundTick(Map<SoundInstance, Channel.SourceManager> sources) {
        if (!enable || sources == null) return;
        soundTicks++;
        obstructions.keySet().retainAll(sources.keySet());

        Set<Integer> activePointers = new HashSet<>();
        for (Map.Entry<SoundInstance, Channel.SourceManager> entry : List.copyOf(sources.entrySet())) {
            SoundInstance sound = entry.getKey();
            Channel.SourceManager manager = entry.getValue();
            if (manager == null || manager.isStopped() || sound == null) continue;
            try {
                manager.run(source -> activePointers.add(
                        ((realclient.mixin.SoundSourceAccessor) (Object) source).realclient$getPointer()));
            } catch (Throwable ignored) {
            }
            Identifier id = sound.getId();
            if (id != null && ignored.contains(id)) continue;

            if (obstruction.get()
                    && sound.getAttenuationType() == SoundInstance.AttenuationType.LINEAR
                    && !sound.isRelative()) {
                float previous = obstructions.getOrDefault(sound, 0.0F);
                float scanned = scanObstruction(mc, sound);
                obstructions.put(sound, (previous * 3.0F + scanned) * 0.25F);
            }
            apply(sound, manager);
        }
        OpenAlReverb.prune(activePointers);
    }

    public void onSoundStarted(SoundInstance sound, Channel.SourceManager manager) {
        if (!enable || sound == null) return;
        onVanillaSound(sound);
        if (manager != null && !manager.isStopped()) {
            apply(sound, manager);
        }
    }

    private void apply(SoundInstance sound, Channel.SourceManager manager) {
        Identifier id = sound.getId();
        if (id != null && ignored.contains(id)) return;

        boolean relative = sound.isRelative();
        float gainValue = (liquid.get() && !relative) ? liquidGain : 1.0F;
        float gainHFValue = (liquid.get() && !relative) ? liquidGainHF : 1.0F;
        float obstructionValue = obstruction.get() ? obstructions.getOrDefault(sound, 0.0F) : 0.0F;
        gainValue *= 1.0F - obstructionValue;
        gainHFValue *= 1.0F - (float) Math.sqrt(obstructionValue);

        boolean reverbSend = !relative && reverb.get() && reverbPercent.get() > 0.0
                && reverbValues.enabled()
                && (reverbValues.reflectionsDelay() > 0.0F || reverbValues.lateDelay() > 0.0F);
        OpenAlReverb.SourceValues values = new OpenAlReverb.SourceValues(
                clamp(gainValue, 0.0F, 1.0F), clamp(gainHFValue, 0.0F, 1.0F), reverbSend, relative);
        float volumeGain = values.gain();
        try {
            manager.run(source -> {
                int pointer = ((realclient.mixin.SoundSourceAccessor) (Object) source).realclient$getPointer();
                OpenAlReverb.apply(pointer, values, reverbValues);
                // Fallback when EFX is unavailable on this device: plain volume gain.
                if (!OpenAlReverb.ready()) {
                    source.setVolume(volumeGain);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    // ---- scans ----

    private void scanReverb(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) return;
        int limit = maxBlocks.get().intValue();
        BlockPos eyePos = BlockPos.ofFloored(client.player.getEyePos());
        Random random = new Random();

        int skyHits = 0;
        if (checkSky.get()) {
            if (hasSky(client, eyePos)) skyHits++;
            for (Direction direction : Direction.values()) {
                if (direction.getAxis().isVertical()) continue;
                BlockPos probe = eyePos.offset(direction, random.nextInt(5) + 5);
                if (hasSky(client, probe)) skyHits++;
                if (hasSky(client, probe.up(5))) skyHits++;
            }
            if (skyHits >= 5) {
                prevSky = 0.0F;
                prevRoom = 0.0F;
                prevDecay = 0.0F;
                reverbValues = OpenAlReverb.ReverbValues.off();
                return;
            }
        }

        Set<BlockPos> visited = new HashSet<>();
        Set<BlockPos> frontierSet = new HashSet<>();
        List<BlockPos> frontier = new ArrayList<>();
        frontier.add(eyePos);
        frontierSet.add(eyePos);
        double low = 0.0;
        double high = 0.0;
        double other = 0.0;
        int iterations = 0;

        while (iterations < limit && !frontier.isEmpty()) {
            BlockPos pos = frontier.remove(random.nextInt(frontier.size()));
            frontierSet.remove(pos);
            visited.add(pos);
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.offset(direction);
                if (!client.world.isChunkLoaded(next)) continue;
                BlockState state = client.world.getBlockState(next);
                Identifier blockId = Registries.BLOCK.getId(state.getBlock());
                if (!state.isOpaque()) {
                    if (!visited.contains(next) && frontierSet.add(next)) {
                        frontier.add(next);
                    }
                    if (state.isAir() || !state.getFluidState().isEmpty()) continue;
                }
                if (isLow(state, blockId)) {
                    low += 1.0;
                } else if (isHigh(state, blockId)) {
                    high += 1.0;
                } else {
                    other += 1.0;
                }
            }
            iterations++;
        }

        Identifier dimensionId = client.world.getRegistryKey().getValue();
        float room = dimensionBase.getOrDefault(dimensionId, 0.0F);
        double sum = low + high + other;
        if (sum > 0.0) {
            room += (float) ((high - low) / sum);
        }
        room = clamp(room, 0.0F, 1.0F);

        float coverage = limit > 0 ? (float) visited.size() / (float) limit : 0.0F;
        float skyFactor = checkSky.get() ? 1.0F - skyHits / 9.0F : 1.0F;
        skyFactor *= skyFactor;

        prevDecay = (room + prevDecay) * 0.5F;
        prevRoom = (coverage + prevRoom) * 0.5F;
        prevSky = (skyFactor + prevSky) * 0.5F;

        float decayTime = clamp(reverbPercent.get().floatValue() * 6.0F * room * coverage * skyFactor,
                minDecay.get().floatValue(), 20.0F);
        float percent = reverbPercent.get().floatValue();
        float reflectionsGain = clamp(percent * (reflectionsGainBase.get().floatValue()
                + reflectionsGainMultiplier.get().floatValue() * coverage), 0.0F, 3.16F);
        float reflectionsDelay = clamp(reflectionsDelayMultiplier.get().floatValue() * coverage, 0.0F, 0.3F);
        float lateGain = clamp(percent * (lateGainBase.get().floatValue()
                + lateGainMultiplier.get().floatValue() * coverage), 0.0F, 10.0F);
        float lateDelay = clamp(lateDelayMultiplier.get().floatValue() * coverage, 0.0F, 0.1F);

        reverbValues = new OpenAlReverb.ReverbValues(true,
                density.get().floatValue(), diffusion.get().floatValue(), gain.get().floatValue(), gainHF.get().floatValue(),
                decayTime, decayHF.get().floatValue(), reflectionsGain, reflectionsDelay, lateGain, lateDelay,
                airAbsorptionHF.get().floatValue());
    }

    private float scanObstruction(MinecraftClient client, SoundInstance sound) {
        if (client == null || client.player == null || client.world == null || sound == null) return 0.0F;
        Vec3d source = new Vec3d(sound.getX(), sound.getY(), sound.getZ());
        Vec3d eye = client.player.getEyePos();
        if (!Double.isFinite(source.x) || !Double.isFinite(source.y) || !Double.isFinite(source.z)) {
            return 0.0F;
        }
        Vec3d delta = eye.subtract(source);
        double length = delta.length();
        if (length < 0.001 || length > 160.0) return 0.0F;

        BlockPos start = BlockPos.ofFloored(source);
        BlockPos end = BlockPos.ofFloored(eye);
        int x = start.getX();
        int y = start.getY();
        int z = start.getZ();
        int stepX = (int) Math.signum(delta.x);
        int stepY = (int) Math.signum(delta.y);
        int stepZ = (int) Math.signum(delta.z);
        double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / delta.x);
        double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / delta.y);
        double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / delta.z);
        double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY
                : ((double) (stepX > 0 ? x + 1 : x) - source.x) / delta.x;
        double tMaxY = stepY == 0 ? Double.POSITIVE_INFINITY
                : ((double) (stepY > 0 ? y + 1 : y) - source.y) / delta.y;
        double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY
                : ((double) (stepZ > 0 ? z + 1 : z) - source.z) / delta.z;

        double total = 0.0;
        double previousT = 0.0;
        int steps = 0;
        while (steps < 100 && !(x == end.getX() && y == end.getY() && z == end.getZ())) {
            double t;
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                t = tMaxX;
                x += stepX;
                tMaxX += tDeltaX;
            } else if (tMaxY <= tMaxZ) {
                t = tMaxY;
                y += stepY;
                tMaxY += tDeltaY;
            } else {
                t = tMaxZ;
                z += stepZ;
                tMaxZ += tDeltaZ;
            }
            if (t >= 1.0) break;
            double nextT = Math.min(1.0, Math.min(tMaxX, Math.min(tMaxY, tMaxZ)));
            BlockPos pos = new BlockPos(x, y, z);
            if (!client.world.isChunkLoaded(pos)) break;
            BlockState state = client.world.getBlockState(pos);
            if (state.isOpaqueFullCube()) {
                Identifier blockId = Registries.BLOCK.getId(state.getBlock());
                double weight = highObstruction.contains(blockId) ? 2.0 : 1.0;
                total += obstructionStep.get() * weight * Math.max(0.0, nextT - previousT) * length;
                if (total >= obstructionMax.get()) {
                    return obstructionMax.get().floatValue();
                }
            }
            previousT = t;
            steps++;
        }
        return (float) total;
    }

    private static boolean hasSky(MinecraftClient client, BlockPos pos) {
        if (client == null || client.world == null || pos == null) return false;
        if (client.world.getDimension().hasCeiling()) return false;
        if (!client.world.isChunkLoaded(pos)) return false;
        int height = client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, pos);
        return height <= pos.getY();
    }

    // ---- lists ----

    private void refreshLists() {
        String ignore = ignoredEvents.get();
        if (ignore != null && !ignore.equals(previousIgnore)) {
            previousIgnore = ignore;
            ignored = parseIds(previousIgnore);
        }
        String heavy = heavyBlocks.get();
        if (heavy != null && !heavy.equals(previousHeavy)) {
            previousHeavy = heavy;
            highObstruction = parseIds(previousHeavy);
        }
        String low = lowBlocks.get();
        if (low != null && !low.equals(previousLow)) {
            previousLow = low;
            lowReverb = parseIds(previousLow);
        }
        String high = highBlocks.get();
        if (high != null && !high.equals(previousHigh)) {
            previousHigh = high;
            highReverb = parseIds(previousHigh);
        }
        String dims = dimensions.get();
        if (dims != null && !dims.equals(previousDimension)) {
            previousDimension = dims;
            Map<Identifier, Float> parsed = new HashMap<>();
            for (String part : previousDimension.split("[,\\r\\n]+")) {
                String[] pieces = part.split(";");
                if (pieces.length < 2) continue;
                Identifier id = Identifier.tryParse(pieces[0].trim());
                if (id == null) continue;
                try {
                    parsed.put(id, Float.parseFloat(pieces[1].trim()));
                } catch (NumberFormatException ignoredFormat) {
                }
            }
            dimensionBase = Map.copyOf(parsed);
        }
    }

    private static Set<Identifier> parseIds(String text) {
        if (text == null) return Set.of();
        Set<Identifier> result = new HashSet<>();
        for (String part : text.split("[,\\r\\n]+")) {
            Identifier id = Identifier.tryParse(part.trim());
            if (id != null) {
                result.add(id);
            }
        }
        return Set.copyOf(result);
    }

    private boolean isLow(BlockState state, Identifier blockId) {
        if (blockId != null && lowReverb.contains(blockId)) return true;
        if (!defaultMaterials.get()) return false;
        return LOW_REVERB.contains(state.getSoundGroup());
    }

    private boolean isHigh(BlockState state, Identifier blockId) {
        if (blockId != null && highReverb.contains(blockId)) return true;
        if (!defaultMaterials.get()) return false;
        return HIGH_REVERB.contains(state.getSoundGroup());
    }

    // ---- soundscape subset (xn) ----

    private void onVanillaSound(SoundInstance sound) {
        if (!footsteps.get() || sound == null) return;
        Identifier id = sound.getId();
        if (id == null || !id.getPath().contains("step")) return;
        SoundEvent event = Registries.SOUND_EVENT.get(id);
        if (event == null) return;
        queuedAccents.addLast(new Accent(event, new Vec3d(sound.getX(), sound.getY(), sound.getZ()), 0.35F));
    }

    private void tickSoundscape(MinecraftClient client, boolean ambienceEnabled, float volume,
                                boolean detailsEnabled, boolean footstepsEnabled, boolean equippedEnabled) {
        if (!ambienceEnabled) {
            queuedAccents.clear();
            lastHeldItem = null;
            soundscapeWorld = client.world;
            return;
        }
        if (soundscapeWorld != client.world) {
            queuedAccents.clear();
            lastHeldItem = null;
            soundscapeWorld = client.world;
        }
        int accents = Math.min(4, queuedAccents.size());
        for (int i = 0; i < accents; i++) {
            Accent accent = queuedAccents.pollFirst();
            if (accent == null) break;
            try {
                client.getSoundManager().play(new PositionedSoundInstance(
                        accent.event(), SoundCategory.AMBIENT, accent.gain() * volume,
                        0.9F + visualsRandom.nextFloat() * 0.2F,
                        net.minecraft.util.math.random.Random.create(),
                        accent.origin().x, accent.origin().y, accent.origin().z));
            } catch (Throwable ignored) {
            }
        }
        if (equippedEnabled) {
            checkHeldItem(client, volume);
        }
        if (detailsEnabled) {
            detailsTick(client, volume);
        }
    }

    private void checkHeldItem(MinecraftClient client, float volume) {
        if (client.player == null) return;
        ItemStack held = client.player.getMainHandStack();
        Item item = held == null ? null : held.getItem();
        if (item == lastHeldItem) return;
        Item previous = lastHeldItem;
        lastHeldItem = item;
        if (previous == null || item == null || item == Items.AIR) return;
        try {
            SoundEvent equip = held.get(DataComponentTypes.EQUIPPABLE) != null
                    ? SoundEvents.ITEM_ARMOR_EQUIP_GENERIC.value() : SoundEvents.ENTITY_ITEM_PICKUP;
            client.getSoundManager().play(new PositionedSoundInstance(
                    equip, SoundCategory.AMBIENT, 0.4F * volume, 1.0F,
                    net.minecraft.util.math.random.Random.create(),
                    client.player.getX(), client.player.getY(), client.player.getZ()));
        } catch (Throwable ignored) {
        }
    }

    private void detailsTick(MinecraftClient client, float volume) {
        if (client.player == null || client.world == null) return;
        if (hasSky(client, client.player.getBlockPos())) return;
        if (visualsRandom.nextInt(400) != 0) return;
        try {
            client.getSoundManager().play(new PositionedSoundInstance(
                    SoundEvents.AMBIENT_CAVE.value(), SoundCategory.AMBIENT, 0.6F * volume,
                    0.9F + visualsRandom.nextFloat() * 0.2F,
                    net.minecraft.util.math.random.Random.create(),
                    client.player.getX(), client.player.getY(), client.player.getZ()));
        } catch (Throwable ignored) {
        }
    }

    // ---- visuals subset (xo) ----

    private void tickVisuals(MinecraftClient client, boolean firefliesEnabled, boolean rainEnabled) {
        if (client.player == null || client.world == null) return;
        if (visualsWorld != client.world) {
            flies.clear();
            visualsWorld = client.world;
        }
        visualsTicks++;
        long now = System.nanoTime();
        flies.removeIf(fly -> now - fly.birth() > fly.life());

        if (!firefliesEnabled) {
            flies.clear();
        } else if (client.world.getRegistryKey().getValue().getPath().equals("overworld")) {
            long clock = client.world.getTimeOfDay() % 24000L;
            boolean night = clock > 13000L && clock < 23000L;
            String biome = client.world.getBiomeAccess().getBiome(client.player.getBlockPos()).getIdAsString();
            boolean biomeOk = biome.contains("forest") || biome.contains("swamp") || biome.contains("jungle")
                    || biome.contains("plains") || biome.contains("meadow") || biome.contains("grove");
            if (night && biomeOk && !client.world.isRaining() && visualsTicks % 5 == 0 && flies.size() < 25) {
                double x = client.player.getX() + (visualsRandom.nextDouble() - 0.5) * 13.0;
                double z = client.player.getZ() + (visualsRandom.nextDouble() - 0.5) * 13.0;
                int surfaceY = client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
                if (Math.abs((double) surfaceY - client.player.getY()) < 5.0) {
                    flies.add(new Firefly(
                            new Vec3d(x, surfaceY + 0.4 + visualsRandom.nextDouble() * 2.0, z),
                            now,
                            (long) ((5.0 + visualsRandom.nextDouble() * 4.0) * 1_000_000_000.0)));
                }
            }
        }

        if (rainEnabled && client.world.isRaining() && visualsTicks % 3 == 0) {
            double x = client.player.getX() + (visualsRandom.nextDouble() - 0.5) * 14.0;
            double z = client.player.getZ() + (visualsRandom.nextDouble() - 0.5) * 14.0;
            int surfaceY = client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
            BlockPos splashPos = new BlockPos((int) Math.floor(x), surfaceY, (int) Math.floor(z));
            if (client.world.isChunkLoaded(splashPos) && !client.world.getDimension().hasCeiling()) {
                client.particleManager.addParticle(ParticleTypes.SPLASH, x, splashPos.getY() + 0.02, z, 0.0, 0.015, 0.0);
            }
        }

        for (Firefly fly : flies) {
            double bob = Math.sin((now - fly.birth()) / 1.0E9 * 2.0) * 0.05;
            client.particleManager.addParticle(ParticleTypes.GLOW, fly.pos().x, fly.pos().y + bob, fly.pos().z, 0.0, 0.0, 0.0);
        }
    }

    static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}

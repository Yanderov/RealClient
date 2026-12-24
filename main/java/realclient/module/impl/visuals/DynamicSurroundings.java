package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.Channel;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.registry.Registries;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Skycore DynamicSurroundings port (iw): standalone ambience/reverb/obstruction
 * settings with block scanners. The Blaze3D channel/EFX engine (xl/xn/xo in
 * Skycore) is mapped onto Yarn sound sources: obstruction and liquid gains are
 * applied per-sound via Source.setVolume from a SoundSystem tick mixin, the
 * reverb scan (BFS over low/high blocks, sky check, dimension base) and the
 * obstruction ray-march run as in the source. Fireflies/soundscapes/EFX reverb
 * sends remain settings-only stubs (no Yarn equivalent).
 */
@IModule(name = "DynamicSurroundings", description = "Standalone Dynamic Surroundings audio, ambience and environment effects for 26.2", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class DynamicSurroundings extends Module {

    private static DynamicSurroundings instance;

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
    /** Computed reverb room factor (0..1), from scanReverb. */
    private float roomFactor;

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
        resetWorld();
        super.onDisable();
    }

    private void resetWorld() {
        obstructions.clear();
        scanTicks = 0;
        soundTicks = 0;
        liquidGain = 1.0F;
        liquidGainHF = 1.0F;
        prevSky = 0.0F;
        prevRoom = 0.0F;
        prevDecay = 0.0F;
        roomFactor = 0.0F;
    }

    @EventInit
    public void onTick(EventUpdate event) {
        refreshLists();
        if (mc.world == null || mc.player == null) {
            resetWorld();
            return;
        }
        updateLiquidGain();
        if (++scanTicks >= 20) {
            scanTicks = 0;
            scanReverb(mc);
        }
    }

    private void updateLiquidGain() {
        if (!liquid.get() || mc.player == null) {
            liquidGain = 1.0F;
            liquidGainHF = 1.0F;
            return;
        }
        if (mc.world != null && mc.player.getEntityPos() != null
                && mc.world.getFluidState(mc.player.getBlockPos()).isIn(net.minecraft.registry.tag.FluidTags.LAVA)) {
            liquidGain = lavaGain.get().floatValue();
            liquidGainHF = lavaGainHF.get().floatValue();
        } else if (mc.player.isTouchingWater()) {
            liquidGain = waterGain.get().floatValue();
            liquidGainHF = waterGainHF.get().floatValue();
        } else {
            liquidGain = 1.0F;
            liquidGainHF = 1.0F;
        }
    }

    // ---- sound application (SoundSystem mixin entry points) ----

    public void onSoundTick(Map<SoundInstance, Channel.SourceManager> sources) {
        if (!enable || sources == null) return;
        soundTicks++;
        obstructions.keySet().retainAll(sources.keySet());
        for (Map.Entry<SoundInstance, Channel.SourceManager> entry : List.copyOf(sources.entrySet())) {
            SoundInstance sound = entry.getKey();
            Channel.SourceManager manager = entry.getValue();
            if (manager == null || manager.isStopped()) continue;
            if (sound == null) continue;
            Identifier id = sound.getId();
            if (id != null && ignored.contains(id)) continue;
            apply(sound, manager);
        }
    }

    public void onSoundStarted(SoundInstance sound, Channel.SourceManager manager) {
        if (!enable || sound == null) return;
        // Skycore forwards to the soundscape (footstep accents); Yarn mapping keeps the filter apply.
        if (manager != null) {
            apply(sound, manager);
        }
    }

    private void apply(SoundInstance sound, Channel.SourceManager manager) {
        Identifier id = sound.getId();
        if (id != null && ignored.contains(id)) return;

        float gainValue = 1.0F;
        if (liquid.get()) {
            gainValue *= liquidGain;
        }
        if (obstruction.get()
                && sound.getAttenuationType() == SoundInstance.AttenuationType.LINEAR
                && !sound.isRelative()) {
            float previous = obstructions.getOrDefault(sound, 0.0F);
            float scanned = scanObstruction(mc, sound);
            float smoothed = previous + (scanned - previous) * 0.5F;
            obstructions.put(sound, smoothed);
            gainValue *= 1.0F - smoothed;
        }
        float clamped = clamp(gainValue, 0.0F, 1.0F);
        try {
            manager.run(source -> source.setVolume(clamped));
        } catch (Throwable ignoredError) {
        }
    }

    // ---- scans ----

    private void scanReverb(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) return;
        int limit = maxBlocks.get().intValue();
        if (limit <= 0) return;

        if (checkSky.get() && hasSky(client, client.player.getBlockPos())) {
            prevSky = 0.0F;
            prevRoom = 0.0F;
            prevDecay = 0.0F;
            roomFactor = 0.0F;
            return;
        }

        Random random = new Random();
        Set<BlockPos> visited = new HashSet<>();
        List<BlockPos> frontier = new ArrayList<>();
        BlockPos start = client.player.getBlockPos();
        frontier.add(start);
        double low = 0.0;
        double high = 0.0;
        double other = 0.0;

        while (visited.size() < limit && !frontier.isEmpty()) {
            int index = random.nextInt(frontier.size());
            BlockPos pos = frontier.remove(index);
            if (!visited.add(pos.toImmutable())) continue;
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.offset(direction);
                if (!client.world.isChunkLoaded(next)) continue;
                BlockState state = client.world.getBlockState(next);
                Identifier blockId = Registries.BLOCK.getId(state.getBlock());
                if (isLow(state, blockId)) {
                    low += 1.0;
                } else if (isHigh(state, blockId)) {
                    high += 1.0;
                } else {
                    other += 1.0;
                }
                if (state.isOpaque()) {
                    frontier.add(next.toImmutable());
                }
            }
        }

        Identifier dimensionId = client.world.getRegistryKey().getValue();
        float room = dimensionBase.getOrDefault(dimensionId, 0.0F);
        double sum = low + high + other;
        if (sum > 0.0) {
            room += (float) ((high - low) / sum);
        }
        room = clamp(room, 0.0F, 1.0F);
        float coverage = limit > 0 ? (float) visited.size() / (float) limit : 0.0F;
        prevSky = room;
        prevRoom = room * coverage;
        prevDecay = room;
        roomFactor = clamp(prevRoom * reverbPercent.get().floatValue(), 0.0F, 1.0F);
    }

    private float scanObstruction(MinecraftClient client, SoundInstance sound) {
        if (client == null || client.player == null || sound == null) return 0.0F;
        Vec3d source = new Vec3d(sound.getX(), sound.getY(), sound.getZ());
        Vec3d eye = client.player.getEyePos();
        if (!Double.isFinite(source.x) || !Double.isFinite(source.y) || !Double.isFinite(source.z)) {
            return 0.0F;
        }
        Vec3d delta = eye.subtract(source);
        double length = delta.length();
        if (!(length > 1.0E-4)) return 0.0F;

        int steps = Math.max(1, (int) Math.ceil(length * 2.0));
        double segment = length / steps;
        double total = 0.0;
        double max = obstructionMax.get();
        for (int i = 1; i < steps; i++) {
            Vec3d point = source.add(delta.multiply(i / (double) steps));
            BlockPos pos = BlockPos.ofFloored(point);
            BlockState state = client.world.getBlockState(pos);
            if (state.isAir() || !state.isOpaque()) continue;
            Identifier blockId = Registries.BLOCK.getId(state.getBlock());
            double weight = highObstruction.contains(blockId) ? 1.0 : 0.4;
            total += obstructionStep.get() * weight * segment;
            if (total >= max) {
                return obstructionMax.get().floatValue();
            }
        }
        return (float) total;
    }

    private static boolean hasSky(MinecraftClient client, BlockPos pos) {
        if (client == null || client.world == null || pos == null) return false;
        if (!client.world.getDimension().hasSkyLight()) return false;
        int top = client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, pos);
        return pos.getY() >= top;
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
        return blockId != null && lowReverb.contains(blockId);
    }

    private boolean isHigh(BlockState state, Identifier blockId) {
        return blockId != null && highReverb.contains(blockId);
    }

    static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}

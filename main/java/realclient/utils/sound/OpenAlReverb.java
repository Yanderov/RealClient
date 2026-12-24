package realclient.utils.sound;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTEfx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Skycore xl (OpenAlReverbController) port: one shared EAX reverb effect on an
 * auxiliary slot, plus a per-source lowpass direct filter carrying the
 * obstruction/liquid gains. Context changes reset all OpenAL objects.
 */
public final class OpenAlReverb {

    public record SourceValues(float gain, float gainHF, boolean reverb, boolean relative) {
    }

    public record ReverbValues(boolean enabled, float density, float diffusion, float gain, float gainHF,
                               float decayTime, float decayHFRatio, float reflectionsGain, float reflectionsDelay,
                               float lateGain, float lateDelay, float airAbsorptionHF) {
        public static ReverbValues off() {
            return new ReverbValues(false, 0.0F, 0.0F, 0.0F, 0.0F, 0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        }
    }

    private static long context;
    private static int slot;
    private static int effect;
    private static final Map<Integer, Integer> LOWPASS = new HashMap<>();
    private static final Set<Integer> ATTACHED = new HashSet<>();
    private static boolean failureReported;
    private static int failures;

    private OpenAlReverb() {
    }

    static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static boolean ready() {
        try {
            long current = ALC10.alcGetCurrentContext();
            if (current == 0L) return false;
            long device = ALC10.alcGetContextsDevice(current);
            if (!ALC10.alcIsExtensionPresent(device, "ALC_EXT_EFX")) return false;
            if (current != context) {
                context = current;
                LOWPASS.clear();
                ATTACHED.clear();
                slot = 0;
                effect = 0;
                failures = 0;
                failureReported = false;
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean configureReverb(ReverbValues values) {
        if (values == null || !ready()) return false;
        try {
            if (slot == 0 || effect == 0) {
                effect = EXTEfx.alGenEffects();
                slot = EXTEfx.alGenAuxiliaryEffectSlots();
                EXTEfx.alEffecti(effect, EXTEfx.AL_EFFECT_TYPE, EXTEfx.AL_EFFECT_EAXREVERB);
                EXTEfx.alAuxiliaryEffectSloti(slot, EXTEfx.AL_EFFECTSLOT_EFFECT, effect);
                EXTEfx.alAuxiliaryEffectSlotf(slot, EXTEfx.AL_EFFECTSLOT_GAIN, 0.0F);
            }
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_DENSITY, clamp(values.density(), 0.0F, 1.0F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_DIFFUSION, clamp(values.diffusion(), 0.0F, 1.0F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_GAIN, clamp(values.gain(), 0.0F, 1.0F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_GAINHF, clamp(values.gainHF(), 0.0F, 1.0F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_DECAY_TIME, clamp(values.decayTime(), 0.1F, 20.0F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_DECAY_HFRATIO, clamp(values.decayHFRatio(), 0.1F, 2.0F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_REFLECTIONS_GAIN, clamp(values.reflectionsGain(), 0.0F, 3.16F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_REFLECTIONS_DELAY, clamp(values.reflectionsDelay(), 0.0F, 0.3F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_LATE_REVERB_GAIN, clamp(values.lateGain(), 0.0F, 10.0F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_LATE_REVERB_DELAY, clamp(values.lateDelay(), 0.0F, 0.1F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_AIR_ABSORPTION_GAINHF, clamp(values.airAbsorptionHF(), 0.892F, 1.0F));
            EXTEfx.alEffectf(effect, EXTEfx.AL_EAXREVERB_ROOM_ROLLOFF_FACTOR, 0.0F);
            EXTEfx.alEffecti(effect, EXTEfx.AL_EAXREVERB_DECAY_HFLIMIT, 1);
            EXTEfx.alAuxiliaryEffectSloti(slot, EXTEfx.AL_EFFECTSLOT_EFFECT, effect);
            EXTEfx.alAuxiliaryEffectSlotf(slot, EXTEfx.AL_EFFECTSLOT_GAIN, 1.0F);
            return AL10.alGetError() == 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void apply(int sourceId, SourceValues values, ReverbValues reverbValues) {
        if (!ready() || values == null) return;
        if (values.relative()) {
            detach(sourceId);
            return;
        }
        if (!applyOnce(sourceId, values, reverbValues)) {
            failures++;
            if (failures >= 2 && !failureReported) {
                failureReported = true;
                System.err.println("Dynamic Surroundings: OpenAL EFX failed twice; disabling filtering until sound device restart");
            }
            release();
        }
    }

    private static boolean applyOnce(int sourceId, SourceValues values, ReverbValues reverbValues) {
        try {
            int filter = LOWPASS.computeIfAbsent(sourceId, id -> {
                int created = EXTEfx.alGenFilters();
                EXTEfx.alFilteri(created, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
                return created;
            });
            if (filter <= 0) return false;
            EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAIN, clamp(values.gain(), 0.0F, 1.0F));
            EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAINHF, clamp(values.gainHF(), 0.0F, 1.0F));
            if (values.reverb()) {
                if (!configureReverb(reverbValues)) return false;
                AL10.alSourcei(sourceId, EXTEfx.AL_DIRECT_FILTER, filter);
                AL11.alSource3i(sourceId, EXTEfx.AL_AUXILIARY_SEND_FILTER, slot, 0, filter);
            } else {
                AL10.alSourcei(sourceId, EXTEfx.AL_DIRECT_FILTER, filter);
                AL11.alSource3i(sourceId, EXTEfx.AL_AUXILIARY_SEND_FILTER, 0, 0, filter);
            }
            if (AL10.alGetError() == 0) {
                ATTACHED.add(sourceId);
                return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void detach(int sourceId) {
        try {
            if (!ready()) return;
            boolean known = ATTACHED.remove(sourceId) || LOWPASS.containsKey(sourceId);
            if (!known) return;
            AL10.alSourcei(sourceId, EXTEfx.AL_DIRECT_FILTER, EXTEfx.AL_FILTER_NULL);
            AL11.alSource3i(sourceId, EXTEfx.AL_AUXILIARY_SEND_FILTER, 0, 0, EXTEfx.AL_FILTER_NULL);
            AL10.alGetError();
            Integer filter = LOWPASS.remove(sourceId);
            if (filter != null && filter > 0) {
                EXTEfx.alDeleteFilters(filter);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void prune(Set<Integer> activeSourceIds) {
        try {
            if (!ready() || activeSourceIds == null) return;
            ATTACHED.retainAll(activeSourceIds);
            for (int sourceId : new ArrayList<>(LOWPASS.keySet())) {
                if (!activeSourceIds.contains(sourceId)) {
                    detach(sourceId);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void release() {
        try {
            long current = ALC10.alcGetCurrentContext();
            if (current == 0L || current != context) {
                slot = 0;
                effect = 0;
                LOWPASS.clear();
                ATTACHED.clear();
                return;
            }
            for (int sourceId : new ArrayList<>(ATTACHED)) {
                detach(sourceId);
            }
            for (int filter : new ArrayList<>(LOWPASS.values())) {
                if (filter > 0) {
                    EXTEfx.alDeleteFilters(filter);
                }
            }
            LOWPASS.clear();
            ATTACHED.clear();
            if (slot != 0) {
                EXTEfx.alAuxiliaryEffectSloti(slot, EXTEfx.AL_EFFECTSLOT_EFFECT, EXTEfx.AL_EFFECT_NULL);
                EXTEfx.alDeleteAuxiliaryEffectSlots(slot);
                slot = 0;
            }
            if (effect != 0) {
                EXTEfx.alDeleteEffects(effect);
                effect = 0;
            }
            AL10.alGetError();
        } catch (Throwable ignored) {
        }
    }
}

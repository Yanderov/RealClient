package realclient.module.impl.misc;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.BooleanSetting;

/**
 * ClientSounds ported from RealClient: module toggle sounds by preset type
 * (Type-1 nuron/nuroff, Type-2 akron/akroff, Type-3 celon/celoff, Type-4 enableold/disableold)
 * plus a join sound when the client entry check is on. Default preset is Type-3.
 * Playback goes through javax.sound Clip with the volume slider as gain, off-thread.
 */
@IModule(name = "ClientSounds", description = "Звуки", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class ClientSounds extends Module {
    public static ClientSounds INSTANCE;

    private final MultiBooleanSetting check = new MultiBooleanSetting("Выбрать",
            new BooleanSetting("Вход в клиент", true));
    public final ModeSetting mode = new ModeSetting("Мод", "Type-3", "Type-1", "Type-2", "Type-3", "Type-4", "Type-5");
    public final SliderSetting volume = new SliderSetting("Громкость", 100.0, 1.0, 100.0, 1.0);

    private static boolean joinPlayed;

    public ClientSounds() {
        INSTANCE = this;
        addSettings(new Setting[]{check, mode, volume});
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (!joinPlayed && check.get("Вход в клиент")) {
            joinPlayed = true;
            playSoundFile("join.wav");
        }
    }

    public static ClientSounds activeModule() {
        ClientSounds module = INSTANCE;
        return module != null && module.enable ? module : null;
    }

    /** Plays a toggle sound for the current preset (called from ClientSound). */
    public static void playToggle(boolean enabled) {
        ClientSounds module = activeModule();
        if (module == null) return;
        String file;
        switch (module.mode.get()) {
            case "Type-1" -> file = enabled ? "nuron.wav" : "nuroff.wav";
            case "Type-2" -> file = enabled ? "akron.wav" : "akroff.wav";
            case "Type-4" -> file = enabled ? "enableold.wav" : "disableold.wav";
            case "Type-5" -> file = enabled ? "on.wav" : "off.wav";
            default -> file = enabled ? "celon.wav" : "celoff.wav"; // Type-3
        }
        module.playSoundFile(file);
    }

    public float volumeFraction() {
        return (float) (volume.get().doubleValue() / 100.0);
    }

    private void playSoundFile(String name) {
        float gain = volumeFraction();
        Thread thread = new Thread(() -> playResource(name, gain), "RealClient-Sound");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    private static void playResource(String name, float volume) {
        try {
            Identifier id = Identifier.of("realclient", "sounds/" + name);
            var resourceManager = net.minecraft.client.MinecraftClient.getInstance().getResourceManager();
            java.util.Optional<Resource> resourceOpt = resourceManager.getResource(id);
            if (resourceOpt.isEmpty()) return;
            byte[] soundData;
            try (var in = resourceOpt.get().getInputStream()) {
                soundData = in.readAllBytes();
            }
            playFromBytes(soundData, volume);
        } catch (Throwable ignored) {
        }
    }

    private static void playFromBytes(byte[] soundData, float volume) {
        try (AudioInputStream stream = AudioSystem.getAudioInputStream(new java.io.ByteArrayInputStream(soundData))) {
            Clip clip = AudioSystem.getClip();
            clip.open(stream);
            if (volume > 0.0F && clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gainControl = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                float dB = (float) (20.0 * Math.log10(Math.max(volume, 0.0001)));
                gainControl.setValue(Math.min(Math.max(dB, gainControl.getMinimum()), gainControl.getMaximum()));
            }
            clip.addLineListener(event -> {
                if (event.getType() == LineEvent.Type.STOP) clip.close();
            });
            clip.start();
        } catch (Throwable ignored) {
        }
    }
}

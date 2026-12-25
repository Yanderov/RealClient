package realclient.module.impl.misc;

import java.util.Arrays;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.utils.notifications.Notifications;

/**
 * Bypass port (AnyDesk / RustDesk (RuDesktop) / Discord demo-control).
 * Deviation: the Dimasik network state helpers (BypassStoppedState,
 * BypassRegistrationState, BypassWaitingState, BypassDistState /
 * BypassQualityState, backed by BypassHandler / RdkxSplHandler /
 * StorageContract / TlsHandshakeRenderUtil / TweetNacl) do not exist in
 * RealClient, so the settings, visibility rules, state labels and lifecycle
 * are ported verbatim but no remote-desktop session is opened; starting a
 * RustDesk/AnyDesk mode reports "Ошибка запуска" like the source ERROR state.
 */
@IModule(name = "Bypass", description = "AnyDesk / RustDesk / управление демонстрацией Discord", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class Bypass extends Module {
    private static final Logger LOGGER = LoggerFactory.getLogger("dimasik-bypass");
    private String text = "";
    private String label = "Disabled";
    private String title = "";
    private String message = "Disabled";
    private long timestamp;
    private String lastMode;
    private String lastErrorMode;

    private final StringSetting ruDesktopId = new StringSetting("RuDesktop ID", "").hidden(this::hasTargetNegated);
    private final ModeSetting mode = new ModeSetting("Mode", "AnyDesk", "AnyDesk", "RustDesk (RuDesktop)", "Discord");
    private final StringSetting sostoyanieRudesktop = new StringSetting("Состояние RuDesktop", "").hidden(this::hasTargetNegated);
    private final SliderSetting kachestvo = new SliderSetting("Качество (%)", 50.0, 1.0, 100.0, 1.0).hidden(() -> !this.isVisible());
    private final ModeSetting identichnost = new ModeSetting("Идентичность", "Ключ оригинала", "Ключ оригинала", "Случайный ключ")
        .hidden(() -> !this.canRun());
    private final SliderSetting fps = new SliderSetting("FPS", 10.0, 1.0, 60.0, 1.0).hidden(() -> !this.isVisible());
    private final ModeSetting setRudesktop = new ModeSetting("Сеть RuDesktop", "Системная", "Системная", "Прямой адаптер (без VPN)")
        .hidden(() -> !this.hasTarget());
    private final ModeSetting oshibkaAnydesk = new ModeSetting("Ошибка AnyDesk", BypassWaylandMode.NONE.readText(),
        Arrays.stream(BypassWaylandMode.values()).map(BypassWaylandMode::readText).toArray(String[]::new))
        .hidden(() -> this.hasTarget() || this.isVisible());
    private final ModeSetting oshibkaRustdesk = new ModeSetting("Ошибка RustDesk", WaylandStage.NONE.readText(),
        Arrays.stream(WaylandStage.values()).map(WaylandStage::readText).toArray(String[]::new))
        .hidden(() -> !this.hasTarget());
    private final StringSetting textInputSetting = new StringSetting("Текст ошибки", WaylandStage.CUSTOM.getLabel())
        .hidden(() -> !(this.hasTarget() && computeWaylandStage() == WaylandStage.CUSTOM));
    private final ButtonSetting actionSetting = new ButtonSetting("Переподключить", this::refresh).hidden(this::isVisibleNegated);
    private final StringSetting id = new StringSetting("ID", "").hidden(this::isVisible);
    private final StringSetting sostoyanie = new StringSetting("Состояние", "").hidden(this::isVisibleNegatedFalse);
    private final ButtonSetting skopirovatIdRudesktop = new ButtonSetting("Скопировать ID RuDesktop", () -> {
        if (this.title.isEmpty()) dispatchText("RuDesktop: дождись регистрации");
        else {
            mc.keyboard.setClipboard(this.title);
            dispatchText("RuDesktop ID скопирован: " + this.title);
        }
    }).hidden(() -> !this.hasTarget());
    private final ButtonSetting skopirovatId = new ButtonSetting("Скопировать ID", () -> {
        if (this.text.isEmpty()) dispatchText("Дождись регистрации");
        else {
            mc.keyboard.setClipboard(this.text);
            dispatchText(this.resolveText() + " ID copied: " + this.text);
        }
    }).hidden(this::isVisible);

    public Bypass() {
        this.addSettings(mode, identichnost, kachestvo, fps, setRudesktop, id, sostoyanie, skopirovatId,
            ruDesktopId, sostoyanieRudesktop, skopirovatIdRudesktop, oshibkaAnydesk, oshibkaRustdesk,
            textInputSetting, actionSetting);
        this.lastMode = this.mode.get();
    }

    private boolean hasTargetNegated() { return !this.hasTarget(); }
    private boolean isVisibleNegated() { return this.isVisible(); }
    private boolean isVisibleNegatedFalse() { return false; }

    public boolean isVisible() {
        return this.mode.is("Discord");
    }

    private boolean canRun() {
        return this.mode.is("AnyDesk");
    }

    private boolean hasTarget() {
        return this.mode.is("RustDesk (RuDesktop)");
    }

    public boolean shouldApply() {
        return this.isValid();
    }

    private boolean isValid() {
        return this.canRun() || this.isVisible();
    }

    private boolean isReady() {
        return this.identichnost.is("Ключ оригинала");
    }

    private String resolveText() {
        return this.hasTarget() ? "RustDesk" : "AnyDesk";
    }

    public String readText() {
        return this.text;
    }

    private BypassWaylandMode computeBypassWaylandMode() {
        return BypassWaylandMode.computeBypassWaylandMode(this.oshibkaAnydesk.get() == null ? "" : this.oshibkaAnydesk.get());
    }

    private WaylandStage computeWaylandStage() {
        return WaylandStage.computeWaylandStage(this.oshibkaRustdesk.get() == null ? "" : this.oshibkaRustdesk.get());
    }

    private static String findText(String peerId, String peerIp) {
        return (peerId != null && !peerId.isBlank() && !peerId.equals("0") ? "ID " + peerId : "неизвестного ID")
            + (peerIp != null && !peerIp.isBlank() ? " (IP from request: " + peerIp + ")" : " (IP not provided)");
    }

    private void dispatchText(String message) {
        Notifications.add(message);
        if (mc.inGameHud != null) mc.inGameHud.getChatHud().addMessage(Text.literal(message));
    }

    private void processText(String detail) {
        LOGGER.warn("{} failed: {}", this.resolveText(), detail);
        dispatchText(this.resolveText() + ": ошибка запуска, подробности в журнале");
        this.label = "Ошибка запуска";
    }

    private void updateText(String detail) {
        this.label = "Переподключение…";
        LOGGER.info("{} reconnecting: {}", this.resolveText(), detail);
    }

    private void update(boolean registered) {
        this.label = "Ожидание подключения";
        if (registered) {
            String error = this.hasTarget() ? computeWaylandStage().readText() : computeBypassWaylandMode().readText();
            dispatchText(this.resolveText() + " ID: " + this.text + " · " + error);
            LOGGER.info("{} registered with ID {}", this.resolveText(), this.text);
        }
    }

    private void handleText(String peer) {
        this.label = "Принятие отправлено";
        dispatchText(this.resolveText() + ": запрос от " + peer + " accepted.");
    }

    private void apply() {
        this.timestamp++;
        this.title = "";
        this.message = "Disabled";
        this.text = "";
        this.label = "Disabled";
    }

    private void refresh() {
        if (this.isValid()) tick();
    }

    private void tick() {
        this.apply();
        long time = this.timestamp;
        this.label = "Регистрация…";
        if (this.isVisible()) {
            // BypassQualityState in source pushed quality/fps to the Discord
            // demo-control helper; unavailable here, values are kept only.
            this.label = "Передача настроек включена";
            LOGGER.info("Discord demo-control quality={} fps={} (helper unavailable in RealClient)", this.kachestvo.get(), this.fps.get());
        } else if (this.hasTarget()) {
            this.message = "Регистрация…";
            processText("BypassRegistrationState/BypassWaitingState helpers are absent in RealClient");
            this.message = "Ошибка запуска";
        } else {
            processText("BypassStoppedState helper is absent in RealClient");
        }
        if (time != this.timestamp) return;
    }

    private void refreshTitles() {
        this.ruDesktopId.name = "RuDesktop ID: " + (this.title.isEmpty() ? "—" : this.title);
        this.sostoyanieRudesktop.name = "RuDesktop: " + this.message;
        this.id.name = (this.hasTarget() ? "RustDesk ID: " : "ID: ") + (this.text.isEmpty() ? "—" : this.text);
        this.sostoyanie.name = this.isVisible()
            ? "Discord: " + (this.enable ? "Передача настроек включена" : "Disabled")
            : (this.hasTarget() ? this.resolveText() + ": " : "") + this.label;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        String currentMode = this.mode.get();
        if (currentMode != null && !currentMode.equals(this.lastMode)) {
            this.lastMode = currentMode;
            refresh();
        }
        String errorMode = this.hasTarget() ? this.oshibkaRustdesk.get() : this.oshibkaAnydesk.get();
        if (errorMode != null && !errorMode.equals(this.lastErrorMode)) {
            this.lastErrorMode = errorMode;
            LOGGER.info("{} error mode -> {}", this.resolveText(), errorMode);
        }
        refreshTitles();
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (this.isValid()) tick();
    }

    @Override
    public void onDisable() {
        this.apply();
        super.onDisable();
    }
}

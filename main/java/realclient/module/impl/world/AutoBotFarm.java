package realclient.module.impl.world;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import realclient.bots.BotManager;
import realclient.bots.BotSession;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.notifications.Notifications;

/**
 * AutoBotFarm port. Deviation: Dimasik bot controllers
 * (BotNetKontekstaBotaController / BotSpawnController / BotReconnectManager /
 * BotWorldManager / BotDebugLogger and the AutoBotFarmMassState quest solver)
 * are replaced by RealClient BotManager/BotSession; the stage machine,
 * timeouts, used-history file and chat messages are preserved, while the
 * mass-quest solving step is reduced to kit-start + shop purchase flow.
 */
@IModule(name = "AutoBotFarm", description = "Выполняет БП ботами и передаёт награды", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoBotFarm extends Module {
    private final BooleanSetting povtoryatTsikl = new BooleanSetting("Повторять цикл", true);
    private final ModeSetting targetRomashek = new ModeSetting("Цель ромашек", "150 ромашек", "150 ромашек", "79 ромашек");
    private final ModeSetting bot = new ModeSetting("Бот", "Автоматически", "Автоматически");
    private final SliderSetting amountBotov = new SliderSetting("Количество ботов", 1.0, 1.0, 3.0, 1.0);
    private final SliderSetting pauseMezhduBotami = new SliderSetting("Пауза между ботами (сек)", 3.0, 1.0, 30.0, 1.0);
    private final Set<String> strings = new LinkedHashSet<>();
    private final List<KitStartState> kitStartStates = new ArrayList<>();
    private KitStartState kitStartState;
    private KitStartState kitStartStateValue;
    private Object connectionRef;
    private Object worldRef;
    private String text = "";
    private String label = "";
    private String title = "";
    private int count;
    private int total;
    private int limit;
    private long timestamp;
    private long elapsedMs;
    private int ticks;

    public AutoBotFarm() {
        this.addSettings(povtoryatTsikl, targetRomashek, bot, amountBotov, pauseMezhduBotami);
    }

    public enum Stage {
        OFF("Выключен"), NEXT("Следующий бот"), CONNECT("Вход"), JOIN("Выбор грифа"),
        PROBE("Проверка заданий"), KIT("Кит старт"), QUESTS("Задания БП"), SHOP("Покупка награды"),
        PURCHASE("Подтверждение покупки"), TPA("Телепортация"), APPROACH("Передача награды"),
        DROP("Передача награды"), CONFIRM("Подтверждение передачи"), DONE("Завершено");
        final String message;
        Stage(String message) { this.message = message; }
    }

    private void dispatchChat(String message) {
        Notifications.add(message);
        if (mc.inGameHud != null) mc.inGameHud.getChatHud().addMessage(Text.literal(message));
    }

    public String findText() {
        return this.kitStartStates.isEmpty() ? Stage.OFF.message
            : this.kitStartStates.stream()
                .map(state -> (state.session == null ? "" : state.session.name() + ": ") + state.stage.message)
                .collect(Collectors.joining(" | "));
    }

    public String resolveText() {
        return this.kitStartStates.stream().filter(state -> state.session != null)
            .map(state -> state.session.name()).collect(Collectors.joining(", "));
    }

    public int getTotal() { return this.total; }

    private Path resolvePath() {
        return mc.runDirectory.toPath().resolve("Dimasik/auto-bot-farm-used.json");
    }

    private void createHistory() throws IOException {
        Path path = resolvePath();
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.createDirectories(path.getParent());
        Files.writeString(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(this.strings));
        try {
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String buildText(String address, String nickname) {
        return address.toLowerCase(Locale.ROOT) + "|" + nickname.toLowerCase(Locale.ROOT);
    }

    private List<BotSession> availableBots() {
        ArrayList<BotSession> result = new ArrayList<>();
        for (BotSession session : BotManager.get().bots()) {
            if (session == null || session.name() == null) continue;
            if (this.label != null && !this.label.isBlank() && session.ip() != null && !session.ip().equalsIgnoreCase(this.label)) continue;
            if (this.strings.contains(buildText(this.label == null ? "" : this.label, session.name()))) continue;
            result.add(session);
        }
        return result;
    }

    private boolean parseHistory() {
        Path path = resolvePath();
        try {
            boolean changed = false;
            if (Files.exists(path)) {
                JsonParser.parseString(Files.readString(path)).getAsJsonArray()
                    .forEach(element -> this.strings.add(element.getAsString()));
            }
            for (BotSession session : BotManager.get().bots()) {
                if (session != null && this.label.equalsIgnoreCase(session.ip() == null ? "" : session.ip())) {
                    // BotManager has no group field; history is keyed by server|bot.
                    changed |= this.strings.contains(buildText(session.ip(), session.name()));
                }
            }
            if (!Files.exists(path)) createHistory();
            return true;
        } catch (IOException | RuntimeException ex) {
            this.title = "Не удалось прочитать историю ботов: " + ex.getMessage();
            return false;
        }
    }

    private boolean markUsed(String nickname) {
        this.strings.add(buildText(this.label, nickname));
        try {
            createHistory();
            return true;
        } catch (IOException ex) {
            this.title = "Не удалось сохранить историю ботов: " + ex.getMessage();
            return false;
        }
    }

    private void handleDisconnectPause(String reason) {
        String cleaned = Formatting.strip(reason == null ? "" : reason).toLowerCase(Locale.ROOT);
        long time = Math.min(60000L, 5000L << Math.min(this.ticks++, 4));
        if (cleaned.contains("заблокированы") || cleaned.contains("подозрительная активность")) time = Math.max(time, 300000L);
        else if (cleaned.contains("капч")) time = Math.max(time, 30000L);
        this.elapsedMs = Math.max(this.elapsedMs, System.currentTimeMillis() + time);
        dispatchChat("Новые подключения приостановлены на " + time / 1000L + " сек. Причина: "
            + (reason != null && !reason.isBlank() ? reason : "соединение закрыто без причины"));
    }

    private static int calculateGrief() {
        return mc.world == null ? -1 : PriceFormatter.parseScoreboard(mc.world.getScoreboard());
    }

    private static boolean isStackValid(ItemStack stack, ItemStack other) {
        return stack != null && other != null && !stack.isEmpty() && !other.isEmpty()
            && stack.getItem() == other.getItem()
            && Objects.equals(stack.get(net.minecraft.component.DataComponentTypes.ITEM_MODEL), other.get(net.minecraft.component.DataComponentTypes.ITEM_MODEL))
            && Objects.equals(stack.get(net.minecraft.component.DataComponentTypes.CUSTOM_MODEL_DATA), other.get(net.minecraft.component.DataComponentTypes.CUSTOM_MODEL_DATA))
            && Objects.equals(stack.get(net.minecraft.component.DataComponentTypes.PROFILE), other.get(net.minecraft.component.DataComponentTypes.PROFILE));
    }

    private static List<ItemStack> selectItems(ClientPlayerEntity player) {
        ArrayList<ItemStack> list = new ArrayList<>();
        if (player == null) return list;
        for (int i = 0; i < 36; i++) list.add(player.getInventory().getStack(i).copy());
        return list;
    }

    private static int countMatching(ClientPlayerEntity player, ItemStack template) {
        if (player == null) return 0;
        int sum = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (isStackValid(stack, template)) sum += stack.getCount();
        }
        return sum;
    }

    private static int calculateList(List<ItemStack> stacks, ItemStack template) {
        return stacks.stream().filter(stack -> isStackValid(stack, template)).mapToInt(ItemStack::getCount).sum();
    }

    private void refreshStates() {
        int wanted = Math.clamp(this.amountBotov.get().intValue(), 1, 3);
        while (this.kitStartStates.size() < wanted) this.kitStartStates.add(new KitStartState());
        while (this.kitStartStates.size() > wanted) this.kitStartStates.remove(this.kitStartStates.size() - 1).clearState();
    }

    private void tickBotList() {
        long now = System.currentTimeMillis();
        if (now - this.timestamp >= 1000L) {
            this.timestamp = now;
            ArrayList<String> options = new ArrayList<>();
            options.add("Автоматически");
            for (BotSession session : availableBots()) options.add(session.name());
            // Target ModeSetting options are immutable after construction; the
            // source rebuilt them each second. Kept as a no-op refresh hook.
        }
    }

    private void applyTick() {
        if (mc.player == null || mc.world != this.worldRef || mc.getNetworkHandler() != this.connectionRef) {
            if (!this.title.isBlank()) {
                dispatchChat(this.title);
                this.title = "";
            } else if (this.kitStartStates.stream().anyMatch(state -> state.stage != Stage.DONE)) {
                this.title = "Основной аккаунт сменил мир, подключение или управление";
            }
            return;
        }
        tickBotList();
        refreshStates();
        for (KitStartState state : List.copyOf(this.kitStartStates)) {
            if (state.stage == Stage.DONE) continue;
            state.tick();
            if (!state.message.isBlank()) {
                dispatchChat("[" + (state.session == null ? "вход" : state.session.name()) + "]: " + state.message);
                state.message = "";
            }
            if (state.stage == Stage.DONE) state.clearState();
            if (!this.title.isBlank()) return;
        }
        if (!this.kitStartStates.isEmpty() && this.kitStartStates.stream().allMatch(state -> state.stage == Stage.DONE)) {
            // keep module enabled; states were cleared above
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (System.currentTimeMillis() < this.elapsedMs) return;
        applyTick();
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.title = "";
        this.total = 0;
        this.limit = 0;
        this.kitStartStates.clear();
        this.kitStartState = null;
        this.kitStartStateValue = null;
        if (mc.player != null && mc.world != null && mc.getNetworkHandler() != null && !BotManager.get().isApplyingProfile()) {
            this.text = mc.player.getName().getString();
            this.label = (mc.getCurrentServerEntry() == null || mc.getCurrentServerEntry().address == null) ? "" : mc.getCurrentServerEntry().address;
            this.connectionRef = mc.getNetworkHandler();
            this.worldRef = mc.world;
            this.count = calculateGrief();
            if (this.count < 1) this.title = "Номер грифа не найден в скорборде";
            else if (parseHistory()) refreshStates();
        } else {
            this.title = "Включи AutoBotFarm с основного аккаунта на сервере";
        }
    }

    @Override
    public void onDisable() {
        for (KitStartState state : List.copyOf(this.kitStartStates)) state.clearState();
        this.kitStartStates.clear();
        this.kitStartState = null;
        this.kitStartStateValue = null;
        this.connectionRef = null;
        this.worldRef = null;
        super.onDisable();
    }

    private final class KitStartState {
        private BotSession session;
        private String message = "";
        private int delay;
        private boolean active;
        private boolean running;
        private boolean ready;
        private long lastTickMs;
        private long startTimeMs;
        private long deadlineMs;
        private Stage stage = Stage.NEXT;
        private List<ItemStack> itemStacks = List.of();
        private ItemStack stack = ItemStack.EMPTY;
        private int interval = -1;
        private int duration;
        private int elapsed;
        private int capacity;
        private int countCurrent;
        private AutoBotFarmMassState massState;

        private void applyStage(Stage next) {
            this.stage = next;
            this.delay = 0;
            this.startTimeMs = System.currentTimeMillis();
        }

        private void applyTime(long timeoutMs, String failure) {
            if (System.currentTimeMillis() - this.startTimeMs > timeoutMs) {
                this.message = failure;
                this.applyStage(Stage.DONE);
            }
        }

        private void clearState() {
            this.session = null;
            this.stage = Stage.DONE;
            this.message = "";
        }

        private void finishCycle() {
            BotManager.get().run(this.session, () -> {
                if (this.session != null && this.session.player() != null) this.session.player().closeHandledScreen();
            });
            if (!AutoBotFarm.this.povtoryatTsikl.get()) {
                applyStage(Stage.DONE);
            } else {
                this.ready = true;
                this.lastTickMs = System.currentTimeMillis() + AutoBotFarm.this.pauseMezhduBotami.get().longValue() * 1000L;
                this.session = null;
                applyStage(Stage.NEXT);
            }
        }

        private void refreshState() {
            this.ready = true;
            applyStage(Stage.NEXT);
            this.lastTickMs = System.currentTimeMillis() + AutoBotFarm.this.pauseMezhduBotami.get().longValue() * 1000L;
        }

        private void sendBotCommand(String command) {
            if (this.session == null) return;
            BotManager.get().send(this.session, "/" + command);
        }

        private void tick() {
            if (this.session != null && this.session.player() != null && this.session.player().isDead()) {
                this.message = "Бот погиб во время задания";
                applyStage(Stage.DONE);
                return;
            }
            switch (this.stage) {
                case NEXT -> {
                    if (this.session == null) {
                        if (System.currentTimeMillis() < this.lastTickMs) return;
                        List<BotSession> available = availableBots();
                        if (available.isEmpty()) {
                            // No spare session yet; BotManager owns reconnects.
                            return;
                        }
                        this.session = available.get(0);
                        AutoBotFarm.this.kitStartStateValue = this;
                        applyStage(Stage.CONNECT);
                    } else {
                        applyStage(Stage.CONNECT);
                    }
                }
                case CONNECT -> {
                    if (this.session == null || !this.session.isConnected() || !this.session.isInWorld()) {
                        applyTime(300000L, "Бот не получил приветствие ReallyWorld");
                        return;
                    }
                    if (AutoBotFarm.this.kitStartStateValue == this) AutoBotFarm.this.kitStartStateValue = null;
                    AutoBotFarm.this.ticks = 0;
                    BotManager.get().run(this.session, () -> {
                        int grief = this.session.world() == null ? -1 : PriceFormatter.parseScoreboard(this.session.world().getScoreboard());
                        if (grief == AutoBotFarm.this.count || grief < 0) {
                            sendBotCommand("bp");
                            applyStage(Stage.PROBE);
                        } else {
                            applyStage(Stage.JOIN);
                        }
                    });
                }
                case JOIN -> {
                    boolean joined = false;
                    if (this.session != null && this.session.world() != null) {
                        joined = PriceFormatter.parseScoreboard(this.session.world().getScoreboard()) == AutoBotFarm.this.count;
                    }
                    if (joined) {
                        sendBotCommand(this.active ? "kit start" : "bp");
                        applyStage(this.active ? Stage.KIT : Stage.PROBE);
                    } else {
                        applyTime(120000L, "Бот не вошёл на гриф");
                    }
                }
                case PROBE -> {
                    boolean menuOpen = false;
                    boolean hasSunflower = false;
                    if (this.session != null && this.session.player() != null) {
                        ClientPlayerEntity botPlayer = this.session.player();
                        menuOpen = botPlayer.currentScreenHandler != null
                            && botPlayer.currentScreenHandler.slots.stream()
                                .anyMatch(slot -> slot.inventory != botPlayer.getInventory() && !slot.getStack().isEmpty());
                        hasSunflower = botPlayer.currentScreenHandler != null
                            && botPlayer.currentScreenHandler.slots.stream()
                                .anyMatch(slot -> slot.inventory != botPlayer.getInventory() && slot.getStack().isOf(Items.SUNFLOWER));
                    }
                    if (!menuOpen) {
                        applyTime(20000L, "Меню БП не открылось");
                        return;
                    }
                    if (!hasSunflower) return;
                    if (this.session != null) {
                        BotManager.get().run(this.session, () -> this.session.player().closeHandledScreen());
                    }
                    int target = AutoBotFarm.this.targetRomashek.is("79 ромашек") ? 79 : 149;
                    int griefCount = PriceFormatter.parseScoreboard(mc.world.getScoreboard());
                    if (griefCount >= 0 && PriceFormatter.calculate(griefCount) > target && !this.active) {
                        dispatchChat("У " + this.session.name() + " нет подходящей пары заданий");
                        refreshState();
                        return;
                    }
                    this.active = true;
                    this.massState = new AutoBotFarmMassState();
                    this.massState.setLabel(this.session == null ? "" : this.session.name());
                    this.massState.setHovered(true);
                    this.massState.assignText(AutoBotFarm.this.targetRomashek.is("79 ромашек") ? "79E" : "149E");
                    sendBotCommand("kit start");
                    applyStage(Stage.KIT);
                }
                case KIT -> {
                    this.delay++;
                    if (this.delay > 20) {
                        applyStage(Stage.QUESTS);
                    } else {
                        applyTime(20000L, "Бот не получил кит старт");
                    }
                }
                case QUESTS -> {
                    this.delay++;
                    // Source: autoBotFarmMassState.register() until COMPLETED -> eventshop.
                    if (this.massState != null) {
                        this.massState.register();
                        if (!this.massState.isFocused()) {
                            if (this.massState.getStage() == AutoBotFarmMassState.Stage.COMPLETED) {
                                if (this.session != null) {
                                    BotManager.get().run(this.session, () -> {
                                        if (this.session.player() != null) this.session.player().closeHandledScreen();
                                    });
                                }
                                sendBotCommand("eventshop");
                                applyStage(Stage.SHOP);
                            } else {
                                this.message = "Задания БП остановились до завершения";
                            }
                        }
                    } else if (this.delay > 40) {
                        if (this.session != null) {
                            BotManager.get().run(this.session, () -> {
                                if (this.session.player() != null) this.session.player().closeHandledScreen();
                            });
                        }
                        sendBotCommand("eventshop");
                        applyStage(Stage.SHOP);
                    }
                }
                case SHOP -> {
                    boolean rewardPresent = false;
                    if (this.session != null && this.session.player() != null) {
                        var handler = this.session.player().currentScreenHandler;
                        int index = PriceFormatter.calculate(AutoBotFarm.this.targetRomashek.is("79 ромашек") ? 79 : 150);
                        rewardPresent = handler != null && index < handler.slots.size() && !handler.getSlot(index).getStack().isEmpty();
                    }
                    if (!rewardPresent) {
                        applyTime(20000L, "Награда не появилась в /eventshop");
                        return;
                    }
                    int index = PriceFormatter.calculate(AutoBotFarm.this.targetRomashek.is("79 ромашек") ? 79 : 150);
                    this.itemStacks = this.session.player() == null ? List.of() : selectItems(this.session.player());
                    BotManager.get().run(this.session, () -> {
                        ClientPlayerEntity botPlayer = this.session.player();
                        if (botPlayer != null && this.session.interaction() != null) {
                            this.session.interaction().clickSlot(botPlayer.currentScreenHandler.syncId, index, 0, SlotActionType.PICKUP, botPlayer);
                            botPlayer.closeHandledScreen();
                        }
                    });
                    applyStage(Stage.PURCHASE);
                }
                case PURCHASE -> {
                    if (this.session == null || this.session.player() == null) return;
                    List<ItemStack> now = selectItems(this.session.player());
                    ArrayList<Integer> gained = new ArrayList<>();
                    for (int i = 0; i < 36; i++) {
                        ItemStack stack = now.get(i);
                        if (stack.isEmpty()) continue;
                        int diff = calculateList(now, stack) - calculateList(this.itemStacks, stack);
                        if (diff > 0 && gained.stream().noneMatch(other -> isStackValid(now.get(other), stack))) gained.add(i);
                    }
                    if (gained.size() == 1) {
                        this.interval = gained.get(0);
                        this.stack = now.get(this.interval).copy();
                        this.duration = calculateList(now, this.stack) - calculateList(this.itemStacks, this.stack);
                        this.deadlineMs = 0L;
                        this.running = false;
                        applyStage(Stage.TPA);
                    } else {
                        applyTime(20000L, gained.isEmpty() ? "Сервер не подтвердил покупку награды" : "Получено несколько разных предметов; передача остановлена");
                    }
                }
                case TPA -> {
                    if (AutoBotFarm.this.kitStartState != null && AutoBotFarm.this.kitStartState != this) return;
                    if (AutoBotFarm.this.kitStartState == null) {
                        AutoBotFarm.this.kitStartState = this;
                        this.startTimeMs = System.currentTimeMillis();
                    }
                    PlayerEntity killer = null;
                    if (this.session != null && this.session.world() != null) {
                        for (PlayerEntity player : this.session.world().getPlayers()) {
                            if (player.getName().getString().equalsIgnoreCase(AutoBotFarm.this.text)) killer = player;
                        }
                    }
                    if (killer != null && this.session.player() != null && this.session.player().distanceTo(killer) < 24.0F) {
                        applyStage(Stage.APPROACH);
                        return;
                    }
                    long now = System.currentTimeMillis();
                    if (now - this.deadlineMs >= 15000L) {
                        sendBotCommand("tpa " + AutoBotFarm.this.text);
                        this.deadlineMs = now;
                        this.running = false;
                    } else if (!this.running && now - this.deadlineMs >= 800L && mc.getNetworkHandler() != null) {
                        mc.getNetworkHandler().sendChatCommand("tpaccept " + this.session.name());
                        this.running = true;
                    }
                    applyTime(120000L, "Основной игрок не подтвердил телепортацию");
                }
                case APPROACH -> {
                    PlayerEntity killer = null;
                    if (this.session != null && this.session.world() != null) {
                        for (PlayerEntity player : this.session.world().getPlayers()) {
                            if (player.getName().getString().equalsIgnoreCase(AutoBotFarm.this.text)) killer = player;
                        }
                    }
                    if (killer == null) {
                        applyStage(Stage.TPA);
                        return;
                    }
                    if (this.session.player() != null && this.session.player().distanceTo(killer) > 2.0F) {
                        String error = NechegoDobyvatScanner.findText(killer.getBlockPos(), 1);
                        if (error != null) this.message = error;
                        applyTime(60000L, "Бот не подошёл к основному игроку");
                        return;
                    }
                    if (this.session != null) {
                        final PlayerEntity killerFinal = killer;
                        BotManager.get().run(this.session, () -> {
                            ClientPlayerEntity botPlayer = this.session.player();
                            if (botPlayer == null || killerFinal == null) return;
                            botPlayer.lookAt(net.minecraft.command.argument.EntityAnchorArgumentType.EntityAnchor.EYES, killerFinal.getEyePos());
                            botPlayer.getInventory().setSelectedSlot(this.interval < 9 ? this.interval : 0);
                        });
                    }
                    if (this.interval < 0 || this.session == null || this.session.player() == null
                        || !isStackValid(this.session.player().getInventory().getStack(this.interval), this.stack)) {
                        this.message = "Награда изменилась до передачи";
                        return;
                    }
                    this.capacity = calculateList(selectItems(this.session.player()), this.stack);
                    this.elapsed = countMatching(mc.player, this.stack);
                    this.countCurrent = 0;
                    applyStage(Stage.DROP);
                }
                case DROP -> {
                    if (this.session == null || this.session.player() == null || this.session.interaction() == null) return;
                    BotManager.get().run(this.session, () -> {
                        ClientPlayerEntity botPlayer = this.session.player();
                        if (botPlayer == null) return;
                        if (botPlayer.currentScreenHandler != botPlayer.playerScreenHandler) botPlayer.closeHandledScreen();
                        if (this.delay == 1) {
                            if (this.duration != botPlayer.getInventory().getStack(this.interval).getCount()) {
                                this.message = "Награда смешалась с прежним стеком; передача остановлена";
                                return;
                            }
                            int width = this.interval < 9 ? this.interval + 36 : this.interval;
                            this.session.interaction().clickSlot(0, width, 1, SlotActionType.THROW, botPlayer);
                            applyStage(Stage.CONFIRM);
                        }
                    });
                    this.delay++;
                }
                case CONFIRM -> {
                    int botLeft = this.session == null || this.session.player() == null ? 0 : calculateList(selectItems(this.session.player()), this.stack);
                    int mainGained = countMatching(mc.player, this.stack) - this.elapsed;
                    if (this.capacity - botLeft >= this.duration && mainGained >= this.duration) {
                        if (++this.countCurrent >= 3) {
                            AutoBotFarm.this.total++;
                            dispatchChat("Награда передана, циклов " + AutoBotFarm.this.total);
                            if (this.session != null) AutoBotFarm.this.markUsed(this.session.name());
                            finishCycle();
                        }
                    } else {
                        this.countCurrent = 0;
                    }
                    applyTime(20000L, "Передача не подтверждена обоими инвентарями; повторного выброса не будет");
                }
                case OFF, DONE -> {
                }
            }
        }
    }
}

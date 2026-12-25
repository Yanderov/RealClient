package realclient.bots.mine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;
import realclient.bots.BotContext;
import realclient.bots.BotManager;
import realclient.bots.BotSession;
import realclient.mixin.PlayerListHudAccessor;

/**
 * SantaClient's rejoin: /hub and back to the wanted anarchy through the menu of HolyWorld, ReallyWorld,
 * FunTime and SpookyTime. Runs inside the context of the session it works for.
 */
public final class BotRejoin {
    private enum Mode { ANARCHY, GRIEF }

    private enum Kind { UNKNOWN, LITE_SPLIT, LITE, CLASSIC }

    private enum Group {
        SOLO("Соло", 0), DUO("Дуо", 1), TRIO("Трио", 2), CLAN("Клан", 3), NONE("", -1);

        private final String title;
        private final int tabSlot;

        Group(String title, int tabSlot) {
            this.title = title;
            this.tabSlot = tabSlot;
        }

        private static Group of(int anarchy) {
            if (anarchy >= 1 && anarchy <= 12) return SOLO;
            if (anarchy >= 13 && anarchy <= 26) return DUO;
            if (anarchy >= 27 && anarchy <= 39) return TRIO;
            return anarchy >= 40 ? CLAN : NONE;
        }

        private static Group of(String text) {
            for (Group group : values()) {
                if (group != NONE && text.contains(group.title)) return group;
            }
            return NONE;
        }
    }

    private enum Click { NOT_FOUND, PAGED, CLICKED }

    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final long TIMEOUT = 30000L;
    private static final long CLICK_DELAY = 300L;
    /** Anarchies bound to an account. */
    static final Set<Integer> BLOCKED = Set.of(2, 11, 21, 29);

    private boolean active;
    private Mode mode = Mode.ANARCHY;
    private int number = -1;
    private Kind kind = Kind.UNKNOWN;
    private String groupTitle = "";
    private boolean listOpened;
    private boolean tabClicked;
    private int tabWait;
    private final List<Integer> triedTabs = new ArrayList<>();
    private boolean commandSent;
    private boolean compassUsed;
    private long stepAt;
    private long startedAt;
    private long nextClickAt;

    public void start(Integer wanted) {
        if (mc.player == null || mc.world == null) return;
        reset();
        this.mode = autoMode();
        readCurrent();
        if (wanted != null) {
            if (holyWorld()) {
                if (this.kind == Kind.UNKNOWN) this.kind = Kind.LITE_SPLIT;
                if (!accept(wanted)) {
                    wrongNumber();
                    return;
                }
            } else {
                this.number = wanted;
            }
        } else if (reallyWorld() && this.mode == Mode.ANARCHY) {
            wrongNumber();
            return;
        }

        if (holyWorld()) {
            if (this.kind == Kind.UNKNOWN) {
                say("Неизвестный режим сервера!");
                reset();
                return;
            }
            if (this.number <= 0) {
                wrongNumber();
                return;
            }
            if (BLOCKED.contains(this.number)) {
                say("Анархия #" + this.number + " с привязкой к аккаунту — не захожу");
                reset();
                return;
            }
        } else if (!funTime() && !spooky()) {
            if (!reallyWorld()) {
                say("Этот сервер не поддерживается");
                reset();
                return;
            }
        } else {
            this.number = this.number > 0 ? this.number : currentAnarchy();
            if (this.number <= 0) {
                wrongNumber();
                return;
            }
        }

        // Remember the grief before leaving to the hub: afterwards the sidebar no longer shows it.
        if (this.number <= 0 && reallyWorld() && this.mode == Mode.GRIEF) {
            this.number = currentGrief();
        }

        long now = System.currentTimeMillis();
        this.stepAt = now;
        this.startedAt = now;
        mc.player.networkHandler.sendChatCommand("hub");
        this.active = true;
        say("Перезахожу" + (this.number > 0 ? " on " + this.number : "") + "…");
    }

    public void stop() {
        if (this.active) say("Остановлено");
        reset();
    }

    public boolean active() {
        return this.active;
    }

    private void reset() {
        this.active = false;
        this.mode = Mode.ANARCHY;
        this.number = -1;
        this.kind = Kind.UNKNOWN;
        this.groupTitle = "";
        resetTabs();
        this.listOpened = false;
        this.commandSent = false;
        this.compassUsed = false;
        this.nextClickAt = 0L;
    }

    private void resetTabs() {
        this.tabClicked = false;
        this.tabWait = 0;
        this.triedTabs.clear();
    }

    private void wrongNumber() {
        say("Неверный номер сервера!");
        reset();
    }

    private static Mode autoMode() {
        if (reallyWorld()) return Mode.GRIEF;
        return (funTime() || spooky()) && griefHeader() ? Mode.GRIEF : Mode.ANARCHY;
    }

    public void tick() {
        if (!this.active || mc.player == null || mc.world == null) return;
        if (System.currentTimeMillis() - this.startedAt > TIMEOUT) {
            say("Не получилось зайти — время вышло");
            reset();
            return;
        }
        if (holyWorld()) holyWorldStep();
        else if (funTime() || spooky()) commandStep();
        else if (reallyWorld()) compassStep();
    }

    private boolean elapsed(long millis) {
        return System.currentTimeMillis() - this.stepAt >= millis;
    }

    private void commandStep() {
        if (elapsed(1000L) && (mc.world.getDifficulty() == Difficulty.EASY || inHub() || elapsed(4000L))) {
            mc.player.networkHandler.sendChatCommand("an" + this.number);
            reset();
        }
    }

    private void compassStep() {
        if (!elapsed(300L)) return;
        if (!this.compassUsed) {
            if (useCompass()) {
                this.compassUsed = true;
                this.stepAt = System.currentTimeMillis();
            }
            return;
        }
        GenericContainerScreenHandler menu = menu();
        if (menu == null) return;
        String title = plain(mc.currentScreen.getTitle().getString());
        boolean grief = this.mode == Mode.GRIEF;
        if (title.contains("выбор сервера") || title.contains("выберите сервер")) {
            int slot = serverSlot(menu, grief);
            if (slot != -1) {
                click(menu, slot);
                this.stepAt = System.currentTimeMillis();
            }
        } else if (title.contains("выбор мира") && (!grief || title.contains("гриф"))) {
            int wanted = this.number > 0 ? this.number : (grief ? currentGrief() : -1);
            if (wanted <= 0) {
                wrongNumber();
                return;
            }
            Click result = clickWorld(menu, title, wanted, grief);
            if (result == Click.CLICKED) reset();
            else if (result == Click.PAGED) this.stepAt = System.currentTimeMillis();
        }
    }

    private boolean useCompass() {
        if (mc.interactionManager == null) return false;
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(Items.COMPASS)) {
                mc.player.getInventory().setSelectedSlot(slot);
                mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                return true;
            }
        }
        return false;
    }

    private static int serverSlot(GenericContainerScreenHandler menu, boolean grief) {
        int size = topSize(menu);
        int fallback = -1;
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = menu.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            String text = plain(describe(stack));
            if (grief) {
                if (stack.isOf(Items.CRAFTING_TABLE) && (text.contains("гриф") || text.contains("выжив"))) return slot;
                if (fallback == -1 && text.contains("гриф")) fallback = slot;
            } else if (text.contains("анарх")) {
                return slot;
            }
        }
        if (grief) {
            for (int slot = 0; slot < size; slot++) {
                if (menu.getSlot(slot).getStack().isOf(Items.CRAFTING_TABLE)) return slot;
            }
        }
        return fallback;
    }

    private Click clickWorld(GenericContainerScreenHandler menu, String title, int wanted, boolean grief) {
        int size = topSize(menu);
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = menu.getSlot(slot).getStack();
            if (!stack.isEmpty() && worldNumber(stack, grief) == wanted) {
                click(menu, slot);
                return Click.CLICKED;
            }
        }
        int guessed = gridSlot(menu, title, wanted);
        if (guessed != -1) {
            click(menu, guessed);
            return Click.CLICKED;
        }
        int lowest = Integer.MAX_VALUE;
        int highest = -1;
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = menu.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            int found = worldNumber(stack, grief);
            if (found > 0) {
                lowest = Math.min(lowest, found);
                highest = Math.max(highest, found);
            }
        }
        if (highest <= 0) return hasNextPage(title) ? turnPage(menu, true) : Click.NOT_FOUND;
        if (wanted < lowest && page(title) > 1) return turnPage(menu, false);
        return wanted > highest && hasNextPage(title) ? turnPage(menu, true) : Click.NOT_FOUND;
    }

    private static int gridSlot(GenericContainerScreenHandler menu, String title, int wanted) {
        int page = page(title);
        if (page <= 0) return -1;
        int index = wanted - (page - 1) * 32;
        if (index < 1 || index > 32) return -1;
        int row = (index - 1) / 8;
        int column = (index - 1) % 8;
        if (column >= 4) column++;
        int slot = row * 9 + column;
        if (slot >= topSize(menu)) return -1;
        ItemStack stack = menu.getSlot(slot).getStack();
        return !stack.isEmpty() && !stack.isOf(Items.ARROW) ? slot : -1;
    }

    private Click turnPage(GenericContainerScreenHandler menu, boolean forward) {
        int size = topSize(menu);
        int fallback = -1;
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = menu.getSlot(slot).getStack();
            if (!stack.isOf(Items.ARROW) && !stack.isOf(Items.SPECTRAL_ARROW)) continue;
            String text = plain(describe(stack));
            if (forward) {
                if (text.contains("след") || text.contains("даль") || text.contains("next")) return paged(menu, slot);
                if (slot % 9 >= 4) fallback = slot;
            } else {
                if (text.contains("пред") || text.contains("назад") || text.contains("previous") || text.contains("back")) {
                    return paged(menu, slot);
                }
                if (slot % 9 <= 4 && fallback == -1) fallback = slot;
            }
        }
        return fallback == -1 ? Click.NOT_FOUND : paged(menu, fallback);
    }

    private Click paged(GenericContainerScreenHandler menu, int slot) {
        click(menu, slot);
        return Click.PAGED;
    }

    private static int worldNumber(ItemStack stack, boolean grief) {
        String text = plain(describe(stack));
        int hash = text.indexOf('#');
        if (hash >= 0) {
            int number = numberFrom(text, hash + 1);
            if (number > 0) return number;
        }
        for (String word : grief ? new String[]{"гриф", "grief"} : new String[]{"анарх", "anarchy"}) {
            int at = text.indexOf(word);
            if (at >= 0) {
                int number = numberFrom(text, at + word.length());
                if (number > 0) return number;
            }
        }
        return -1;
    }

    /** Current page of a title like "... 1/3". */
    private static int page(String title) {
        int slash = title.indexOf('/');
        if (slash == -1) return -1;
        int end = slash - 1;
        while (end >= 0 && !Character.isDigit(title.charAt(end))) end--;
        if (end < 0) return -1;
        int start = end;
        while (start >= 0 && Character.isDigit(title.charAt(start))) start--;
        return parse(title.substring(start + 1, end + 1));
    }

    private static boolean hasNextPage(String title) {
        int slash = title.indexOf('/');
        int page = page(title);
        int pages = slash == -1 ? -1 : numberFrom(title, slash + 1);
        return page <= 0 || pages <= 0 || page < pages;
    }

    private void holyWorldStep() {
        Screen screen = mc.currentScreen;
        GenericContainerScreenHandler menu = menu();
        if (menu == null) {
            if (screen == null && hasCompass() && !this.commandSent) {
                this.commandSent = true;
                if (this.kind == Kind.LITE_SPLIT) resetTabs();
                mc.player.networkHandler.sendChatCommand(this.kind == Kind.LITE_SPLIT ? "lite" : "menu");
            }
        } else if (!isEmpty(menu)) {
            String title = screen.getTitle().getString();
            switch (this.kind) {
                case LITE_SPLIT -> liteSplit(menu, title);
                case LITE -> lite(menu, title);
                case CLASSIC -> classic(menu, title);
                default -> { }
            }
        }
    }

    private void liteSplit(GenericContainerScreenHandler menu, String title) {
        if (title.contains("Выберите режим")) {
            if (canClick()) {
                click(menu, 12);
                resetTabs();
            }
        } else if (title.contains("Выбор Лайт анархии")) {
            if (!this.listOpened) {
                this.listOpened = true;
                resetTabs();
            }
            int slot = liteSlot(menu, this.number);
            if (filled(menu, slot)) {
                if (canClick()) {
                    click(menu, slot);
                    reset();
                }
            } else if (this.tabWait > 0) {
                this.tabWait--;
            } else {
                int tab = nextTab(menu);
                if (tab == -1) {
                    say("Лайт #" + this.number + " не найден в меню");
                    reset();
                } else if (!this.tabClicked) {
                    if (canClick()) {
                        click(menu, tab);
                        this.tabClicked = true;
                        this.triedTabs.add(tab);
                        this.tabWait = 5;
                    }
                } else {
                    this.tabClicked = false;
                }
            }
        }
    }

    private void lite(GenericContainerScreenHandler menu, String title) {
        if (!canClick()) return;
        if (title.contains("Выберите режим")) {
            click(menu, 10);
        } else if (title.contains("Выберите сервер Лайт")) {
            int slot = switch (this.number) {
                case 1 -> 11;
                case 2 -> 12;
                case 3 -> 13;
                default -> 10;
            };
            if (filled(menu, slot)) {
                click(menu, slot);
                reset();
            }
        }
    }

    private void classic(GenericContainerScreenHandler menu, String title) {
        if (!canClick()) return;
        if (title.contains("Выберите режим")) {
            click(menu, 15);
        } else if (title.contains("Выберите Классич")) {
            int slot = classicSlot(this.number);
            if (filled(menu, slot)) {
                click(menu, slot);
                reset();
            }
        }
    }

    private boolean accept(int wanted) {
        switch (this.kind) {
            case LITE_SPLIT -> {
                Group group = Group.of(wanted);
                if (group == Group.NONE) return false;
                this.number = wanted;
                this.groupTitle = group.title;
                return true;
            }
            case LITE -> {
                if (wanted < 1 || wanted > 3) return false;
                this.number = wanted;
                return true;
            }
            case CLASSIC -> {
                if (classicSlot(wanted) == -1) return false;
                this.number = wanted;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private void readCurrent() {
        this.kind = Kind.UNKNOWN;
        this.groupTitle = "";
        this.number = -1;
        if (!holyWorld()) return;
        String header = header();
        if (header.isBlank()) {
            StringBuilder names = new StringBuilder();
            for (PlayerListEntry entry : mc.player.networkHandler.getPlayerList()) {
                names.append(entry.getProfile().name()).append(' ');
            }
            header = names.toString();
        }
        if (header.isBlank()) return;
        if (header.contains("Классик")) {
            this.kind = Kind.CLASSIC;
            readNumber(header, "Классик");
        } else if (header.contains("Лайт") && !header.contains("СолоЛайт") && !header.contains("ДуоЛайт")
                && !header.contains("ТриоЛайт") && !header.contains("КланЛайт")) {
            this.kind = Kind.LITE;
            readNumber(header, "Лайт");
        } else if (header.contains("Лайт")) {
            this.kind = Kind.LITE_SPLIT;
            readNumber(header, "Лайт");
        }
    }

    private void readNumber(String header, String kindName) {
        String[] parts = header.split("▶");
        if (parts.length < 2) return;
        String tail = parts[1].replace("Анархия", "").trim();
        String[] numbered = tail.split("#");
        if (numbered.length < 2) return;
        this.groupTitle = tail.replace(kindName, "").replaceAll("#\\d+", "").trim();
        String digits = numbered[1].replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) this.number = parse(digits);
    }

    private int nextTab(GenericContainerScreenHandler menu) {
        if (!this.groupTitle.isBlank()) {
            int named = groupSlot(menu, this.groupTitle);
            if (named != -1 && !this.triedTabs.contains(named)) return named;
            int fixed = Group.of(this.groupTitle).tabSlot;
            if (fixed != -1 && !this.triedTabs.contains(fixed)) return fixed;
        }
        for (int slot = 0; slot < menu.slots.size(); slot++) {
            ItemStack stack = menu.getSlot(slot).getStack();
            if (stack.isEmpty() || this.triedTabs.contains(slot)) continue;
            String text = plain(describe(stack));
            if (!text.contains("#") && text.contains("лайт") && (text.contains("соло") || text.contains("дуо")
                    || text.contains("трио") || text.contains("клан"))) {
                return slot;
            }
        }
        return -1;
    }

    private static int groupSlot(GenericContainerScreenHandler menu, String group) {
        String wanted = plain(group);
        if (wanted.isBlank()) return -1;
        for (int slot = 0; slot < menu.slots.size(); slot++) {
            ItemStack stack = menu.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            String text = plain(describe(stack));
            if (text.contains(wanted) && text.contains("лайт") && !text.contains("#")) return slot;
        }
        return -1;
    }

    private static int liteSlot(GenericContainerScreenHandler menu, int number) {
        if (number <= 0) return -1;
        String tag = "#" + number;
        for (int slot = 0; slot < menu.slots.size(); slot++) {
            ItemStack stack = menu.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            String text = plain(describe(stack));
            if (!text.contains("лайт")) continue;
            int from = 0;
            while (true) {
                int at = text.indexOf(tag, from);
                if (at < 0) break;
                int end = at + tag.length();
                if (end == text.length() || !Character.isDigit(text.charAt(end))) return slot;
                from = end;
            }
        }
        return -1;
    }

    private static int classicSlot(int number) {
        return switch (number) {
            case 1 -> 20;
            case 2 -> 21;
            case 3 -> 22;
            case 4 -> 29;
            case 5 -> 30;
            case 6 -> 31;
            case 7 -> 38;
            case 8 -> 39;
            case 9 -> 40;
            default -> -1;
        };
    }

    private static String address() {
        var handler = mc.getNetworkHandler();
        var info = handler != null ? handler.getServerInfo() : null;
        if (info == null) info = mc.getCurrentServerEntry();
        return info != null && info.address != null ? info.address.toLowerCase(Locale.ROOT) : "";
    }

    private static boolean addressContains(String... parts) {
        String address = address();
        for (String part : parts) {
            if (address.contains(part)) return true;
        }
        return false;
    }

    private static boolean funTime() {
        return addressContains("funtime", "playft");
    }

    private static boolean spooky() {
        return addressContains("spooky");
    }

    private static boolean reallyWorld() {
        return addressContains("reallyworld", "playrw");
    }

    private static boolean holyWorld() {
        if (addressContains("holy", "holly", "playhw")) return true;
        String header = header().toLowerCase(Locale.ROOT);
        return header.contains("holyworld") || header.contains("режимpvp");
    }

    private static boolean griefHeader() {
        return header().toLowerCase(Locale.ROOT).contains("гриф");
    }

    private static int currentAnarchy() {
        String sidebar = sidebar();
        if (funTime()) {
            if (griefHeader()) return sidebar.contains("Гриферский") ? numberAfter(sidebar, '-') : -1;
            if (mc.world.getDifficulty() == Difficulty.EASY) return -1;
        } else if (header().toLowerCase(Locale.ROOT).contains("дуэли")) {
            return 1;
        }
        return sidebar.contains("Анархия") ? numberAfter(sidebar, '-') : -1;
    }

    private static int currentGrief() {
        String sidebar = sidebar();
        return sidebar.contains("ГРИФ") ? numberAfter(sidebar, '#') : -1;
    }

    /** The grief number currently shown in the sidebar ("ГРИФ #49"), or -1 when not on one. */
    public static int detectCurrentGrief() {
        return currentGrief();
    }

    private static boolean inHub() {
        if (mc.player == null || mc.world == null) return false;
        BlockPos at = mc.player.getBlockPos();
        Block below = mc.world.getBlockState(at.down()).getBlock();
        Block floor = mc.world.getBlockState(new BlockPos(at.getX(), 0, at.getZ())).getBlock();
        if (funTime() && mc.world.getDifficulty() == Difficulty.NORMAL) return false;
        if (funTime() || spooky()) return below == Blocks.AIR || floor == Blocks.AIR;
        if (holyWorld()) return mc.world.getBlockState(new BlockPos(at.getX(), 6, at.getZ())).getBlock() == Blocks.SAND;
        return mc.world.getRegistryKey() == World.OVERWORLD && (floor == Blocks.BEDROCK || below == Blocks.BEDROCK);
    }

    /** Tab list header of the session this runs for (a background bot's header never reaches the HUD). */
    private static String header() {
        BotSession session = BotContext.current();
        Text header = session != null ? session.tabHeader()
                : mc.inGameHud == null ? null
                : ((PlayerListHudAccessor) mc.inGameHud.getPlayerListHud()).realclient$getHeader();
        return header != null ? header.getString() : "";
    }

    private static String sidebar() {
        if (mc.world == null) return "";
        ScoreboardObjective objective = mc.world.getScoreboard().getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        return objective != null ? objective.getDisplayName().getString() : "";
    }

    private static GenericContainerScreenHandler menu() {
        return mc.currentScreen instanceof HandledScreen<?>
                && mc.player.currentScreenHandler instanceof GenericContainerScreenHandler handler ? handler : null;
    }

    private boolean canClick() {
        return System.currentTimeMillis() >= this.nextClickAt;
    }

    private void click(GenericContainerScreenHandler menu, int slot) {
        if (mc.interactionManager == null || slot < 0 || slot >= menu.slots.size()) return;
        mc.interactionManager.clickSlot(menu.syncId, slot, 0, SlotActionType.PICKUP, mc.player);
        this.nextClickAt = System.currentTimeMillis() + CLICK_DELAY;
    }

    private static boolean filled(GenericContainerScreenHandler menu, int slot) {
        return slot >= 0 && slot < menu.slots.size() && menu.getSlot(slot).hasStack();
    }

    private static boolean isEmpty(GenericContainerScreenHandler menu) {
        int size = topSize(menu);
        for (int slot = 0; slot < size; slot++) {
            if (menu.getSlot(slot).hasStack()) return false;
        }
        return true;
    }

    private static boolean hasCompass() {
        for (int slot = 0; slot < 36; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(Items.COMPASS)) return true;
        }
        return false;
    }

    private static int topSize(GenericContainerScreenHandler menu) {
        return Math.max(0, menu.slots.size() - 36);
    }

    private static String describe(ItemStack stack) {
        StringBuilder text = new StringBuilder(stack.getName().getString());
        try {
            Item.TooltipContext context = mc.world != null ? Item.TooltipContext.create(mc.world) : Item.TooltipContext.DEFAULT;
            for (Text line : stack.getTooltip(context, mc.player, TooltipType.BASIC)) {
                text.append(' ').append(line.getString());
            }
        } catch (Exception ignored) {
        }
        return text.toString();
    }

    private static String plain(String text) {
        return text == null ? "" : text.replaceAll("§.", "").replace('ё', 'е').replace('Ё', 'Е').toLowerCase(Locale.ROOT);
    }

    private static int numberAfter(String text, char mark) {
        int at = text.indexOf(mark);
        return at < 0 ? -1 : numberFrom(text, at + 1);
    }

    private static int numberFrom(String text, int from) {
        if (from < 0) return -1;
        for (int i = from; i < text.length(); i++) {
            if (Character.isDigit(text.charAt(i))) {
                int end = i + 1;
                while (end < text.length() && Character.isDigit(text.charAt(end))) end++;
                return parse(text.substring(i, end));
            }
        }
        return -1;
    }

    private static int parse(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException error) {
            return -1;
        }
    }

    private static void say(String message) {
        BotSession session = BotContext.current();
        BotManager.notice("§7[RCT] §f" + (session != null ? session.name() + ": " : "") + message);
    }
}

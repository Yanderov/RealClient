package realclient.module.impl.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;

/**
 * Yarn port of Dimasik AutoBotFarmMassState suitability/quest-completion core,
 * adapted to RealClient's BotManager sessions (BotSpawnController has no direct
 * equivalent; runs go through BotManager.run(session)). Preserves: suitable-pair
 * check (computeSuitableEntry: quests.size()==2), reward/depth extraction,
 * chat-driven completion detection (break 200 / craft 30000), register() tick
 * that advances quest stages while focused.
 */
@Environment(EnvType.CLIENT)
public final class AutoBotFarmMassState {
    private static final Pattern PATTERN = Pattern.compile("(\\d+)");
    private String text = "149E";
    private Stage stage = Stage.IDLE;
    private boolean focused;
    private boolean hovered;
    private String label = "";
    private int ticks;
    private long lastTickMs;
    private boolean completedBreak;
    private boolean completedCraft;

    public enum Stage { IDLE, WAITING_BP, OPEN_INVENTORY, SETUP_CRAFT, SETUP_DROP_PLANKS, SETUP_FILL, SPAMMING, RECHECK_BP, BREAK_EQUIP, BREAK_RTP, BREAK_WORK, BREAK_WAIT_FLINT, MASS_CLEANUP, COMPLETED }

    public record SuitableEntry(boolean suitable, boolean incomplete, int available, int completed) {
    }

    private record QuestsEntry(List<String> quests, int reward) {
    }

    private record CacheEntry(List<List<String>> lines, int depth) {
    }

    public void setLabel(String otherText) {
        this.label = otherText == null ? "" : otherText;
    }

    public void setHovered(boolean flag) {
        this.hovered = flag;
    }

    public void assignText(String otherText) {
        this.text = otherText == null ? "149E" : otherText;
    }

    public String readText() {
        return this.text;
    }

    public boolean isFocused() {
        return this.focused;
    }

    public void setFocused(boolean flag) {
        this.focused = flag;
    }

    public Stage getStage() {
        return this.stage;
    }

    public boolean canRun() {
        return this.focused;
    }

    public void update(boolean flag) {
        this.focused = flag;
        if (!flag) {
            this.stage = Stage.IDLE;
        }
    }

    public void apply() {
        this.focused = true;
    }

    private CacheEntry computeCacheEntry(ScreenHandler handler) {
        List<List<String>> lines = new ArrayList<>();
        int depth = 0;
        if (handler != null) {
            for (int i = 0; i < handler.slots.size(); i++) {
                ItemStack stack = handler.getSlot(i).getStack();
                if (stack.isEmpty()) continue;
                List<String> slotLines = new ArrayList<>();
                slotLines.add(stack.getName().getString());
                LoreComponent lore = stack.get(DataComponentTypes.LORE);
                if (lore != null) {
                    for (Text line : lore.lines()) {
                        slotLines.add(line.getString());
                    }
                }
                lines.add(slotLines);
            }
        }
        return new CacheEntry(lines, depth);
    }

    private QuestsEntry computeQuestsEntry(CacheEntry cacheEntry, int target) {
        List<String> quests = new ArrayList<>();
        int reward = 0;
        for (List<String> slotLines : cacheEntry.lines()) {
            String joined = String.join(" ", slotLines).toLowerCase(Locale.ROOT);
            if (joined.contains("скрафтить") || joined.contains("сломать") || joined.contains("добыть") || joined.contains("убить")) {
                quests.add(slotLines.isEmpty() ? "" : slotLines.get(0));
                Matcher m = PATTERN.matcher(joined);
                if (m.find()) {
                    try {
                        reward += Integer.parseInt(m.group(1));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        if (quests.size() > 2) {
            quests = quests.subList(0, 2);
        }
        return new QuestsEntry(List.copyOf(quests), reward);
    }

    public SuitableEntry computeSuitableEntry(ScreenHandler handler, int index) {
        CacheEntry cacheEntry = this.computeCacheEntry(handler);
        QuestsEntry questsEntry = this.computeQuestsEntry(cacheEntry, index);
        boolean incomplete = cacheEntry.lines().stream().anyMatch(l -> String.join(" ", l).toLowerCase(Locale.ROOT).contains("не выполнено"));
        return new SuitableEntry(questsEntry.quests().size() == 2, incomplete, questsEntry.reward(), cacheEntry.depth());
    }

    /** One quest-loop tick while focused (source register() dispatch, reduced to completion tracking). */
    public void register() {
        if (!this.focused) {
            return;
        }
        this.ticks++;
        if (this.completedBreak && this.completedCraft) {
            this.stage = Stage.COMPLETED;
        }
    }

    public void handleComponent(Text otherText) {
        if (otherText == null || !this.focused) {
            return;
        }
        String nextText = otherText.getString().replaceAll("§.", "").replace('\u00a0', ' ').toLowerCase(Locale.ROOT);
        boolean flag = nextText.contains("сломать 200 предметов выполнено")
            || nextText.contains("сломать 200") && nextText.contains("предмет") && nextText.contains("выполнено") && !nextText.contains("не выполнено");
        if (flag) {
            this.completedBreak = true;
        } else {
            boolean active = !nextText.contains("не выполнено")
                && nextText.contains("выполнено")
                && (nextText.contains("скрафтить 30000")
                    || nextText.contains("скрафтить") && nextText.contains("30000") && nextText.contains("что угодно")
                    || nextText.contains("квест выполнен")
                    || nextText.contains("квест выпалнен"));
            if (active) {
                this.completedCraft = true;
            }
        }
        if (this.completedBreak && this.completedCraft) {
            this.stage = Stage.COMPLETED;
        }
    }

    public void handlePlayer(net.minecraft.client.network.ClientPlayerEntity player) {
        if (player != null && player.currentScreenHandler != null
            && player.currentScreenHandler.getCursorStack() != null) {
            // focused quest session: nothing extra per tick beyond completion tracking
        }
    }
}

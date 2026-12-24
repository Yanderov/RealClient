package realclient.module.impl.world;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SpawnerBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ListSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.notifications.Notifications;

/**
 * KeyFinder port (ReallyWorld key search). Settings/constants preserved verbatim;
 * Mojang packets/containers adapted to Yarn. Movement uses NechegoDobyvatScanner
 * (Baritone GoalNear) or the teleport/clip fly helper when Teleport is on.
 * Deviation: the source's chunk-section spawner pre-scan + on-packet position
 * correction are simplified to a periodic block scan around the player and
 * per-tick goal refresh with the same radii/delays.
 */
@IModule(name = "KeyFinder", description = "Поиск ключей по спавнерам на ReallyWorld", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public class KeyFinder extends Module {
    private final SliderSetting radiusPoiska = new SliderSetting("Радиус поиска", 64.0, 4.0, 64.0, 1.0);
    private final BooleanSetting poiskSundukov = new BooleanSetting("Поиск сундуков", true);
    private final BooleanSetting poiskVagonetok = new BooleanSetting("Поиск вагонеток", true);
    private final BooleanSetting onlyRyadomS = new BooleanSetting("Только рядом с спавнером", true);
    private final ListSetting chtoBreakZa = new ListSetting("Что ломать за собой", "Сундуки", "Вагонетки");
    private final ListSetting chtoLutat = new ListSetting("Что лутать",
        "Зачарованные яблоки", "Золотые яблоки", "Ключ Карты", "Зачар книги");
    private final BooleanSetting ec = new BooleanSetting("/ec", false);
    private final BooleanSetting vykidyvatMusor = new BooleanSetting("Выкидывать мусор", true);
    private final SliderSetting delayVzyatiya = new SliderSetting("Задержка взятия", 120.0, 0.0, 1000.0, 10.0);
    private final SliderSetting delayOtkrytiya = new SliderSetting("Задержка открытия", 600.0, 0.0, 3000.0, 50.0);
    private final SliderSetting radiusHodba = new SliderSetting("Радиус ходьба", 256.0, 16.0, 256.0, 1.0);
    private final BooleanSetting teleport = new BooleanSetting("Teleport", false);
    private final BooleanSetting statusVChate = new BooleanSetting("Статус в чате", false);
    private final BooleanSetting autoHeal = new BooleanSetting("Авто /heal", false);
    private final SliderSetting kogdaHealFood = new SliderSetting("Когда /heal(еда)", 7.0, 0.0, 20.0, 1.0)
        .hidden(() -> !this.autoHeal.get());

    public enum SearchMode { SEARCH, GO, OPEN, LOOT, BREAK, DONE }

    private SearchMode searchMode = SearchMode.SEARCH;
    private BlockPos targetPos;
    private ChestMinecartEntity targetMinecart;
    private BlockPos spawnerPos;
    private final Set<Long> visited = new HashSet<>();
    private long phaseStartMs;
    private long lastHealMs;
    private boolean opened;
    private final KeyFinderNuzhenFlyState fly = KeyFinderNuzhenFlyState.getInstance();

    public KeyFinder() {
        this.chtoLutat.selected.addAll(List.of("Зачарованные яблоки", "Золотые яблоки", "Ключ Карты", "Зачар книги"));
        this.addSettings(radiusPoiska, poiskSundukov, poiskVagonetok, onlyRyadomS, chtoBreakZa, chtoLutat,
            ec, vykidyvatMusor, delayVzyatiya, delayOtkrytiya, radiusHodba, teleport, statusVChate, autoHeal, kogdaHealFood);
    }

    private void notify(String message) {
        Notifications.add(message);
        if (this.statusVChate.get() && mc.inGameHud != null) {
            mc.inGameHud.getChatHud().addMessage(Text.literal(message));
        }
    }

    private boolean lootSelected(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        if (stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) return this.chtoLutat.selected.contains("Зачарованные яблоки");
        if (stack.isOf(Items.GOLDEN_APPLE)) return this.chtoLutat.selected.contains("Золотые яблоки");
        if (stack.isOf(Items.ENCHANTED_BOOK)) return this.chtoLutat.selected.contains("Зачар книги");
        String name = stack.getName().getString().toLowerCase(Locale.ROOT);
        if (name.contains("ключ")) return this.chtoLutat.selected.contains("Ключ Карты");
        return false;
    }

    private boolean isChestBlock(BlockPos pos) {
        if (mc.world == null) return false;
        BlockState state = mc.world.getBlockState(pos);
        return state.isOf(Blocks.CHEST) || state.isOf(Blocks.TRAPPED_CHEST) || state.isOf(Blocks.BARREL)
            || state.isOf(Blocks.SHULKER_BOX);
    }

    private BlockPos findSpawnerNear(BlockPos center, int radius) {
        if (mc.world == null) return null;
        int r = Math.max(4, radius);
        for (int x = -r; x <= r; x += 4) {
            for (int y = -8; y <= 8; y += 2) {
                for (int z = -r; z <= r; z += 4) {
                    BlockPos pos = center.add(x, y, z);
                    if (mc.world.getBlockState(pos).getBlock() instanceof SpawnerBlock) return pos;
                }
            }
        }
        return null;
    }

    private boolean hasSpawnerWithin(BlockPos center, int radius) {
        return findSpawnerNear(center, radius) != null;
    }

    private List<BlockPos> scanChests() {
        ArrayList<BlockPos> found = new ArrayList<>();
        if (mc.world == null || mc.player == null || !this.poiskSundukov.get()) return found;
        int r = this.radiusPoiska.get().intValue();
        BlockPos center = mc.player.getBlockPos();
        for (int x = -r; x <= r; x++) {
            for (int y = -16; y <= 16; y++) {
                for (int z = -r; z <= r; z++) {
                    BlockPos pos = center.add(x, y, z);
                    if (visited.contains(pos.asLong())) continue;
                    if (isChestBlock(pos)) {
                        if (this.onlyRyadomS.get() && !hasSpawnerWithin(pos, 16)) continue;
                        found.add(pos);
                    }
                }
            }
        }
        found.sort((a, b) -> Double.compare(a.getSquaredDistance(center), b.getSquaredDistance(center)));
        return found;
    }

    private ChestMinecartEntity scanMinecart() {
        if (mc.world == null || !this.poiskVagonetok.get()) return null;
        ChestMinecartEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof ChestMinecartEntity cart) {
                if (visited.contains(cart.getBlockPos().asLong())) continue;
                if (this.onlyRyadomS.get() && !hasSpawnerWithin(cart.getBlockPos(), 16)) continue;
                double dist = cart.getEntityPos().squaredDistanceTo(mc.player.getEntityPos());
                if (dist < bestDist) {
                    bestDist = dist;
                    best = cart;
                }
            }
        }
        return best;
    }

    private void setPhase(SearchMode mode) {
        this.searchMode = mode;
        this.phaseStartMs = System.currentTimeMillis();
        this.opened = false;
    }

    private void goTo(Vec3d target) {
        if (this.teleport.get() && mc.player != null && mc.world != null) {
            if (this.fly.isValidPlayer(mc.player, mc.world, target.x, target.y + 1.0, target.z)) {
                this.fly.tick(mc.player);
            }
            return;
        }
        int range = this.radiusHodba.get().intValue();
        BlockPos goal = BlockPos.ofFloored(target.x, target.y, target.z);
        String error = NechegoDobyvatScanner.findText(goal, Math.max(1, Math.min(range, 4)));
        if (error != null) notify(error);
    }

    private void maybeHeal() {
        if (!this.autoHeal.get() || mc.player == null || mc.getNetworkHandler() == null) return;
        if (System.currentTimeMillis() - this.lastHealMs < 5000L) return;
        if (mc.player.getHungerManager().getFoodLevel() <= this.kogdaHealFood.get().intValue()
            || mc.player.getHealth() <= this.kogdaHealFood.get().intValue()) {
            mc.getNetworkHandler().sendChatCommand("heal");
            this.lastHealMs = System.currentTimeMillis();
        }
    }

    private void lootOpenedContainer() {
        if (!(mc.player.currentScreenHandler instanceof GenericContainerScreenHandler handler)) return;
        long now = System.currentTimeMillis();
        if (now - this.phaseStartMs < this.delayOtkrytiya.get().longValue()) return;
        for (int i = 0; i < handler.getRows() * 9; i++) {
            ItemStack stack = handler.getSlot(i).getStack();
            if (stack.isEmpty()) continue;
            if (lootSelected(stack)) {
                if (mc.interactionManager != null) {
                    mc.interactionManager.clickSlot(handler.syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
                }
                this.phaseStartMs = now;
                return;
            }
            if (this.vykidyvatMusor.get() && mc.interactionManager != null) {
                mc.interactionManager.clickSlot(handler.syncId, i, 1, SlotActionType.THROW, mc.player);
            }
        }
        mc.player.closeHandledScreen();
        setPhase(SearchMode.BREAK);
    }

    private void breakBehind() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) { setPhase(SearchMode.SEARCH); return; }
        boolean broke = false;
        if (this.targetPos != null && this.chtoBreakZa.selected.contains("Сундуки") && isChestBlock(this.targetPos)) {
            mc.player.lookAt(net.minecraft.command.argument.EntityAnchorArgumentType.EntityAnchor.EYES, Vec3d.ofCenter(this.targetPos));
            mc.interactionManager.attackBlock(this.targetPos, net.minecraft.util.math.Direction.UP);
            broke = true;
        }
        if (this.targetMinecart != null && this.chtoBreakZa.selected.contains("Вагонетки") && !this.targetMinecart.isRemoved()) {
            mc.interactionManager.attackEntity(mc.player, this.targetMinecart);
            broke = true;
        }
        if (!broke) setPhase(SearchMode.SEARCH);
        else if (System.currentTimeMillis() - this.phaseStartMs > 5000L) setPhase(SearchMode.SEARCH);
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (event.isReceive() && this.teleport.get() && this.fly.isReady(event.getPacket())) {
            this.fly.tick(mc.player);
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        maybeHeal();
        long now = System.currentTimeMillis();
        switch (this.searchMode) {
            case SEARCH -> {
                if (this.teleport.get() && this.fly.readState() == KeyFinderNuzhenFlyState.State.RUNNING) {
                    this.fly.tick(mc.player);
                    return;
                }
                List<BlockPos> chests = scanChests();
                ChestMinecartEntity cart = scanMinecart();
                if (!chests.isEmpty() && (cart == null || mc.player.getEntityPos().squaredDistanceTo(Vec3d.ofCenter(chests.get(0)))
                    <= cart.getEntityPos().squaredDistanceTo(mc.player.getEntityPos()))) {
                    this.targetPos = chests.get(0);
                    this.targetMinecart = null;
                    notify("Сундук: " + this.targetPos.toShortString());
                    setPhase(SearchMode.GO);
                } else if (cart != null) {
                    this.targetMinecart = cart;
                    this.targetPos = cart.getBlockPos();
                    notify("Вагонетка с сундуком рядом");
                    setPhase(SearchMode.GO);
                }
            }
            case GO -> {
                Vec3d target = this.targetMinecart != null && !this.targetMinecart.isRemoved()
                    ? this.targetMinecart.getEntityPos() : Vec3d.ofCenter(this.targetPos);
                double dist = mc.player.getEntityPos().distanceTo(target);
                if (dist <= 4.5) {
                    setPhase(SearchMode.OPEN);
                } else if (dist > this.radiusHodba.get().doubleValue()) {
                    notify("Цель дальше радиуса ходьба, пропускаю");
                    if (this.targetPos != null) visited.add(this.targetPos.asLong());
                    setPhase(SearchMode.SEARCH);
                } else {
                    goTo(target);
                    if (now - this.phaseStartMs > 120000L) setPhase(SearchMode.SEARCH);
                }
            }
            case OPEN -> {
                if (now - this.phaseStartMs < this.delayOtkrytiya.get().longValue()) return;
                if (this.targetMinecart != null && !this.targetMinecart.isRemoved()) {
                    mc.interactionManager.interactEntity(mc.player, this.targetMinecart, net.minecraft.util.Hand.MAIN_HAND);
                    this.opened = true;
                } else if (this.targetPos != null && isChestBlock(this.targetPos)) {
                    var hit = new net.minecraft.util.hit.BlockHitResult(
                        Vec3d.ofCenter(this.targetPos), net.minecraft.util.math.Direction.UP, this.targetPos, false);
                    mc.interactionManager.interactBlock(mc.player, net.minecraft.util.Hand.MAIN_HAND, hit);
                    this.opened = true;
                }
                if (this.opened) setPhase(SearchMode.LOOT);
                else if (now - this.phaseStartMs > 10000L) setPhase(SearchMode.SEARCH);
            }
            case LOOT -> lootOpenedContainer();
            case BREAK -> breakBehind();
            case DONE -> setPhase(SearchMode.SEARCH);
        }
        if (this.targetPos != null && this.searchMode == SearchMode.SEARCH) {
            visited.add(this.targetPos.asLong());
            this.targetPos = null;
            this.targetMinecart = null;
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.visited.clear();
        this.fly.reset();
        setPhase(SearchMode.SEARCH);
    }

    @Override
    public void onDisable() {
        this.fly.reset();
        if (NechegoDobyvatScanner.isVisible() || NechegoDobyvatScanner.isReady()) NechegoDobyvatScanner.tick();
        super.onDisable();
    }
}

package realclient.module.impl.player;

import java.util.Random;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Hand;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.player.MoveUtil;

@IModule(
        name = "AntiAFK",
        description = "Предотвращает кик сервером за AFK",
        category = Category.PLAYER,
        bind = -1
)
@Environment(EnvType.CLIENT)
public class AntiAfk extends Module {
    private static final char[] ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();

    private final MultiBooleanSetting actions = new MultiBooleanSetting("Действия",
            new BooleanSetting("Прыжок", false),
            new BooleanSetting("Команда", true),
            new BooleanSetting("Качание рукой", false),
            new BooleanSetting("Поворот камеры", false),
            new BooleanSetting("Случайное движение", false));

    private final SliderSetting delay = new SliderSetting("Задержка (сек)", 20.0, 1.0, 120.0, 1.0);
    private final BooleanSetting randomDelay = new BooleanSetting("Случайная задержка", false);
    private final SliderSetting minDelay = new SliderSetting("Мин. задержка (сек)", 15.0, 5.0, 60.0, 1.0)
            .hidden(() -> !randomDelay.get());
    private final SliderSetting maxDelay = new SliderSetting("Макс. задержка (сек)", 30.0, 10.0, 120.0, 1.0)
            .hidden(() -> !randomDelay.get());
    private final ModeSetting commandType = new ModeSetting("Тип команды", "Случайная", "Случайная")
            .hidden(() -> !actions.get("Команда"));
    private final SliderSetting jumpCount = new SliderSetting("Кол-во прыжков", 1.0, 1.0, 5.0, 1.0)
            .hidden(() -> !actions.get("Прыжок"));
    private final SliderSetting moveDuration = new SliderSetting("Длительность движения (тик)", 10.0, 5.0, 40.0, 1.0)
            .hidden(() -> !actions.get("Случайное движение"));
    private final BooleanSetting resetOnMove = new BooleanSetting("Сброс при движении", true);

    private final Random random = new Random();

    private long lastActionAt;
    private long nextDelay = 20_000L;
    private int moveTicks;
    private int moveDirection = -1;

    public AntiAfk() {
        addSettings(actions, delay, randomDelay, minDelay, maxDelay, commandType, jumpCount, moveDuration, resetOnMove);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        lastActionAt = System.currentTimeMillis();
        nextDelay = (long) (delay.get() * 1_000.0);
        moveTicks = 0;
        moveDirection = -1;
    }

    @Override
    public void onDisable() {
        releaseMovementKeys();
        lastActionAt = System.currentTimeMillis();
        moveTicks = 0;
        moveDirection = -1;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (!enable || mc.player == null || mc.world == null) {
            return;
        }

        if (moveTicks > 0) {
            applyMovement(true);
            moveTicks--;
            return;
        } else if (moveTicks == 0 && moveDirection != -1) {
            applyMovement(false);
            moveDirection = -1;
        }

        if (resetOnMove.get() && MoveUtil.isMoving()) {
            resetTimer();
            return;
        }

        if (System.currentTimeMillis() - lastActionAt >= nextDelay) {
            performActions();
            resetTimer();
        }
    }

    private void resetTimer() {
        lastActionAt = System.currentTimeMillis();
        nextDelay = getNextDelay();
    }

    private void applyMovement(boolean pressed) {
        releaseMovementKeys();

        if (!pressed) {
            return;
        }

        switch (moveDirection) {
            case 0 -> mc.options.forwardKey.setPressed(true);
            case 1 -> mc.options.backKey.setPressed(true);
            case 2 -> mc.options.leftKey.setPressed(true);
            case 3 -> mc.options.rightKey.setPressed(true);
            case 4 -> {
                mc.options.forwardKey.setPressed(true);
                mc.options.leftKey.setPressed(true);
            }
            case 5 -> {
                mc.options.forwardKey.setPressed(true);
                mc.options.rightKey.setPressed(true);
            }
            case 6 -> {
                mc.options.backKey.setPressed(true);
                mc.options.leftKey.setPressed(true);
            }
            case 7 -> {
                mc.options.backKey.setPressed(true);
                mc.options.rightKey.setPressed(true);
            }
            default -> {
            }
        }
    }

    private void releaseMovementKeys() {
        if (mc.options == null) {
            return;
        }
        mc.options.forwardKey.setPressed(false);
        mc.options.backKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.rightKey.setPressed(false);
    }

    private long getNextDelay() {
        if (randomDelay.get()) {
            return (long) ((minDelay.get() + random.nextDouble() * (maxDelay.get() - minDelay.get())) * 1_000.0);
        }
        return (long) (delay.get() * 1_000.0);
    }

    private void performActions() {
        if (actions.get("Прыжок") && mc.player.isOnGround()) {
            int jumps = jumpCount.get().intValue();
            for (int i = 0; i < jumps; i++) {
                if (mc.player.isOnGround()) {
                    mc.player.jump();
                }
            }
        }

        if (actions.get("Команда") && mc.player.networkHandler != null) {
            mc.player.networkHandler.sendChatMessage('/' + randomAlphabetic(5));
        }

        if (actions.get("Качание рукой")) {
            mc.player.swingHand(random.nextBoolean() ? Hand.MAIN_HAND : Hand.OFF_HAND);
        }

        if (actions.get("Поворот камеры")) {
            mc.player.setYaw(random.nextFloat() * 360.0F);
            mc.player.setPitch(random.nextFloat() * 180.0F - 90.0F);
        }

        if (actions.get("Случайное движение")) {
            moveDirection = random.nextInt(8);
            moveTicks = moveDuration.get().intValue();
        }
    }

    private String randomAlphabetic(int length) {
        StringBuilder result = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            result.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return result.toString();
    }
}

package realclient.module.impl.delta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import realclient.module.api.Category;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;

final class DeltaMovementPortContractTest {
    private static final Path DELTA = Path.of("main/java/realclient/module/impl/delta");

    @Test
    void exposesTheDonorNamesCategoriesAndSettings() {
        DeltaWindHop windHop = new DeltaWindHop();
        DeltaNoDelay noDelay = new DeltaNoDelay();
        DeltaNoCrouch noCrouch = new DeltaNoCrouch();
        DeltaSprint sprint = new DeltaSprint();

        assertEquals("Wind Hop", windHop.name);
        assertEquals(Category.MOVEMENT, windHop.category);
        assertTrue(((BooleanSetting) windHop.getSettings().getFirst()).get());

        assertEquals("NoDelay", noDelay.name);
        assertEquals(Category.MOVEMENT, noDelay.category);
        MultiBooleanSetting delays = (MultiBooleanSetting) noDelay.getSettings().getFirst();
        assertEquals(List.of("Поставку блоков", "Прыжки", "Слом блоков", "Быстрая установка"),
                delays.settings.stream().map(setting -> setting.name).toList());
        assertTrue(delays.get("Поставку блоков"));
        assertTrue(delays.get("Прыжки"));
        assertFalse(delays.get("Слом блоков"));
        assertFalse(delays.get("Быстрая установка"));

        assertEquals("No Crouch", noCrouch.name);
        assertTrue(noCrouch.getSettings().isEmpty());
        assertEquals("Sprint", sprint.name);
        assertTrue(sprint.getSettings().isEmpty());

    }

    @Test
    void modernNoCrouchPreservesTheDeltaServerLocalSplit() throws Exception {
        String source = source("DeltaNoCrouch.java");

        assertTrue(source.contains("new PlayerInputC2SPacket"));
        assertTrue(source.contains("input.jump(), wasSneaking, input.sprint()"));
        assertTrue(source.contains("event.setSneak(false)"));
        assertTrue(source.contains("boolean shouldSend = sneaking || wasSneaking"));
        assertTrue(source.indexOf("wasSneaking = sneaking")
                < source.indexOf("sendPacket(createInputPacket"));
        assertFalse(source.contains("PRESS_SHIFT_KEY"));
        assertFalse(source.contains("RELEASE_SHIFT_KEY"));
    }

    @Test
    void keepsTheOtherThreeDonorStateMachines() throws Exception {
        String windHop = source("DeltaWindHop.java");
        assertTrue(windHop.contains("jumpTicks = 2"));
        assertTrue(windHop.contains("if (jumpTicks > 0) jumpTicks--"));
        assertTrue(windHop.contains("if (jumpTicks == 0)"));
        assertTrue(windHop.contains("event.setJump(true)"));

        String sprint = source("DeltaSprint.java");
        assertTrue(sprint.contains("getMovementInput().y > 0.0F"));
        assertTrue(sprint.contains("StatusEffects.BLINDNESS"));
        assertTrue(sprint.contains("getFoodLevel() > 6"));

        String noDelay = source("DeltaNoDelay.java");
        assertTrue(noDelay.contains("getMainHandStack().getItem() instanceof BlockItem"));
        assertTrue(noDelay.contains("!isDeltaScaffoldEnabled()"));
        assertTrue(noDelay.contains("setItemUseCooldown(0)"));
        assertTrue(noDelay.contains("setJumpingCooldown(0)"));
    }

    @Test
    void registersTheRemainingPortsIndependently() throws Exception {
        String manager = Files.readString(Path.of(
                "main/java/realclient/module/api/ModuleManager.java"));

        for (String type : List.of(
                "DeltaWindHop", "DeltaNoDelay", "DeltaSprint")) {
            assertTrue(manager.contains("new realclient.module.impl.delta." + type + "()"));
        }
        // NoJumpDelay was merged into NoDelay (its "Прыжки" toggle): no separate module anymore.
        assertTrue(!manager.contains("WonderfulNoJumpDelay()"));
        // NoCrouch was removed from the client on request
        assertTrue(!manager.contains("DeltaNoCrouch()"));
    }

    private static String source(String file) throws Exception {
        return Files.readString(DELTA.resolve(file));
    }
}

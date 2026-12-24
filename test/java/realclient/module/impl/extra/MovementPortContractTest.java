package realclient.module.impl.extra;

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

final class MovementPortContractTest {
    private static final Path EXTRA = Path.of("main/java/realclient/module/impl/extra");

    @Test
    void exposesTheDonorNamesCategoriesAndSettings() {
        NoDelay noDelay = new NoDelay();
        Sprint sprint = new Sprint();

        assertEquals("NoDelay", noDelay.name);
        assertEquals(Category.MOVEMENT, noDelay.category);
        MultiBooleanSetting delays = (MultiBooleanSetting) noDelay.getSettings().getFirst();
        assertEquals(List.of("Поставку блоков", "Прыжки", "Слом блоков", "Быстрая установка"),
                delays.settings.stream().map(setting -> setting.name).toList());
        assertTrue(delays.get("Поставку блоков"));
        assertTrue(delays.get("Прыжки"));
        assertFalse(delays.get("Слом блоков"));
        assertFalse(delays.get("Быстрая установка"));

        assertEquals("Sprint", sprint.name);
        assertTrue(sprint.getSettings().isEmpty());

    }

    @Test
    void keepsTheOtherDonorStateMachines() throws Exception {
        String sprint = source("Sprint.java");
        assertTrue(sprint.contains("getMovementInput().y > 0.0F"));
        assertTrue(sprint.contains("StatusEffects.BLINDNESS"));
        assertTrue(sprint.contains("getFoodLevel() > 6"));

        String noDelay = source("NoDelay.java");
        assertTrue(noDelay.contains("getMainHandStack().getItem() instanceof BlockItem"));
        assertTrue(noDelay.contains("!isCritScaffoldEnabled()"));
        assertTrue(noDelay.contains("setItemUseCooldown(0)"));
        assertTrue(noDelay.contains("setJumpingCooldown(0)"));
    }

    @Test
    void registersTheRemainingPortsIndependently() throws Exception {
        String manager = Files.readString(Path.of(
                "main/java/realclient/module/api/ModuleManager.java"));

        for (String type : List.of(
                "NoDelay", "Sprint")) {
            assertTrue(manager.contains("new realclient.module.impl.extra." + type + "()"));
        }
        // NoJumpDelay was merged into NoDelay (its "Прыжки" toggle): no separate module anymore.
        assertTrue(!manager.contains("WonderfulNoJumpDelay()"));
        // NoCrouch was removed from the client on request
        assertTrue(!manager.contains("NoCrouch()"));
    }

    private static String source(String file) throws Exception {
        return Files.readString(EXTRA.resolve(file));
    }
}

package realclient.utils.combat;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

final class NEWAutoMaceIntegrationTest {
    private static final Path NEW_AURA = Path.of(
            "main/java/realclient/module/impl/combat/newreleon/NEWAttackAura.java");
    private static final Path AUTO_MACE = Path.of(
            "main/java/realclient/module/impl/combat/newreleon/NEWAutoMaceController.java");
    private static final Path STRIKE = Path.of(
            "main/java/realclient/module/impl/combat/newreleon/aura/attack/NEWStrikeManager.java");

    @Test
    void newAuraContainsEveryLegacyAttackCheckAndAdvancedSetting() throws IOException {
        String source = Files.readString(NEW_AURA);
        for (String setting : new String[]{
                // "Бить через блоки" was removed together with WallBypass (user request)
                "Проверки до удара", "Только с оружием",
                "Не бить если ешь", "Не бить в гуишках", "Пробивать щит",
                "Отжимать щит", "Дополнительно", "Только критами", "Умные криты",
                "Сохранять спринт когда возможно", "Игнорировать голых",
                "Синхронизация с TPS"}) {
            assertTrue(source.contains(setting), setting);
        }
    }

    @Test
    void autoMaceKeepsLegacyConstantsAndFullSwapLifecycle() throws IOException {
        String source = Files.readString(AUTO_MACE);
        assertTrue(source.contains("MIN_MACE_FALL_DISTANCE = 1.5F"));
        assertTrue(source.contains("MACE_HOLD_TIMEOUT_TICKS = 40"));
        assertTrue(source.contains("MACE_RESTORE_DELAY_TICKS = 2"));
        assertTrue(source.contains("MACE_SWAP_COOLDOWN_MS = 300L"));
        assertTrue(source.contains("MACE_PITCH_PREDICTION_TICKS = 20"));
        assertTrue(source.contains("InventoryScope.HOTBAR"));
        assertTrue(source.contains("InventoryScope.INVENTORY"));
        assertTrue(source.contains("prepareForDive"));
        assertTrue(source.contains("queueMaceRestore"));
        assertTrue(source.contains("predictImpactPitch"));
        assertTrue(source.contains("MaceItem.shouldDealAdditionalDamage"));
    }

    @Test
    void strikePipelineWaitsForMaceSwapAndMarksIssuedSmash() throws IOException {
        String source = Files.readString(STRIKE);
        assertTrue(source.contains("isAutoMaceActionPending"));
        assertTrue(source.contains("isAutoMaceDivePrepared"));
        assertTrue(source.contains("isAutoMaceSmashReady"));
        assertTrue(source.contains("handleAutoMaceSmash(config, aura)"));
        assertTrue(source.indexOf("handleAutoMaceSmash(config, aura)")
                < source.indexOf("if (canAttack(config, 1))"));
        assertTrue(source.contains("isOf(Items.MACE)"));
        assertTrue(source.contains("!NEWRaycastAngle.rayTrace(config)"));
        assertTrue(source.contains("shouldDelayAttackAfterShieldRelease(config)"));
        assertTrue(source.contains("onAuraAttackIssued"));
    }
}

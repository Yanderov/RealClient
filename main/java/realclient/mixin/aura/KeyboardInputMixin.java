package realclient.mixin.aura;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import realclient.module.impl.combat.aura.CombatRuntime;
import realclient.module.impl.combat.aura.TriggerSprintCoordinator;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.AngleConstructor;
import realclient.module.impl.combat.aura.event.impl.InputEvent;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
    @ModifyExpressionValue(method = "tick",
            at = @At(value = "NEW", target = "(ZZZZZZZ)Lnet/minecraft/util/PlayerInput;"))
    private PlayerInput realclient$input(PlayerInput original) {
        InputEvent event = CombatRuntime.postEvent(new InputEvent(original));
        PlayerInput input = event.getInput();
        MinecraftClient client = MinecraftClient.getInstance();
        Angle angle = AngleConnection.INSTANCE.getCurrentAngle();
        AngleConstructor plan = AngleConnection.INSTANCE.getCurrentRotationPlan();
        if (client.player == null || angle == null || plan == null
                || !plan.isMoveCorrection() || !plan.isFreeCorrection()) {
            return TriggerSprintCoordinator.INSTANCE.apply(input);
        }
        float critYaw = client.player.getYaw() - angle.getYaw();
        float z = input.forward() == input.backward() ? 0.0F : input.forward() ? 1.0F : -1.0F;
        float x = input.left() == input.right() ? 0.0F : input.left() ? 1.0F : -1.0F;
        float radians = critYaw * MathHelper.RADIANS_PER_DEGREE;
        int sideways = Math.round(x * MathHelper.cos(radians) - z * MathHelper.sin(radians));
        int forward = Math.round(z * MathHelper.cos(radians) + x * MathHelper.sin(radians));
        PlayerInput corrected = new PlayerInput(forward > 0, forward < 0, sideways > 0, sideways < 0,
                input.jump(), input.sneak(), input.sprint());
        return TriggerSprintCoordinator.INSTANCE.apply(corrected);
    }
}

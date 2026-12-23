package realclient.mixin.newreleon;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.NEWTriggerSprintCoordinator;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConstructor;
import realclient.module.impl.combat.newreleon.event.impl.NEWInputEvent;

@Mixin(KeyboardInput.class)
public abstract class NEWKeyboardInputMixin {
    @ModifyExpressionValue(method = "tick",
            at = @At(value = "NEW", target = "(ZZZZZZZ)Lnet/minecraft/util/PlayerInput;"))
    private PlayerInput newreleon$input(PlayerInput original) {
        NEWInputEvent event = NEWCombatRuntime.postEvent(new NEWInputEvent(original));
        PlayerInput input = event.getInput();
        MinecraftClient client = MinecraftClient.getInstance();
        NEWAngle angle = NEWAngleConnection.INSTANCE.getCurrentAngle();
        NEWAngleConstructor plan = NEWAngleConnection.INSTANCE.getCurrentRotationPlan();
        if (client.player == null || angle == null || plan == null
                || !plan.isMoveCorrection() || !plan.isFreeCorrection()) {
            return NEWTriggerSprintCoordinator.INSTANCE.apply(input);
        }
        float deltaYaw = client.player.getYaw() - angle.getYaw();
        float z = input.forward() == input.backward() ? 0.0F : input.forward() ? 1.0F : -1.0F;
        float x = input.left() == input.right() ? 0.0F : input.left() ? 1.0F : -1.0F;
        float radians = deltaYaw * MathHelper.RADIANS_PER_DEGREE;
        int sideways = Math.round(x * MathHelper.cos(radians) - z * MathHelper.sin(radians));
        int forward = Math.round(z * MathHelper.cos(radians) + x * MathHelper.sin(radians));
        PlayerInput corrected = new PlayerInput(forward > 0, forward < 0, sideways > 0, sideways < 0,
                input.jump(), input.sneak(), input.sprint());
        return NEWTriggerSprintCoordinator.INSTANCE.apply(corrected);
    }
}

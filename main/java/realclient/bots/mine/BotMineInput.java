package realclient.bots.mine;

import net.minecraft.client.input.Input;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;

/** Movement keys pressed by the mining engine instead of the keyboard. */
final class BotMineInput extends Input {
    boolean forward;
    boolean jump;
    boolean sprint;
    boolean sneak;

    @Override
    public void tick() {
        this.playerInput = new PlayerInput(this.forward, false, false, false, this.jump, this.sneak, this.sprint && !this.sneak);
        this.movementVector = new Vec2f(0.0F, this.forward ? 1.0F : 0.0F);
    }

    void release() {
        this.forward = false;
        this.jump = false;
        this.sprint = false;
        this.sneak = false;
    }
}

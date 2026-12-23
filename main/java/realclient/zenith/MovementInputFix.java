package realclient.zenith;

import net.minecraft.client.input.Input;

/** Reads the movement vector of the player input (forward = y, strafe = x). */
public final class MovementInputFix {
    private MovementInputFix() {
    }

    public static float getMovementInput(Input input) {
        return input.getMovementInput().y;
    }

    public static float computeValue(Input input) {
        return input.getMovementInput().x;
    }
}

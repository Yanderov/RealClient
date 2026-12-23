package realclient.module.impl.combat.newreleon.event.impl;

import net.minecraft.util.PlayerInput;
import realclient.module.impl.combat.newreleon.event.NEWCancellableEvent;

public class NEWInputEvent extends NEWCancellableEvent {
    private PlayerInput input;

    public NEWInputEvent(PlayerInput input) {
        this.input = input;
    }

    public PlayerInput getInput() {
        return input;
    }

    public void setInput(PlayerInput input) {
        this.input = input;
    }

    public void setJumping(boolean jump) {
        input = new PlayerInput(input.forward(), input.backward(), input.left(), input.right(), jump, input.sneak(), input.sprint());
    }

    public void setSprinting(boolean sprint) {
        input = new PlayerInput(input.forward(), input.backward(), input.left(), input.right(), input.jump(), input.sneak(), sprint);
    }

    public void setDirectional(boolean forward, boolean backward, boolean left, boolean right, boolean sneak, boolean sprint, boolean jump) {
        input = new PlayerInput(forward, backward, left, right, jump, sneak, sprint);
    }

    public void setDirectionalLow(boolean forward, boolean backward, boolean left, boolean right) {
        input = new PlayerInput(forward, backward, left, right, input.jump(), input.sneak(), input.sprint());
    }

    public void inputNone() {
        input = new PlayerInput(false, false, false, false, false, false, false);
    }

    public int forward() {
        return input.forward() ? 1 : input.backward() ? -1 : 0;
    }

    public float sideways() {
        return input.left() ? 1 : input.right() ? -1 : 0;
    }
}

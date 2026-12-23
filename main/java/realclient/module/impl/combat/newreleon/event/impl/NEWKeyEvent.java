package realclient.module.impl.combat.newreleon.event.impl;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import realclient.module.impl.combat.newreleon.event.NEWEvent;

public record NEWKeyEvent(Screen screen, InputUtil.Type type, int key, int action) implements NEWEvent {
}

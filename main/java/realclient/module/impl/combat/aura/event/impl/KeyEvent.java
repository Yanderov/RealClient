package realclient.module.impl.combat.aura.event.impl;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import realclient.module.impl.combat.aura.event.AuraEvent;

public record KeyEvent(Screen screen, InputUtil.Type type, int key, int action) implements AuraEvent {
}

package vesence.wui.client.modules.impl.misc;

import net.minecraft.text.Text;

/** Forwards to the client's NameProtect. */
public final class NameProtect {
    public boolean isEnable() {
        return vesence.module.impl.misc.NameProtect.isEnabled();
    }

    public Text patchText(Text text) {
        if (text == null) return null;
        String original = text.getString();
        String patched = vesence.module.impl.misc.NameProtect.getReplaced(original);
        return patched == null || patched.equals(original) ? text : Text.literal(patched).setStyle(text.getStyle());
    }
}

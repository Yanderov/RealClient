package realclient.utils.notifications;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

@Environment(EnvType.CLIENT)
public enum NotificationPreset {
    FRIEND_ADDED("Friends", "Friend added", 0x55E27A, Items.PLAYER_HEAD),
    FRIEND_REMOVED("Friends", "Friend removed", 0xFF6868, Items.SKELETON_SKULL),
    FRIENDS_CLEARED("Friends", "Friends list cleared", 0xFF8A65, Items.LAVA_BUCKET),

    CONFIG_SAVED("Configs", "Config created", 0x65C7FF, Items.WRITABLE_BOOK),
    CONFIG_LOADED("Configs", "Config loaded", 0x72E6B1, Items.ENCHANTED_BOOK),
    CONFIG_DELETED("Configs", "Config deleted", 0xFF6868, Items.BARRIER),
    CONFIG_RESET("Configs", "Settings cleared", 0xFFB85C, Items.CLOCK),

    MARKER_CREATED("Markers", "Marker created", 0x62D9FF, Items.COMPASS),
    MARKER_REMOVED("Markers", "Marker removed", 0xFF7D73, Items.RECOVERY_COMPASS),

    PARTY_CREATED("Party", "Party created", 0xFFD45C, Items.NETHER_STAR),
    PARTY_JOINED("Party", "Entered Party", 0x73E6C5, Items.ENDER_EYE),
    PARTY_LEFT("Party", "Left Party", 0xFF8A73, Items.ENDER_PEARL),
    PARTY_MEMBER_JOINED("Party", "Member joined", 0x68E889, Items.PLAYER_HEAD),
    PARTY_MEMBER_LEFT("Party", "Member left", 0xFF7474, Items.SKELETON_SKULL),
    PARTY_CODE("Party", "Party code", 0xFFE477, Items.NAME_TAG),

    EVENT_SEARCH_STARTED("EventParser", "Event search started", 0xB991FF, Items.SPYGLASS),
    EVENT_FOUND("EventParser", "Event found", 0xFFB84D, Items.BEACON),
    EVENT_REMOVED("EventParser", "Event removed", 0xFF776D, Items.BARRIER),

    HUD_STYLE("HUD", "HUD style changed", 0x75C8FF, Items.PAINTING),
    TARGET_HUD_STYLE("HUD", "Target HUD changed", 0xBA93FF, Items.PLAYER_HEAD),

    AUTO_ACCEPT("AutoAccept", "Request accepted", 0x65E6A0, Items.ENDER_PEARL),

    IRC_EVENTS("IRC", "IRC", 0x6E86FF, Items.NAME_TAG);

    private final String group;
    private final String title;
    private final int accentColor;
    private final Item icon;

    NotificationPreset(String group, String title, int accentColor, Item icon) {
        this.group = group;
        this.title = title;
        this.accentColor = accentColor;
        this.icon = icon;
    }

    public String group() {
        return this.group;
    }

    public String title() {
        return this.title;
    }

    public String toggleName() {
        if (name().startsWith("IRC_")) return "IRC";
        return switch (this) {
            default -> this.title;
        };
    }

    public int accentColor() {
        return this.accentColor;
    }

    public ItemStack icon() {
        return new ItemStack(this.icon);
    }
}

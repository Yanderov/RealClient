package realclient.module.impl.misc;

import java.util.HashMap;
import java.util.Map;

/** Tracks auction chat ids / seller timestamps used by AutoBuy rescan throttling. */
public final class AutoBuyChatIdState {
    private final Map<String, Long> lastSeenBySeller = new HashMap<>();
    private String lastChatId = "";
    private long lastSeenMs;

    public void clear() {
        this.lastSeenBySeller.clear();
        this.lastChatId = "";
        this.lastSeenMs = 0L;
    }

    public void record(String chatId, String seller) {
        if (chatId != null) this.lastChatId = chatId;
        if (seller != null && !seller.isBlank()) this.lastSeenBySeller.put(seller, System.currentTimeMillis());
        this.lastSeenMs = System.currentTimeMillis();
    }

    public boolean isDuplicate(String chatId, String seller) {
        if (chatId != null && !chatId.isBlank() && chatId.equals(this.lastChatId)) return true;
        Long seen = seller == null ? null : this.lastSeenBySeller.get(seller);
        return seen != null && System.currentTimeMillis() - seen < 1000L;
    }

    public String lastChatId() {
        return this.lastChatId;
    }

    public long lastSeenMs() {
        return this.lastSeenMs;
    }
}

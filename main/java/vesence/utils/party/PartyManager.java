package vesence.utils.party;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;
import vesence.utils.chat.ClientChat;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.utils.notifications.NotificationPreset;
import vesence.utils.notifications.Notifications;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Environment(EnvType.CLIENT)
@Native
public final class PartyManager {

   private static final PartyManager INSTANCE = new PartyManager();

   public static PartyManager getInstance() {
      return INSTANCE;
   }

   private enum Pending {NONE, CREATE, JOIN}

   private final MinecraftClient mc = MinecraftClient.getInstance();
   private final PartyConfig config = new PartyConfig();
   private final Map<String, PartyMember> members = new ConcurrentHashMap<>();

   private volatile PartyClient client;
   private final AtomicBoolean connecting = new AtomicBoolean(false);
   private volatile boolean authed = false;

   private volatile String code = null;
   private volatile String leader = null;

   private volatile Pending pending = Pending.NONE;
   private volatile Pending awaitingPartyState = Pending.NONE;
   private volatile String pendingJoinCode = null;
   private volatile String pendingLeaveCode = null;

   private ScheduledExecutorService scheduler;
   private int tickCounter = 0;

   private volatile String currentUrl = null;
   private volatile String lastGoodUrl = null;
   private int attemptIndex = 0;

   private static final int POS_INTERVAL_TICKS = 4;
   private static final long RECONNECT_DELAY_SEC = 4;

   private PartyManager() {
   }

   public PartyConfig getConfig() {
      return config;
   }

   public void init() {
      config.load();
      scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
         Thread t = new Thread(r, "RealClient-Party");
         t.setDaemon(true);
         return t;
      });
      if (config.isEnabled()) {
         scheduleConnect(1);
      }
   }

   private void scheduleConnect(long delaySec) {
      if (scheduler == null) return;
      scheduler.schedule(this::connectNow, delaySec, TimeUnit.SECONDS);
   }

   private void connectNow() {
      if (!Boolean.getBoolean("vesence.externalServices")) return;
      if (!config.isEnabled()) return;
      if (isConnected()) return;
      if (!connecting.compareAndSet(false, true)) return;

      authed = false;

      List<String> endpoints = config.getEndpoints();
      String url;
      if (lastGoodUrl != null && endpoints.contains(lastGoodUrl)) {
         url = lastGoodUrl;
      } else if (endpoints.isEmpty()) {
         url = config.getUrl();
      } else {
         url = endpoints.get(Math.floorMod(attemptIndex, endpoints.size()));
         attemptIndex++;
      }
      currentUrl = url;

      PartyClient c = new PartyClient(new ClientListener());
      this.client = c;
      c.connect(url);
   }

   public boolean isConnected() {
      PartyClient c = client;
      return c != null && c.isOpen() && authed;
   }

   public boolean isInParty() {
      return code != null;
   }

   public String getCode() {
      return code;
   }

   public String getLeader() {
      return leader;
   }

   public List<PartyMember> getOtherMembers() {
      String self = selfName();
      List<PartyMember> out = new ArrayList<>();
      for (PartyMember m : members.values()) {
         if (self == null || !m.name.equalsIgnoreCase(self)) {
            out.add(m);
         }
      }
      return out;
   }

   public int getMemberCount() {
      return members.size();
   }

   @Exclude
   public boolean isMember(String name) {
      if (name == null || name.isBlank()) return false;
      return members.containsKey(name.toLowerCase(Locale.ROOT));
   }

   public void reconnect() {
      PartyClient c = client;
      if (c != null) c.close();
      authed = false;
      connecting.set(false);
      scheduleConnect(0);
   }

   public void createParty() {
      config.setEnabled(true);
      awaitingPartyState = Pending.CREATE;
      if (isConnected()) {
         send("{\"type\":\"create\"}");
      } else {
         pending = Pending.CREATE;
         connectNow();
         info("Connecting to server...");
      }
   }

   public void joinParty(String joinCode) {
      if (joinCode == null || joinCode.isBlank()) {
         error("Specify a code: .party join <code>");
         return;
      }
      String normalized = joinCode.trim().toUpperCase(Locale.ROOT);
      config.setEnabled(true);
      awaitingPartyState = Pending.JOIN;
      if (isConnected()) {
         sendJoin(normalized);
      } else {
         pending = Pending.JOIN;
         pendingJoinCode = normalized;
         connectNow();
         info("Connecting to server...");
      }
   }

   public void leaveParty() {
      if (!isInParty()) {
         info("You are not in a party");
         return;
      }
      send("{\"type\":\"leave\"}");
      pendingLeaveCode = this.code;
      clearParty();
      info("You left the party");
   }

   @EventInit
   @Exclude
   public void onUpdate(EventUpdate event) {
      if (!isConnected() || !isInParty()) return;
      if (++tickCounter < POS_INTERVAL_TICKS) return;
      tickCounter = 0;

      if (mc.player == null || mc.world == null) return;

      try {
         double x = mc.player.getX();
         double y = mc.player.getY();
         double z = mc.player.getZ();
         float yaw = mc.player.getYaw();
         float health = mc.player.getHealth();
         String dim = mc.world.getRegistryKey().getValue().toString();

         JsonObject obj = new JsonObject();
         obj.addProperty("type", "pos");
         obj.addProperty("x", x);
         obj.addProperty("y", y);
         obj.addProperty("z", z);
         obj.addProperty("yaw", yaw);
         obj.addProperty("health", health);
         obj.addProperty("dim", dim);
         send(obj.toString());
      } catch (Exception ignored) {
      }
   }

    @Exclude
   private void handleMessage(String text) {
      JsonObject obj;
      try {
         JsonElement parsed = JsonParser.parseString(text);
         if (!parsed.isJsonObject()) return;
         obj = parsed.getAsJsonObject();
      } catch (Exception e) {
         return;
      }
      if (!obj.has("type")) return;
      String type = obj.get("type").getAsString();

      switch (type) {
         case "welcome":
            onWelcome();
            break;
         case "party":
            onPartyState(obj);
            break;
         case "left":
            String previousCode = this.code != null ? this.code : pendingLeaveCode;
            clearParty();
            pendingLeaveCode = null;
            if (previousCode != null) {
               Notifications.show(NotificationPreset.PARTY_LEFT, "Code: " + previousCode);
            }
            break;
         case "error":
            error(obj.has("message") ? obj.get("message").getAsString() : "unknown error");
            break;
         case "pos":
            onPos(obj);
            break;
         case "marker":
            onMarker(obj);
            break;
         default:
            break;
      }
   }

   private void onWelcome() {
      authed = true;
      connecting.set(false);
      lastGoodUrl = currentUrl;

      if (pending == Pending.CREATE) {
         pending = Pending.NONE;
         send("{\"type\":\"create\"}");
      } else if (pending == Pending.JOIN && pendingJoinCode != null) {
         pending = Pending.NONE;
         sendJoin(pendingJoinCode);
         pendingJoinCode = null;
      } else if (code != null) {

         sendJoin(code);
      }
   }
    @Exclude
   private void onPartyState(JsonObject obj) {
      String newCode = obj.has("code") && !obj.get("code").isJsonNull() ? obj.get("code").getAsString() : null;
      String newLeader = obj.has("leader") && !obj.get("leader").isJsonNull() ? obj.get("leader").getAsString() : null;

      boolean firstTime = code == null;
      java.util.Set<String> previousMembers = new java.util.HashSet<>(members.keySet());
      java.util.Map<String, String> previousMemberNames = new java.util.HashMap<>();
      members.forEach((key, member) -> previousMemberNames.put(key, member.name));
      this.code = newCode;
      this.leader = newLeader;

      if (newCode != null && !newCode.isBlank()) {
         config.addCode(newCode);
      }

      java.util.Set<String> present = new java.util.HashSet<>();
      if (obj.has("members") && obj.get("members").isJsonArray()) {
         JsonArray arr = obj.getAsJsonArray("members");
         for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            JsonObject m = el.getAsJsonObject();
            String name = m.has("name") ? m.get("name").getAsString() : null;
            if (name == null || name.isBlank()) continue;
            String key = name.toLowerCase(Locale.ROOT);
            present.add(key);
            String uuid = m.has("uuid") && !m.get("uuid").isJsonNull() ? m.get("uuid").getAsString() : "";
            PartyMember existing = members.get(key);
            if (existing == null) {
               PartyMember created = new PartyMember(name, uuid);
               created.leader = name.equalsIgnoreCase(newLeader);
               members.put(key, created);
            } else {
               existing.uuid = uuid;
               existing.leader = name.equalsIgnoreCase(newLeader);
            }
         }
      }
      members.keySet().removeIf(k -> !present.contains(k));

      Pending completedAction = this.awaitingPartyState;
      if ((firstTime || completedAction != Pending.NONE) && newCode != null) {
         this.awaitingPartyState = Pending.NONE;
         NotificationPreset preset = completedAction == Pending.CREATE
               ? NotificationPreset.PARTY_CREATED
               : NotificationPreset.PARTY_JOINED;
         Notifications.show(preset, "Code: " + newCode + " · members: " + members.size());
         String action = completedAction == Pending.CREATE ? "Party created. Code: " : "Joined party. Code: ";
         printCodeLine("§a" + action, newCode, " §7(click to copy)");
      } else {
         String self = selfName();
         for (String key : present) {
            if (!previousMembers.contains(key)) {
               PartyMember member = members.get(key);
               if (member != null && (self == null || !member.name.equalsIgnoreCase(self))) {
                  Notifications.show(NotificationPreset.PARTY_MEMBER_JOINED,
                        member.name + " · members: " + members.size());
               }
            }
         }
         for (String key : previousMembers) {
            if (!present.contains(key)) {
               Notifications.show(NotificationPreset.PARTY_MEMBER_LEFT,
                     previousMemberNames.getOrDefault(key, key) + " · members: " + members.size());
            }
         }
         info("Party updated (" + members.size() + "). Code: §f" + newCode);
      }
   }

    @Exclude
   private void onPos(JsonObject obj) {
      String name = obj.has("name") ? obj.get("name").getAsString() : null;
      if (name == null) return;
      String key = name.toLowerCase(Locale.ROOT);
      PartyMember m = members.get(key);
      if (m == null) {
         m = new PartyMember(name, obj.has("uuid") ? obj.get("uuid").getAsString() : "");
         members.put(key, m);
      }
      try {
         double x = obj.get("x").getAsDouble();
         double y = obj.get("y").getAsDouble();
         double z = obj.get("z").getAsDouble();
         String dim = obj.has("dim") && !obj.get("dim").isJsonNull() ? obj.get("dim").getAsString() : "";
         float yaw = obj.has("yaw") ? obj.get("yaw").getAsFloat() : 0f;
         float health = obj.has("health") ? obj.get("health").getAsFloat() : -1f;
         m.updatePosition(x, y, z, dim, yaw, health);
      } catch (Exception ignored) {
      }
   }

    @Exclude
   private void onMarker(JsonObject obj) {
      try {
         String by = obj.has("by") && !obj.get("by").isJsonNull() ? obj.get("by").getAsString() : "";
         String label = obj.has("label") && !obj.get("label").isJsonNull() ? obj.get("label").getAsString() : "Marker";
         int kind = obj.has("kind") && !obj.get("kind").isJsonNull() ? obj.get("kind").getAsInt() : 0;
         double x = obj.get("x").getAsDouble();
         double y = obj.get("y").getAsDouble();
         double z = obj.get("z").getAsDouble();
         String dim = obj.has("dim") && !obj.get("dim").isJsonNull() ? obj.get("dim").getAsString() : "";
         vesence.module.impl.visuals.Metki.onRemoteMarker(label, x, y, z, dim, by, kind);
      } catch (Exception ignored) {
      }
   }

   private void clearParty() {
      code = null;
      leader = null;
      members.clear();
   }

   public void sendMarker(double x, double y, double z, String dim, String label, int kind) {
      if (!isConnected() || !isInParty()) return;
      JsonObject obj = new JsonObject();
      obj.addProperty("type", "marker");
      obj.addProperty("x", x);
      obj.addProperty("y", y);
      obj.addProperty("z", z);
      obj.addProperty("dim", dim);
      obj.addProperty("label", label);
      obj.addProperty("kind", kind);
      send(obj.toString());
   }

   private void sendHello() {
      String name = selfName();
      String uuid = selfUuid();
      JsonObject obj = new JsonObject();
      obj.addProperty("type", "hello");
      obj.addProperty("name", name == null ? "Player" : name);
      obj.addProperty("uuid", uuid == null ? "" : uuid);
      obj.addProperty("secret", config.getSecret());
      send(obj.toString());
   }

   private void sendJoin(String joinCode) {
      JsonObject obj = new JsonObject();
      obj.addProperty("type", "join");
      obj.addProperty("code", joinCode);
      send(obj.toString());
   }

   private void send(String text) {
      PartyClient c = client;
      if (c != null) c.send(text);
   }

   private String selfName() {
      try {
         if (mc.getSession() != null) return mc.getSession().getUsername();
      } catch (Exception ignored) {
      }
      return null;
   }

   private String selfUuid() {
      try {
         if (mc.player != null) return mc.player.getUuidAsString();
      } catch (Exception ignored) {
      }
      return "";
   }

   private void info(String message) {
      ClientChat.info("Party", message);
   }

   private void success(String message) {
      ClientChat.success("Party", message);
   }

   private void error(String message) {
      ClientChat.error("Party", message);
   }

   public void printCodeLine(String prefix, String code, String suffix) {
      printCodeLine(prefix, code, suffix, false);
   }

   public void printSavedCodeLine(String prefix, String code) {
      printCodeLine(prefix, code, "", true);
   }

    @Exclude
   private void printCodeLine(String prefix, String code, String suffix, boolean showJoinAction) {
      mc.execute(() -> {
         if (mc.inGameHud == null && mc.player == null) return;
         MutableText line = Text.empty().append(ClientChat.muted(prefix == null ? "" : prefix));
         MutableText codeText = Text.literal(code).setStyle(Style.EMPTY
               .withColor(net.minecraft.text.TextColor.fromRgb(vesence.utils.render.ColorUtil.themeAt(0.35f, 255) & 0xFFFFFF))
               .withBold(true)
               .withClickEvent(new ClickEvent.CopyToClipboard(code))
               .withHoverEvent(new HoverEvent.ShowText(Text.literal("Click to copy the code"))));
         line.append(codeText);
         if (suffix != null) line.append(ClientChat.secondary(suffix));
         line.append(ClientChat.actionGap())
               .append(ClientChat.copyAction("copy", code, ClientChat.ActionTone.NEUTRAL,
                     "Copy party code"));
         if (showJoinAction) {
            line.append(ClientChat.actionGap())
                  .append(ClientChat.suggestAction("join", ".party join " + code, ClientChat.ActionTone.PRIMARY,
                        "Insert party join command"));
         }
         ClientChat.entry("Party", ClientChat.Icon.PARTY, line);
      });
   }

   private final class ClientListener implements PartyClient.Listener {
      @Override
      public void onOpen() {

         sendHello();
      }

      @Override
      public void onMessage(String text) {
         handleMessage(text);
      }

      @Override
      public void onClose(String reason) {
         authed = false;
         connecting.set(false);
         if (currentUrl != null && currentUrl.equals(lastGoodUrl)) {
            lastGoodUrl = null;
         }
         if (config.isEnabled()) {
            scheduleConnect(RECONNECT_DELAY_SEC);
         }
      }

      @Override
      public void onError(Throwable errorEx) {
         authed = false;
         connecting.set(false);
         if (currentUrl != null && currentUrl.equals(lastGoodUrl)) {
            lastGoodUrl = null;
         }

         long delay = (lastGoodUrl == null) ? 1 : RECONNECT_DELAY_SEC;
         if (config.isEnabled()) {
            scheduleConnect(delay);
         }
      }
   }
}

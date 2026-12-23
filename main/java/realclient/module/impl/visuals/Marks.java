package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventScreenPre;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.other.Mathf;
import realclient.utils.friends.FriendStorage;
import realclient.utils.notifications.NotificationPreset;
import realclient.utils.notifications.Notifications;
import realclient.utils.render.ColorUtil;
import java.util.Locale;
import java.util.function.Consumer;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.text.TextRenderer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Marks: place a mark at the look-at point locally, and (with a website account)
 * sync it to friends. The website ({@code /api/marks/*}) is the source of truth for
 * accounts, friendships and shared marks; this module keeps local marks expiring as
 * before and mirrors them to the server, and renders friends' server marks that do
 * not expire locally.
 */
@IModule(name = "Marks", description = "Метки в точке взгляда для пати (синхронизация с сайтом)", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Marks extends Module {

   private static final SoundEvent PING = SoundEvent.of(Identifier.of("realclient", "playerping"));

   private static final MarkerType[] TYPES = {
         new MarkerType(Identifier.of("realclient", "images/metki_pin.png"), "Mark"),
         new MarkerType(Identifier.of("realclient", "images/metki_help.png"), "Attention"),
         new MarkerType(Identifier.of("realclient", "images/metki_loot.png"), "Loot here"),
   };

   private static final float EDGE_MARGIN = 40f;
   private static final float FADE_MS = 1200f;

   private static final List<Marker> MARKERS = new CopyOnWriteArrayList<>();

   public final BindSettings key = new BindSettings("Кнопка метки", -1);
   public final ModeSetting mode = new ModeSetting("Режим", "Круг", "Круг", "Просто");
   public final SliderSetting lifetime = new SliderSetting("Время жизни (сек)", 15.0, 2.0, 120.0, 1.0);
   public final SliderSetting size = new SliderSetting("Размер иконки", 30.0, 12.0, 72.0, 1.0);
   public final SliderSetting maxRange = new SliderSetting("Дальность", 200.0, 16.0, 512.0, 1.0);
   public final SliderSetting volume = new SliderSetting("Громкость звука", 100.0, 0.0, 100.0, 1.0);
   public final BooleanSetting sound = new BooleanSetting("Звук", true);
   public final BooleanSetting showCoords = new BooleanSetting("Координаты", true);

   private boolean wasDown = false;

   // Reused every frame: the marker/wheel math used to allocate arrays per element per frame.
   private final double[] scratchCross = new double[3];
   private final double[] scratchRight = new double[3];
   private final double[] scratchUp = new double[3];
   private final float[][] wheelCenters = new float[TYPES.length][2];

   private boolean wheelOpen = false;
   private boolean cursorUnlocked = false;
   private int selectedIndex = -1;
   private Vec3d wheelTarget = null;
   private String wheelDim = "";

   public final realclient.module.api.setting.impl.StringSetting serverUrl =
         new realclient.module.api.setting.impl.StringSetting("Адрес сайта", "https://yanderov.lol", 64);
   public final realclient.module.api.setting.impl.StringSetting accountUser =
         new realclient.module.api.setting.impl.StringSetting("Аккаунт (сайт)", "", 24);
   public final realclient.module.api.setting.impl.StringSetting accountPass =
         new realclient.module.api.setting.impl.StringSetting("Пароль (сайт)", "", 128);
   public final realclient.module.api.setting.impl.StringSetting accountToken =
         new realclient.module.api.setting.impl.StringSetting("Токен аккаунта", "", 64).hidden(() -> true);
   public final BooleanSetting syncEnabled = new BooleanSetting("Синхронизация с сайтом", true);
   public final BooleanSetting onlyFriends = new BooleanSetting("Только друзья", false)
         .description("Скрывает чужие метки, если автора нет в локальном списке друзей");
   public final BooleanSetting showOwnMarks = new BooleanSetting("Свои метки с сайта", false)
         .description("Показывать также свои серверные метки как постоянные (созданные с другого ПК)");
   public final SliderSetting maxDistance = new SliderSetting("Дальность меток (0-без лимита)", 0.0, 0.0, 512.0, 16.0);
   public final BooleanSetting notifySync = new BooleanSetting("Уведомления синхронизации", false);
   public final SliderSetting syncInterval = new SliderSetting("Интервал синхронизации (сек)", 15.0, 5.0, 120.0, 5.0)
         .hidden(() -> !syncEnabled.get());
   public final realclient.module.api.setting.impl.StringSetting friendName =
         new realclient.module.api.setting.impl.StringSetting("Друг (аккаунт сайта)", "", 24);
   public final realclient.module.api.setting.impl.ButtonSetting loginButton =
         new realclient.module.api.setting.impl.ButtonSetting("Войти / Регистрация", this::loginOrRegisterAsync);
   public final realclient.module.api.setting.impl.ButtonSetting addFriendButton =
         new realclient.module.api.setting.impl.ButtonSetting("Добавить друга", this::addFriendAsync);
   public final realclient.module.api.setting.impl.ButtonSetting syncNowButton =
         new realclient.module.api.setting.impl.ButtonSetting("Синхронизировать сейчас", () -> syncNowAsync(true));
   public final realclient.module.api.setting.impl.ButtonSetting openMenuButton =
         new realclient.module.api.setting.impl.ButtonSetting("Open Menu", () -> {
            if (mc != null) mc.setScreen(new MarksScreen(this));
         });

   /** A server-side mark as returned by GET /api/marks/marks (for the Open Menu list). */
   public record ServerMark(String id, String owner, String label, double x, double y, double z,
                            String dim, int kind, long ts) {
   }

   /** Site friends of the signed-in account, refreshed from GET /api/marks/me. */
   public final List<String> serverFriends = new CopyOnWriteArrayList<>();
   /** Last server marks snapshot (own + friends'), refreshed on sync / menu fetch. */
   public final List<ServerMark> serverMarks = new CopyOnWriteArrayList<>();

   private static final java.util.concurrent.ExecutorService MARKS_HTTP = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
      Thread thread = new Thread(r, "RealClient-Marks");
      thread.setDaemon(true);
      return thread;
   });
   private long lastSyncAt;
   private volatile boolean syncRunning;

   public Marks() {
      // Only the menu button is listed in the module settings; every other
      // setting lives in the Open Menu screen. They stay registered (hidden)
      // so config autosave, save/load and bot profiles keep persisting them.
      this.addSetting(openMenuButton);
      Setting[] rest = new Setting[]{key, mode, lifetime, size, maxRange, volume, sound, showCoords,
            serverUrl, accountUser, accountPass, syncEnabled, syncInterval, friendName,
            loginButton, addFriendButton, syncNowButton, accountToken,
            onlyFriends, showOwnMarks, maxDistance, notifySync};
      for (Setting setting : rest) {
         setting.hidden = () -> true;
      }
      this.addSettings(rest);
   }

   @Override
   public void onDisable() {
      super.onDisable();
      if (wheelOpen) closeWheel();
      MARKERS.clear();
      wasDown = false;
   }

   @EventInit
   public void onWorldChange(EventChangeWorld event) {
      // Coordinates of the previous world are meaningless in the new one.
      MARKERS.clear();
      if (wheelOpen) closeWheel();
      wasDown = false;
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      pruneExpired();

      if (syncEnabled.get() && hasToken() && !syncRunning
            && System.currentTimeMillis() - lastSyncAt >= (long) (syncInterval.get().doubleValue() * 1000.0)) {
         syncNowAsync(false);
      }

      if (wheelOpen && mc.currentScreen != null) {
         closeWheel();
      }

      boolean down = key.isPressed();
      boolean pressed = down && !wasDown;
      boolean released = !down && wasDown;
      wasDown = down;

      if (mc.player == null || mc.world == null) return;

      if (mode.is("Круг")) {
         if (pressed && mc.currentScreen == null) {
            openWheel();
         } else if (released && wheelOpen) {
            int kind = selectedIndex >= 0 ? selectedIndex : 0;
            if (wheelTarget != null) placeAt(wheelTarget, wheelDim, kind);
            closeWheel();
         }
      } else {

         if (pressed && mc.currentScreen == null) {
            RayResult r = raycastLook();
            if (r != null) placeAt(r.pos, r.dim, 0);
         }
      }
   }

   private void openWheel() {
      RayResult r = raycastLook();
      if (r == null) return;
      wheelTarget = r.pos;
      wheelDim = r.dim;
      selectedIndex = -1;
      wheelOpen = true;
      if (!cursorUnlocked && mc.currentScreen == null) {
         try {
            mc.mouse.unlockCursor();
            cursorUnlocked = true;
         } catch (Exception ignored) {
         }
      }
   }

   private void closeWheel() {
      wheelOpen = false;
      selectedIndex = -1;
      if (cursorUnlocked) {
         try {
            if (mc.currentScreen == null) mc.mouse.lockCursor();
         } catch (Exception ignored) {
         }
         cursorUnlocked = false;
      }
   }

   private RayResult raycastLook() {
      try {
         Vec3d eye = mc.player.getEyePos();
         Vec3d look = mc.player.getRotationVec(1.0f);
         double range = maxRange.get();
         Vec3d end = eye.add(look.multiply(range));
         BlockHitResult hit = mc.world.raycast(new RaycastContext(
               eye, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
         Vec3d pos = (hit != null && hit.getType() != HitResult.Type.MISS) ? hit.getPos() : end;
         String dim = mc.world.getRegistryKey().getValue().toString();
         return new RayResult(pos, dim);
      } catch (Exception e) {
         return null;
      }
   }

   private void placeAt(Vec3d pos, String dim, int kind) {
      kind = clampKind(kind);
      String label = TYPES[kind].label;
      String by = mc.getSession() != null ? mc.getSession().getUsername() : "";
      Marker marker = addMarker(label, pos.x, pos.y, pos.z, dim, by, kind, true);
      createRemoteAsync(marker);
   }

   private Marker addMarker(String label, double x, double y, double z, String dim, String by, int kind, boolean playSound) {
      Marker marker = new Marker(label, x, y, z, dim, by, clampKind(kind), System.currentTimeMillis(), false, null);
      MARKERS.add(marker);
      String author = by == null || by.isBlank() ? "" : " · " + by;
      Notifications.show(NotificationPreset.MARKER_CREATED,
            label + author + " · " + formatCoords(x, y, z));
      if (playSound && sound.get()) playPing();
      return marker;
   }

   private void playPing() {
      float vol = (float) (double) volume.get() / 100.0f;
      if (vol <= 0f) return;
      mc.execute(() -> {
         if (mc.getSoundManager() != null) {
            mc.getSoundManager().play(PositionedSoundInstance.ui(PING, 1.0f, vol));
         }
      });
   }

   private void pruneExpired() {
      long now = System.currentTimeMillis();
      long life = (long) (lifetime.get() * 1000.0);
      MARKERS.removeIf(marker -> {
         if (marker.remote) return false;
         boolean expired = now - marker.placedAt > life;
         if (expired) {
            Notifications.show(NotificationPreset.MARKER_REMOVED,
                  marker.label + " · expired · " + formatCoords(marker.x, marker.y, marker.z));
            deleteRemoteAsync(marker.remoteId);
         }
         return expired;
      });
   }

   private static String formatCoords(double x, double y, double z) {
      return (int)Math.round(x) + ", " + (int)Math.round(y) + ", " + (int)Math.round(z);
   }

   public static void onRemoteMarker(String label, double x, double y, double z, String dim, String by, int kind) {
      try {
         Marks inst = realclient.RealClient.get.manager.get(Marks.class);
         if (inst == null || !inst.enable) return;
         int k = clampKind(kind);
         String l = (label == null || label.isBlank()) ? TYPES[k].label : label;
         inst.addMarker(l, x, y, z, dim, by, k, true);
      } catch (Exception ignored) {
      }
   }

   // ---- website synchronization (/api/marks/*) ----

   private String marksBaseUrl() {
      String url = serverUrl.get() == null ? "" : serverUrl.get().trim();
      while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
      return url;
   }

   private boolean hasToken() {
      return accountToken.get() != null && !accountToken.get().isBlank();
   }

   /** One blocking HTTP call on the sync thread. Returns {status, json} or null on network failure. */
   private Object[] marksRequest(String method, String path, com.google.gson.JsonObject body) {
      try {
         java.net.http.HttpRequest.Builder builder = java.net.http.HttpRequest.newBuilder()
               .uri(java.net.URI.create(marksBaseUrl() + path))
               .timeout(java.time.Duration.ofSeconds(10))
               .header("Accept", "application/json");
         if (hasToken()) builder.header("Authorization", "Bearer " + accountToken.get().trim());
         if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, java.net.http.HttpRequest.BodyPublishers.ofString(body.toString()));
         } else {
            builder.method(method, java.net.http.HttpRequest.BodyPublishers.noBody());
         }
         java.net.http.HttpResponse<String> response = java.net.http.HttpClient.newHttpClient()
               .send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofString());
         com.google.gson.JsonObject json = null;
         try {
            json = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject();
         } catch (Exception ignored) {
         }
         return new Object[]{response.statusCode(), json};
      } catch (Exception ignored) {
         return null;
      }
   }

   private static String marksError(Object[] result) {
      if (result == null) return "network error (site unreachable)";
      if (result[1] instanceof com.google.gson.JsonObject json && json.has("error")) {
         return json.get("error").getAsString();
      }
      return "HTTP " + result[0];
   }

   private void saveAccountToken(String token) {
      accountToken.set(token);
      if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
         realclient.RealClient.get.configManager.autoSave();
      }
   }

   /** Login, or register when the account does not exist yet. done receives a status or error text. */
   public void marksLogin(String user, String pass, Consumer<String> done) {
      String name = user == null ? "" : user.trim();
      String password = pass == null ? "" : pass;
      if (name.isBlank() || password.isBlank()) {
         done.accept("Enter username and password");
         return;
      }
      MARKS_HTTP.execute(() -> {
         com.google.gson.JsonObject credentials = new com.google.gson.JsonObject();
         credentials.addProperty("username", name);
         credentials.addProperty("password", password);
         Object[] result = marksRequest("POST", "/api/marks/login", credentials);
         if (result == null || (Integer) result[0] != 200) {
            Object[] registered = marksRequest("POST", "/api/marks/register", credentials);
            if (registered != null && ((Integer) registered[0] == 200 || (Integer) registered[0] == 201)) {
               result = registered;
            } else if (registered != null && (Integer) registered[0] == 409) {
               done.accept("Wrong password (account already exists)");
               return;
            } else {
               done.accept(marksError(registered != null ? registered : result));
               return;
            }
         }
         com.google.gson.JsonObject data = result[1] == null ? null : ((com.google.gson.JsonObject) result[1]).getAsJsonObject("data");
         String token = data != null && data.has("token") ? data.get("token").getAsString() : null;
         if (token == null) {
            done.accept(marksError(result));
            return;
         }
         saveAccountToken(token);
         done.accept("Signed in as " + name);
         marksRefreshFriends(null);
         syncNowAsync(false);
      });
   }

   public void marksLogout() {
      accountToken.set("");
      serverFriends.clear();
      serverMarks.clear();
      if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
         realclient.RealClient.get.configManager.autoSave();
      }
   }

   public boolean isSignedIn() {
      return hasToken();
   }

   public boolean isServerFriend(String name) {
      if (name == null) return false;
      String lower = name.toLowerCase(Locale.ROOT);
      for (String friend : serverFriends) {
         if (friend != null && friend.equalsIgnoreCase(lower)) return true;
      }
      return false;
   }

   /** Refreshes the site friend list from GET /api/marks/me. */
   public void marksRefreshFriends(Consumer<String> done) {
      if (!hasToken()) {
         if (done != null) done.accept("Not signed in");
         return;
      }
      MARKS_HTTP.execute(() -> {
         Object[] result = marksRequest("GET", "/api/marks/me", null);
         if (result == null || (Integer) result[0] != 200) {
            if (done != null) done.accept(marksError(result));
            return;
         }
         com.google.gson.JsonObject data = result[1] == null ? null : ((com.google.gson.JsonObject) result[1]).getAsJsonObject("data");
         serverFriends.clear();
         if (data != null && data.has("friends")) {
            for (com.google.gson.JsonElement element : data.getAsJsonArray("friends")) {
               serverFriends.add(element.getAsString());
            }
         }
         if (done != null) done.accept("Friends: " + serverFriends.size());
      });
   }

   public void marksAddFriend(String name, Consumer<String> done) {
      String friend = name == null ? "" : name.trim();
      if (friend.isBlank() || !hasToken()) {
         done.accept(friend.isBlank() ? "Enter a username" : "Not signed in");
         return;
      }
      MARKS_HTTP.execute(() -> {
         com.google.gson.JsonObject body = new com.google.gson.JsonObject();
         body.addProperty("username", friend);
         Object[] result = marksRequest("POST", "/api/marks/friends/add", body);
         if (result != null && (Integer) result[0] == 200) {
            if (done != null) done.accept("Friend added: " + friend);
            marksRefreshFriends(null);
            syncNowAsync(false);
         } else if (done != null) {
            done.accept(marksError(result));
         }
      });
   }

   public void marksRemoveFriend(String name, Consumer<String> done) {
      String friend = name == null ? "" : name.trim();
      if (friend.isBlank() || !hasToken()) {
         if (done != null) done.accept(friend.isBlank() ? "Enter a username" : "Not signed in");
         return;
      }
      MARKS_HTTP.execute(() -> {
         com.google.gson.JsonObject body = new com.google.gson.JsonObject();
         body.addProperty("username", friend);
         Object[] result = marksRequest("POST", "/api/marks/friends/remove", body);
         if (result != null && (Integer) result[0] == 200) {
            if (done != null) done.accept("Friend removed: " + friend);
            marksRefreshFriends(null);
            syncNowAsync(false);
         } else if (done != null) {
            done.accept(marksError(result));
         }
      });
   }

   /** Fetches /me friends + the visible server marks; fills serverFriends/serverMarks. */
   public void marksFetchAll(Consumer<String> done) {
      if (!hasToken()) {
         if (done != null) done.accept("Not signed in");
         return;
      }
      MARKS_HTTP.execute(() -> {
         marksRefreshFriendsSync();
         fetchServerMarksSnapshot();
         if (done != null) done.accept("Synced: " + serverMarks.size() + " marks, " + serverFriends.size() + " friends");
      });
   }

   private void marksRefreshFriendsSync() {
      Object[] result = marksRequest("GET", "/api/marks/me", null);
      if (result == null || (Integer) result[0] != 200) return;
      com.google.gson.JsonObject data = result[1] == null ? null : ((com.google.gson.JsonObject) result[1]).getAsJsonObject("data");
      serverFriends.clear();
      if (data != null && data.has("friends")) {
         for (com.google.gson.JsonElement element : data.getAsJsonArray("friends")) {
            serverFriends.add(element.getAsString());
         }
      }
   }

   private void fetchServerMarksSnapshot() {
      marksRefreshFriendsSync();
      Object[] result = marksRequest("GET", "/api/marks/marks", null);
      if (result == null || (Integer) result[0] != 200 || result[1] == null) return;
      com.google.gson.JsonObject data = ((com.google.gson.JsonObject) result[1]).getAsJsonObject("data");
      serverMarks.clear();
      if (data == null || !data.has("marks")) return;
      for (com.google.gson.JsonElement element : data.getAsJsonArray("marks")) {
         com.google.gson.JsonObject entry = element.getAsJsonObject();
         if (!entry.has("id")) continue;
         serverMarks.add(new ServerMark(
               entry.get("id").getAsString(),
               entry.has("owner") ? entry.get("owner").getAsString() : "",
               entry.has("label") ? entry.get("label").getAsString() : "",
               entry.has("x") ? entry.get("x").getAsDouble() : 0,
               entry.has("y") ? entry.get("y").getAsDouble() : 0,
               entry.has("z") ? entry.get("z").getAsDouble() : 0,
               entry.has("dim") ? entry.get("dim").getAsString() : "",
               entry.has("kind") ? entry.get("kind").getAsInt() : 0,
               entry.has("ts") ? entry.get("ts").getAsLong() : 0L));
      }
   }

   public void marksDeleteMark(String id, Consumer<String> done) {
      if (id == null || id.isBlank() || !hasToken()) {
         if (done != null) done.accept("Not signed in");
         return;
      }
      MARKS_HTTP.execute(() -> {
         Object[] result = marksRequest("DELETE", "/api/marks/marks/" + id, null);
         if (result != null && (Integer) result[0] == 200) {
            serverMarks.removeIf(mark -> id.equals(mark.id()));
            MARKERS.removeIf(marker -> id.equals(marker.remoteId));
            if (done != null) done.accept("Mark deleted");
         } else if (done != null) {
            done.accept(marksError(result));
         }
      });
   }

   private void loginOrRegisterAsync() {
      String user = accountUser.get() == null ? "" : accountUser.get().trim();
      String pass = accountPass.get() == null ? "" : accountPass.get();
      if (user.isBlank() || pass.isBlank()) {
         Notifications.show(NotificationPreset.MARKER_CREATED, "Marks: enter username and password");
         return;
      }
      marksLogin(user, pass, message -> mc.execute(() -> Notifications.show(
            NotificationPreset.MARKER_CREATED, "Marks: " + message)));
   }

   private void addFriendAsync() {
      String friend = friendName.get() == null ? "" : friendName.get().trim();
      if (friend.isBlank() || !hasToken()) {
         mc.execute(() -> Notifications.show(NotificationPreset.MARKER_CREATED,
               friend.isBlank() ? "Marks: enter friend username" : "Marks: sign in first"));
         return;
      }
      marksAddFriend(friend, message -> mc.execute(() -> Notifications.show(
            NotificationPreset.MARKER_CREATED, "Marks: " + message)));
   }

   private void createRemoteAsync(Marker marker) {
      if (!syncEnabled.get() || !hasToken() || marker == null) return;
      MARKS_HTTP.execute(() -> {
         com.google.gson.JsonObject body = new com.google.gson.JsonObject();
         body.addProperty("label", marker.label);
         body.addProperty("x", marker.x);
         body.addProperty("y", marker.y);
         body.addProperty("z", marker.z);
         body.addProperty("dim", marker.dim);
         body.addProperty("kind", marker.kind);
         Object[] result = marksRequest("POST", "/api/marks/marks", body);
         if (result != null && ((Integer) result[0] == 200 || (Integer) result[0] == 201) && result[1] != null) {
            com.google.gson.JsonObject data = ((com.google.gson.JsonObject) result[1]).getAsJsonObject("data");
            if (data != null && data.has("mark")) {
               com.google.gson.JsonObject mark = data.getAsJsonObject("mark");
               if (mark.has("id")) marker.remoteId = mark.get("id").getAsString();
            }
         }
      });
   }

   private void deleteRemoteAsync(String remoteId) {
      if (remoteId == null || !syncEnabled.get() || !hasToken()) return;
      MARKS_HTTP.execute(() -> marksRequest("DELETE", "/api/marks/marks/" + remoteId, null));
   }

   private void syncNowAsync(boolean manual) {
      if (!syncEnabled.get() || !hasToken() || syncRunning) return;
      syncRunning = true;
      lastSyncAt = System.currentTimeMillis();
      MARKS_HTTP.execute(() -> {
         try {
            Object[] result = marksRequest("GET", "/api/marks/marks", null);
            if (result == null || (Integer) result[0] != 200 || result[1] == null) {
               syncRunning = false;
               return;
            }
            com.google.gson.JsonObject data = ((com.google.gson.JsonObject) result[1]).getAsJsonObject("data");
            java.util.Set<String> linkedIds = new java.util.HashSet<>();
            for (Marker local : MARKERS) {
               if (local.remoteId != null) linkedIds.add(local.remoteId);
            }
            String myAccount = accountUser.get() == null ? "" : accountUser.get().trim().toLowerCase(java.util.Locale.ROOT);
            int added = 0;
            java.util.List<ServerMark> parsedMarks = new java.util.ArrayList<>();
            if (data != null && data.has("marks")) {
               for (com.google.gson.JsonElement element : data.getAsJsonArray("marks")) {
                  com.google.gson.JsonObject entry = element.getAsJsonObject();
                  String id = entry.has("id") ? entry.get("id").getAsString() : null;
                  String owner = entry.has("owner") ? entry.get("owner").getAsString() : "";
                  if (id != null) {
                     parsedMarks.add(new ServerMark(id, owner,
                           entry.has("label") ? entry.get("label").getAsString() : "",
                           entry.has("x") ? entry.get("x").getAsDouble() : 0,
                           entry.has("y") ? entry.get("y").getAsDouble() : 0,
                           entry.has("z") ? entry.get("z").getAsDouble() : 0,
                           entry.has("dim") ? entry.get("dim").getAsString() : "",
                           entry.has("kind") ? entry.get("kind").getAsInt() : 0,
                           entry.has("ts") ? entry.get("ts").getAsLong() : 0L));
                  }
                  if (id == null || linkedIds.contains(id)) continue;
                  if (!showOwnMarks.get() && owner != null && owner.toLowerCase(java.util.Locale.ROOT).equals(myAccount)) continue;
                  if (MARKERS.stream().anyMatch(m -> m.remote && id.equals(m.remoteId))) continue;
                  String label = entry.has("label") ? entry.get("label").getAsString() : "Mark";
                  double x = entry.has("x") ? entry.get("x").getAsDouble() : 0;
                  double y = entry.has("y") ? entry.get("y").getAsDouble() : 0;
                  double z = entry.has("z") ? entry.get("z").getAsDouble() : 0;
                  String dim = entry.has("dim") ? entry.get("dim").getAsString() : "";
                  int kind = entry.has("kind") ? entry.get("kind").getAsInt() : 0;
                  Marker remote = new Marker(label, x, y, z, dim, owner, clampKind(kind), System.currentTimeMillis(), true, id);
                  MARKERS.add(remote);
                  added++;
               }
            }
            serverMarks.clear();
            serverMarks.addAll(parsedMarks);
            // Drop remote markers the server no longer returns (edited away / unfriended).
            java.util.Set<String> serverIds = new java.util.HashSet<>();
            if (data != null && data.has("marks")) {
               for (com.google.gson.JsonElement element : data.getAsJsonArray("marks")) {
                  com.google.gson.JsonObject entry = element.getAsJsonObject();
                  if (entry.has("id")) serverIds.add(entry.get("id").getAsString());
               }
            }
            MARKERS.removeIf(m -> m.remote && m.remoteId != null && !serverIds.contains(m.remoteId));
            if (manual || (added > 0 && notifySync.get())) {
               int count = added;
               mc.execute(() -> Notifications.show(NotificationPreset.MARKER_CREATED, "Marks: synced (new: " + count + ")"));
            }
         } finally {
            syncRunning = false;
         }
      });
   }

   private static int clampKind(int kind) {
      if (kind < 0) return 0;
      if (kind >= TYPES.length) return TYPES.length - 1;
      return kind;
   }

   @EventInit
   public void onRender(EventScreenPre event) {
      if (mc.world == null || mc.player == null) return;

      Renderer2D renderer = event.renderer();
      FontObject font = FontRegistry.MONTSERRAT;
      float scale = (float) Mathf.getScaleFactor();
      int fbWidth = event.viewportWidth();
      int fbHeight = event.viewportHeight();
      float cx = fbWidth / 2f;
      float cy = fbHeight / 2f;

      if (!MARKERS.isEmpty()) {
         renderMarkers(renderer, font, scale, fbWidth, fbHeight, cx, cy);
      }
      if (wheelOpen) {
         renderWheel(renderer, font, scale, fbWidth, fbHeight, cx, cy);
      }
   }

   private void renderMarkers(Renderer2D renderer, FontObject font, float scale,
                              int fbWidth, int fbHeight, float cx, float cy) {
      var camera = mc.gameRenderer.getCamera();
      Vec3d camPos = camera.getCameraPos();
      double yawRad = Math.toRadians(camera.getYaw());
      double pitchRad = Math.toRadians(camera.getPitch());
      double cosPitch = Math.cos(pitchRad);
      double fx = -Math.sin(yawRad) * cosPitch;
      double fy = -Math.sin(pitchRad);
      double fz = Math.cos(yawRad) * cosPitch;
      cross(fx, fy, fz, 0, 1, 0, scratchCross);
      normalize(scratchCross, scratchRight);
      cross(scratchRight[0], scratchRight[1], scratchRight[2], fx, fy, fz, scratchCross);
      normalize(scratchCross, scratchUp);
      double[] right = scratchRight;
      double[] up = scratchUp;

      String localDim = mc.world.getRegistryKey().getValue().toString();
      Vec3d playerPos = mc.player.getEntityPos();
      long now = System.currentTimeMillis();
      long life = (long) (lifetime.get() * 1000.0);
      float iconSize = (float) (double) size.get() * scale;

      for (Marker m : MARKERS) {
         if (!m.dim.isEmpty() && !m.dim.equals(localDim)) continue;

         long age = now - m.placedAt;
         float alpha = 1.0f;
         long remaining = life - age;
         if (!m.remote && remaining < FADE_MS) alpha = Math.max(0f, remaining / FADE_MS);
         if (alpha <= 0f) continue;

         Vec3d worldPos = new Vec3d(m.x, m.y, m.z);
         double dx = worldPos.x - camPos.x;
         double dy = worldPos.y - camPos.y;
         double dz = worldPos.z - camPos.z;
         double dot = dx * fx + dy * fy + dz * fz;
         double dist = Math.sqrt(
               (m.x - playerPos.x) * (m.x - playerPos.x)
                     + (m.y - playerPos.y) * (m.y - playerPos.y)
                     + (m.z - playerPos.z) * (m.z - playerPos.z));

         float sx, sy;
         if (dot > 0.05) {
            Vec3d screen = Mathf.worldSpaceToScreenSpace(worldPos);
            float px = (float) screen.x * scale;
            float py = (float) screen.y * scale;
            if (Float.isFinite(px) && Float.isFinite(py)
                  && px >= EDGE_MARGIN && px <= fbWidth - EDGE_MARGIN
                  && py >= EDGE_MARGIN && py <= fbHeight - EDGE_MARGIN) {
               sx = px;
               sy = py;
            } else {
               float[] c = clampToEdge(cx, cy, fbWidth, fbHeight,
                     dot(dx, dy, dz, right[0], right[1], right[2]),
                     -dot(dx, dy, dz, up[0], up[1], up[2]));
               sx = c[0];
               sy = c[1];
            }
         } else {
            float[] c = clampToEdge(cx, cy, fbWidth, fbHeight,
                  dot(dx, dy, dz, right[0], right[1], right[2]),
                  -dot(dx, dy, dz, up[0], up[1], up[2]));
            sx = c[0];
            sy = c[1];
         }

         if (m.remote && onlyFriends.get() && m.by != null && !m.by.isBlank()
               && !FriendStorage.isFriend(m.by) && !isServerFriend(m.by)) continue;
         double maxDist = maxDistance.get().doubleValue();
         if (maxDist > 0 && dist > maxDist) continue;
         drawMarker(renderer, font, sx, sy, iconSize, m, dist, alpha);
      }
   }

   private void drawMarker(Renderer2D renderer, FontObject font, float sx, float sy,
                           float iconSize, Marker m, double dist, float alpha) {
      int a = Math.round(255 * alpha);
      Identifier icon = TYPES[clampKind(m.kind)].icon;

      boolean friend = m.remote || (m.by != null && !m.by.isBlank() && FriendStorage.isFriend(m.by));
      int iconTint = friend ? ColorUtil.getColor(80, 235, 120, a) : ColorUtil.replAlpha(-1, a);

      float pinW = iconSize;
      float pinH = iconSize;
      renderer.drawImage(icon, sx - pinW / 2f, sy - pinH, pinW, pinH, iconTint, false, 0f);

      float fontSize = 23f;
      String line1 = m.label;
      String line2 = showCoords.get()
            ? ((int) Math.floor(m.x) + ", " + (int) Math.floor(m.y) + ", " + (int) Math.floor(m.z))
            : (Math.round(dist) + "m");
      String line3 = m.by == null || m.by.isBlank() ? null : (m.by + " · " + Math.round(dist) + "m");

      TextRenderer.TextMetrics t1 = renderer.measureText(font, line1, fontSize);
      TextRenderer.TextMetrics t2 = renderer.measureText(font, line2, fontSize - 3f);
      TextRenderer.TextMetrics t3 = line3 != null ? renderer.measureText(font, line3, fontSize - 5f) : null;

      float lineGap = 3f;
      float contentW = Math.max(t1.width, Math.max(t2.width, t3 != null ? t3.width : 0f));
      float contentH = t1.height + lineGap + t2.height + (t3 != null ? lineGap + t3.height : 0f);
      float padH = 10f;
      float padV = 7f;
      float boxW = contentW + padH * 2f;
      float boxH = contentH + padV * 2f;
      float boxX = sx - boxW / 2f;
      float boxY = sy + 4f;

      int white = ColorUtil.getColor(255, 255, 255, a);
      int whiteSoft = ColorUtil.getColor(235, 238, 245, a);
      renderer.blur(boxX, boxY, boxW, boxH, 5, 8, 1);

      renderer.gradient(boxX, boxY, boxW, boxH, 6,
            ColorUtil.multAlpha(ColorUtil.BLACK, 0.78f * alpha),
            ColorUtil.multAlpha(ColorUtil.BLACK, 0.78f * alpha),
            ColorUtil.multAlpha(ColorUtil.BLACK, 0.66f * alpha),
            ColorUtil.multAlpha(ColorUtil.BLACK, 0.66f * alpha), true);

      renderer.gradientOutline(boxX, boxY, boxW, boxH, 6,
            ColorUtil.multAlpha(white, 0.85f),
            ColorUtil.multAlpha(white, 0.85f),
            ColorUtil.multAlpha(white, 0.35f),
            ColorUtil.multAlpha(white, 0.35f), 1.4f, true);

      float y1 = boxY + padV + t1.height - 2f;
      renderer.textCenter(font, sx, y1, fontSize, line1, white);
      float y2 = y1 + lineGap + t2.height;
      renderer.textCenter(font, sx, y2, fontSize - 3f, line2, whiteSoft);
      if (t3 != null) {
         float y3 = y2 + lineGap + t3.height;
         renderer.textCenter(font, sx, y3, fontSize - 5f, line3, ColorUtil.getColor(215, 218, 225, a));
      }
   }

   private void renderWheel(Renderer2D renderer, FontObject font, float scale,
                            int fbWidth, int fbHeight, float cx, float cy) {

      renderer.gradient(0, 0, fbWidth, fbHeight, 0,
            ColorUtil.multAlpha(ColorUtil.BLACK, 0.45f),
            ColorUtil.multAlpha(ColorUtil.BLACK, 0.45f),
            ColorUtil.multAlpha(ColorUtil.BLACK, 0.45f),
            ColorUtil.multAlpha(ColorUtil.BLACK, 0.45f), false);

      float radius = 100f * scale;
      float btnR = 32f * scale;
      float icon = 34f * scale;
      int n = TYPES.length;
      int white = ColorUtil.getColor(255, 255, 255, 255);

      float mx = (float) mc.mouse.getX();
      float my = (float) mc.mouse.getY();

      int hover = -1;
      float best = Float.MAX_VALUE;
      float[][] centers = wheelCenters;
      for (int i = 0; i < n; i++) {
         double ang = Math.toRadians(-90.0 + i * (360.0 / n));
         float bx = cx + (float) Math.cos(ang) * radius;
         float by = cy + (float) Math.sin(ang) * radius;
         centers[i][0] = bx;
         centers[i][1] = by;
         float d = (float) Math.hypot(mx - bx, my - by);
         if (d < btnR * 1.8f && d < best) {
            best = d;
            hover = i;
         }
      }
      selectedIndex = hover;

      for (int i = 0; i < n; i++) {
         float bx = centers[i][0];
         float by = centers[i][1];
         boolean hovered = (i == hover);

         renderer.circle(bx, by, btnR, 0f, 1f, hovered
               ? ColorUtil.getColor(255, 255, 255, 55)
               : ColorUtil.getColor(15, 17, 20, 210));
         renderer.circleOutline(bx, by, btnR, 0f, 1f,
               hovered ? white : ColorUtil.getColor(255, 255, 255, 70),
               hovered ? 2.5f : 1.4f);

         float is = hovered ? icon * 1.12f : icon;
         renderer.drawImage(TYPES[i].icon, bx - is / 2f, by - is / 2f, is, is, -1, false, 0f);

         drawLabelPill(renderer, font, bx, by + btnR + 15f * scale,
               TYPES[i].label, hovered ? 21f : 19f, hovered ? 255 : 225);
      }

      String hint = hover >= 0 ? TYPES[hover].label : "Release — mark";
      drawLabelPill(renderer, font, cx, cy, hint, 20f, 255);
   }

   private void drawLabelPill(Renderer2D renderer, FontObject font, float cx, float cy,
                              String text, float size, int alpha) {
      TextRenderer.TextMetrics tm = renderer.measureText(font, text, size);
      float padH = 7f;
      float padV = 4f;
      float w = tm.width + padH * 2f;
      float h = tm.height + padV * 2f;
      float x = cx - w / 2f;
      float y = cy - h / 2f;
      renderer.gradient(x, y, w, h, 5,
            ColorUtil.getColor(0, 0, 0, 165),
            ColorUtil.getColor(0, 0, 0, 165),
            ColorUtil.getColor(0, 0, 0, 135),
            ColorUtil.getColor(0, 0, 0, 135), true);
      renderer.textCenter(font, cx, y + padV + tm.height - 2f, size, text,
            ColorUtil.getColor(255, 255, 255, alpha));
   }

   private static float[] clampToEdge(float cx, float cy, int w, int h, double dirX, double dirY) {
      double len = Math.sqrt(dirX * dirX + dirY * dirY);
      if (len < 1.0E-6) return new float[]{cx, cy - (h / 2f - EDGE_MARGIN)};
      double nx = dirX / len;
      double ny = dirY / len;
      double halfW = w / 2f - EDGE_MARGIN;
      double halfH = h / 2f - EDGE_MARGIN;
      double sX = Math.abs(nx) < 1.0E-6 ? Double.MAX_VALUE : halfW / Math.abs(nx);
      double sY = Math.abs(ny) < 1.0E-6 ? Double.MAX_VALUE : halfH / Math.abs(ny);
      double s = Math.min(sX, sY);
      return new float[]{(float) (cx + nx * s), (float) (cy + ny * s)};
   }

   private static double dot(double ax, double ay, double az, double bx, double by, double bz) {
      return ax * bx + ay * by + az * bz;
   }

   private static void cross(double ax, double ay, double az, double bx, double by, double bz, double[] out) {
      out[0] = ay * bz - az * by;
      out[1] = az * bx - ax * bz;
      out[2] = ax * by - ay * bx;
   }

   private static void normalize(double[] v, double[] out) {
      double len = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
      if (len < 1.0E-6) {
         out[0] = 1;
         out[1] = 0;
         out[2] = 0;
         return;
      }
      out[0] = v[0] / len;
      out[1] = v[1] / len;
      out[2] = v[2] / len;
   }

   private static final class MarkerType {
      final Identifier icon;
      final String label;

      MarkerType(Identifier icon, String label) {
         this.icon = icon;
         this.label = label;
      }
   }

   private static final class Marker {
      final String label;
      final double x, y, z;
      final String dim;
      final String by;
      final int kind;
      final long placedAt;
      /** True for marks received from the website (friends); they never expire locally. */
      final boolean remote;
      /** Server id, set once the owning client has created the mark on the website. */
      String remoteId;

      Marker(String label, double x, double y, double z, String dim, String by, int kind, long placedAt, boolean remote, String remoteId) {
         this.label = label;
         this.x = x;
         this.y = y;
         this.z = z;
         this.dim = dim == null ? "" : dim;
         this.by = by;
         this.kind = kind;
         this.placedAt = placedAt;
         this.remote = remote;
         this.remoteId = remoteId;
      }
   }

   private static final class RayResult {
      final Vec3d pos;
      final String dim;

      RayResult(Vec3d pos, String dim) {
         this.pos = pos;
         this.dim = dim;
      }
   }
}

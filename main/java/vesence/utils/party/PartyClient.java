package vesence.utils.party;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;

@Environment(EnvType.CLIENT)
public final class PartyClient {

   public interface Listener {
      void onOpen();

      void onMessage(String text);

      void onClose(String reason);

      void onError(Throwable error);
   }

   private final HttpClient httpClient;
   private final Listener listener;

   private volatile WebSocket webSocket;
   private final AtomicBoolean open = new AtomicBoolean(false);

   public PartyClient(Listener listener) {
      this.listener = listener;
      this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .build();
   }

   public boolean isOpen() {
      WebSocket ws = webSocket;
      return open.get() && ws != null && !ws.isOutputClosed();
   }

   public void connect(String url) {
      if (!Boolean.getBoolean("vesence.externalServices")) return;
      try {
         URI uri = URI.create(url);
         httpClient.newWebSocketBuilder()
               .connectTimeout(Duration.ofSeconds(6))
               .buildAsync(uri, new SocketHandler())
               .whenComplete((ws, err) -> {
                  if (err != null) {
                     open.set(false);
                     listener.onError(err);
                  } else {
                     webSocket = ws;
                     open.set(true);
                     listener.onOpen();
                  }
               });
      } catch (Exception e) {
         open.set(false);
         listener.onError(e);
      }
   }

   public void send(String text) {
      WebSocket ws = webSocket;
      if (ws != null && !ws.isOutputClosed()) {
         try {
            ws.sendText(text, true);
         } catch (Exception e) {
            listener.onError(e);
         }
      }
   }

   public void close() {
      WebSocket ws = webSocket;
      open.set(false);
      if (ws != null) {
         try {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
         } catch (Exception ignored) {
         }
         webSocket = null;
      }
   }

   private final class SocketHandler implements WebSocket.Listener {
      private final StringBuilder buffer = new StringBuilder();

      @Override
      public void onOpen(WebSocket ws) {
         ws.request(1);
      }

      @Override
      public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
         buffer.append(data);
         if (last) {
            String complete = buffer.toString();
            buffer.setLength(0);
            try {
               listener.onMessage(complete);
            } catch (Throwable t) {
               listener.onError(t);
            }
         }
         ws.request(1);
         return null;
      }

      @Override
      public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
         open.set(false);
         listener.onClose(reason == null ? "" : reason);
         return null;
      }

      @Override
      public void onError(WebSocket ws, Throwable error) {
         open.set(false);
         listener.onError(error);
      }

      @Override
      public CompletionStage<?> onPing(WebSocket ws, java.nio.ByteBuffer message) {
         ws.request(1);
         return WebSocket.Listener.super.onPing(ws, message);
      }
   }
}

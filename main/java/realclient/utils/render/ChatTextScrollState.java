package realclient.utils.render;

public final class ChatTextScrollState {
   private static volatile float offset;

   private ChatTextScrollState() {}

   public static float getOffset() {
      return offset;
   }

   public static void setOffset(float value) {
      offset = value;
   }
}

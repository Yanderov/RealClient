package realclient.com.discord.callbacks;

import com.sun.jna.Callback;
import realclient.com.discord.DiscordUser;

public interface JoinRequestCallback extends Callback {
   void apply(DiscordUser p0);
}

package realclient.mixin;

import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.network.packet.s2c.play.BossBarS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.RealClient;
import realclient.module.impl.visuals.NoRender;

@Environment(EnvType.CLIENT)
@Mixin(BossBarHud.class)
public class BossBarHudMixin {
   @Shadow private Map<UUID, BossBar> bossBars;

   @Inject(method = "render", at = @At("HEAD"), cancellable = true)
   private void onRender(CallbackInfo ci) {
      if (RealClient.get.manager.get(NoRender.class).enable && NoRender.elements.get("Линия босса")) {
         ci.cancel();
      }
   }

   @Inject(method = "handlePacket", at = @At("HEAD"))
   private void onHandlePacket(BossBarS2CPacket packet, CallbackInfo ci) {
      BossBarS2CPacketAccessor accessor = (BossBarS2CPacketAccessor) (Object) packet;
      UUID id = accessor.getUuid();
      if (id == null || this.bossBars.containsKey(id) || this.bossBars.isEmpty()) return;
      // ReallyWorld re-ADDs the same boss under a fresh UUID. Detect ADD + name via the
      // packet Consumer (the Action enum is package-private, no accessor for it), and
      // MOVE the existing bar to the new id instead of aliasing it: aliasing added an
      // entry per ADD and the renderer drew the same bar again and again.
      boolean[] isAdd = {false};
      net.minecraft.text.Text[] packetName = {null};
      packet.accept(new BossBarS2CPacket.Consumer() {
         @Override
         public void add(UUID uuid, net.minecraft.text.Text name, float percent,
               BossBar.Color color, BossBar.Style style, boolean darkenSky, boolean dragonMusic, boolean thickenFog) {
            isAdd[0] = true;
            packetName[0] = name;
         }
      });
      if (!isAdd[0] || packetName[0] == null) return;
      BossBar existing = this.bossBars.values().iterator().next();
      if (!packetName[0].getString().equals(existing.getName().getString())) return;
      this.bossBars.values().removeIf(bar -> bar == existing);
      this.bossBars.put(id, existing);
   }
}

package realclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.misc.NameProtect;
import realclient.module.impl.visuals.Cape;

import java.util.Objects;
import java.util.Optional;

@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {
    @Unique
    private Identifier realclient$cachedCapeTexture;
    @Unique
    private Identifier realclient$cachedElytraTexture;
    @Unique
    private SkinTextures.SkinOverride realclient$cachedCapeOverride;
    @Unique
    private SkinTextures realclient$cachedOverrideBase;
    @Unique
    private SkinTextures realclient$cachedOverrideResult;

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void realclient$injectCape(CallbackInfoReturnable<SkinTextures> cir) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null) return;

            AbstractClientPlayerEntity self = (AbstractClientPlayerEntity) (Object) this;
            NameProtect np = NameProtect.getInstance();
            boolean forceDefaultSkin = np != null && np.shouldForceDefaultSkins();

            Cape cape = null;
            if (RealClient.get != null && RealClient.get.manager != null) {
                Cape candidate = RealClient.get.manager.get(Cape.class);
                if (candidate != null && candidate.enable && candidate.shouldRenderFor(self)) cape = candidate;
            }

            Identifier cosmeticCape = self == mc.player ? realclient.cosmetics.CosmeticCapes.current() : null;
            if (!forceDefaultSkin && cape == null && cosmeticCape == null) return;

            SkinTextures result = cir.getReturnValue();
            if (result == null) return;
            boolean changed = false;

            if (forceDefaultSkin) {
                SkinTextures defaultSkin = DefaultSkinHelper.getSkinTextures(self.getUuid());
                if (defaultSkin != null) {
                    result = defaultSkin;
                    changed = true;
                }
            }

            if (cape != null || cosmeticCape != null) {
                Identifier capeTexture = cosmeticCape != null ? cosmeticCape : cape.getCapeTexture();
                Identifier elytraTexture = cosmeticCape != null ? cosmeticCape : cape.getElytraTexture();

                if (realclient$cachedCapeOverride == null
                        || !Objects.equals(capeTexture, realclient$cachedCapeTexture)
                        || !Objects.equals(elytraTexture, realclient$cachedElytraTexture)) {
                    AssetInfo.TextureAssetInfo capeInfo = new AssetInfo.TextureAssetInfo(capeTexture, capeTexture);
                    AssetInfo.TextureAssetInfo elytraInfo = new AssetInfo.TextureAssetInfo(elytraTexture, elytraTexture);
                    realclient$cachedCapeOverride = SkinTextures.SkinOverride.create(
                            Optional.empty(), Optional.of(capeInfo), Optional.of(elytraInfo), Optional.empty());
                    realclient$cachedCapeTexture = capeTexture;
                    realclient$cachedElytraTexture = elytraTexture;
                    realclient$cachedOverrideBase = null;
                    realclient$cachedOverrideResult = null;
                }

                if (result != realclient$cachedOverrideBase || realclient$cachedOverrideResult == null) {
                    realclient$cachedOverrideBase = result;
                    realclient$cachedOverrideResult = result.withOverride(realclient$cachedCapeOverride);
                }
                result = realclient$cachedOverrideResult;
                changed = true;
            }

            if (changed) cir.setReturnValue(result);
        } catch (Throwable ignored) {

        }
    }
}

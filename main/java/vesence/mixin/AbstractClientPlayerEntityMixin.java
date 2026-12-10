package vesence.mixin;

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
import vesence.Vesence;
import vesence.module.impl.misc.NameProtect;
import vesence.module.impl.visuals.Cape;

import java.util.Objects;
import java.util.Optional;

@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {
    @Unique
    private Identifier vesence$cachedCapeTexture;
    @Unique
    private Identifier vesence$cachedElytraTexture;
    @Unique
    private SkinTextures.SkinOverride vesence$cachedCapeOverride;
    @Unique
    private SkinTextures vesence$cachedOverrideBase;
    @Unique
    private SkinTextures vesence$cachedOverrideResult;

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void vesence$injectCape(CallbackInfoReturnable<SkinTextures> cir) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null) return;

            AbstractClientPlayerEntity self = (AbstractClientPlayerEntity) (Object) this;
            NameProtect np = NameProtect.getInstance();
            boolean forceDefaultSkin = np != null && np.shouldForceDefaultSkins();

            Cape cape = null;
            if (Vesence.get != null && Vesence.get.manager != null) {
                Cape candidate = Vesence.get.manager.get(Cape.class);
                if (candidate != null && candidate.enable && candidate.shouldRenderFor(self)) cape = candidate;
            }

            Identifier cosmeticCape = self == mc.player ? vesence.cosmetics.CosmeticCapes.current() : null;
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

                if (vesence$cachedCapeOverride == null
                        || !Objects.equals(capeTexture, vesence$cachedCapeTexture)
                        || !Objects.equals(elytraTexture, vesence$cachedElytraTexture)) {
                    AssetInfo.TextureAssetInfo capeInfo = new AssetInfo.TextureAssetInfo(capeTexture, capeTexture);
                    AssetInfo.TextureAssetInfo elytraInfo = new AssetInfo.TextureAssetInfo(elytraTexture, elytraTexture);
                    vesence$cachedCapeOverride = SkinTextures.SkinOverride.create(
                            Optional.empty(), Optional.of(capeInfo), Optional.of(elytraInfo), Optional.empty());
                    vesence$cachedCapeTexture = capeTexture;
                    vesence$cachedElytraTexture = elytraTexture;
                    vesence$cachedOverrideBase = null;
                    vesence$cachedOverrideResult = null;
                }

                if (result != vesence$cachedOverrideBase || vesence$cachedOverrideResult == null) {
                    vesence$cachedOverrideBase = result;
                    vesence$cachedOverrideResult = result.withOverride(vesence$cachedCapeOverride);
                }
                result = vesence$cachedOverrideResult;
                changed = true;
            }

            if (changed) cir.setReturnValue(result);
        } catch (Throwable ignored) {

        }
    }
}

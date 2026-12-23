package realclient.module.impl.visuals.custompet;

import net.minecraft.util.Identifier;

import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.base.GeoRenderState;

public class CustomPetModel extends GeoModel<CustomPetEntity> {
    private static final Identifier MODEL = Identifier.of("realclient", "custom_pet");
    private static final Identifier ANIMATIONS = Identifier.of("realclient", "custom_pet");
    private static final Identifier TEXTURE = Identifier.of("realclient", "textures/entity/custom_pet.png");

    @Override
    public Identifier getModelResource(GeoRenderState renderState) {
        return MODEL;
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        return TEXTURE;
    }

    @Override
    public Identifier getAnimationResource(CustomPetEntity animatable) {
        return ANIMATIONS;
    }
}

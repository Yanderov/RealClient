package realclient.module.impl.visuals.pet;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumerProvider.Immediate;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.EventManager;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.visuals.custompet.CustomPetFollowerController;
import realclient.module.impl.visuals.custompet.CustomPetVariant;

@IModule(name = "Pet", description = "Питомец", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Pet extends Module {

   public final ModeSetting petType = new ModeSetting("Выбор Питомца", "Дракон", "Дракон", "Коровка", "Спайк", "Жаба");
   private final ModeSetting toadVariant = new ModeSetting(
      "Вид жабы", CustomPetVariant.NITWIT.getSettingValue(), CustomPetVariant.settingValues())
      .hidden(() -> !this.petType.is("Жаба"));
   private final SliderSetting size = new SliderSetting("Размер", 1.0, 0.1, 5.0, 0.1, false);

   private final DragonModel dragonModel = new DragonModel();
   private final CowModel cowModel = new CowModel();
   private final SpikeModel spikeModel = new SpikeModel();

   private final DragonBrain dragonBrain = new DragonBrain();
   private final CowBrain cowBrain = new CowBrain();
   private final SpikeBrain spikeBrain = new SpikeBrain();

   private final CustomPetFollowerController toadController = new CustomPetFollowerController();

   public Pet() {
      this.petType.hidden(() -> true); // chosen in the cosmetics menu
      this.addSettings(new Setting[]{this.petType, this.toadVariant, this.size});
   }

   @Override
   public void onEnable() {
      super.onEnable();
      EventManager.register(this.dragonBrain);
      EventManager.register(this.cowBrain);
      EventManager.register(this.spikeBrain);
   }

   @Override
   public void onDisable() {
      EventManager.unregister(this.dragonBrain);
      EventManager.unregister(this.cowBrain);
      EventManager.unregister(this.spikeBrain);
      try {
         this.toadController.reset();
      } catch (Throwable ignored) {
      }
      super.onDisable();
   }

   @EventInit
   public void onUpdate(EventUpdate event) {

      if (this.isToadSelected() && mc.player != null && mc.world != null) {
         CustomPetVariant variant = CustomPetVariant.fromSettingValue(this.toadVariant.get());
         this.toadController.tick(mc.player, variant, this.size.get().floatValue());
      } else {
         this.toadController.reset();
      }
   }

   /** Питомец за спиной камеры не рисуется (его CPU-модель дорогая): конус ~84 градуса от взгляда + вблизи всегда. */
   private boolean inView(Vec3d pos, Vec3d cameraPos) {
      double dx = pos.x - cameraPos.x;
      double dy = pos.y + 0.4D - cameraPos.y;
      double dz = pos.z - cameraPos.z;
      double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (dist < 3.0D) {
         return true;
      }
      org.joml.Vector3f forward = new org.joml.Vector3f(0.0F, 0.0F, -1.0F);
      mc.gameRenderer.getCamera().getRotation().transform(forward);
      return (dx * forward.x + dy * forward.y + dz * forward.z) / dist > 0.1D;
   }

   @EventInit
   public void onRender3D(EventRender3D event) {
      if (mc.player == null || mc.world == null) {
         return;
      }

      MatrixStack matrices = event.getMatrixStack();
      float tickDelta = event.getTickDelta();
      Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
      Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();
      float scale = this.size.get().floatValue();

      if (this.isDragonSelected()) {
         this.dragonBrain.setEntity(mc.player);
         Vec3d pos = this.dragonBrain.getPos();
         if (!this.inView(pos, cameraPos)) {
            return;
         }
         matrices.push();
         matrices.translate(pos.x - cameraPos.x, pos.y - cameraPos.y, pos.z - cameraPos.z);
         matrices.scale(scale, scale, scale);
         this.dragonModel.setRotationAngles(mc.player.age + tickDelta, this.dragonBrain);
         this.dragonModel.render(matrices, immediate, tickDelta, this.dragonBrain);
         matrices.pop();
      } else if (this.isCowSelected()) {
         this.cowBrain.setEntity(mc.player);
         Vec3d pos = this.cowBrain.getPos();
         if (!this.inView(pos, cameraPos)) {
            return;
         }
         matrices.push();
         matrices.translate(pos.x - cameraPos.x, pos.y - cameraPos.y, pos.z - cameraPos.z);
         matrices.scale(scale, scale, scale);
         this.cowModel.render(matrices, immediate, tickDelta, this.cowBrain);
         matrices.pop();
      } else if (this.isSpikeSelected()) {
         this.spikeBrain.setEntity(mc.player);
         Vec3d pos = this.spikeBrain.getPos();
         if (!this.inView(pos, cameraPos)) {
            return;
         }
         matrices.push();
         matrices.translate(pos.x - cameraPos.x, pos.y - cameraPos.y, pos.z - cameraPos.z);
         matrices.scale(scale, scale, scale);
         this.spikeModel.render(matrices, immediate, tickDelta, this.spikeBrain);
         matrices.pop();
      }

      immediate.draw();
   }

   public boolean isDragonSelected() {
      return this.petType.is("Дракон");
   }

   public boolean isCowSelected() {
      return this.petType.is("Коровка");
   }

   public boolean isSpikeSelected() {
      return this.petType.is("Спайк");
   }

   public boolean isToadSelected() {
      return this.petType.is("Жаба");
   }
}

package vesence.module.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;
import vesence.module.impl.combat.*;
import vesence.module.impl.misc.*;
import vesence.module.impl.movement.*;
import vesence.module.impl.player.*;
import vesence.module.impl.visuals.*;
import vesence.Vesence;

@Environment(EnvType.CLIENT)
@Native
public class ModuleManager {
   public ArrayList<Module> module = new ArrayList<>();
   private final Map<Class<?>, Module> classCache = new HashMap<>();
   private final Map<String, Module> nameCache = new HashMap<>();
   private final Map<Category, List<Module>> visibleModulesByCategory =
           new EnumMap<>(Category.class);

   public void init() {

      this.module.add(new vesence.module.impl.delta.DeltaSprint());
      this.module.add(new vesence.module.impl.movement.GuiMove());
      this.module.add(new vesence.module.impl.delta.DeltaNoDelay());
      this.module.add(new vesence.module.impl.delta.DeltaWindHop());
      this.module.add(new vesence.module.impl.visuals.ThemeModule());
      this.module.add(new Hud());
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Music", "Music"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Watermark", "Watermark"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Informations", "Informations"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Keybinds", "Keybinds"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Macros", "Macros"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Target Hud", "Target Hud"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("RealClient Target Info", "RealClient Target Info"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Potions List", "Potions List"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Cooldowns", "Cooldowns"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Armor HUD", "Armor HUD"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Staff List", "Staff List"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Inventory", "Inventory"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Notifications", "Notifications"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Scoreboard", "Scoreboard"));
      this.module.add(new vesence.module.impl.visuals.HudToggleModule("Events", "Events"));
      this.module.add(new vesence.module.impl.visuals.AfkScreen());
      this.module.add(new Arrows());
      this.module.add(new vesence.module.impl.visuals.JumpCircle());
      this.module.add(new vesence.module.impl.visuals.TargetESP());
      this.module.add(new vesence.module.impl.visuals.ChunksAnimation());
      this.module.add(new vesence.module.impl.visuals.HitEffect());
      this.module.add(new vesence.module.impl.visuals.HitSound());
      this.module.add(new vesence.module.impl.visuals.KillEffect());
      this.module.add(new vesence.module.impl.visuals.CameraClip());
      this.module.add(new vesence.module.impl.visuals.FlyingBeetle());
      this.module.add(new vesence.module.impl.visuals.InterpolateF5());
      this.module.add(new vesence.module.impl.visuals.SmoothCamera());
      this.module.add(new vesence.module.impl.misc.InvseeExploit());
      this.module.add(new vesence.module.impl.misc.RegionExploit());
      this.module.add(new vesence.module.impl.player.TapeMouse());
      this.module.add(new vesence.module.impl.player.InventorySort());
      this.module.add(new vesence.module.impl.visuals.GpsArrow());
      this.module.add(new vesence.module.impl.visuals.CosmeticsModule());
      this.module.add(new vesence.module.impl.visuals.CrystalChams());
      this.module.add(new vesence.module.impl.misc.FastBreak());
      this.module.add(new vesence.module.impl.misc.StaffCheckerRW());
      this.module.add(new vesence.module.impl.misc.SettingSound());
      this.module.add(new vesence.module.impl.misc.ItemHelper());
      this.module.add(new vesence.module.impl.misc.AuctionHelper());
      this.module.add(new vesence.module.impl.misc.AutoSell());
            this.module.add(new vesence.module.impl.misc.CrystalOptimizer());
      this.module.add(new vesence.module.impl.combat.MaceHelper());
      this.module.add(new AimBot());
      this.module.add(new vesence.module.impl.combat.newreleon.NEWAttackAura());
      this.module.add(new vesence.module.impl.combat.Criticals());
      this.module.add(new vesence.module.impl.combat.CrystalAura());
      this.module.add(new vesence.module.impl.combat.AutoExplosion());
      this.module.add(new vesence.module.impl.combat.newreleon.NEWTriggerBot());
      this.module.add(new vesence.module.impl.combat.newreleon.NEWAntiBot());
      this.module.add(new vesence.module.impl.combat.ElytraTarget());
      this.module.add(new vesence.wonderful.module.WonderfulTpsSync());
            this.module.add(new vesence.module.impl.misc.ElytraSwap());

      this.module.add(new NoFriendDamage());
      this.module.add(new NoSlotChange());
      this.module.add(new NameProtect());
      this.module.add(new DiscordRCP());
      this.module.add(new RPSpoofer());
      this.module.add(new ClickGui());
      this.module.add(new NoRender());
      this.module.add(new Ambience());
      this.module.add(new FullBright());
      this.module.add(new NoJumpBoost());
      this.module.add(new AspectRatio());
      this.module.add(new vesence.module.impl.player.ClickAction());
      this.module.add(new vesence.module.impl.misc.RWHelper());
      this.module.add(new vesence.module.impl.misc.EventHelper());
      this.module.add(new AutoEat());
      this.module.add(new vesence.module.impl.player.AutoFish());
      this.module.add(new vesence.module.impl.player.KeyFinder());
      this.module.add(new AutoArmor());
      this.module.add(new FreeLook());
            this.module.add(new AntiAfk());
      this.module.add(new BlockOutline());
      this.module.add(new vesence.module.impl.visuals.Nametags());
      this.module.add(new AutoTotem());
      this.module.add(new AutoSwap());
      this.module.add(new vesence.module.impl.combat.AutoPotion());
      this.module.add(new vesence.module.impl.combat.FastBow());
      this.module.add(new vesence.module.impl.combat.AntiThorn());
      this.module.add(new SeeInvisibles());
      this.module.add(new Crosshair());
      this.module.add(new vesence.module.impl.visuals.Animations());
      this.module.add(new vesence.module.impl.visuals.Tracers());
      this.module.add(new vesence.module.impl.visuals.Metki());
      this.module.add(new ContainerESP());
      this.module.add(new ShulkerViewer());
      this.module.add(new vesence.module.impl.visuals.ChorusESP());
      this.module.add(new vesence.module.impl.visuals.ShaderESP());
      this.module.add(new vesence.module.impl.visuals.Chams());
      this.module.add(new vesence.module.impl.visuals.GhostHit());
      this.module.add(new vesence.module.impl.visuals.ImpactNova());
      this.module.add(new vesence.module.impl.visuals.DeathManager());
      this.module.add(new vesence.module.impl.visuals.EntityEspModule());
      this.module.add(new Projectile());
      this.module.add(new vesence.module.impl.visuals.Trajectories());
      this.module.add(new ItemPhysic());
      this.module.add(new FoletSword());
      this.module.add(new SkinLayers3D());
      this.module.add(new CustomModels());
      this.module.add(new vesence.module.impl.visuals.CustomHand());
      this.module.add(new vesence.module.impl.visuals.ShaderHands());
      this.module.add(new vesence.module.impl.visuals.pet.Pet());
      this.module.add(new vesence.module.impl.visuals.ViewModel());
      this.module.add(new vesence.module.impl.visuals.LivingHands());
      this.module.add(new NoEntityTrace());
      this.module.add(new AutoAccept());
      this.module.add(new AutoFix());
      this.module.add(new ItemScroller());
      this.module.add(new OpenWalls());
      this.module.add(new ItemRelease());
      this.module.add(new AutoTool());
      this.module.add(new vesence.module.impl.combat.BowSpammer());
      this.module.add(new vesence.module.impl.combat.HeadSwap());
      this.module.add(new vesence.module.impl.combat.WebTrap());
            this.module.add(new vesence.module.impl.combat.ArrowSwap());
      this.module.add(new vesence.module.impl.misc.DropCoords());
      this.module.add(new vesence.module.impl.visuals.CustomChat());
      this.module.add(new vesence.module.impl.visuals.CustomTab());
      this.module.add(new vesence.module.impl.visuals.Beautify());
      this.module.add(new vesence.module.impl.visuals.BlockESP());
      this.module.add(new vesence.module.impl.movement.ElytraMotion());
            this.module.add(new LockSlot());
      this.module.add(new NoInteract());
      this.module.add(new NoPush());
      this.module.add(new vesence.module.impl.movement.FreeCam());
      this.module.add(new vesence.module.impl.movement.NoWeb());
      this.module.add(new vesence.module.impl.movement.NoWebController());
      this.module.add(new AirStuck());
      this.module.add(new vesence.module.impl.misc.BetterMinecraft());
      this.module.add(new ChatHelper());
      this.module.add(new vesence.module.impl.misc.AutoEvent());
      this.module.add(new vesence.module.impl.misc.AntiServerSwap());
      this.module.add(new vesence.module.impl.misc.ClickPearl());
      this.module.add(new vesence.module.impl.misc.InventorySort());
      this.module.add(new vesence.module.impl.misc.RWFixer());
            this.module.add(new ItemPickupTracker());
      this.module.add(new vesence.module.impl.visuals.Cape());
      this.module.add(new vesence.module.impl.visuals.Attributes());
      this.module.add(new vesence.module.impl.player.AutoMine());
      this.module.add(new vesence.module.impl.player.Nuker());
      this.module.add(new vesence.module.impl.player.ChestCleaner());
      this.module.add(new vesence.module.impl.player.SphereHelper());
      this.module.add(new vesence.module.impl.misc.CropFarmer());
      this.module.add(new vesence.module.impl.player.AutoBrew());
      this.module.add(new vesence.module.impl.player.Bots());



      // Sorted menus: by category (enum order), then module name.
      this.module.sort(java.util.Comparator.comparing((Module m) -> m.category)
              .thenComparing(m -> m.name, String.CASE_INSENSITIVE_ORDER));

      for (Module m : this.module) {
         classCache.put(m.getClass(), m);
         nameCache.putIfAbsent(normalizeName(m.name), m);
      }

      vesence.module.impl.visuals.SkinLayers3D skinLayers3D = get(vesence.module.impl.visuals.SkinLayers3D.class);
      vesence.module.impl.visuals.Animations animations = get(vesence.module.impl.visuals.Animations.class);
      vesence.module.impl.visuals.ChunksAnimation chunksAnimation = get(vesence.module.impl.visuals.ChunksAnimation.class);
      vesence.module.impl.visuals.InterpolateF5 cinematicCamera = get(vesence.module.impl.visuals.InterpolateF5.class);
      vesence.module.impl.visuals.CameraClip cameraClip = get(vesence.module.impl.visuals.CameraClip.class);
      vesence.module.impl.misc.BetterMinecraft betterMinecraft = get(vesence.module.impl.misc.BetterMinecraft.class);

      skinLayers3D.hiddenFromGui = true;
      animations.hiddenFromGui = true;
      chunksAnimation.hiddenFromGui = true;
      cinematicCamera.hiddenFromGui = true;
      cameraClip.hiddenFromGui = true;

      betterMinecraft.attachMovedModules(
              skinLayers3D, animations, chunksAnimation,
              cinematicCamera, cameraClip);

      vesence.module.impl.visuals.FlyingBeetle flyingBeetle = get(vesence.module.impl.visuals.FlyingBeetle.class);
      vesence.module.impl.visuals.Ambience customWorld = get(vesence.module.impl.visuals.Ambience.class);
      flyingBeetle.hiddenFromGui = true;
      customWorld.attachFlyingBeetle(flyingBeetle);

      rebuildVisibleCategoryIndex();
   }

   private void rebuildVisibleCategoryIndex() {
      visibleModulesByCategory.clear();
      for (Category category : Category.values()) {
         ArrayList<Module> visible = new ArrayList<>();
         for (Module candidate : module) {
            if (candidate.category == category && !candidate.hiddenFromGui) {
               visible.add(candidate);
            }
         }
         visibleModulesByCategory.put(category,
                 Collections.unmodifiableList(visible));
      }
   }

   private static String normalizeName(String name) {
      return name == null ? "" : name.toLowerCase(Locale.ROOT);
   }

   public ArrayList<Module> getModules() {
      return this.module;
   }

    @Exclude
   public <T extends Module> T get(Class<T> clazz) {

      Module cached = classCache.get(clazz);
      if (cached != null) {
         return clazz.cast(cached);
      }

      return this.module.stream().filter(module -> clazz.isAssignableFrom(module.getClass())).map(clazz::cast).findFirst().orElse(null);
   }

   @Exclude
   public Module getByName(String name) {
      return name == null ? null : nameCache.get(normalizeName(name));
   }

    @Exclude
   public Module getModule(Class<?> class1) {
      for (Module module1 : this.module) {
         if (module1.getClass() == class1) {
            return module1;
         }
      }

      return null;
   }

    @Exclude
   public ArrayList<Module> getType(Category category) {
      return new ArrayList<>(getTypeView(category));
   }

   @Exclude
   public List<Module> getTypeView(Category category) {
      if (category == null) return List.of();
      return visibleModulesByCategory.getOrDefault(category, List.of());
   }

    @Exclude
   public Module[] getBind(int bind) {
      if (bind == -1) {
         return new Module[0];
      }
      return Vesence.get.manager.module.stream().filter(module -> module.bind == bind).toArray(Module[]::new);
   }
}

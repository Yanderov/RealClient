package realclient.module.api;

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
import realclient.module.impl.combat.*;
import realclient.module.impl.misc.*;
import realclient.module.impl.movement.*;
import realclient.module.impl.player.*;
import realclient.module.impl.visuals.*;
import realclient.RealClient;

@Environment(EnvType.CLIENT)
@Native
public class ModuleManager {
   public ArrayList<Module> module = new ArrayList<>();
   private final Map<Class<?>, Module> classCache = new HashMap<>();
   private final Map<String, Module> nameCache = new HashMap<>();
   private final Map<Category, List<Module>> visibleModulesByCategory =
           new EnumMap<>(Category.class);

   public void init() {

      this.module.add(new realclient.module.impl.extra.Sprint());
      this.module.add(new realclient.module.impl.movement.GuiMove());
      this.module.add(new realclient.module.impl.extra.NoDelay());
      this.module.add(new realclient.module.impl.visuals.ThemeModule());
      this.module.add(new Hud());
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Music", "Music"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Watermark", "Watermark"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Informations", "Informations"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Keybinds", "Keybinds"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Macros", "Macros"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Target Hud", "Target Hud"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("RealClient Target Info", "RealClient Target Info"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Potions List", "Potions List"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Cooldowns", "Cooldowns"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Armor HUD", "Armor HUD"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Staff List", "Staff List"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Inventory", "Inventory"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Notifications", "Notifications"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Scoreboard", "Scoreboard"));
      this.module.add(new realclient.module.impl.visuals.HudToggleModule("Events", "Events"));
      this.module.add(new Arrows());
      this.module.add(new realclient.module.impl.visuals.JumpCircle());
      this.module.add(new realclient.module.impl.visuals.TargetESP());
      this.module.add(new realclient.module.impl.visuals.DynamicSurroundings());
      this.module.add(new realclient.module.impl.visuals.ChunksAnimation());
      this.module.add(new realclient.module.impl.visuals.HitEffect());
      this.module.add(new realclient.module.impl.visuals.HitSound());
      this.module.add(new realclient.module.impl.visuals.KillEffect());
      this.module.add(new realclient.module.impl.visuals.CameraClip());
      this.module.add(new realclient.module.impl.visuals.FlyingBeetle());
      this.module.add(new realclient.module.impl.visuals.InterpolateF5());
      this.module.add(new realclient.module.impl.visuals.SmoothCamera());
      this.module.add(new realclient.module.impl.misc.InvseeExploit());
      this.module.add(new realclient.module.impl.misc.RegionExploit());
      this.module.add(new realclient.module.impl.player.TapeMouse());
      this.module.add(new realclient.module.impl.visuals.GpsArrow());
      this.module.add(new realclient.module.impl.visuals.CosmeticsModule());
      this.module.add(new realclient.module.impl.visuals.CrystalChams());
      this.module.add(new realclient.module.impl.visuals.Chams());
      this.module.add(new realclient.module.impl.misc.StaffCheckerRW());
      this.module.add(new realclient.module.impl.misc.AuctionHelper());
      this.module.add(new realclient.module.impl.misc.AutoSell());
            this.module.add(new realclient.module.impl.misc.CrystalOptimizer());
            this.module.add(new realclient.module.impl.misc.ClientSounds());

      this.module.add(new AimBot());
      this.module.add(new realclient.module.impl.combat.aura.AttackAura());
      this.module.add(new realclient.module.impl.combat.ElytraTarget());
      this.module.add(new realclient.module.impl.combat.Criticals());
      this.module.add(new realclient.module.impl.combat.CrystalAura());
      this.module.add(new realclient.module.impl.combat.AutoExplosion());
      this.module.add(new realclient.module.impl.combat.aura.TriggerBot());
      this.module.add(new realclient.module.impl.combat.aura.AntiBot());
      this.module.add(new realclient.wonderful.module.WonderfulTpsSync());
            this.module.add(new realclient.module.impl.misc.ElytraSwap());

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
      this.module.add(new realclient.module.impl.player.ClickAction());
      this.module.add(new realclient.module.impl.misc.RWHelper());
      this.module.add(new realclient.module.impl.misc.EventHelper());
      this.module.add(new AutoEat());
      this.module.add(new realclient.module.impl.player.AutoFish());
      this.module.add(new AutoBp());
      this.module.add(new realclient.module.impl.player.AutoTool());
      this.module.add(new AutoDuel());
      this.module.add(new RwJoiner());
      this.module.add(new AutoArmor());
      this.module.add(new FreeLook());
            this.module.add(new AntiAfk());
      this.module.add(new BlockOutline());
      this.module.add(new realclient.module.impl.visuals.Nametags());
      this.module.add(new AutoTotem());
      this.module.add(new AutoSwap());
      this.module.add(new realclient.module.impl.combat.AntiThorn());
      this.module.add(new SeeInvisibles());
      this.module.add(new Crosshair());
      this.module.add(new realclient.module.impl.visuals.Animations());
      this.module.add(new realclient.module.impl.visuals.Tracers());
      this.module.add(new realclient.module.impl.visuals.Marks());
      this.module.add(new ContainerESP());
      this.module.add(new ShulkerViewer());
      this.module.add(new realclient.module.impl.visuals.ChorusESP());
      this.module.add(new realclient.module.impl.visuals.ShaderESP());
      this.module.add(new realclient.module.impl.visuals.GhostHit());
      this.module.add(new realclient.module.impl.visuals.DeathManager());
      this.module.add(new Projectile());
      this.module.add(new realclient.module.impl.visuals.Trajectories());
      this.module.add(new ItemPhysic());
      this.module.add(new FoletSword());
      this.module.add(new CustomModels());
      this.module.add(new realclient.module.impl.visuals.CustomHand());
      this.module.add(new realclient.module.impl.visuals.ShaderHands());
      this.module.add(new realclient.module.impl.visuals.pet.Pet());
      this.module.add(new realclient.module.impl.visuals.ViewModel());
      this.module.add(new realclient.module.impl.visuals.LivingHands());
      this.module.add(new NoEntityTrace());
      this.module.add(new AutoAccept());
      this.module.add(new realclient.module.impl.misc.Optimization());
      this.module.add(new AutoFix());
      this.module.add(new realclient.module.impl.misc.CommandFixer());
      this.module.add(new realclient.module.impl.misc.BetterF3());
      this.module.add(new realclient.module.impl.movement.PearlBoost());
      this.module.add(new realclient.module.impl.movement.NoWebController());
      this.module.add(new realclient.module.impl.world.FastBreak());
      this.module.add(new realclient.module.impl.world.AutoVault());
      this.module.add(new realclient.module.impl.misc.GuiFixRW());
      this.module.add(new realclient.module.impl.combat.AutoThrow());
      this.module.add(new realclient.module.impl.combat.AutoPotion());
      this.module.add(new realclient.module.impl.combat.AnchorAura());
      this.module.add(new realclient.module.impl.combat.AntiCrystal());
      this.module.add(new realclient.module.impl.combat.AntiTotem());
      this.module.add(new realclient.module.impl.combat.AutoWebTrap());
      this.module.add(new realclient.module.impl.combat.AutoMace());
      this.module.add(new realclient.module.impl.combat.AutoMaceTarget());
      this.module.add(new realclient.module.impl.combat.WallActionBypass());
      this.module.add(new realclient.module.impl.combat.PvPHelper());
      this.module.add(new realclient.module.impl.movement.ElytraBooster());
      this.module.add(new realclient.module.impl.movement.PearlHelper());
      this.module.add(new realclient.module.impl.visuals.FakePlayer());
      this.module.add(new realclient.module.impl.visuals.Hands());
      this.module.add(new realclient.module.impl.visuals.HeatVeil());
      this.module.add(new realclient.module.impl.visuals.MotionBlur());
      this.module.add(new realclient.module.impl.visuals.KillEffects());
      this.module.add(new realclient.module.impl.world.AutoBuild());
      this.module.add(new realclient.module.impl.world.AutoBotFarm());
      this.module.add(new realclient.module.impl.world.KeyFinder());
      this.module.add(new realclient.module.impl.world.ObsBypass());
      this.module.add(new realclient.module.impl.misc.Bypass());
      this.module.add(new realclient.module.impl.misc.MCP());
      this.module.add(new realclient.module.impl.misc.RwFixer());
      this.module.add(new realclient.module.impl.misc.AutoBuy());
      this.module.add(new realclient.module.impl.extra.UseTracker());
      this.module.add(new ItemScroller());
      this.module.add(new OpenWalls());
      this.module.add(new ItemRelease());
      this.module.add(new realclient.module.impl.combat.HeadSwap());
      this.module.add(new realclient.module.impl.combat.AutoTrap());
            this.module.add(new realclient.module.impl.combat.ArrowSwap());
      this.module.add(new realclient.module.impl.misc.DropCoords());
      this.module.add(new realclient.module.impl.visuals.CustomChat());
      this.module.add(new realclient.module.impl.visuals.CustomTab());
      this.module.add(new realclient.module.impl.visuals.Beautify());
      this.module.add(new realclient.module.impl.visuals.BlockESP());
            this.module.add(new LockSlot());
      this.module.add(new NoInteract());
      this.module.add(new NoPush());
      this.module.add(new realclient.module.impl.movement.FreeCam());
      this.module.add(new realclient.module.impl.movement.NoWeb());
      this.module.add(new realclient.module.impl.movement.ElytraMotion());
      this.module.add(new realclient.module.impl.movement.AirStuck());
      this.module.add(new realclient.module.impl.movement.WebIgnore());
      this.module.add(new realclient.module.impl.movement.BowSpam());
      this.module.add(new realclient.module.impl.movement.PearlCatch());
      this.module.add(new ChatHelper());
      this.module.add(new realclient.module.impl.misc.AutoEvent());
      this.module.add(new realclient.module.impl.misc.AntiServerSwap());
      this.module.add(new realclient.module.impl.misc.InventorySort());
            this.module.add(new ItemTracker());
      this.module.add(new realclient.module.impl.visuals.Cape());
      this.module.add(new realclient.module.impl.visuals.Attributes());
      this.module.add(new realclient.module.impl.player.AutoMine());
      this.module.add(new realclient.module.impl.player.WindCharge());
      this.module.add(new realclient.module.impl.player.ChestCleaner());
      this.module.add(new realclient.module.impl.player.SphereHelper());
      this.module.add(new realclient.module.impl.misc.CropFarmer());
      this.module.add(new realclient.module.impl.player.Bots());



      // Sorted menus: by category (enum order), then module name.
      this.module.sort(java.util.Comparator.comparing((Module m) -> m.category)
              .thenComparing(m -> m.name, String.CASE_INSENSITIVE_ORDER));

      for (Module m : this.module) {
         classCache.put(m.getClass(), m);
         nameCache.putIfAbsent(normalizeName(m.name), m);
      }

      realclient.module.impl.visuals.Animations animations = get(realclient.module.impl.visuals.Animations.class);
      realclient.module.impl.visuals.ChunksAnimation chunksAnimation = get(realclient.module.impl.visuals.ChunksAnimation.class);
      realclient.module.impl.visuals.InterpolateF5 cinematicCamera = get(realclient.module.impl.visuals.InterpolateF5.class);
      realclient.module.impl.visuals.CameraClip cameraClip = get(realclient.module.impl.visuals.CameraClip.class);
      // ChunksAnimation was only hidden inside Better Minecraft; with that module
      // gone it is standalone again. The three transferred helpers (Animations,
      // Cinematic Camera, Camera Clip) now belong to Beautify.
      animations.hiddenFromGui = true;
      cinematicCamera.hiddenFromGui = true;
      cameraClip.hiddenFromGui = true;

      realclient.module.impl.visuals.Beautify beautify = get(realclient.module.impl.visuals.Beautify.class);
      if (beautify != null) {
         beautify.attachMovedModules(animations, cinematicCamera, cameraClip);
      }

      // Cape, Pet and Attributes are no longer standalone modules: their settings are
      // edited inside the Cosmetics menu, so they stay registered but hidden from the GUI.
      realclient.module.impl.visuals.Cape capeModule = get(realclient.module.impl.visuals.Cape.class);
      if (capeModule != null) capeModule.hiddenFromGui = true;
      realclient.module.impl.visuals.pet.Pet petModule = get(realclient.module.impl.visuals.pet.Pet.class);
      if (petModule != null) petModule.hiddenFromGui = true;
      realclient.module.impl.visuals.Attributes attributesModule = get(realclient.module.impl.visuals.Attributes.class);
      if (attributesModule != null) attributesModule.hiddenFromGui = true;
      // 3D Swords likewise: no standalone GUI entry, skins are picked in Cosmetics.
      realclient.module.impl.visuals.FoletSword foletSword = get(realclient.module.impl.visuals.FoletSword.class);
      if (foletSword != null) foletSword.hiddenFromGui = true;

      realclient.module.impl.visuals.FlyingBeetle flyingBeetle = get(realclient.module.impl.visuals.FlyingBeetle.class);
      realclient.module.impl.visuals.Ambience customWorld = get(realclient.module.impl.visuals.Ambience.class);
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
      return RealClient.get.manager.module.stream().filter(module -> module.bind == bind).toArray(Module[]::new);
   }
}

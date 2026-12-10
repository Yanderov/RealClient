package vesence.module.impl.player.keyfinder;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.Settings;
import baritone.api.Settings.Setting;
import baritone.api.behavior.IPathingBehavior;
import baritone.api.pathing.goals.Goal;
import baritone.api.pathing.goals.GoalBlock;
import baritone.api.pathing.goals.GoalComposite;
import baritone.api.pathing.goals.GoalNear;
import baritone.api.process.ICustomGoalProcess;
import baritone.api.selection.ISelection;
import baritone.api.selection.ISelectionManager;
import baritone.api.utils.BetterBlockPos;
import java.awt.Color;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

public final class KeyFinderBaritoneNavigator implements KeyFinderNavigator {
   private static final List<Block> COMMON_TUNNEL_BLOCKS = List.of(
      Blocks.STONE, Blocks.COBBLESTONE, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE,
      Blocks.TUFF, Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE, Blocks.DIRT,
      Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.NETHERRACK, Blocks.BLACKSTONE,
      Blocks.BASALT, Blocks.END_STONE
   );
   public final Map<String, Object> saved = new LinkedHashMap<>();
   public KeyFinderNavigationOptions options;
   public BlockPos boundMin;
   public int aoe;
   public BlockPos boundMax;
   public ISelection selection;
   public BlockPos goal;

   @Override
   public String diagnostics() {
      int var3 = this.options != null ? 1 : 0;
      boolean isPathing = this.isPathing();
      boolean isMining = this.isMining();

      String text = String.valueOf(this.goal);
      String text2 = String.valueOf(this.boundMin);

      return "official=1.20.0 session=" + var3 + " pathing=" + isPathing + " mining=" + isMining + " goal=" + text + " bounds=" + text2 + ":" + this.boundMax;
   }

   @Override
   public boolean isPathing() {
      if (this.isAvailable()) {
         IBaritone iBaritone = baritone();

         if (iBaritone.getPathingBehavior().isPathing()) {
            return true;
         }
      }

      return false;
   }

   @Override
   public boolean isMining() {
      if (this.isAvailable()) {
         IBaritone iBaritone2 = baritone();

         if (iBaritone2.getMineProcess().isActive()) {
            return true;
         }
      }

      return false;
   }

   @Override
   public synchronized void pathTo(BlockPos blockPos, int var2) {
      this.requireSession();
      BlockPos goal2 = blockPos.toImmutable();

      this.goal = goal2;

      ICustomGoalProcess customGoalProcess = baritone().getCustomGoalProcess();
      BlockPos goal3 = this.goal;
      int maximum = Math.max(0, var2);

      customGoalProcess.setGoalAndPath(new GoalNear(goal3, maximum));
   }

   public static IBaritone baritone() {
      return BaritoneAPI.getProvider().getPrimaryBaritone();
   }

   @Override
   public Optional<BlockPos> currentGoal() {
      return Optional.ofNullable(this.goal);
   }

   // $VF: Could not verify finally blocks. A semaphore variable has been added to preserve control flow.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   @Override
   public synchronized void end() {
      boolean var5 = false /* VF: Semaphore variable */;

      try {
         var5 = true;

         this.removeSelection();
         this.cancel();
         var5 = false;
      } finally {
         if (var5) {
            Settings settings = BaritoneAPI.getSettings();

            Map saved2 = this.saved;

            BiConsumer<String, Object> biConsumer = (text3, var2) -> {
               Setting setting2 = setting(settings, text3);

               restore(setting2, var2);
            };

            saved2.forEach(biConsumer);

            this.saved.clear();
            this.options = null;

            this.boundMax = null;
            this.boundMin = null;
            this.aoe = 0;
         }
      }

      Settings settings2 = BaritoneAPI.getSettings();
      Map saved3 = this.saved;

      BiConsumer<String, Object> biConsumer2 = (text4, var2) -> {
         Setting setting3 = setting(settings2, text4);

         restore(setting3, var2);
      };

      saved3.forEach(biConsumer2);

      this.saved.clear();

      this.options = null;
      this.boundMin = this.boundMax = null;

      this.aoe = 0;
   }

   @Override
   public synchronized void mine(int var1, Block... blockArray) {
      this.requireSession();
      if (blockArray == null || blockArray.length == 0) {
         throw new IllegalArgumentException("At least one target block is required");
      }

      if (this.boundMin == null && this.options.mineSearchRadius() <= 0 && this.aoe <= 0) {
         if (this.options.strictBreakWhitelist()) {
            java.util.LinkedHashSet<net.minecraft.block.Block> linkedHashSet = new LinkedHashSet<>(commonTunnelBlocks());
            linkedHashSet.addAll(List.of(blockArray));
            linkedHashSet.removeAll(List.of(Blocks.LADDER, Blocks.VINE, Blocks.SCAFFOLDING));
            BaritoneAPI.getSettings().allowBreakAnyway.value = new ArrayList(linkedHashSet);
         }

         this.goal = null;
         baritone().getMineProcess().mine(Math.max(0, var1), blockArray);
      } else {
         throw new IllegalStateException("Официальный Baritone не поддерживает старые ограничения радиуса/региона и AoE добычи");
      }
   }

   @Override
   public synchronized void begin(KeyFinderNavigationOptions options2) {
      Objects.requireNonNull(options2);
      Settings settings3 = BaritoneAPI.getSettings();
      if (this.options == null) {
         for (String text5 : List.of(
            "allowBreak",
            "allowBreakAnyway",
            "allowPlace",
            "allowSprint",
            "freeLook",
            "allowParkour",
            "allowParkourAscend",
            "allowParkourPlace",
            "assumeSafeWalk",
            "blockFreeLook",
            "mineScanDroppedItems",
            "blocksToDisallowBreaking",
            "chunkCaching",
            "renderCachedChunks",
            "mineGoalUpdateInterval",
            "mineMaxOreLocationsCount",
            "mineDropLoiterDurationMSThanksLouca",
            "exploreForBlocks",
            "chatControl",
            "chatControlAnyway",
            "renderPath",
            "renderGoal",
            "renderSelection",
            "colorSelection",
            "colorSelectionPos1",
            "colorSelectionPos2"
         )) {
            Setting setting4 = setting(settings3, text5);
            Object value = setting4.value;
            this.saved.put(text5, value instanceof List list ? new ArrayList(list) : value);
         }
      }

      this.options = options2;
      settings3.allowBreak.value = options2.strictBreakWhitelist() ? false : options2.allowBreak();
      settings3.allowBreakAnyway.value = options2.strictBreakWhitelist() ? new ArrayList<>(commonTunnelBlocks()) : this.list("allowBreakAnyway");
      settings3.allowPlace.value = options2.allowPlace();
      settings3.allowSprint.value = options2.allowSprint();
      settings3.freeLook.value = true;
      settings3.blockFreeLook.value = true;
      settings3.mineScanDroppedItems.value = options2.scanDroppedItems();
      settings3.blocksToDisallowBreaking.value = this.list("blocksToDisallowBreaking");
      if (options2.protectClimbables()) {
         for (Block block : List.of(Blocks.LADDER, Blocks.VINE, Blocks.SCAFFOLDING)) {
            if (!((List)settings3.blocksToDisallowBreaking.value).contains(block)) {
               ((List)settings3.blocksToDisallowBreaking.value).add(block);
            }
         }
      }

      settings3.chunkCaching.value = false;
      settings3.renderCachedChunks.value = false;
      if (options2.fastMining()) {
         settings3.mineGoalUpdateInterval.value = 5;
         settings3.mineMaxOreLocationsCount.value = 6;
         settings3.mineDropLoiterDurationMSThanksLouca.value = 0L;
         settings3.exploreForBlocks.value = false;
      } else {
         for (String text6 : List.of("mineGoalUpdateInterval", "mineMaxOreLocationsCount", "mineDropLoiterDurationMSThanksLouca", "exploreForBlocks")) {
            restore(setting(settings3, text6), this.saved.get(text6));
         }
      }

      settings3.chatControl.value = false;
      settings3.chatControlAnyway.value = false;
      settings3.renderPath.value = true;
      settings3.renderGoal.value = true;
   }

   @Override
   public synchronized void pathToAny(List<BlockPos> list2) {
      this.requireSession();
      if (list2.isEmpty()) {
         throw new IllegalArgumentException("No interaction positions");
      }

      this.goal = ((BlockPos)list2.getFirst()).toImmutable();
      java.util.stream.Stream<net.minecraft.util.math.BlockPos> stream = list2.stream();

      java.util.function.Function<net.minecraft.util.math.BlockPos,baritone.api.pathing.goals.GoalBlock> function = GoalBlock::new;

      Goal[] array = stream.map(function).toArray(var0 -> {
         return new Goal[var0];
      });
      IBaritone iBaritone3 = baritone();

      ICustomGoalProcess customGoalProcess2 = iBaritone3.getCustomGoalProcess();

      customGoalProcess2.setGoalAndPath(new GoalComposite(array));
   }

   public void removeSelection() {
      if (this.selection != null) {
         ISelectionManager selectionManager = baritone().getSelectionManager();

         selectionManager.removeSelection(this.selection);

         this.selection = null;
      }
   }

   @Override
   public boolean isAvailable() {
      try {
         return baritone() != null;
      } catch (LinkageError | RuntimeException error) {
         return false;
      }
   }

   @Override
   public synchronized void setMineBounds(BlockPos blockPos2, BlockPos blockPos3) {
      this.removeSelection();
      BlockPos boundMax2 = blockPos2 == null ? null : blockPos2.toImmutable();

      this.boundMin = boundMax2;
      if (blockPos3 == null) {
         boundMax2 = null;
      } else {
         boundMax2 = blockPos3.toImmutable();
      }

      this.boundMax = boundMax2;
      if (blockPos2 != null && blockPos3 != null) {
         ISelectionManager selectionManager2 = baritone().getSelectionManager();
         BetterBlockPos betterBlockPos = BetterBlockPos.from(blockPos2);
         BetterBlockPos betterBlockPos2 = BetterBlockPos.from(blockPos3);

         this.selection = selectionManager2.addSelection(betterBlockPos, betterBlockPos2);
         Settings settings4 = BaritoneAPI.getSettings();

         settings4.renderSelection.value = true;
      }
   }

   public KeyFinderBaritoneNavigator() {
      BaritoneAPI.getSettings().freeLook.value = true;
      BaritoneAPI.getSettings().blockFreeLook.value = true;
   }

   public void shutdown() throws ReflectiveOperationException {
      try {
         this.end();
      } finally {
         Class var9 = baritone().getClass();
         Method[] methods = var9.getMethods();
         for (Method method : methods) {
            if (Modifier.isStatic(method.getModifiers())
                  && method.getParameterCount() == 0
                  && Executor.class.isAssignableFrom(method.getReturnType())
                  && method.invoke(null) instanceof ExecutorService executorService) {
               stopExecutor(executorService, 3000L);
            }
         }
      }
   }

   private static List<Block> commonTunnelBlocks() {
      return COMMON_TUNNEL_BLOCKS;
   }

   private static void stopExecutor(ExecutorService executor, long timeoutMillis) {
      if (executor.isShutdown()) return;
      executor.shutdown();
      Thread worker = new Thread(() -> {
         try {
            if (!executor.awaitTermination(timeoutMillis, TimeUnit.MILLISECONDS)) executor.shutdownNow();
         } catch (InterruptedException interrupted) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
         }
      }, "KeyFinder Baritone shutdown");
      worker.setDaemon(true);
      worker.start();
   }

   public static void restore(Setting setting5, Object value2) {
      setting5.value = value2;
   }

   @Override
   public synchronized void beginParkour() {
      KeyFinderNavigationOptions var8 = KeyFinderNavigationOptions.walking();

      this.begin(var8);
      Settings settings5 = BaritoneAPI.getSettings();

      baritone.api.Settings.Setting<java.lang.Boolean> allowParkour = settings5.allowParkour;

      Boolean value3 = true;

      allowParkour.value = value3;
      baritone.api.Settings.Setting<java.lang.Boolean> allowParkourAscend = settings5.allowParkourAscend;

      Boolean value4 = true;

      allowParkourAscend.value = value4;

      baritone.api.Settings.Setting<java.lang.Boolean> allowParkourPlace = settings5.allowParkourPlace;
      Boolean value5 = false;

      allowParkourPlace.value = value5;
      settings5.assumeSafeWalk.value = false;

      baritone.api.Settings.Setting<java.util.List<net.minecraft.block.Block>> allowBreakAnyway = settings5.allowBreakAnyway;

      java.util.ArrayList<net.minecraft.block.Block> value6 = new ArrayList();

      allowBreakAnyway.value = value6;
   }

   @Override
   public List<BlockPos> miningTargets() {
      return List.of();
   }

   @Override
   public void setMineRenderColor(int var1) {
      if (this.options != null) {
         Settings settings6 = BaritoneAPI.getSettings();
         Color value7 = new Color(var1, true);

         settings6.colorSelection.value = value7;

         settings6.colorSelectionPos1.value = value7;

         settings6.colorSelectionPos2.value = value7;
      }
   }

   public void requireSession() {
      if (this.options != null) {
         if (this.isAvailable()) {
            return;
         }
      }

      throw new IllegalStateException("Navigation session has not started");
   }

   @Override
   public void setMineAoeLevel(int var1) {
      this.aoe = Math.clamp(var1, 0, 2);
   }

   @Override
   public Optional<Double> estimatedTicksToGoal() {
      IBaritone iBaritone4 = baritone();

      IPathingBehavior pathingBehavior = iBaritone4.getPathingBehavior();

      return pathingBehavior.estimatedTicksToGoal();
   }

   @Override
   public synchronized void cancel() {
      if (this.isAvailable()) {
         IPathingBehavior pathingBehavior2 = baritone().getPathingBehavior();

         pathingBehavior2.cancelEverything();
      }

      this.goal = null;
   }

   public List<Block> list(String text7) {
      return new ArrayList<>((List)this.saved.get(text7));
   }

   public static Setting<?> setting(Settings settings7, String text8) {
      try {
         return (Setting<?>)Settings.class.getField(text8).get(settings7);
      } catch (ReflectiveOperationException reflectiveOperationException) {
         throw new IllegalStateException("Unsupported official Baritone setting: " + text8, reflectiveOperationException);
      }
   }
}

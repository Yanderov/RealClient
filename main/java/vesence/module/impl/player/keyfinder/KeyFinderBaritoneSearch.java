package vesence.module.impl.player.keyfinder;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.IBaritoneProvider;
import baritone.api.behavior.IPathingBehavior;
import baritone.api.pathing.calc.IPath;
import baritone.api.pathing.path.IPathExecutor;
import baritone.api.utils.IInputOverrideHandler;
import baritone.api.utils.Rotation;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket.Action;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.Entity;
import net.minecraft.util.PlayerInput;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.item.ItemStack;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.Heightmap;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import vesence.utils.combat.ServerActionCoordinator;
import vesence.zenith.RotationAngle;
import vesence.zenith.ZRotation;
public final class KeyFinderBaritoneSearch {
   public volatile KeyFinderBaritoneSearch.Contents contents;
   public GenericContainerScreenHandler ownedMenu;
   public boolean relocating;
   public final int stallTicks;
   public long lastDenialTick;
   public BlockPos lastDeniedBlock;
   public final int distance;
   public int attempts;
   public final Predicate<ItemStack> wanted;
   public final KeyFinderNavigator navigator;
   public final Map<UUID, Long> skipped;
   public final Consumer<ChestMinecartEntity> remember;
   public boolean opening;
   public volatile boolean denied;
   public long targetSince;
   public int lootSlot;
   public final KeyFinderRoute route = new KeyFinderRoute();
   public long tick;
   public long progressTick;
   public ItemStack lastLoot;
   public final int height;
   public volatile BlockPos deniedBlock;
   public boolean paused;
   public volatile BlockPos lastBreak;
   public int failures;
   public KeyFinderUnderground underground;
   public int cooldown;
   public Vec3d legStart;
   public final boolean smartHeight;
   public double bestGoalDistance;
   public final Runnable disable;
   public int ceiling;
   public BlockPos goal;
   public int searchY;
   public volatile long lastBreakNanos;
   public Vec3d lastProgress;
   public long openEpoch;
   public long clickTick;
   public long openingSince;
   public final Predicate<ChestMinecartEntity> handled;
   public boolean started;
   public ChestMinecartEntity target;
   public boolean descending;

   public static boolean isAccessDenied(String text) {
      String text2 = text.toLowerCase(Locale.ROOT).replace('’', '\'');
      if (!text2.contains("нет прав")
         && !text2.contains("нет доступа")
         && !text2.contains("no permission")
         && !text2.contains("access denied")
         && !text2.contains("cannot build")
         && !text2.contains("cannot break")) {
         int var2 = !text2.contains("нельзя")
               && !text2.contains("запрещ")
               && !text2.contains("не можете")
               && !text2.contains("не можешь")
               && !text2.contains("not allowed")
               && !text2.contains("protected")
               && !text2.contains("защищ")
               && !text2.contains("can't")
               && !text2.contains("cannot")
               && !text2.contains("can not")
               && !text2.contains("don't have permission")
            ? 0
            : 1;
         int var3 = !text2.contains("ломать")
               && !text2.contains("разруш")
               && !text2.contains("строить")
               && !text2.contains("откры")
               && !text2.contains("взаимод")
               && !text2.contains("использ")
               && !text2.contains("регион")
               && !text2.contains("приват")
               && !text2.contains("территор")
               && !text2.contains("region")
               && !text2.contains("area")
               && !text2.contains("break")
               && !text2.contains("interact")
            ? 0
            : 1;
         return var2 != 0 && var3 != 0;
      } else {
         return true;
      }
   }

   public void loot() {
      KeyFinderBaritoneSearch.Contents contents2 = this.contents;
      if (contents2.sequence > this.openEpoch && contents2.id == this.ownedMenu.syncId) {
         if (this.tick - this.clickTick >= 3L) {
            if (this.lootSlot >= 0
               && ItemStack.areItemsAndComponentsEqual(this.lastLoot, this.ownedMenu.getSlot(this.lootSlot).getStack())
               && this.lastLoot.getCount() == this.ownedMenu.getSlot(this.lootSlot).getStack().getCount()) {
               if (this.tick - this.clickTick > 60L) {
                  this.stopWithMessage("Нет места в инвентаре или сервер отклонил перенос");
               }
            } else {
               for (int lootSlot2 = 0; lootSlot2 < this.ownedMenu.getRows() * 9; lootSlot2++) {
                  if (this.wanted.test(this.ownedMenu.getSlot(lootSlot2).getStack())) {
                     this.lootSlot = lootSlot2;
                     this.lastLoot = this.ownedMenu.getSlot(lootSlot2).getStack().copy();
                     this.clickTick = this.tick;
                     vesence.utils.phobia.InventoryClicks.quickMoveSlot(lootSlot2);
                     return;
                  }
               }

               this.finish(true);
            }
         }
      } else {
         if (this.tick - this.clickTick > 100L) {
            this.fail();
         }
      }
   }

   public void beginNavigation(boolean var1) {
      KeyFinderNavigator navigator2 = this.navigator;
      KeyFinderNavigationOptions var5 = new KeyFinderNavigationOptions(true, false, true, false, 0, false, false, true, var1, false);

      navigator2.begin(var5);
   }

   public void onContents(InventoryS2CPacket clientboundContainerSetContentPacket) {
      long var10003 = this.contents.sequence + 1L;

      int var5 = clientboundContainerSetContentPacket.syncId();

      KeyFinderBaritoneSearch.Contents contents3 = new KeyFinderBaritoneSearch.Contents(var10003, var5);

      this.contents = contents3;
   }

   public void stop() {
      try {
         if (this.started) {
            this.haltNavigation();
            this.navigator.end();
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            if (player != null && player.currentScreenHandler == this.ownedMenu) {
               player.closeHandledScreen();
            }
         }
      } finally {
         this.started = false;
         this.ownedMenu = null;
         this.target = null;
         ServerActionCoordinator.release(ServerActionCoordinator.KEY_FINDER, 0);
      }
   }

   public BlockPos unsafe(IPathExecutor iPathExecutor) {
      if (iPathExecutor == null) {
         return null;
      }

      BlockPos blockPos = MinecraftClient.getInstance().player.getBlockPos();
      IPath path = iPathExecutor.getPath();

      List list = path.positions();

      int position = iPathExecutor.getPosition();

      Optional optional = KeyFinderUnderground.firstUnsafe(list, position, blockPos2 -> {
         if (!this.descending) {
            if (!this.underground(blockPos2)) {
               return false;
            }
         }

         return this.route.allows(blockPos, blockPos2, this.tick);
      });
      return optional.isPresent() ? (BlockPos)optional.get() : null;
   }

   public void onBlockAction(PlayerActionC2SPacket serverboundPlayerActionPacket) {
      long lastBreakNanos2 = -8712405578044176186L;
      if (serverboundPlayerActionPacket.getAction() != Action.START_DESTROY_BLOCK) {
         lastBreakNanos2 = -8712405578044176186L;
         if (serverboundPlayerActionPacket.getAction() != Action.STOP_DESTROY_BLOCK) {
            return;
         }
      }

      BlockPos lastBreak2 = serverboundPlayerActionPacket.getPos().toImmutable();

      this.lastBreak = lastBreak2;
      lastBreakNanos2 = -8712405578044176186L;
      lastBreakNanos2 = System.nanoTime();

      this.lastBreakNanos = lastBreakNanos2;
   }

   public boolean passable(BlockPos blockPos3) {
      MinecraftClient instance2 = MinecraftClient.getInstance();
      if (blockPos3.getY() > this.ceiling) {
         return false;
      }

      if (!instance2.world.isChunkLoaded(blockPos3)) {
         return true;
      }

      if (!this.underground(blockPos3)) {
         return false;
      }

      for (int var3 = 0; var3 < 2; var3++) {
         BlockPos above = blockPos3.up(var3);
         BlockState blockState = instance2.world.getBlockState(above);
         if (blockState.isOf(Blocks.BARRIER) || blockState.isOf(Blocks.BEDROCK)
               || !blockState.getFluidState().isEmpty() || blockState.getHardness(instance2.world, above) < 0.0F) {
            return false;
         }
      }

      return true;
   }

   public void relocateAfterDenial() {
      MinecraftClient instance3 = MinecraftClient.getInstance();
      BlockPos deniedBlock2 = this.deniedBlock;
      this.deniedBlock = null;
      if (deniedBlock2 == null) {
         deniedBlock2 = instance3.crosshairTarget instanceof BlockHitResult blockHitResult ? blockHitResult.getBlockPos() : (this.goal != null ? this.goal : instance3.player.getBlockPos());
      }

      this.route.avoid(deniedBlock2, this.tick);
      this.finish(false);
      this.relocating = true;
      if (++this.failures >= 12) {
         this.stopWithMessage("Не удалось обойти защищённую область: измените начальную точку");
      } else {
         KeyFinderChat.info("KeyFinder: запрет региона — меняю направление");
      }
   }

   public void finish(boolean var1) {
      ClientPlayerEntity player2 = MinecraftClient.getInstance().player;
      if (this.target != null) {
         if (var1) {
            this.remember.accept(this.target);
         } else {
            this.skipped.put(this.target.getUuid(), this.tick + 6000L);
         }
      }

      if (player2 != null && player2.currentScreenHandler == this.ownedMenu) {
         player2.closeHandledScreen();
      }

      this.ownedMenu = null;
      this.target = null;
      this.goal = null;
      this.opening = false;
      this.lootSlot = -1;
      this.haltNavigation();
      this.cooldown = 10;
      this.progressTick = this.tick;
   }

   public void start() {
      if (!this.navigator.isAvailable()) {
         throw new IllegalStateException("Baritone недоступен");
      }

      if (!ServerActionCoordinator.tryAcquire(ServerActionCoordinator.KEY_FINDER, 5)) {
         throw new IllegalStateException("Движение или инвентарь занят другим ПВЕ-модулем");
      }

      try {
         MinecraftClient instance4 = MinecraftClient.getInstance();
         this.searchY = Math.clamp(this.height, instance4.world.getBottomY() + 8, instance4.world.getBottomY() + instance4.world.getHeight() - 8);
         this.ceiling = Math.max(instance4.player.getBlockY(), this.searchY + 4);
         this.underground = new KeyFinderUnderground(this.ceiling);
         this.lastProgress = this.legStart = instance4.player.getEntityPos();
         this.descending = (!this.underground(instance4.player.getBlockPos()));
         this.beginNavigation(!this.descending);
         this.started = true;
         if (this.descending) {
            KeyFinderChat.info("KeyFinder: спускаюсь под землю через Baritone");
         }
      } catch (RuntimeException | Error error) {
         this.navigator.end();
         this.started = false;
         ServerActionCoordinator.release(ServerActionCoordinator.KEY_FINDER, 0);
         throw error;
      }
   }

   public void path(BlockPos blockPos4) {
      this.navigator.cancel();
      BlockPos goal2 = blockPos4.toImmutable();

      this.goal = goal2;
      Vec3d lastProgress2 = this.legStart = MinecraftClient.getInstance().player.getEntityPos();

      this.lastProgress = lastProgress2;

      this.progressTick = this.tick;

      double bestGoalDistance2 = this.lastProgress.squaredDistanceTo(Vec3d.ofCenter(this.goal));

      this.bestGoalDistance = bestGoalDistance2;

      int var12 = this.target == null ? 2 : 0;

      this.navigator.pathTo(this.goal, var12);
   }

   public void tick() {
      if (this.started) {
         if (!ServerActionCoordinator.refresh(ServerActionCoordinator.KEY_FINDER, 5)
               && !ServerActionCoordinator.tryAcquire(ServerActionCoordinator.KEY_FINDER, 5)) {
            this.stopWithMessage("Движение занято другим модулем автоматизации");
            return;
         }
         MinecraftClient instance5 = MinecraftClient.getInstance();
         ClientPlayerEntity player3 = instance5.player;
         this.tick++;
         if (player3 != null && instance5.world != null && instance5.interactionManager != null && player3.isAlive()) {
            if (this.denied) {
               this.denied = false;
               if (this.tick - this.lastDenialTick >= 40L || !Objects.equals(this.lastDeniedBlock, this.deniedBlock)) {
                  this.lastDeniedBlock = this.deniedBlock;
                  this.lastDenialTick = this.tick;
                  this.relocateAfterDenial();
                  return;
               }

               this.deniedBlock = null;
            }

            if (!this.descending && !this.underground(player3.getBlockPos())) {
               this.finish(false);
               this.descending = true;
               this.beginNavigation(false);
               KeyFinderChat.info("KeyFinder: возвращаюсь под землю через Baritone");
            }

            if (!this.rejectUnsafePath()) {
               if (this.ownedMenu != null && player3.currentScreenHandler != this.ownedMenu) {
                  this.finish(false);
               } else if (instance5.currentScreen == null || this.ownedMenu != null || this.opening && player3.currentScreenHandler instanceof GenericContainerScreenHandler) {
                  if (this.paused) {
                     this.paused = false;
                     this.progressTick = this.tick;
                  }

                  if (this.cooldown > 0) {
                     this.cooldown--;
                  } else if (this.relocating) {
                     if (this.goal == null) {
                        WorldBorder worldBorder = instance5.world.getWorldBorder();
                        java.util.Optional<net.minecraft.util.math.BlockPos> element = this.route
                           .next(
                              player3.getBlockPos(),
                              player3.getBlockY(),
                              32,
                              worldBorder.getBoundWest(),
                              worldBorder.getBoundEast(),
                              worldBorder.getBoundNorth(),
                              worldBorder.getBoundSouth(),
                              this.tick,
                              this.descending ? blockPos5 -> {
                                 return true;
                              } : this::passable
                           );
                        if (element.isEmpty()) {
                           this.stopWithMessage("Нет доступного направления для обхода региона");
                           return;
                        }

                        this.path((BlockPos)element.get());
                     }

                     if (player3.getBlockPos().getSquaredDistance(this.goal) < 9.0) {
                        this.haltNavigation();
                        this.goal = null;
                        this.relocating = false;
                     } else if (player3.getEntityPos().squaredDistanceTo(this.lastProgress) > 1.0) {
                        this.lastProgress = player3.getEntityPos();
                        this.progressTick = this.tick;
                     } else if (this.tick - this.progressTick >= this.stallTicks) {
                        this.relocateAfterDenial();
                     }
                  } else if (this.descending) {
                     this.descend();
                  } else if (this.ownedMenu != null) {
                     this.loot();
                  } else if (this.target == null
                     || this.target.isAlive()
                        && instance5.world.getEntityById(this.target.getId()) == this.target
                        && instance5.world.getWorldBorder().contains(this.target.getBlockPos())
                        && this.underground(this.target.getBlockPos())) {
                     if (this.tick % 10L == 1L && this.target == null) {
                        this.scan();
                     }

                     if (this.target != null) {
                        if (this.tick - this.targetSince > 2400L) {
                           this.fail();
                           return;
                        }

                        double minimum = Math.min(3.0, player3.getEntityInteractionRange() - 0.15);
                        Vec3d center = this.target.getBoundingBox().getCenter();
                        if (player3.getEyePos().squaredDistanceTo(center) <= minimum * minimum && player3.canSee(this.target)) {
                           this.open();
                           return;
                        }

                        if (this.opening) {
                           this.opening = false;
                           this.goal = null;
                        }

                        BlockPos blockPos6 = this.target.getBlockPos();
                        if (this.goal == null || this.goal.getSquaredDistance(blockPos6) > 4.0) {
                           this.path(blockPos6);
                        }
                     } else if (this.goal == null || player3.getBlockPos().getSquaredDistance(this.goal) < 9.0) {
                        WorldBorder worldBorder2 = instance5.world.getWorldBorder();
                        java.util.Optional<net.minecraft.util.math.BlockPos> element2 = this.route
                           .next(
                              player3.getBlockPos(),
                              this.searchY,
                              this.failures > 0 ? Math.min(this.distance, 32) : this.distance,
                              worldBorder2.getBoundWest(),
                              worldBorder2.getBoundEast(),
                              worldBorder2.getBoundNorth(),
                              worldBorder2.getBoundSouth(),
                              this.tick,
                              this::passable
                           );
                        if (element2.isEmpty()) {
                           this.stopWithMessage("Нет безопасного подземного направления внутри границы мира");
                           return;
                        }

                        this.path((BlockPos)element2.get());
                     }

                     double bestGoalDistance3 = this.goal == null ? Double.MAX_VALUE : player3.getEntityPos().squaredDistanceTo(Vec3d.ofCenter(this.goal));
                     if (bestGoalDistance3 + 0.64 < this.bestGoalDistance) {
                        this.bestGoalDistance = bestGoalDistance3;
                        this.lastProgress = player3.getEntityPos();
                        this.progressTick = this.tick;
                        if (player3.getEntityPos().squaredDistanceTo(this.legStart) > 16.0) {
                           this.failures = 0;
                        }
                     }

                     if (this.tick - this.progressTick >= this.stallTicks) {
                        this.fail();
                     } else {
                        if (this.goal != null
                           && this.tick - this.progressTick >= 40L
                           && !this.navigator.isPathing()
                           && !BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().getInProgress().isPresent()) {
                           this.fail();
                        }
                     }
                  } else {
                     this.finish(false);
                  }
               } else {
                  if (!this.paused) {
                     this.navigator.cancel();
                     this.goal = null;
                     this.paused = true;
                  }

                  this.progressTick = this.tick;
               }
            }
         } else {
            this.disable.run();
         }
      }
   }

   public void open() {
      MinecraftClient instance6 = MinecraftClient.getInstance();
      ClientPlayerEntity player4 = instance6.player;
      if (!this.opening) {
         this.navigator.cancel();
         this.opening = true;
         this.openingSince = this.tick;
         this.attempts = 0;
         this.openEpoch = this.contents.sequence;
         this.clickTick = -20L;
      }

      if (this.tick - this.openingSince > 160L) {
         this.fail();
      } else if (player4.currentScreenHandler instanceof GenericContainerScreenHandler ownedMenu2 && this.attempts > 0) {
         this.ownedMenu = ownedMenu2;
         this.clickTick = this.tick;
         this.lootSlot = -1;
      } else {
         Vec3d vector = this.target.getBoundingBox().getCenter().subtract(player4.getEyePos());
         float var13 = (float)Math.toDegrees(Math.atan2(-vector.x, vector.z));
         float var5 = (float)(-Math.toDegrees(Math.atan2(vector.y, Math.hypot(vector.x, vector.z))));
         BaritoneAPI.getProvider().getPrimaryBaritone().getLookBehavior().updateTarget(new Rotation(var13, var5), true);
         this.progressTick = this.tick;
         if (this.tick - this.clickTick >= 20L) {
            if (this.attempts >= 3) {
               this.fail();
            } else {
               Vec3d eyePosition = player4.getEyePos();
               RotationAngle serverRotation = ZRotation.lastServer();
               Vec3d vector2 = eyePosition.add(
                  Vec3d.fromPolar(serverRotation.getPitch(), serverRotation.getYaw())
                     .multiply(Math.min(3.0, player4.getEntityInteractionRange() - 0.1))
               );
               java.util.Optional<Vec3d> optional2 = this.target.getBoundingBox().raycast(eyePosition, vector2);
               if (!optional2.isEmpty()) {
                  BlockHitResult blockHitResult2 = instance6.world.raycast(new RaycastContext(eyePosition, optional2.get(), ShapeType.OUTLINE, FluidHandling.NONE, player4));
                  if (blockHitResult2.getType() == net.minecraft.util.hit.HitResult.Type.MISS) {
                     this.attempts++;
                     this.clickTick = this.tick;
                     ActionResult interactionResult = instance6.interactionManager
                        .interactEntityAtLocation(player4, this.target, new EntityHitResult(this.target, optional2.get()), Hand.MAIN_HAND);
                     if (interactionResult.isAccepted()) {
                        player4.swingHand(Hand.MAIN_HAND);
                     }
                  }
               }
            }
         }
      }
   }

   public void haltNavigation() {
      this.navigator.cancel();
      IBaritoneProvider provider = BaritoneAPI.getProvider();

      IBaritone primaryBaritone = provider.getPrimaryBaritone();
      IPathingBehavior pathingBehavior = primaryBaritone.getPathingBehavior();

      pathingBehavior.forceCancel();

      IInputOverrideHandler inputOverrideHandler = primaryBaritone.getInputOverrideHandler();

      inputOverrideHandler.clearAllKeys();
      ClientPlayerEntity player5 = MinecraftClient.getInstance().player;
      if (player5 != null) {
         player5.input.playerInput = PlayerInput.DEFAULT;
      }
   }

   public boolean underground(BlockPos blockPos7) {
      MinecraftClient instance7 = MinecraftClient.getInstance();

      ClientWorld level = instance7.world;
      if (level.isChunkLoaded(blockPos7)) {
         KeyFinderUnderground underground2 = this.underground;
         int y = blockPos7.getY();
         Heightmap.Type types = Heightmap.Type.MOTION_BLOCKING_NO_LEAVES;

         int x = blockPos7.getX();

         int z = blockPos7.getZ();

         if (underground2.allows(y, level.getTopY(types, x, z))) {
            return true;
         }
      }

      return false;
   }

   public KeyFinderBaritoneSearch(
      KeyFinderNavigator navigator3,
      int height2,
      int distance2,
      int stallTicks2,
      boolean smartHeight2,
      Predicate<ChestMinecartEntity> handled2,
      Consumer<ChestMinecartEntity> remember2,
      Predicate<ItemStack> wanted2,
      Runnable disable2
   ) {
      this.skipped = new HashMap<>();
      this.lootSlot = -1;
      this.lastLoot = ItemStack.EMPTY;
      this.lastDenialTick = -40L;
      this.contents = new KeyFinderBaritoneSearch.Contents(0L, -1);
      this.navigator = navigator3;
      this.height = height2;
      this.distance = distance2;
      this.stallTicks = stallTicks2;
      this.smartHeight = smartHeight2;
      this.handled = handled2;
      this.remember = remember2;
      this.wanted = wanted2;
      this.disable = disable2;
   }

   public void descend() {
      MinecraftClient instance8 = MinecraftClient.getInstance();
      ClientPlayerEntity player6 = instance8.player;
      if (this.underground(player6.getBlockPos())) {
         this.haltNavigation();
         this.goal = null;
         this.descending = false;
         this.beginNavigation(true);
         this.failures = 0;
         this.progressTick = this.tick;
         KeyFinderChat.info("KeyFinder: спуск завершён, начинаю подземный поиск");
      } else {
         if (this.goal == null) {
            int height3 = instance8.world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, player6.getBlockX(), player6.getBlockZ());
            int var4 = this.underground.descentY(this.searchY, height3, instance8.world.getBottomY() + 8);
            if (!this.underground.allows(var4, height3)) {
               this.stopWithMessage("Недостаточно глубины для подземного поиска в этом месте");
               return;
            }

            this.path(new BlockPos(player6.getBlockX(), var4, player6.getBlockZ()));
         }

         double bestGoalDistance4 = player6.getEntityPos().squaredDistanceTo(Vec3d.ofCenter(this.goal));
         if (bestGoalDistance4 + 0.64 < this.bestGoalDistance) {
            this.bestGoalDistance = bestGoalDistance4;
            this.progressTick = this.tick;
         }

         if (this.tick - this.progressTick >= this.stallTicks) {
            this.stopWithMessage("Не удалось спуститься: путь недоступен или блоки нельзя сломать. Смените начальную точку");
         }
      }
   }

   public boolean rejectUnsafePath() {
      IBaritone primaryBaritone2 = BaritoneAPI.getProvider().getPrimaryBaritone();
      IPathingBehavior pathingBehavior2 = primaryBaritone2.getPathingBehavior();
      BlockPos blockPos8 = this.unsafe(pathingBehavior2.getCurrent());
      if (blockPos8 == null) {
         blockPos8 = this.unsafe(pathingBehavior2.getNext());
      }

      if (blockPos8 == null) {
         return false;
      }

      this.route.avoid(blockPos8, this.tick);
      if (this.goal != null) {
         this.route.avoid(this.goal, this.tick);
      }

      this.finish(false);
      if (++this.failures >= 12) {
         this.stopWithMessage("Не найден доступный маршрут в обход ограничений: измените начальную точку");
      }

      return true;
   }

   public void fail() {
      MinecraftClient instance9 = MinecraftClient.getInstance();

      BlockPos blockPos9;
      if (instance9.crosshairTarget instanceof BlockHitResult blockHitResult3) {
         blockPos9 = blockHitResult3.getBlockPos();
      } else {
         BlockPos blockPos10 = instance9.player.getBlockPos();
         Vec3d lookAngle = instance9.player.getRotationVec(1.0F);

         double var12 = lookAngle.x * 8.0;

         int var13 = (int)Math.round(var12);

         blockPos9 = blockPos10.add(var13, 0, (int)Math.round(instance9.player.getRotationVec(1.0F).z * 8.0));
      }

      BlockPos blockPos11 = blockPos9;

      this.route.avoid(blockPos11, this.tick);

      if (this.goal != null) {
         this.route.avoid(this.goal, this.tick);
      }

      this.finish(false);

      int failures2 = this.failures + 1;

      this.failures = failures2;
      if (failures2 >= 12) {
         this.stopWithMessage("Не удалось выйти из недоступной области: измените начальную точку");
      }
   }

   public void scan() {
      MinecraftClient instance10 = MinecraftClient.getInstance();
      this.skipped.entrySet().removeIf(entry -> {
         Long value = entry.getValue();

         long var5x = value;

         return var5x <= this.tick;
      });
      ChestMinecartEntity target2 = null;
      double var3 = Double.MAX_VALUE;
      HashMap<Integer, Integer> hashMap = new HashMap<>();

      for (ChestMinecartEntity minecartChest : instance10.world.getEntitiesByClass(ChestMinecartEntity.class, instance10.player.getBoundingBox().expand(192.0), Entity::isAlive)) {
         if (minecartChest.isAlive()
            && !this.handled.test(minecartChest)
            && !this.skipped.containsKey(minecartChest.getUuid())
            && instance10.world.getWorldBorder().contains(minecartChest.getBlockPos())
            && this.underground(minecartChest.getBlockPos())) {
            double var9 = instance10.player.squaredDistanceTo(minecartChest);
            if (!(var9 > 36864.0)) {
               hashMap.merge(Math.floorDiv(minecartChest.getBlockY(), 8) * 8 + 4, 1, Integer::sum);
               if (var9 < var3) {
                  target2 = minecartChest;
                  var3 = var9;
               }
            }
         }
      }

      if (this.smartHeight && !hashMap.isEmpty()) {
         this.searchY = (Integer)hashMap.entrySet().stream().max(Comparator.<Entry<Integer, Integer>>comparingInt(Entry::getValue).thenComparingInt(entry2 -> {
            Integer value2 = (Integer)entry2.getKey();

            int var5x = value2 - this.height;

            return -Math.abs(var5x);
         })).orElseThrow().getKey();
      }

      this.searchY = Math.clamp(this.searchY, instance10.world.getBottomY() + 8, Math.min(this.ceiling, instance10.world.getBottomY() + instance10.world.getHeight() - 8));
      if (target2 != null) {
         this.target = target2;
         this.targetSince = this.tick;
         this.opening = false;
         this.attempts = 0;
         this.path(this.target.getBlockPos());
      }
   }

   public void stopWithMessage(String text3) {
      String text4 = "KeyFinder: " + text3;

      KeyFinderChat.error(text4);

      this.disable.run();
   }

   public void deny() {
      long var10001 = -8712405578044176186L;
      var10001 = System.nanoTime();

      BlockPos deniedBlock3;
      if (var10001 - this.lastBreakNanos < 3000000000L) {
         deniedBlock3 = this.lastBreak;
      } else {
         deniedBlock3 = null;
      }

      this.deniedBlock = deniedBlock3;

      this.denied = true;
   }

   public record Contents(long sequence, int id) {
      public long sequence() {
         return this.sequence;
      }

      public int id() {
         return this.id;
      }
   }
}

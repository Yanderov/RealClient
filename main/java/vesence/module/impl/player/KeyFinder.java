package vesence.module.impl.player;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Map.Entry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.network.packet.c2s.play.*;
import net.minecraft.network.packet.s2c.play.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.DisplayEntity.TextDisplayEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.block.*;
import net.minecraft.block.entity.*;
import net.minecraft.block.enums.ChestType;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.Hand;
import net.minecraft.text.Text;
import vesence.event.EventInit;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.utils.phobia.setting.BooleanSetting;
import vesence.utils.phobia.setting.ModeSetting;
import vesence.utils.phobia.setting.MultiSelectSetting;
import vesence.utils.phobia.setting.NumberSetting;
import vesence.module.impl.player.keyfinder.KeyFinderBaritoneSearch;
import vesence.module.impl.player.keyfinder.KeyFinderBaritoneNavigator;
import vesence.module.impl.player.keyfinder.KeyFinderChat;
import vesence.module.impl.player.keyfinder.KeyFinderWorldRules;
import vesence.utils.phobia.InventoryClicks;
import vesence.utils.network.NetworkUtils;

@IModule(name = "KeyFinder", description = "Ищет вагонетки с сундуками через Baritone или Teleport", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class KeyFinder extends Module {
   public int stopCooldown;
   public int legProgress;
   public BlockPos targetBlockPos;
   public int lootingWaitTicks;
   public Vec3d exploreDestination;
   public boolean aimArmed;
   public int interactCooldown;
   public final MultiSelectSetting targetTypes;
   public final Set<String> unsafeTargets;
   public double driftAccumX;
   public final NumberSetting routeDistance;
   public final BooleanSetting returnOnDisable;
   public static final double SMART_DRIFT_CHUNKS = 4.0;
   public int postTargetRestTicks;
   public int rollbackPauseTicks;
   public static final Path LOOTED_FILE = Path.of("Phobia", "temp", "tpkeyfinder.file");
   public ChestMinecartEntity targetMinecart;
   public int chargeTicks;
   public long openAttemptTime;
   public int interactAttempts;
   public int unloadedChunkWaitTicks;
   public int wantedBeforeLoot;
   public static final int SMART_STRIDE_CHUNKS = 6;
   public int spiralX;
   public final BooleanSetting smartHeight;
   public int completedLegs;
   public int enderMenuContainerId;
   public final ModeSetting mode = this.register(new ModeSetting("Режим", "Teleport", "Baritone", "Teleport"));
   public Vec3d targetPosition;
   public volatile KeyFinderBaritoneSearch baritoneSearch;
   public final BooleanSetting notifyChat;
   public Vec3d startPos;
   public final Set<Long> visitedChunks;
   public float aimYaw;
   public double driftAccumZ;
   public int directionZ;
   public float aimPitch;
   public double driftDirX;
   public final MultiSelectSetting whatToLoot;
   public static final double STEP = 9.5;
   public int settleTicks;
   public KeyFinder.TargetType targetType;
   public int originChunkX;
   public int directionX;
   public int legLength;
   public final Set<String> handledTargets;
   public long ecActionTime;
   public final NumberSetting maxChestY;
   public int spiralZ;
   public KeyFinder.State state;
   public final NumberSetting pauseOnRollback;
   public final NumberSetting searchHeight = this.register(new NumberSetting("Высота поиска", 32.0, -48.0, 56.0, 1.0, ""));
   public Vec3d targetStandPosition;
   public Vec3d position;
   public double voidY;
   public final BooleanSetting autoDepositEc;
   public static final Path ALT_LOOTED_FILE = Path.of("Phobia", "temp", "teleportkeycard.txt");
   public final NumberSetting ticks;
   public String runningMode;
   public int originChunkZ;
   public int ecSlotWaitTicks;
   public final NumberSetting stuckTimeout;
   public double driftDirZ;

   public void skipUnsafeTarget(ClientPlayerEntity player) {
      if (this.targetBlockPos != null) {
         this.unsafeTargets.add(this.targetType == KeyFinder.TargetType.CHEST ? this.chestKey(this.targetBlockPos) : this.minecartKey(this.targetBlockPos));
      }

      if (player != null && player.currentScreenHandler != player.playerScreenHandler) {
         player.closeHandledScreen();
      }

      this.clearTarget();
      this.postTargetRestTicks = 0;
      this.rollbackPauseTicks = 0;
      this.chargeTicks = 0;
      this.state = this.position != null && this.position.y > this.voidY ? KeyFinder.State.DESCENDING_TO_VOID : KeyFinder.State.EXPLORING;
      if (this.notifyChat.get()) {
         vesence.utils.phobia.ChatMessages.info(this.isRu() ? "Цель пропущена: нет безопасной точки без лавы." : "Target skipped: no safe landing away from lava.");
      }
   }

   public Vec3d calculateChestStandPosition(ClientPlayerEntity player2, ClientWorld clientLevel, BlockPos blockPos) {
      Vec3d vector = Vec3d.ofCenter(blockPos);
      Vec3d vector2 = new Vec3d(vector.x, blockPos.getY() + 1.0, vector.z);
      if (this.isSafeStandPosition(player2, clientLevel, vector2)) {
         return vector2;
      }

      for (Direction direction : Direction.Type.HORIZONTAL) {
         double var8 = vector.x + direction.getOffsetX() * 1.25;
         double var10 = vector.z + direction.getOffsetZ() * 1.25;

         for (double var15 : new double[]{0.0, 0.4, 0.8, -0.4}) {
            Vec3d vector3 = new Vec3d(var8, blockPos.getY() + var15, var10);
            if (this.isSafeStandPosition(player2, clientLevel, vector3)) {
               return vector3;
            }
         }
      }

      for (int var9 : new int[]{-1, 1}) {
         for (int var29 : new int[]{-1, 1}) {
            double var30 = vector.x + var9 * 1.15;
            double var16 = vector.z + var29 * 1.15;

            for (double var21 : new double[]{0.0, 0.4, 0.8}) {
               Vec3d vector4 = new Vec3d(var30, blockPos.getY() + var21, var16);
               if (this.isSafeStandPosition(player2, clientLevel, vector4)) {
                  return vector4;
               }
            }
         }
      }

      return null;
   }

   @EventInit
   public void onPlayerTick(vesence.event.impl.EventUpdate playerTickEvent) {
      if (this.enable) {
         if (this.runningMode != null && !this.runningMode.equals(this.mode.get())) {
            this.toggle();
            vesence.utils.phobia.ChatMessages.info("KeyFinder: режим изменён, включите модуль для запуска выбранного режима");
         } else if (this.baritoneSearch != null) {
            this.baritoneSearch.tick();
         } else if (this.state != KeyFinder.State.IDLE) {
            MinecraftClient instance = MinecraftClient.getInstance();
            ClientPlayerEntity player3 = instance.player;
            ClientWorld level = instance.world;
            if (player3 != null && level != null && !player3.isAlive()) {
               if (this.targetStandPosition != null
                  && this.position != null
                  && this.position.y >= level.getBottomY()
                  && this.state != KeyFinder.State.TRAVELING_TO_TARGET
                  && this.state != KeyFinder.State.ASCENDING_TO_TARGET
                  && !KeyFinderWorldRules.isLavaSafe(player3.getDimensions(EntityPose.STANDING).getBoxAt(this.position), level::getBlockState, level::isChunkLoaded)) {
                  this.skipUnsafeTarget(player3);
               }

               if (this.rollbackPauseTicks > 0) {
                  this.rollbackPauseTicks--;
                  this.position = player3.getEntityPos();
                  player3.setVelocity(Vec3d.ZERO);
                  player3.fallDistance = 0.0;
                  if (this.rollbackPauseTicks == 0 && this.notifyChat.get()) {
                     vesence.utils.phobia.ChatMessages.info(this.isRu() ? "Пауза отката завершена. Продолжаем полет." : "Rollback pause ended. Resuming flight.");
                  }
               } else {
                  switch (this.state) {
                     case STARTING_CLIP:
                        this.clip(new Vec3d(this.position.x, this.voidY, this.position.z), KeyFinder.State.EXPLORING);
                        if (this.state == KeyFinder.State.EXPLORING && this.notifyChat.get()) {
                           vesence.utils.phobia.ChatMessages.info(
                              this.isRu()
                                 ? "Спуск завершен. Поиск целей под картой на " + this.ticks.get().intValue() + " тике..."
                                 : "Descent finished. Searching for targets under bedrock on " + this.ticks.get().intValue() + " tick..."
                           );
                        }
                        break;
                     case EXPLORING:
                        this.updateExploring(level);
                        break;
                     case TRAVELING_TO_TARGET:
                        this.updateTravelingToTarget(level);
                        break;
                     case ASCENDING_TO_TARGET:
                        this.updateAscendingToTarget(player3);
                        break;
                     case OPENING_TARGET:
                        this.updateOpeningTarget(player3);
                        break;
                     case LOOTING_TARGET:
                        this.updateLootingTarget(player3);
                        break;
                     case REQUESTING_ENDER_CHEST:
                        this.updateRequestingEnderChest(player3);
                        break;
                     case OPENING_ENDER_MENU:
                        this.updateOpeningEnderMenu(player3);
                        break;
                     case WAITING_ENDER_CHEST:
                        this.updateWaitingEnderChest(player3);
                        break;
                     case DEPOSITING_TO_EC:
                        this.updateDepositingToEc(player3);
                        break;
                     case DESCENDING_TO_VOID:
                        if (this.postTargetRestTicks > 0) {
                           this.postTargetRestTicks--;
                           return;
                        }

                        this.clip(new Vec3d(this.position.x, this.voidY, this.position.z), KeyFinder.State.EXPLORING);
                        if (this.state == KeyFinder.State.EXPLORING) {
                           this.clearTarget();
                        }
                  }

                  if (this.position != null) {
                     player3.setPosition(this.position);
                     player3.setVelocity(Vec3d.ZERO);
                     player3.fallDistance = 0.0;
                  }
               }
            } else {
               this.toggle();
            }
         }
      }
   }

   public void markCurrentTargetHandled() {
      if (this.targetBlockPos != null) {
         String text;
         if (this.targetType == KeyFinder.TargetType.CHEST) {
            text = this.chestKey(this.targetBlockPos);
         } else {
            text = this.minecartKey(this.targetBlockPos);
         }

         String text2 = text;
         if (this.handledTargets.add(text2)) {
            MinecraftClient instance2 = MinecraftClient.getInstance();
            if (this.targetType == KeyFinder.TargetType.CHEST) {
               if (instance2.world != null) {
                  this.markOtherDoubleChestHalf(instance2.world, this.targetBlockPos);
               }
            }

            this.saveHandledTargets();
         }
      }
   }

   public boolean isPrivatText(String text3) {
      if (text3 != null && !text3.isBlank()) {
         String text4 = text3.toLowerCase(Locale.ROOT);
         return text4.contains("приват")
            || text4.contains("запривач")
            || text4.contains("private")
            || text4.contains("замок")
            || text4.contains("lock")
            || text4.contains("регион")
            || text4.contains("rg")
            || text4.contains("владелец")
            || text4.contains("участник")
            || text4.contains("holyworld")
            || text4.contains("reallyworld")
            || text4.contains("до конца")
            || text4.contains("сетка");
      } else {
         return false;
      }
   }

   public int countWantedItemsInInventory() {
      MinecraftClient instance3 = MinecraftClient.getInstance();
      if (instance3.player == null) {
         return 0;
      }

      int var2 = 0;
      int var3 = 0;

      while (true) {
         PlayerInventory inventory = instance3.player.getInventory();

         if (var3 >= inventory.size()) {
            return var2;
         }

         PlayerInventory inventory2 = instance3.player.getInventory();

         ItemStack item = inventory2.getStack(var3);

         if (this.isWantedItem(item)) {
            var2 += item.getCount();
         }

         var3++;
      }
   }

   public boolean hasBaseBlocksNear(ClientWorld clientLevel2, BlockPos blockPos2, int var3) {
      for (int var4 = -var3; var4 <= var3; var4++) {
         for (int var5 = -var3; var5 <= var3; var5++) {
            for (int var6 = -var3; var6 <= var3; var6++) {
               BlockState blockState = clientLevel2.getBlockState(blockPos2.add(var4, var5, var6));
               if (blockState.isOf(Blocks.CRAFTING_TABLE)
                  || blockState.isOf(Blocks.FURNACE)
                  || blockState.isOf(Blocks.BLAST_FURNACE)
                  || blockState.isOf(Blocks.SMOKER)
                  || blockState.isOf(Blocks.BARREL)
                  || blockState.isOf(Blocks.HOPPER)
                  || blockState.isOf(Blocks.ANVIL)
                  || blockState.isOf(Blocks.CHIPPED_ANVIL)
                  || blockState.isOf(Blocks.DAMAGED_ANVIL)
                  || blockState.isOf(Blocks.BREWING_STAND)
                  || blockState.isOf(Blocks.ENCHANTING_TABLE)
                  || blockState.getBlock() instanceof DoorBlock
                  || blockState.getBlock() instanceof BedBlock) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   public ChestMinecartEntity getValidTargetMinecart() {
      if (this.targetMinecart != null && this.targetMinecart.isAlive()) {
         return this.targetMinecart;
      }

      MinecraftClient instance4 = MinecraftClient.getInstance();
      if (instance4.world != null && this.targetBlockPos != null) {
         for (Entity entity : instance4.world.getEntities()) {
            if (entity instanceof ChestMinecartEntity targetMinecart2 && targetMinecart2.isAlive() && targetMinecart2.getBlockPos().getSquaredDistance(this.targetBlockPos) <= 9.0) {
               this.targetMinecart = targetMinecart2;
               return targetMinecart2;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public void updateDepositingToEc(ClientPlayerEntity player4) {
      if (!(player4.currentScreenHandler instanceof GenericContainerScreenHandler chestMenu)) {
         this.state = KeyFinder.State.DESCENDING_TO_VOID;
         this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
      } else if (this.ecSlotWaitTicks > 0) {
         this.ecSlotWaitTicks--;
      } else {
         int var7 = chestMenu.getRows() * 9;
         int var4 = -1;

         for (int var5 = var7; var5 < chestMenu.slots.size(); var5++) {
            ItemStack item2 = chestMenu.getSlot(var5).getStack();
            if (this.isWantedItem(item2)) {
               var4 = var5;
               break;
            }
         }

         if (var4 != -1) {
            vesence.utils.phobia.InventoryClicks.quickMoveSlot(var4);
            this.ecSlotWaitTicks = 3;
         } else {
            player4.closeHandledScreen();
            if (this.notifyChat.get()) {
               KeyFinderChat.success(this.isRu() ? "Все найденные предметы сложены в Эндер-сундук!" : "All found items deposited into ender chest!");
            }

            this.state = KeyFinder.State.DESCENDING_TO_VOID;
            this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
         }
      }
   }

   public void updateRequestingEnderChest(ClientPlayerEntity player5) {
      if (System.currentTimeMillis() - this.ecActionTime >= 300L) {
         long ecActionTime2 = 6427300415402423806L;
         if (player5.networkHandler != null) {
            player5.networkHandler.sendChatCommand("ec");
         }

         this.state = KeyFinder.State.OPENING_ENDER_MENU;
         ecActionTime2 = 6427300415402423806L;
         ecActionTime2 = System.currentTimeMillis();

         this.ecActionTime = ecActionTime2;

         this.enderMenuContainerId = -1;
      }
   }

   public boolean isWantedItem(ItemStack itemStack) {
      if (itemStack == null || itemStack.isEmpty()) {
         return false;
      }

      if (this.whatToLoot.isSelected("Зачарованное золотое яблоко") && itemStack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) {
         return true;
      }

      if (this.whatToLoot.isSelected("Золотое яблоко") && itemStack.isOf(Items.GOLDEN_APPLE)) {
         return true;
      }

      if (this.whatToLoot.isSelected("Ключ карты")) {
         String text5 = itemStack.getName().getString().toLowerCase(Locale.ROOT);
         if ((itemStack.isOf(Items.NAME_TAG) || itemStack.isOf(Items.TRIPWIRE_HOOK) || itemStack.isOf(Items.PAPER))
            && (text5.contains("ключ") || text5.contains("key") || text5.contains("карта"))) {
            return true;
         }
      }

      return false;
   }

   public void loadHandledTargets() {
      this.handledTargets.clear();
      this.loadTargetsFromFile(LOOTED_FILE);

      this.loadTargetsFromFile(ALT_LOOTED_FILE);
   }

   public KeyFinder() {
      super();
      this.smartHeight = this.register(new BooleanSetting("Умная высота", true));
      this.routeDistance = this.register(new NumberSetting("Длина маршрута", 96.0, 32.0, 256.0, 16.0, ""));
      this.stuckTimeout = this.register(new NumberSetting("Смена направления", 8.0, 4.0, 30.0, 1.0, "s"));
      this.ticks = this.register(new NumberSetting("Тики", 1.0, 1.0, 2.0, 1.0, ""));
      this.pauseOnRollback = this.register(new NumberSetting("Rollback Pause", 1.5, 0.5, 4.0, 0.1, "s"));
      this.maxChestY = this.register(new NumberSetting("Макс. Y данжей", 35.0, -40.0, 64.0, 1.0, ""));
      this.targetTypes = this.register(new MultiSelectSetting("Цели", List.of("Вагонетки", "Данжи"), "Вагонетки", "Данжи"));
      this.whatToLoot = this.register(
         new MultiSelectSetting(
            "Что лутать", List.of("Зачарованное золотое яблоко", "Золотое яблоко", "Ключ карты"), "Зачарованное золотое яблоко", "Золотое яблоко", "Ключ карты"
         )
      );
      this.autoDepositEc = this.register(new BooleanSetting("Deposit To /ec", true));
      this.returnOnDisable = this.register(new BooleanSetting("Return On Disable", true));
      this.notifyChat = this.register(new BooleanSetting("Chat Notify", true));
      this.handledTargets = new HashSet<>();
      this.unsafeTargets = new HashSet<>();
      this.visitedChunks = new HashSet<>();
      this.state = KeyFinder.State.IDLE;
      this.driftDirX = 1.0;
      this.driftDirZ = 1.0;
      this.directionX = 1;
      this.directionZ = 0;
      this.legLength = 1;
      this.legProgress = 0;
      this.completedLegs = 0;
      this.unloadedChunkWaitTicks = 0;
      this.enderMenuContainerId = -1;

      for (Setting setting : List.of(this.ticks, this.pauseOnRollback, this.maxChestY, this.targetTypes, this.autoDepositEc, this.returnOnDisable)) {
         setting.hidden = () -> !this.mode.is("Teleport");
      }

      for (Setting setting2 : List.of(this.searchHeight, this.smartHeight, this.routeDistance, this.stuckTimeout)) {
         setting2.hidden = () -> !this.mode.is("Baritone");
      }
   }

   public void clip(Vec3d position2, KeyFinder.State state2) {
      int chargeTicks2 = this.chargeTicks;
      int chargeTicks3 = this.chargeTicks - 1;

      this.chargeTicks = chargeTicks3;
      if (chargeTicks2 <= 0) {
         send(position2);
         this.position = position2;

         this.state = state2;
      }
   }

   public void updateWaitingEnderChest(ClientPlayerEntity player6) {
      if (player6.currentScreenHandler instanceof GenericContainerScreenHandler chestMenu2 && chestMenu2.syncId != this.enderMenuContainerId) {
         this.state = KeyFinder.State.DEPOSITING_TO_EC;
         this.ecActionTime = System.currentTimeMillis();
         this.ecSlotWaitTicks = 2;
      } else {
         if (System.currentTimeMillis() - this.ecActionTime > 4000L) {
            if (player6.currentScreenHandler != player6.playerScreenHandler) {
               player6.closeHandledScreen();
            }

            this.state = KeyFinder.State.DESCENDING_TO_VOID;
            this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
         }
      }
   }

   public Vec3d calculateMinecartStandPosition(ClientPlayerEntity player7, ClientWorld clientLevel3, ChestMinecartEntity minecartChest) {
      if (player7 == null) {
         return null;
      }

      Vec3d vector5 = minecartChest.getEntityPos();

      for (Direction direction2 : Direction.Type.HORIZONTAL) {
         double var7 = vector5.x + direction2.getOffsetX() * 1.25;
         double var9 = vector5.z + direction2.getOffsetZ() * 1.25;
         Vec3d vector6 = new Vec3d(var7, vector5.y, var9);
         if (this.isSafeStandPosition(player7, clientLevel3, vector6)) {
            return vector6;
         }
      }

      return null;
   }

   public void updateOpeningTarget(ClientPlayerEntity player8) {
      if (player8.currentScreenHandler instanceof GenericContainerScreenHandler) {
         this.state = KeyFinder.State.LOOTING_TARGET;
         this.lootingWaitTicks = 2;
      } else {
         long var2 = System.currentTimeMillis() - this.openAttemptTime;
         if (var2 > 2800L) {
            this.markCurrentTargetHandled();
            this.restAfterTarget();
            if (this.notifyChat.get()) {
               vesence.utils.phobia.ChatMessages.error(this.isRu() ? "Не удалось открыть цель (таймаут / запривачено). Пропускаем." : "Failed to open target (timeout / claimed). Skipping.");
            }

            this.state = KeyFinder.State.DESCENDING_TO_VOID;
            this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
         } else if (this.settleTicks > 0) {
            this.settleTicks--;
         } else if (this.interactCooldown > 0) {
            this.interactCooldown--;
         } else {
            MinecraftClient instance5 = MinecraftClient.getInstance();
            if (this.targetType == KeyFinder.TargetType.MINECART) {
               ChestMinecartEntity validTargetMinecart = this.getValidTargetMinecart();
               if (validTargetMinecart == null) {
                  this.markCurrentTargetHandled();
                  this.restAfterTarget();
                  this.state = KeyFinder.State.DESCENDING_TO_VOID;
                  this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
                  return;
               }

               if (this.isClaimedOrProtected((ClientWorld)player8.getEntityWorld(), validTargetMinecart.getBlockPos())) {
                  this.markCurrentTargetHandled();
                  this.restAfterTarget();
                  if (this.notifyChat.get()) {
                     vesence.utils.phobia.ChatMessages.error(this.isRu() ? "Вагонетка находится в чужом привате! Пропускаем." : "Minecart is in private region! Skipping.");
                  }

                  this.state = KeyFinder.State.DESCENDING_TO_VOID;
                  this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
                  return;
               }

               Vec3d center = validTargetMinecart.getBoundingBox().getCenter();
               this.silentSnapAndExecute(player8, center, () -> {
                  byte var5x = 0;

                  if (instance5.interactionManager != null) {
                     ClientPlayerInteractionManager gameMode = instance5.interactionManager;

                     EntityHitResult entityHitResult = new EntityHitResult(validTargetMinecart, center);

                     gameMode.interactEntityAtLocation(player8, validTargetMinecart, entityHitResult, Hand.MAIN_HAND);
                     player8.swingHand(Hand.MAIN_HAND);
                  }
               });
               this.interactAttempts++;
               this.interactCooldown = 8;
            } else if (this.targetType == KeyFinder.TargetType.CHEST) {
               if (this.targetBlockPos == null || instance5.world == null) {
                  this.markCurrentTargetHandled();
                  this.state = KeyFinder.State.DESCENDING_TO_VOID;
                  this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
                  return;
               }

               if (this.isClaimedOrProtected((ClientWorld)player8.getEntityWorld(), this.targetBlockPos)) {
                  this.markCurrentTargetHandled();
                  this.restAfterTarget();
                  if (this.notifyChat.get()) {
                     vesence.utils.phobia.ChatMessages.error(this.isRu() ? "Сундук находится в чужом привате! Пропускаем." : "Chest is in private region! Skipping.");
                  }

                  this.state = KeyFinder.State.DESCENDING_TO_VOID;
                  this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
                  return;
               }

               if (this.interactAttempts >= 2) {
                  this.markCurrentTargetHandled();
                  this.restAfterTarget();
                  this.state = KeyFinder.State.DESCENDING_TO_VOID;
                  this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
                  return;
               }

               Vec3d vector7 = new Vec3d(this.targetBlockPos.getX() + 0.5, this.targetBlockPos.getY() + 0.875, this.targetBlockPos.getZ() + 0.5);
               Direction direction3 = Direction.UP;
               double var7 = player8.getY() - (this.targetBlockPos.getY() + 0.5);
               if (var7 < -0.1) {
                  double var9 = player8.getX() - (this.targetBlockPos.getX() + 0.5);
                  double var11 = player8.getZ() - (this.targetBlockPos.getZ() + 0.5);
                  direction3 = Math.abs(var9) > Math.abs(var11) ? (var9 > 0.0 ? Direction.EAST : Direction.WEST) : (var11 > 0.0 ? Direction.SOUTH : Direction.NORTH);
                  vector7 = Vec3d.ofCenter(this.targetBlockPos).add(direction3.getOffsetX() * 0.5, direction3.getOffsetY() * 0.5, direction3.getOffsetZ() * 0.5);
               }

               Direction direction4 = direction3;
               Vec3d vector8 = vector7;
               this.silentSnapAndExecute(player8, vector8, () -> {
                  if (instance5.interactionManager != null) {
                     player8.setSneaking(false);
                     BlockHitResult blockHitResult = new BlockHitResult(vector8, direction4, this.targetBlockPos, false);

                     instance5.interactionManager.interactBlock(player8, Hand.MAIN_HAND, blockHitResult);

                     player8.swingHand(Hand.MAIN_HAND);
                  }
               });
               this.interactAttempts++;
               this.interactCooldown = 10;
            }
         }
      }
   }

   public void markOtherDoubleChestHalf(ClientWorld clientLevel4, BlockPos blockPos3) {
      try {
         BlockState blockState2 = clientLevel4.getBlockState(blockPos3);
         if (blockState2.contains(ChestBlock.CHEST_TYPE)) {
            ChestType chestType = (ChestType)blockState2.get(ChestBlock.CHEST_TYPE);

            if (chestType != ChestType.SINGLE && blockState2.contains(ChestBlock.FACING)) {
               Direction direction5 = (Direction)blockState2.get(ChestBlock.FACING);
               Direction direction6 = chestType == ChestType.LEFT ? direction5.rotateYClockwise() : direction5.rotateYCounterclockwise();
               BlockPos blockPos4 = blockPos3.offset(direction6);
               java.util.Set<java.lang.String> handledTargets2 = this.handledTargets;
               String text6 = this.chestKey(blockPos4);

               handledTargets2.add(text6);
            }
         }
      } catch (Exception error) {
      }
   }

   public void saveHandledTargets() {
      try {
         Files.createDirectories(ALT_LOOTED_FILE.getParent());
         Path path = ALT_LOOTED_FILE;

         java.util.stream.Stream<java.lang.String> stream = this.handledTargets.stream();

         Files.write(path, stream.sorted().toList(), StandardCharsets.UTF_8);
      } catch (Exception error2) {
      }
   }

   public RuntimeException rejectBaritoneStart(String text7) {
      vesence.utils.phobia.ChatMessages.error(text7);

      if (this.enable) this.toggle();
      return new RuntimeException(text7);
   }

   public boolean isRu() {
      return !vesence.utils.lang.Lang.isEnglish();
   }

   public boolean isDungeonChest(ClientWorld clientLevel5, BlockPos blockPos5) {
      int var10000 = 0;
      var10000 = (byte)0;

      BlockState blockState3 = clientLevel5.getBlockState(blockPos5);

      if (!blockState3.isOf(Blocks.CHEST)) {
         if (!blockState3.isOf(Blocks.TRAPPED_CHEST)) {
            return false;
         }
      }

      var10000 = blockPos5.getY();
      Double value = this.maxChestY.get();

      if (var10000 > value.intValue()) {
         return false;
      }

      BlockPos blockPos6 = blockPos5.up();

      BlockState blockState4 = clientLevel5.getBlockState(blockPos6);

      VoxelShape collisionShape = blockState4.getCollisionShape(clientLevel5, blockPos6);

      if (!collisionShape.isEmpty()) {
         return false;
      }

      java.util.function.Function<net.minecraft.util.math.BlockPos,net.minecraft.block.BlockState> function = clientLevel5::getBlockState;

      java.util.function.Predicate<net.minecraft.util.math.BlockPos> predicate = clientLevel5::isChunkLoaded;

      return KeyFinderWorldRules.matchesDungeonChest(blockPos5, function, predicate);
   }

   public void silentSnapAndExecute(ClientPlayerEntity player9, Vec3d vector9, Runnable runnable) {
      Vec3d eyePosition = player9.getEyePos();

      double var5 = vector9.x - eyePosition.x;
      double var7 = vector9.y - eyePosition.y;
      double var9 = vector9.z - eyePosition.z;
      double var11 = Math.hypot(var5, var9);
      double var15 = -var5;

      double var16 = Math.atan2(var15, var9);

      float aimYaw2 = (float)Math.toDegrees(var16);

      this.aimYaw = aimYaw2;
      double var18 = Math.atan2(var7, var11);

      double var19 = -Math.toDegrees(var18);

      this.aimPitch = (float)MathHelper.clamp(var19, -90.0, 90.0);

      this.aimArmed = true;
      runnable.run();
   }

   public void beginTargetChest(ClientWorld clientLevel6, BlockPos blockPos7) {
      MinecraftClient instance6 = MinecraftClient.getInstance();
      ClientPlayerEntity player10 = instance6.player;
      if (player10 != null) {
         this.targetType = KeyFinder.TargetType.CHEST;
         this.targetBlockPos = blockPos7.toImmutable();
         this.targetStandPosition = this.calculateChestStandPosition(player10, clientLevel6, blockPos7);
         if (this.targetStandPosition == null) {
            this.skipUnsafeTarget(player10);
         } else {
            this.targetPosition = new Vec3d(this.targetStandPosition.x, this.voidY, this.targetStandPosition.z);
            this.state = KeyFinder.State.TRAVELING_TO_TARGET;
            this.stopCooldown = 0;
            this.interactAttempts = 0;
            if (this.notifyChat.get()) {
               vesence.utils.phobia.ChatMessages.info(
                  String.format(
                     Locale.ROOT,
                     this.isRu() ? "Найден сундук в данже на [%d, %d, %d]. Летим к нему..." : "Found dungeon chest at [%d, %d, %d]. Flying to it...",
                     blockPos7.getX(),
                     blockPos7.getY(),
                     blockPos7.getZ()
                  )
               );
            }
         }
      }
   }

   public void loadTargetsFromFile(Path path2) {
      try {
         if (Files.exists(path2)) {
            java.util.Iterator<java.lang.String> iterator = Files.readAllLines(path2, StandardCharsets.UTF_8).iterator();

            while (true) {
               if (!iterator.hasNext()) {
                  break;
               }

               String text8 = (String)iterator.next();

               String text9 = text8.trim();

               if (!text9.isEmpty()) {
                  this.handledTargets.add(text9);
               }
            }
         }
      } catch (Exception error3) {
      }
   }

   public static void send(Vec3d vector10) {
      vesence.utils.network.NetworkUtils.sendSilentPacket(new PlayerMoveC2SPacket.PositionAndOnGround(vector10.x, vector10.y, vector10.z, false, false));

      vesence.utils.network.NetworkUtils.sendSilentPacket(ClientTickEndC2SPacket.INSTANCE);
   }

   public BlockPos findNearestUnhandledDungeonChest(ClientWorld clientLevel7) {
      int var2 = ChunkSectionPos.getSectionCoord(this.position.x);
      int var3 = ChunkSectionPos.getSectionCoord(this.position.z);
      BlockPos blockPos8 = null;
      double var5 = Double.MAX_VALUE;

      for (int var7 = -2; var7 <= 2; var7++) {
         for (int var8 = -2; var8 <= 2; var8++) {
            int var9 = var2 + var7;
            int var10 = var3 + var8;
            if (clientLevel7.getChunkManager().isChunkLoaded(var9, var10)) {
               WorldChunk chunk = clientLevel7.getChunk(var9, var10);
               if (chunk != null) {
                  for (Entry entry : chunk.getBlockEntities().entrySet()) {
                     BlockPos blockPos9 = (BlockPos)entry.getKey();
                     BlockEntity blockEntity = (BlockEntity)entry.getValue();
                     if (blockEntity instanceof ChestBlockEntity) {
                        String text10 = this.chestKey(blockPos9);
                        if (!this.handledTargets.contains(text10) && !this.unsafeTargets.contains(text10)) {
                           BlockState blockState5 = chunk.getBlockState(blockPos9);
                           if ((blockState5.isOf(Blocks.CHEST) || blockState5.isOf(Blocks.TRAPPED_CHEST)) && this.isDungeonChest(clientLevel7, blockPos9)) {
                              if (this.isClaimedOrProtected(clientLevel7, blockPos9)) {
                                 this.handledTargets.add(text10);
                                 this.saveHandledTargets();
                              } else {
                                 double var18 = this.horizontalDistanceSq(this.position, Vec3d.ofCenter(blockPos9));
                                 if (var18 < var5) {
                                    var5 = var18;
                                    blockPos8 = blockPos9.toImmutable();
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return blockPos8;
   }

   @EventInit
   public void onPacketPostSend(vesence.event.impl.EventPacketPostSend event) {
      if (this.baritoneSearch != null && event.getPacket() instanceof PlayerActionC2SPacket action) this.baritoneSearch.onBlockAction(action);
   }

   @EventInit
   public void onPacketSend(vesence.event.impl.EventPacket event) {
      if (!event.isSend() || this.baritoneSearch != null || this.state == KeyFinder.State.IDLE) return;
      boolean suppressMovement = this.state == KeyFinder.State.STARTING_CLIP || this.state == KeyFinder.State.EXPLORING
            || this.state == KeyFinder.State.TRAVELING_TO_TARGET || this.state == KeyFinder.State.ASCENDING_TO_TARGET
            || this.state == KeyFinder.State.DESCENDING_TO_VOID || this.rollbackPauseTicks > 0;
      if (suppressMovement && (event.getPacket() instanceof PlayerMoveC2SPacket || event.getPacket() instanceof ClientTickEndC2SPacket)) {
         event.cancel(); return;
      }
      if (this.aimArmed && event.getPacket() instanceof PlayerMoveC2SPacket movement) {
         this.aimArmed = false;
         ClientPlayerEntity player = MinecraftClient.getInstance().player;
         if (player != null) {
            event.cancel();
            vesence.utils.network.NetworkUtils.sendSilentPacket(new PlayerMoveC2SPacket.Full(
                  movement.getX(player.getX()), movement.getY(player.getY()), movement.getZ(player.getZ()),
                  this.aimYaw, this.aimPitch, movement.isOnGround(), player.horizontalCollision));
         }
      }
   }

   public String extractChatMessage(Object packet) {
      if (packet instanceof GameMessageS2CPacket message) return message.content().getString();
      if (packet instanceof ProfilelessChatMessageS2CPacket message) return message.message().getString();
      if (packet instanceof ChatMessageS2CPacket message)
         return message.unsignedContent() != null ? message.unsignedContent().getString() : message.body().content();
      return null;
   }


   public void computeDriftDirection(ClientPlayerEntity player12) {
      double var2;
      double var4;
      if (Math.hypot(player12.getX(), player12.getZ()) > 150.0) {
         var2 = player12.getX();
         var4 = player12.getZ();
      } else {
         float var6 = (float)Math.toRadians(player12.getYaw());
         var2 = -Math.sin(var6);
         var4 = Math.cos(var6);
      }

      double var8 = Math.hypot(var2, var4);
      if (var8 < 0.001) {
         var2 = 1.0;
         var4 = 1.0;
         var8 = Math.hypot(var2, var4);
      }

      this.driftDirX = var2 / var8;
      this.driftDirZ = var4 / var8;
   }

   public String chestKey(BlockPos blockPos10) {
      int var10000 = 0;
      var10000 = (byte)0;
      var10000 = (byte)0;

      var10000 = blockPos10.getX();

      int y = blockPos10.getY();
      int z = blockPos10.getZ();

      return "chest:" + var10000 + ":" + y + ":" + z;
   }

   public static int packetsFor(double var0) {
      return Math.max(1, (int)Math.ceil(var0 / 9.5));
   }

   @EventInit
   public void onPacketReceive(vesence.event.impl.EventPacket packetReceiveEvent) {
      KeyFinderBaritoneSearch baritoneSearch2 = this.baritoneSearch;
      if (baritoneSearch2 != null) {
         if (!packetReceiveEvent.isSend()) {
            if (packetReceiveEvent.getPacket() instanceof InventoryS2CPacket clientboundContainerSetContentPacket) {
               baritoneSearch2.onContents(clientboundContainerSetContentPacket);
            }

            String text11 = this.extractChatMessage(packetReceiveEvent.getPacket());
            if (text11 != null && KeyFinderBaritoneSearch.isAccessDenied(text11)) {
               baritoneSearch2.deny();
            }
         }
      } else if (this.state != KeyFinder.State.IDLE) {
         if (!packetReceiveEvent.isSend()) {
            if (packetReceiveEvent.getPacket() instanceof PlayerPositionLookS2CPacket) {
               if (this.rollbackPauseTicks <= 0 && this.notifyChat.get()) {
                  vesence.utils.phobia.ChatMessages.error(
                     String.format(
                        Locale.ROOT,
                        this.isRu() ? "Сервер откатил позицию (rollback). Пауза %.1f сек..." : "Server rolled back position. Pausing for %.1f s...",
                        this.pauseOnRollback.get()
                     )
                  );
               }

               this.rollbackPauseTicks = (int)(this.pauseOnRollback.get() * 20.0);
            }

            if (this.state == KeyFinder.State.OPENING_TARGET
               || this.state == KeyFinder.State.TRAVELING_TO_TARGET
               || this.state == KeyFinder.State.ASCENDING_TO_TARGET) {
               String text12 = this.extractChatMessage(packetReceiveEvent.getPacket());
               if (text12 != null) {
                  String text13 = text12.toLowerCase(Locale.ROOT);
                  if (this.isPrivatDenialMessage(text13)) {
                     this.markCurrentTargetHandled();
                     if (this.notifyChat.get()) {
                        vesence.utils.phobia.ChatMessages.error(
                           this.isRu() ? "Сервер отклонил доступ (приват/регион)! Пропускаем цель." : "Server denied access (claim/region)! Skipping target."
                        );
                     }

                     this.state = KeyFinder.State.DESCENDING_TO_VOID;
                     this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
                  }
               }
            }
         }
      }
   }

   public void clipImmediate(Vec3d position3) {
      int var2 = packetsFor(Math.abs(position3.y - this.position.y));

      for (int var3 = 1; var3 < var2; var3++) {
         send(this.position);
      }

      send(position3);

      this.position = position3;
   }

   public ChestMinecartEntity findNearestUnhandledMinecart(ClientWorld clientLevel8) {
      ChestMinecartEntity minecartChest2 = null;
      double var3 = Double.MAX_VALUE;

      for (Entity entity2 : clientLevel8.getEntities()) {
         if (entity2 instanceof ChestMinecartEntity minecartChest3 && minecartChest3.isAlive()) {
            BlockPos blockPos11 = minecartChest3.getBlockPos();
            String text14 = this.minecartKey(blockPos11);
            if (!this.handledTargets.contains(text14) && !this.unsafeTargets.contains(text14)) {
               if (this.isClaimedOrProtected(clientLevel8, blockPos11)) {
                  this.handledTargets.add(text14);
                  this.saveHandledTargets();
               } else {
                  double var10 = this.horizontalDistanceSq(this.position, minecartChest3.getEntityPos());
                  if (var10 < var3) {
                     var3 = var10;
                     minecartChest2 = minecartChest3;
                  }
               }
            }
         }
      }

      return minecartChest2;
   }

   public void beginTargetMinecart(ClientWorld clientLevel9, ChestMinecartEntity targetMinecart3) {
      MinecraftClient instance7 = MinecraftClient.getInstance();
      ClientPlayerEntity player13 = instance7.player;
      this.targetType = KeyFinder.TargetType.MINECART;
      this.targetMinecart = targetMinecart3;
      this.targetBlockPos = targetMinecart3.getBlockPos().toImmutable();
      this.targetStandPosition = this.calculateMinecartStandPosition(player13, clientLevel9, targetMinecart3);
      if (this.targetStandPosition == null) {
         this.skipUnsafeTarget(player13);
      } else {
         this.targetPosition = new Vec3d(this.targetStandPosition.x, this.voidY, this.targetStandPosition.z);
         this.state = KeyFinder.State.TRAVELING_TO_TARGET;
         this.stopCooldown = 0;
         this.interactAttempts = 0;
         if (this.notifyChat.get()) {
            vesence.utils.phobia.ChatMessages.info(
               this.isRu()
                  ? "Найдена вагонетка на " + this.targetBlockPos.toShortString() + ". Летим к ней..."
                  : "Found minecart at " + this.targetBlockPos.toShortString() + ". Flying to it..."
            );
         }
      }
   }

   public void finishTargetLoot(ClientPlayerEntity player14) {
      this.markCurrentTargetHandled();
      this.restAfterTarget();
      if (player14.currentScreenHandler != player14.playerScreenHandler) {
         player14.closeHandledScreen();
      }

      if (this.notifyChat.get()) {
         vesence.utils.phobia.ChatMessages.info(this.isRu() ? "Цель проверена." : "Target checked.");
      }

      if (this.autoDepositEc.get() && this.countWantedItemsInInventory() > this.wantedBeforeLoot) {
         this.state = KeyFinder.State.REQUESTING_ENDER_CHEST;
         this.ecActionTime = System.currentTimeMillis();
         this.ecSlotWaitTicks = 4;
         if (this.notifyChat.get()) {
            vesence.utils.phobia.ChatMessages.info(this.isRu() ? "Открываем Эндер-сундук (/ec)..." : "Opening ender chest (/ec)...");
         }
      } else {
         this.state = KeyFinder.State.DESCENDING_TO_VOID;
         this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
      }
   }

   public boolean isPrivatSign(SignBlockEntity signBlockEntity) {
      for (SignText signText : List.of(signBlockEntity.getFrontText(), signBlockEntity.getBackText())) {
         for (Text line : signText.getMessages(false)) {
            if (this.isPrivatText(line.getString())) return true;
         }
      }
      return false;
   }

   @Override
   public void onDisable() {
      if (this.baritoneSearch != null) {
         try {
            this.baritoneSearch.stop();
         } finally {
            this.baritoneSearch = null;
            this.runningMode = null;
            this.state = KeyFinder.State.IDLE;
         }
      } else {
         MinecraftClient instance8 = MinecraftClient.getInstance();
         ClientPlayerEntity player15 = instance8.player;
         if (player15 != null && player15.currentScreenHandler != player15.playerScreenHandler) {
            player15.closeHandledScreen();
         }

         if (this.returnOnDisable.get() && this.startPos != null && player15 != null && this.position != null && this.position.y < player15.getEntityWorld().getBottomY()) {
            if (this.isSafeStandPosition(player15, (ClientWorld)player15.getEntityWorld(), this.startPos)) {
               this.clipImmediate(this.startPos);
               player15.setPosition(this.startPos);
            } else {
               vesence.utils.phobia.ChatMessages.error(
                  this.isRu() ? "Возврат отменён: начальная точка небезопасна или не загружена." : "Return cancelled: starting position is unsafe or unloaded."
               );
            }
         }

         this.state = KeyFinder.State.IDLE;
         this.clearTarget();
         this.visitedChunks.clear();
         this.rollbackPauseTicks = 0;
         this.postTargetRestTicks = 0;
         this.exploreDestination = null;
         this.driftAccumX = 0.0;
         this.driftAccumZ = 0.0;
         this.unloadedChunkWaitTicks = 0;
         if (this.notifyChat.get()) {
            vesence.utils.phobia.ChatMessages.info(this.isRu() ? "KeyFinder остановлен." : "KeyFinder stopped.");
         }
      }
      super.onDisable();
   }

   public void updateExploring(ClientWorld clientLevel10) {
      ChestMinecartEntity minecartChest4 = this.targetTypes.isSelected("Вагонетки") ? this.findNearestUnhandledMinecart(clientLevel10) : null;
      BlockPos blockPos12 = this.targetTypes.isSelected("Данжи") ? this.findNearestUnhandledDungeonChest(clientLevel10) : null;
      if (minecartChest4 != null && blockPos12 != null) {
         double var15 = this.horizontalDistanceSq(this.position, minecartChest4.getEntityPos());
         double var16 = this.horizontalDistanceSq(this.position, Vec3d.ofCenter(blockPos12));
         if (var15 <= var16) {
            this.beginTargetMinecart(clientLevel10, minecartChest4);
         } else {
            this.beginTargetChest(clientLevel10, blockPos12);
         }
      } else if (minecartChest4 != null) {
         this.beginTargetMinecart(clientLevel10, minecartChest4);
      } else if (blockPos12 != null) {
         this.beginTargetChest(clientLevel10, blockPos12);
      } else {
         if (this.exploreDestination == null || this.horizontalDistance(this.position, this.exploreDestination) < 2.0) {
            this.exploreDestination = this.nextSpiralChunkDestination();
         }

         if (this.exploreDestination != null) {
            if (this.stopCooldown > 0) {
               this.stopCooldown--;
            } else {
               double var4 = this.exploreDestination.x - this.position.x;
               double var6 = this.exploreDestination.z - this.position.z;
               double var8 = Math.hypot(var4, var6);
               if (var8 < 0.001) {
                  this.exploreDestination = null;
               } else {
                  double minimum = Math.min(9.5, var8);
                  double var12 = minimum / var8;
                  Vec3d position4 = new Vec3d(this.position.x + var4 * var12, this.voidY, this.position.z + var6 * var12);
                  if (!clientLevel10.getChunkManager().isChunkLoaded(ChunkSectionPos.getSectionCoord(position4.x), ChunkSectionPos.getSectionCoord(position4.z))) {
                     this.unloadedChunkWaitTicks++;
                     if (this.unloadedChunkWaitTicks > 60) {
                        this.unloadedChunkWaitTicks = 0;
                        this.exploreDestination = null;
                     }
                  } else {
                     this.unloadedChunkWaitTicks = 0;
                     send(position4);
                     this.position = position4;
                     this.stopCooldown = Math.max(0, this.ticks.get().intValue() - 1);
                  }
               }
            }
         }
      }
   }

   public Vec3d nextSpiralChunkDestination() {
      MinecraftClient instance9 = MinecraftClient.getInstance();
      if (instance9.world == null) {
         return null;
      }

      WorldBorder worldBorder = instance9.world.getWorldBorder();

      for (int var3 = 0; var3 < 50000; var3++) {
         this.advanceSpiral();
         int var4 = this.originChunkX + (int)Math.round(this.driftAccumX) + this.spiralX;
         int var5 = this.originChunkZ + (int)Math.round(this.driftAccumZ) + this.spiralZ;
         double var6 = (var4 << 4) + 8.5;
         double var8 = (var5 << 4) + 8.5;
         if (worldBorder == null
            || !(var6 <= worldBorder.getBoundWest() + 32.0) && !(var6 >= worldBorder.getBoundEast() - 32.0) && !(var8 <= worldBorder.getBoundNorth() + 32.0) && !(var8 >= worldBorder.getBoundSouth() - 32.0)) {
            long var10 = ChunkSectionPos.withZeroY(var4, var5);
            if (this.visitedChunks.add(var10)) {
               return new Vec3d(var6, this.voidY, var8);
            }
         }
      }

      return null;
   }

   public void restAfterTarget() {
      this.postTargetRestTicks = 7;
   }

   public boolean isPrivatDenialMessage(String text16) {
      if (!text16.contains("приват")) {
         if (!text16.contains("запривач")) {
            if (!text16.contains("регион")) {
               if (!text16.contains("чужой")) {
                  if (!text16.contains("запрещен")) {
                     if (!text16.contains("нельзя")) {
                        if (!text16.contains("не можете")) {
                           if (!text16.contains("нет прав")) {
                              if (!text16.contains("нет доступа")) {
                                 if (!text16.contains("private")) {
                                    if (!text16.contains("region") && !text16.contains("protected") && !text16.contains("denied") && !text16.contains("cannot open")) {
                                       if (!text16.contains("locked")) {
                                          if (!text16.contains("no permission")) {
                                             if (!text16.contains("not allowed")) {
                                                return false;
                                             }
                                          }
                                       }
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return true;
   }

   @EventInit
   public void onWorldLeave(vesence.event.impl.EventChangeWorld worldLeaveEvent) {
      this.toggle();
   }

   public void advanceSpiral() {
      this.spiralX = this.spiralX + this.directionX * 6;
      this.spiralZ = this.spiralZ + this.directionZ * 6;
      this.legProgress++;
      if (this.legProgress >= this.legLength) {
         this.legProgress = 0;
         int directionZ2 = this.directionX;
         this.directionX = -this.directionZ;
         this.directionZ = directionZ2;
         this.completedLegs++;
         if ((this.completedLegs & 1) == 0) {
            this.legLength++;
         }

         if (this.completedLegs % 4 == 0) {
            this.driftAccumX = this.driftAccumX + this.driftDirX * 4.0;
            this.driftAccumZ = this.driftAccumZ + this.driftDirZ * 4.0;
         }
      }
   }

   public double horizontalDistance(Vec3d vector11, Vec3d vector12) {
      double var5 = vector12.x - vector11.x;
      double var6 = vector12.z - vector11.z;

      return Math.hypot(var5, var6);
   }

   public void updateOpeningEnderMenu(ClientPlayerEntity player16) {
      if (player16.currentScreenHandler instanceof GenericContainerScreenHandler chestMenu3) {
         int var8 = chestMenu3.getRows() * 9;
         int var4 = -1;

         for (int var5 = 0; var5 < var8; var5++) {
            ItemStack item3 = chestMenu3.getSlot(var5).getStack();
            if (!item3.isEmpty()) {
               String text17 = item3.getName().getString().toLowerCase(Locale.ROOT);
               if (text17.contains("открыть") || text17.contains("open")) {
                  var4 = var5;
                  break;
               }
            }
         }

         if (var4 != -1) {
            this.enderMenuContainerId = chestMenu3.syncId;
            vesence.utils.phobia.InventoryClicks.leftClickSlot(var4);
            this.state = KeyFinder.State.WAITING_ENDER_CHEST;
            this.ecActionTime = System.currentTimeMillis();
            return;
         }

         if (System.currentTimeMillis() - this.ecActionTime >= 700L) {
            this.state = KeyFinder.State.DEPOSITING_TO_EC;
            this.ecActionTime = System.currentTimeMillis();
            this.ecSlotWaitTicks = 2;
         }
      } else if (System.currentTimeMillis() - this.ecActionTime > 4000L) {
         this.state = KeyFinder.State.DESCENDING_TO_VOID;
         this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
      }
   }

   public void updateAscendingToTarget(ClientPlayerEntity player17) {
      ClientWorld level2 = MinecraftClient.getInstance().world;
      if (this.chargeTicks >= 0
         || this.targetType != KeyFinder.TargetType.CHEST
         || this.targetBlockPos == null
         || level2 != null && this.isDungeonChest(level2, this.targetBlockPos) && !this.isClaimedOrProtected(level2, this.targetBlockPos)) {
         if (this.targetStandPosition == null) {
            this.skipUnsafeTarget(player17);
         } else {
            if (level2 == null || !this.isSafeStandPosition(player17, level2, this.targetStandPosition)) {
               this.targetStandPosition = level2 == null
                  ? null
                  : (
                     this.targetType == KeyFinder.TargetType.CHEST && this.targetBlockPos != null
                        ? this.calculateChestStandPosition(player17, level2, this.targetBlockPos)
                        : (
                           this.targetMinecart != null && this.targetMinecart.isAlive()
                              ? this.calculateMinecartStandPosition(player17, level2, this.targetMinecart)
                              : null
                        )
                  );
               if (this.targetStandPosition == null) {
                  this.skipUnsafeTarget(player17);
                  return;
               }
            }

            if (this.chargeTicks < 0) {
               this.chargeTicks = packetsFor(this.targetStandPosition.y - this.voidY) + 2;
            }

            this.clip(this.targetStandPosition, KeyFinder.State.OPENING_TARGET);
            if (this.state == KeyFinder.State.OPENING_TARGET) {
               this.openAttemptTime = System.currentTimeMillis();
               this.settleTicks = 2;
               this.interactCooldown = 0;
               this.interactAttempts = 0;
               this.wantedBeforeLoot = this.countWantedItemsInInventory();
               if (this.notifyChat.get()) {
                  vesence.utils.phobia.ChatMessages.info(this.isRu() ? "Прибыли к цели. Открываем..." : "Arrived at target. Opening...");
               }
            }
         }
      } else {
         this.state = KeyFinder.State.DESCENDING_TO_VOID;
         this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
      }
   }

   public boolean isClaimedOrProtected(ClientWorld clientLevel11, BlockPos blockPos13) {
      for (int var3 = -2; var3 <= 2; var3++) {
         for (int var4 = -2; var4 <= 2; var4++) {
            for (int var5 = -2; var5 <= 2; var5++) {
               BlockPos blockPos14 = blockPos13.add(var3, var4, var5);
               if (clientLevel11.getBlockEntity(blockPos14) instanceof SignBlockEntity signBlockEntity2 && this.isPrivatSign(signBlockEntity2)) {
                  return true;
               }
            }
         }
      }

      byte var10 = 0;

      for (int var11 = -12; var11 <= 12; var11++) {
         for (int var13 = -6; var13 <= 6; var13++) {
            for (int var15 = -12; var15 <= 12; var15++) {
               BlockPos blockPos15 = blockPos13.add(var11, var13, var15);
               BlockState blockState6 = clientLevel11.getBlockState(blockPos15);
               if (blockState6.isOf(Blocks.ANCIENT_DEBRIS)
                  || blockState6.isOf(Blocks.CRYING_OBSIDIAN)
                  || blockState6.isOf(Blocks.RESPAWN_ANCHOR)
                  || blockState6.isOf(Blocks.BEACON)
                  || blockState6.isOf(Blocks.EMERALD_ORE)
                  || blockState6.isOf(Blocks.DEEPSLATE_EMERALD_ORE)
                  || blockState6.isOf(Blocks.EMERALD_BLOCK)
                  || blockState6.isOf(Blocks.NETHERITE_BLOCK)) {
                  var10 = 1;
                  break;
               }
            }

            if (var10 != 0) {
               break;
            }
         }

         if (var10 != 0) {
            break;
         }
      }

      if (var10 != 0 && this.hasBaseBlocksNear(clientLevel11, blockPos13, 10)) {
         return true;
      }

      Box bounds = new Box(blockPos13).expand(16.0);

      for (Entity entity3 : clientLevel11.getOtherEntities((Entity)null, bounds, entity4 -> {
         return entity4 instanceof ArmorStandEntity || entity4 instanceof TextDisplayEntity;
      })) {
         String text18 = "";
         if (entity3 instanceof ArmorStandEntity armorStand && armorStand.hasCustomName() && armorStand.getCustomName() != null) {
            text18 = armorStand.getCustomName().getString().toLowerCase(Locale.ROOT);
         } else if (entity3 instanceof TextDisplayEntity textDisplay && textDisplay.getText() != null) {
            text18 = textDisplay.getText().getString().toLowerCase(Locale.ROOT);
         }

         if (this.isPrivatText(text18)) {
            return true;
         }
      }

      return false;
   }

   public void updateLootingTarget(ClientPlayerEntity player18) {
      if (!(player18.currentScreenHandler instanceof GenericContainerScreenHandler chestMenu4)) {
         this.finishTargetLoot(player18);
      } else if (this.lootingWaitTicks > 0) {
         this.lootingWaitTicks--;
      } else {
         int var8 = chestMenu4.getRows() * 9;
         int var4 = -1;

         for (int var5 = 0; var5 < var8; var5++) {
            ItemStack item4 = chestMenu4.getSlot(var5).getStack();
            if (this.isWantedItem(item4)) {
               var4 = var5;
               break;
            }
         }

         if (var4 != -1) {
            ItemStack item5 = chestMenu4.getSlot(var4).getStack();
            String string = item5.getName().getString();
            int count = item5.getCount();
            vesence.utils.phobia.InventoryClicks.quickMoveSlot(var4);
            this.lootingWaitTicks = 3;
            if (this.notifyChat.get()) {
               KeyFinderChat.success(this.isRu() ? "Забрали: " + string + " (x" + count + ")!" : "Looted: " + string + " (x" + count + ")!");
            }
         } else {
            this.finishTargetLoot(player18);
         }
      }
   }

   @Override
   public void onEnable() {
      MinecraftClient instance10 = MinecraftClient.getInstance();
      ClientPlayerEntity player19 = instance10.player;
      ClientWorld level3 = instance10.world;
      if (player19 != null && level3 != null) {
         this.runningMode = this.mode.get();
         if (this.mode.is("Baritone")) {
            if (!new KeyFinderBaritoneNavigator().isAvailable()) {
               throw this.rejectBaritoneStart("KeyFinder: Baritone не установлен");
            }

            if (!player19.getAbilities().flying && !player19.isGliding()) {
               this.loadHandledTargets();
               this.state = KeyFinder.State.IDLE;
               this.startPos = null;
               this.position = null;
               this.clearTarget();
               this.baritoneSearch = new KeyFinderBaritoneSearch(
                  new KeyFinderBaritoneNavigator(),
                  this.searchHeight.get().intValue(),
                  this.routeDistance.get().intValue(),
                  this.stuckTimeout.get().intValue() * 20,
                  this.smartHeight.get(),
                  minecartChest5 -> {
                     return this.handledTargets.contains(this.minecartKey(minecartChest5.getBlockPos()));
                  },
                  minecartChest6 -> {
                     java.util.Set<java.lang.String> handledTargets3 = this.handledTargets;
                     BlockPos blockPos16 = minecartChest6.getBlockPos();

                     if (handledTargets3.add(this.minecartKey(blockPos16))) {
                        this.saveHandledTargets();
                     }
                  },
                  this::isWantedItem,
                  () -> {
                     long var10002 = 6427300415402423806L;
                     this.toggle();
                  }
               );

               try {
                  this.baritoneSearch.start();
               } catch (RuntimeException error4) {
                  this.baritoneSearch.stop();
                  this.baritoneSearch = null;
                  throw this.rejectBaritoneStart(error4.getMessage() == null ? "KeyFinder: не удалось запустить поиск через Baritone" : error4.getMessage());
               }

               if (this.notifyChat.get()) {
                  vesence.utils.phobia.ChatMessages.info("KeyFinder: поиск вагонеток через Baritone");
               }
            } else {
               throw this.rejectBaritoneStart("KeyFinder Baritone: сначала отключите полёт");
            }
         } else if ((player19.getAbilities().allowFlying || player19.isCreative()) && player19.getAbilities().flying && !player19.isOnGround()) {
            this.loadHandledTargets();
            this.unsafeTargets.clear();
            this.visitedChunks.clear();
            this.startPos = player19.getEntityPos();
            this.position = player19.getEntityPos();
            this.voidY = level3.getBottomY() - player19.getDimensions(EntityPose.STANDING).height() - 0.05;
            this.stopCooldown = 0;
            this.rollbackPauseTicks = 0;
            this.postTargetRestTicks = 0;
            this.clearTarget();
            this.originChunkX = ChunkSectionPos.getSectionCoord(player19.getBlockX());
            this.originChunkZ = ChunkSectionPos.getSectionCoord(player19.getBlockZ());
            this.driftAccumX = 0.0;
            this.driftAccumZ = 0.0;
            this.computeDriftDirection(player19);
            this.spiralX = 0;
            this.spiralZ = 0;
            this.directionX = 1;
            this.directionZ = 0;
            this.legLength = 1;
            this.legProgress = 0;
            this.completedLegs = 0;
            this.unloadedChunkWaitTicks = 0;
            this.exploreDestination = null;
            this.chargeTicks = packetsFor(this.position.y - this.voidY) + 2;
            this.state = KeyFinder.State.STARTING_CLIP;
            if (this.notifyChat.get()) {
               if (this.targetTypes.isSelected("Данжи")) {
                  vesence.utils.phobia.ChatMessages.error(this.isRu() ? "Осторожнее! Лут по \"Данжи\" может кикаться." : "Caution! Looting \"Dungeons\" can cause kicks.");
               } else {
                  vesence.utils.phobia.ChatMessages.info(
                     String.format(
                        Locale.ROOT,
                        this.isRu()
                           ? "KeyFinder включен. Загружено проверенных: %d. Поиск вагонеток (Y=%.1f)..."
                           : "KeyFinder enabled. Loaded checked: %d. Searching minecarts (Y=%.1f)...",
                        this.handledTargets.size(),
                        this.voidY
                     )
                  );
               }
            }
         } else {
            vesence.utils.phobia.ChatMessages.error(this.isRu() ? "Для использования нужно взлететь на /fly." : "Take off with /fly before using this feature.");
            this.toggle();
         }
      } else {
         this.toggle();
      }
      if (this.enable) super.onEnable();
   }

   public void updateTravelingToTarget(ClientWorld clientLevel12) {
      if (this.targetPosition == null) {
         this.state = KeyFinder.State.EXPLORING;
      } else {
         double var2 = this.targetPosition.x - this.position.x;
         double var4 = this.targetPosition.z - this.position.z;
         double var6 = Math.hypot(var2, var4);
         if (!(var6 < 1.0)) {
            if (this.stopCooldown > 0) {
               this.stopCooldown--;
            } else {
               double minimum2 = Math.min(9.5, var6);
               double var10 = minimum2 / var6;
               Vec3d position5 = new Vec3d(this.position.x + var2 * var10, this.voidY, this.position.z + var4 * var10);
               if (clientLevel12.getChunkManager().isChunkLoaded(ChunkSectionPos.getSectionCoord(position5.x), ChunkSectionPos.getSectionCoord(position5.z))) {
                  send(position5);
                  this.position = position5;
                  this.stopCooldown = Math.max(0, this.ticks.get().intValue() - 1);
               }
            }
         } else if (this.targetType != KeyFinder.TargetType.CHEST
            || this.targetBlockPos == null
            || this.isDungeonChest(clientLevel12, this.targetBlockPos) && !this.isClaimedOrProtected(clientLevel12, this.targetBlockPos)) {
            MinecraftClient instance11 = MinecraftClient.getInstance();
            ClientPlayerEntity player20 = instance11.player;
            if (player20 != null && this.targetType == KeyFinder.TargetType.CHEST && this.targetBlockPos != null) {
               this.targetStandPosition = this.calculateChestStandPosition(player20, clientLevel12, this.targetBlockPos);
            }

            this.state = KeyFinder.State.ASCENDING_TO_TARGET;
            this.chargeTicks = -1;
         } else {
            this.clearTarget();
            this.state = KeyFinder.State.EXPLORING;
         }
      }
   }

   public void clearTarget() {
      this.targetType = null;
      this.targetMinecart = null;
      this.targetBlockPos = null;

      this.targetPosition = null;
      this.targetStandPosition = null;
      this.aimArmed = false;
      this.enderMenuContainerId = -1;

      this.interactAttempts = 0;
      this.settleTicks = 0;

      this.interactCooldown = 0;
   }

   public double horizontalDistanceSq(Vec3d vector13, Vec3d vector14) {
      double var3 = vector14.x - vector13.x;
      double var5 = vector14.z - vector13.z;
      return var3 * var3 + var5 * var5;
   }

   public boolean isSafeStandPosition(ClientPlayerEntity player21, ClientWorld clientLevel13, Vec3d vector15) {
      if (player21 != null && vector15 != null) {
         EntityDimensions dimensions = player21.getDimensions(EntityPose.STANDING);

         Box bounds2 = dimensions.getBoxAt(vector15);

         java.util.function.Function<net.minecraft.util.math.BlockPos,net.minecraft.block.BlockState> function2 = clientLevel13::getBlockState;

         if (KeyFinderWorldRules.isLavaSafe(bounds2, function2, clientLevel13::isChunkLoaded)) {
            if (clientLevel13.isSpaceEmpty(player21, bounds2)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public String minecartKey(BlockPos blockPos17) {
      int x = blockPos17.getX();

      return "minecart:" + x + ":" + blockPos17.getY() + ":" + blockPos17.getZ();
   }

   private <T extends vesence.module.api.setting.Setting<?>> T register(T setting) { addSetting(setting); return setting; }

   public enum State {
      IDLE,
      STARTING_CLIP,
      EXPLORING,
      TRAVELING_TO_TARGET,
      ASCENDING_TO_TARGET,
      OPENING_TARGET,
      LOOTING_TARGET,
      REQUESTING_ENDER_CHEST,
      OPENING_ENDER_MENU,
      WAITING_ENDER_CHEST,
      DEPOSITING_TO_EC,
      DESCENDING_TO_VOID;
   }

   public enum TargetType {
      MINECART,
      CHEST;
   }
}

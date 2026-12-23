package realclient.zenith;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import lombok.Generated;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.SequencedPacketCreator;
import net.minecraft.client.util.InputUtil.Key;
import net.minecraft.client.util.InputUtil.Type;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.Full;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.scoreboard.ReadableScoreboardScore;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.number.StyledNumberFormat;
import net.minecraft.text.MutableText;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult.Success;
import net.minecraft.util.ActionResult.SwingSource;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class ServerUtil implements ClientAccess {
    public static void sendSequencedPacket(SequencedPacketCreator packetCreator) {
        mc.interactionManager.sendSequencedPacket(mc.world, packetCreator);
    }

    public static void startGliding() {
        mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, Mode.START_FALL_FLYING));
        mc.player.startGliding();
    }

    public static void handlePacket(Packet<?> packet) {
        mc.getNetworkHandler().getConnection().send(packet, null);
    }

    public static List<BlockPos> computePoses2(BlockPos pos, float value) {
        return computePoses3(pos, value, value, true);
    }

    public static List<BlockPos> computePoses4(BlockPos blockPos, float value, float value2) {
        return computePoses3(blockPos, value, value2, true);
    }

    public static List<BlockPos> computePoses3(BlockPos pos, float value, float value2, boolean flag) {
        java.util.ArrayList<net.minecraft.util.math.BlockPos> list = new ArrayList();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        int value3 = flag ? y - (int)value2 : y;

        for (int i = x - (int)value; i <= x + value; i++) {
            for (int i2 = z - (int)value; i2 <= z + value; i2++) {
                for (int i3 = value3; i3 <= y + value2; i3++) {
                    list.add(new BlockPos(i, i3, i2));
                }
            }
        }

        return list;
    }

    public static List<BlockPos> computePoses(BlockPos pos, BlockPos pos2) {
        java.util.ArrayList<net.minecraft.util.math.BlockPos> list = new ArrayList();

        for (int i = pos.getX(); i <= pos2.getX(); i++) {
            for (int z = pos.getZ(); z <= pos2.getZ(); z++) {
                for (int y = pos.getY(); y <= pos2.getY(); y++) {
                    list.add(new BlockPos(i, y, z));
                }
            }
        }

        return list;
    }

    public static Type computeType(int key) {
        return key < 8 ? Type.MOUSE : Type.KEYSYM;
    }

    public static Stream<Entity> spliterator() {
        return StreamSupport.stream(mc.world.getEntities().spliterator(), false);
    }

    public static boolean isSpaceEmpty(EntityPose pose) {
        return mc.player.getEntityWorld().isSpaceEmpty(mc.player, mc.player.getDimensions(pose).getBoxAt(mc.player.getEntityPos()).contract(1.0E-7));
    }

    public static boolean isValidRegistryEntry(RegistryEntry<StatusEffect> registryEntry) {
        return mc.player.getActiveStatusEffects().containsKey(registryEntry);
    }

    public static boolean isValidBlock(Block block) {
        return isValidBox2(mc.player.getBoundingBox().expand(-0.001), block);
    }

    public static void interactBlock(BlockHitResult hitResult, Hand hand) {
        if (mc.interactionManager.interactBlock(mc.player, hand, hitResult) instanceof Success var3) {
            if (var3.swingSource() == SwingSource.CLIENT) {
                mc.player.swingHand(hand);
            }
        }
    }

    public static boolean isValidBox2(Box box, Block block) {
        return check(box, pos -> mc.world.getBlockState(pos).getBlock().equals(block));
    }

    public static boolean isValidBox(Box box, List<Block> blocks) {
        return check(box, pos -> blocks.contains(mc.world.getBlockState(pos).getBlock()));
    }

    public static FireworkRocketEntity getEntities() {
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof FireworkRocketEntity var2 && var2.shooter == mc.player) {
                return var2;
            }
        }

        return null;
    }

    public static int getAttackCooldownProgress() {
        int baseTime = 0;

        while (mc.player.getAttackCooldownProgress(baseTime) < 0.9F && baseTime < 20) {
            baseTime++;
        }

        return baseTime;
    }

    public static boolean check(Box box, Predicate<BlockPos> posFilter) {
        return BlockPos.stream(box).anyMatch(posFilter);
    }

    public static boolean isValidKey(Key boundKeyOf) {
        return isValidType(boundKeyOf.getCategory(), boundKeyOf.getCode());
    }

    public static boolean isValidType(Type category, int key) {
        if (key != -1) {
            switch (category) {
                case KEYSYM:
                    return GLFW.glfwGetKey(mc.getWindow().getHandle(), key) == 1;
                case MOUSE:
                    return GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), key) == 1;
            }
        }

        return false;
    }

    public static boolean isValidPos(BlockPos pos) {
        return isAir(mc.world.getBlockState(pos));
    }

    public static boolean isAir(BlockState blockState) {
        return blockState.isAir() || blockState.getBlock().equals(Blocks.CAVE_AIR) || blockState.getBlock().equals(Blocks.VOID_AIR);
    }

    public static boolean isValidScreen(Screen currentScreen) {
        return currentScreen instanceof ChatScreen;
    }

    public static boolean isNotInGame() {
        return mc.player == null || mc.world == null;
    }

    public static void useItem(Hand hand) {
        if (mc.interactionManager.interactItem(mc.player, hand) instanceof Success var2 && var2.swingSource() == SwingSource.CLIENT) {
            mc.player.swingHand(hand);
        }
    }

    /** "ReallyWorld" / "FunTime" by the address of the current server, "" otherwise. */
    public static String detectServer() {
        net.minecraft.client.network.ServerInfo info = mc.getCurrentServerEntry();
        String address = info == null || info.address == null ? "" : info.address.toLowerCase(java.util.Locale.ROOT);
        if (address.contains("reallyworld")) {
            return "ReallyWorld";
        }
        return address.contains("funtime") ? "FunTime" : "";
    }

    public static float getHealth(LivingEntity entity) {
        float value = entity.getHealth() + entity.getAbsorptionAmount();
        if (entity instanceof PlayerEntity var2) {
            String text = detectServer();
            switch (text) {
                case "FunTime":
                case "ReallyWorld":
                    ScoreboardObjective objectiveForSlot = var2.getEntityWorld().getScoreboard().getObjectiveForSlot(ScoreboardDisplaySlot.BELOW_NAME);
                    if (objectiveForSlot != null) {
                        ReadableScoreboardScore score = var2.getEntityWorld().getScoreboard().getScore(var2, objectiveForSlot);
                        if (score != null) {
                            MutableText formattedScore = ReadableScoreboardScore.getFormattedScore(score, objectiveForSlot.getNumberFormatOr(StyledNumberFormat.EMPTY));
                            String stripFormatting = net.minecraft.util.Formatting.strip(formattedScore.getString());
                            if (stripFormatting != null && isValidText(stripFormatting.trim())) {
                                try {
                                    value = Float.parseFloat(stripFormatting);
                                } catch (NumberFormatException e) {
                                }
                            }
                        }
                    }
            }
        }

        return value;
    }

    private static boolean isValidText(String text) {
        int length = text.length();
        int index = 0;
        if (index < length && (text.charAt(index) == '+' || text.charAt(index) == '-')) {
            index++;
        }

        boolean flag;
        for (flag = false; index < length && text.charAt(index) >= '0' && text.charAt(index) <= '9'; flag = true) {
            index++;
        }

        if (index < length && text.charAt(index) == '.') {
            index++;

            while (index < length && text.charAt(index) >= '0' && text.charAt(index) <= '9') {
                index++;
                flag = true;
            }
        }

        if (!flag) {
            return false;
        } else {
            if (index < length && (text.charAt(index) == 'e' || text.charAt(index) == 'E')) {
                index++;
                if (index < length && (text.charAt(index) == '+' || text.charAt(index) == '-')) {
                    index++;
                }

                boolean value;
                for (value = false; index < length && text.charAt(index) >= '0' && text.charAt(index) <= '9'; value = true) {
                    index++;
                }

                if (!value) {
                    return false;
                }
            }

            if (index < length && "fFdD".indexOf(text.charAt(index)) >= 0) {
                index++;
            }

            return index == length;
        }
    }

    public static float getEquippedStack(LivingEntity player) {
        if (player instanceof PlayerEntity var1) {
            int value = 0;
            if (!var1.getEquippedStack(EquipmentSlot.FEET).isEmpty()) {
                value++;
            }

            if (!var1.getEquippedStack(EquipmentSlot.LEGS).isEmpty()) {
                value++;
            }

            if (!var1.getEquippedStack(EquipmentSlot.CHEST).isEmpty()) {
                value++;
            }

            if (!var1.getEquippedStack(EquipmentSlot.HEAD).isEmpty()) {
                value++;
            }

            return value;
        } else {
            return player.getArmor();
        }
    }

    public static boolean isUsingItem(LivingEntity target) {
        RotationAngle fromDirection = RotationAngle.fromDirection(mc.player.getBoundingBox().getCenter().subtract(target.getEyePos()));
        boolean flag = target.isUsingItem() && target.getActiveItem().getItem().equals(Items.SHIELD);
        boolean value = Math.abs(MathHelper.wrapDegrees(target.getYaw() - fromDirection.getYaw())) < 60.0F;
        return flag && value;
    }

    public static String computeText(LivingEntity entity) {
        return computeText2(getHealth(entity));
    }

    public static String computeText2(float health) {
        return String.format("%.1f", health).replace(",", ".").replace(".0", "");
    }

    public static void updateYaw(double value, RotationAngle addDelta) {
        handlePacket(
            new Full(
                mc.player.getX(),
                mc.player.getY() + value,
                mc.player.getZ(),
                addDelta.getYaw(),
                addDelta.getPitch(),
                mc.player.isOnGround(),
                mc.player.horizontalCollision
            )
        );
    }

    @Nullable
    public static ServerUtil.FacingPos getBlockState(@NotNull BlockPos pos) {
        if (mc.world.getBlockState(pos.add(0, -1, 0)).isSolid()) {
            return new ServerUtil.FacingPos(pos.add(0, -1, 0), Direction.UP);
        } else if (mc.world.getBlockState(pos.add(-1, 0, 0)).isSolid()) {
            return new ServerUtil.FacingPos(pos.add(-1, 0, 0), Direction.EAST);
        } else if (mc.world.getBlockState(pos.add(1, 0, 0)).isSolid()) {
            return new ServerUtil.FacingPos(pos.add(1, 0, 0), Direction.WEST);
        } else if (mc.world.getBlockState(pos.add(0, 0, 1)).isSolid()) {
            return new ServerUtil.FacingPos(pos.add(0, 0, 1), Direction.NORTH);
        } else {
            return mc.world.getBlockState(pos.add(0, 0, -1)).isSolid() ? new ServerUtil.FacingPos(pos.add(0, 0, -1), Direction.SOUTH) : null;
        }
    }

    @Generated
    private ServerUtil() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }

    public record FacingPos(BlockPos position, Direction facing) {
    }
}

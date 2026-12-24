package realclient.module.impl.player.autobp;


import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item.TooltipContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import org.lwjgl.glfw.GLFW;

public class Bp0345 {
    public static volatile boolean f_UVU1jvSocZ;
    public static long f_bS1yljYa4p;
    public static String f_h0KnZkrjsz;
    public static ArrayDeque f_6K5ffhoh04 = new ArrayDeque();
    public static long f_HR9RnvHzRn;
    public static int f_kxyV8osLJ5;
    public static Pattern f_IzUArrWZn7 = Pattern.compile("(\\d[\\d\\s,.  ]*)");
    public static Pattern f_Z7WWpB7Km3 = Pattern.compile("(?iu)гриф\\s*[#№]?\\s*(\\d+)");
    public static BlockPos f_2Ct6lxcakY;
    public static int f_VCm2mWFAvG;
    public static long f_rk609uU5US;
    public static int f_ZWDEIDGcxr;
    public static int f_EzC7Me9Ijc;
    public static int f_yT1DWL3q68;
    public static int f_T4pch5gL3D;
    public static double f_WzesuaUskh;
    public static long f_ldbdDwM8eG;
    public static long f_qGmYNa2pNe;

    public static List a(ItemStack itemStack) {
        if (itemStack != null && !itemStack.isEmpty() && A().player != null) {
            try {
                return itemStack.getTooltip(TooltipContext.create(A().world), A().player, TooltipType.BASIC);
            } catch (Exception var2) {
                return Collections.emptyList();
            }
        } else {
            return Collections.emptyList();
        }
    }


    public static void a(String string) {
        if (string != null && (string.contains("не спамь") || string.contains("не флуди"))) {
            long var1 = System.currentTimeMillis();
            f_ldbdDwM8eG = var1 + 750L;
            if (f_h0KnZkrjsz != null && var1 - f_bS1yljYa4p <= 3000L && f_kxyV8osLJ5 < 3 && !f_6K5ffhoh04.contains(f_h0KnZkrjsz)) {
                f_kxyV8osLJ5++;
                f_6K5ffhoh04.addFirst(f_h0KnZkrjsz);
            }

            f_bS1yljYa4p = var1;
        }
    }

    public static Vec2f a(Vec3d vec3d) {
        Vec3d var1 = A().player.getEyePos();
        double var2 = vec3d.x - var1.x;
        double var4 = vec3d.y - var1.y;
        double var6 = vec3d.z - var1.z;
        double var8 = Math.sqrt(var2 * var2 + var6 * var6);
        float var10 = (float)(Math.atan2(var6, var2) * 180.0 / Math.PI) - 90.0F;
        float var11 = (float)(-(Math.atan2(var4, var8) * 180.0 / Math.PI));
        float var12 = (float)(Math.pow(A().options.getMouseSensitivity().getValue(), 1.5) * 0.05F + 0.1F);
        float var13 = var12 * var12 * var12 * 1.2F;
        var10 -= var10 % var13;
        var11 -= var11 % (var13 * var12);
        return new Vec2f(var10, var11);
    }

    public static boolean a() {
        return !f_6K5ffhoh04.isEmpty();
    }

    public static long A(String string) {
        for (String var2 : (Iterable<String>)(Object)(d())) {
            String var3 = var2.toLowerCase();
            int var4 = var3.indexOf(string);
            if (var4 >= 0) {
                Matcher var5 = f_IzUArrWZn7.matcher(var2.substring(var4 + string.length()));
                if (var5.find()) {
                    String var6 = var5.group(1).replaceAll("[^0-9]", "");
                    if (!var6.isEmpty()) {
                        try {
                            return Long.parseLong(var6);
                        } catch (NumberFormatException var8) {
                        }
                    }
                }
            }
        }

        return -1L;
    }

    public static MinecraftClient A() {
        return MinecraftClient.getInstance();
    }

    public static void b(String string) {
        if (A().player != null && string != null) {
            MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(net.minecraft.text.Text.literal(string));

        }
    }

    public static boolean b() {
        try {
            long var0 = A().getWindow().getHandle();
            if (GLFW.glfwGetWindowAttrib(var0, 131074) != 0) {
                return true;
            }
        } catch (Throwable var2) {
        }

        return !A().isWindowFocused();
    }

    public static String a(String string, Set set) {
        if (string.startsWith("SELLMINE_")) {
            return set.contains("SELLMINE_OPEN") ? "SELLMINE_OPEN" : null;
        }

        if (string.endsWith("_GLASS")) {
            return set.contains("HOLD_GLASS") ? "HOLD_GLASS" : null;
        }

        if (string.equals("BUY_MORE")) {
            for (String var12 : new String[]{"SEARCH_GOLD", "SEARCH_WHEAT"}) {
                if (set.contains(var12)) {
                    return var12;
                }
            }

            return null;
        } else {
            for (String var5 : new String[]{"CLICK_", "CONFIRM_", "WAIT_BUY_", "BUY_MORE_", "BUY_"}) {
                if (string.startsWith(var5)) {
                    String var6 = "SEARCH_" + string.substring(var5.length());
                    return set.contains(var6) ? var6 : null;
                }
            }

            switch (string) {
                case "OPEN_TABLE":
                case "CRAFT_PLACE":
                case "CRAFT_FILL":
                case "DROP_GOLDEN_APPLES":
                case "CRAFT_PLANKS":
                case "PLACE_SHIELD":
                case "FILL_INV":
                    return set.contains("OPEN_TABLE") ? "OPEN_TABLE" : null;
                case "INV_OPEN":
                case "INV_PLACE":
                case "INV_FILL":
                    return "INV_OPEN";
                case "CRAFT_POWDER_OPEN":
                case "CRAFT_POWDER":
                    return "CRAFT_POWDER_OPEN";
                default:
                    return null;
            }
        }
    }

    public static String B(String string) {
        String var1 = Formatting.strip(string);
        return var1 == null ? "" : var1;
    }

    public static boolean a(BlockPos blockPos) {
        if (A().world == null) {
            return false;
        }

        BlockState var1 = A().world.getBlockState(blockPos);
        return var1.isSolid() && !var1.getCollisionShape(A().world, blockPos).isEmpty();
    }

    public static int B() {
        for (String var1 : (Iterable<String>)(Object)(d())) {
            Matcher var2 = f_Z7WWpB7Km3.matcher(var1);
            if (var2.find()) {
                try {
                    return Integer.parseInt(var2.group(1));
                } catch (NumberFormatException var4) {
                }
            }
        }

        return -1;
    }

    public static void c(String string) {
    }

    public static BlockHitResult a(BlockPos blockPos, double d) {
        if (A().player != null && A().world != null) {
            Vec3d var3 = A().player.getEyePos();
            double[] var4 = new double[]{0.5, 0.2, 0.8};
            BlockHitResult var5 = null;
            double var6 = Double.MAX_VALUE;

            for (double var11 : var4) {
                for (double var16 : var4) {
                    for (double var21 : var4) {
                        Vec3d var23 = new Vec3d(blockPos.getX() + var11, blockPos.getY() + var16, blockPos.getZ() + var21);
                        double var24 = var3.squaredDistanceTo(var23);
                        if (!(var24 > (d + 0.5) * (d + 0.5))) {
                            BlockHitResult var26 = A().world.raycast(new RaycastContext(var3, var23, ShapeType.OUTLINE, FluidHandling.NONE, A().player));
                            if (var26 instanceof BlockHitResult var27 && var26.getType() == Type.BLOCK && var27.getBlockPos().equals(blockPos)) {
                                double var28 = var3.squaredDistanceTo(var27.getPos());
                                if (var28 <= d * d && var28 < var6) {
                                    var6 = var28;
                                    var5 = var27;
                                }
                            }
                        }
                    }
                }
            }

            return var5;
        } else {
            return null;
        }
    }

    public static void c() {

        f_6K5ffhoh04.clear();
        f_ldbdDwM8eG = 0L;
        f_h0KnZkrjsz = null;
        f_kxyV8osLJ5 = 0;
    }

    public static List C() {
        ArrayList var0 = new ArrayList(4);
        if (A().player == null) {
            return var0;
        }

        var0.add(A().player.getEquippedStack(EquipmentSlot.HEAD));
        var0.add(A().player.getEquippedStack(EquipmentSlot.CHEST));
        var0.add(A().player.getEquippedStack(EquipmentSlot.LEGS));
        var0.add(A().player.getEquippedStack(EquipmentSlot.FEET));
        return var0;
    }

    public static BlockPos a(float f, Block block) {
        if (A().player != null && A().world != null) {
            int var2 = (int)Math.ceil(f);
            BlockPos var3 = A().player.getBlockPos();
            BlockPos var4 = null;
            double var5 = Double.MAX_VALUE;

            for (BlockPos var8 : BlockPos.iterate(var3.add(-var2, -var2, -var2), var3.add(var2, var2, var2))) {
                if (A().world.getBlockState(var8).getBlock() == block) {
                    double var9 = A().player.squaredDistanceTo(var8.getX() + 0.5, var8.getY() + 0.5, var8.getZ() + 0.5);
                    if (var9 <= f * f && var9 < var5) {
                        var5 = var9;
                        var4 = var8.toImmutable();
                    }
                }
            }

            return var4;
        } else {
            return null;
        }
    }

    public static int A(BlockPos blockPos) {
        BlockHitResult var1 = a(blockPos, 4.0);
        if (var1 == null) {
            f_2Ct6lxcakY = null;
            return -1;
        }

        Vec2f var2 = a(var1.getPos());
        Bp0416 var3 = Bp0416.c();
        if (var3 != null) {
            var3.C(var2.x, var2.y);
        }

        int var4 = A().player.age;
        if (blockPos.equals(f_2Ct6lxcakY) && var4 - f_EzC7Me9Ijc <= 3 && var4 != f_EzC7Me9Ijc) {
            f_2Ct6lxcakY = null;
            A().interactionManager.interactBlock(A().player, Hand.MAIN_HAND, var1);
            A().player.swingHand(Hand.MAIN_HAND);
            return 0;
        } else {
            f_2Ct6lxcakY = blockPos.toImmutable();
            f_EzC7Me9Ijc = var4;
            return 1;
        }
    }

    public static void C(String string) {
        if (A().player != null && A().player.networkHandler != null && string != null) {
            if (!f_6K5ffhoh04.contains(string)) {
                f_6K5ffhoh04.addLast(string);
            }

            D();
        }
    }

    public static List d() {
        ArrayList var0 = new ArrayList();
        if (A().world == null) {
            return var0;
        }

        Scoreboard var1 = A().world.getScoreboard();
        ScoreboardObjective var2 = var1.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (var2 == null) {
            return var0;
        }

        var0.add(B(var2.getDisplayName().getString()));

        for (ScoreboardEntry var4 : var1.getScoreboardEntries(var2)) {
            if (!var4.hidden()) {
                Team var5 = var1.getScoreHolderTeam(var4.owner());
                String var6 = (var5 != null ? var5.getPrefix().getString() : "") + var4.name().getString() + (var5 != null ? var5.getSuffix().getString() : "");
                var0.add(B(var6));
            }
        }

        return var0;
    }

    public static boolean a(Block block, TagKey tagKey) {
        return block.getDefaultState().isIn(tagKey);
    }

    public static void D() {
        if (!f_6K5ffhoh04.isEmpty() && A().player != null && A().player.networkHandler != null) {
            long var0 = System.currentTimeMillis();
            if (var0 >= f_ldbdDwM8eG && var0 - f_bS1yljYa4p >= 600L) {
                String var2 = (String)f_6K5ffhoh04.pollFirst();
                if (!var2.equals(f_h0KnZkrjsz)) {
                    f_kxyV8osLJ5 = 0;
                }

                f_h0KnZkrjsz = var2;
                f_bS1yljYa4p = var0;
                if (var2.startsWith("/")) {
                    String var3 = var2.substring(1);
                    if (true) {
                        A().player.networkHandler.sendChatCommand(var3);
                    }
                } else if (true) {
                    A().player.networkHandler.sendChatMessage(var2);
                }
            }
        }
    }
}

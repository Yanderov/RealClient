package realclient.module.impl.player.autobp;


import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class Bp0022 {
    public static String f_flduSjPRzl = "загрузка";

    public static boolean a(String string) {
        return string != null && !string.isEmpty()
            ? (string.contains("уже был куплен") || string.contains("уже купили") || string.contains("куплен другим"))
                && (string.contains("деньги") || string.contains("возвращ") || string.contains("маркет"))
            : false;
    }

    public static String A(String string) {
        String var1 = Formatting.strip(string);
        return var1 == null ? "" : var1.replaceAll("§[0-9a-fk-or]", "");
    }

    public static boolean a(ItemStack itemStack) {
        if (itemStack != null && !itemStack.isEmpty() && !b(itemStack)) {
            String var1 = B(itemStack).toLowerCase();
            return A(itemStack) || Bp0271.F(var1) || var1.contains("итого") || var1.contains("товар по") || var1.contains("товаров по");
        } else {
            return false;
        }
    }

    public static boolean A(ItemStack itemStack) {
        if (itemStack != null && !itemStack.isEmpty()) {
            String var1 = B(itemStack).toLowerCase();
            if (var1.contains("загрузка")) {
                return false;
            } else {
                return Bp0271.F(var1)
                    ? false
                    : var1.contains("нажмите, чтобы купить")
                        || var1.contains("нажмите для покупки")
                        || var1.contains("нажмите лкм")
                        || var1.contains("click to buy")
                        || var1.contains("купить") && var1.contains("нажмите");
            }
        } else {
            return false;
        }
    }

    public static boolean b(ItemStack itemStack) {
        return itemStack != null && !itemStack.isEmpty() ? B(itemStack).toLowerCase().contains("загрузка") : true;
    }

    public static String B(ItemStack itemStack) {
        StringBuilder var1 = new StringBuilder();

        for (Text var3 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            var1.append(A(var3.getString())).append(' ');
        }

        return var1.toString();
    }

}

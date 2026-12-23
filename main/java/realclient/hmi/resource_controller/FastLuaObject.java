package realclient.hmi.resource_controller;

import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.client.util.math.MatrixStack;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.lib.jse.CoerceJavaToLua;
import org.luaj.vm2.lib.jse.CoerceLuaToJava;

/**
 * Быстрая замена CoerceJavaToLua.coerce(obj) для «горячих» оболочек скриптов (M, I, P, Items, Tags).
 * Userdata LuaJ при каждом вызове метода из Lua ищет его в HashMap по LuaString (с коллизиями) и подбирает перегрузку;
 * здесь методы лежат в обычной Lua-таблице (быстрый поиск по интернированной строке), а перегрузка выбирается по числу аргументов.
 * Для неоднозначных перегрузок (одинаковое число аргументов) вызов делегируется исходному userdata, поведение не меняется.
 * Синтаксис скриптов тот же: {@code M:rotateX(matrices, 10)}.
 */
final class FastLuaObject {
    private FastLuaObject() {
    }

    static LuaValue of(Object instance) {
        LuaValue userdata = CoerceJavaToLua.coerce(instance);
        LuaTable table = new LuaTable();
        Map<String, List<Method>> byName = new LinkedHashMap<>();
        for (Method method : instance.getClass().getMethods()) {
            if (method.getDeclaringClass() == Object.class || Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            byName.computeIfAbsent(method.getName(), key -> new ArrayList<>()).add(method);
        }
        for (Map.Entry<String, List<Method>> entry : byName.entrySet()) {
            table.set(entry.getKey(), new Fast(instance, userdata, entry.getKey(), entry.getValue()));
        }
        return table;
    }

    /** (double,double,double) -> double без рефлексии (M:clamp, M:lerp). */
    interface D3 {
        double apply(double a, double b, double c);
    }

    /** (MatrixStack,double) -> void без рефлексии (M:moveX/rotateX/...). */
    interface MatD {
        void apply(MatrixStack matrices, double amount);
    }

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /** Пара «объект -> его Lua-оболочка»: хранится целиком, чтобы чтение из другого потока не видело рассогласованную пару. */
    private record Wrapped(Object key, LuaValue value) {
    }

    private static final Wrapped[] WRAPPED = new Wrapped[512];
    private static final Wrapped[] STRINGS = new Wrapped[256];

    private static int slot(Object key, int size) {
        return (System.identityHashCode(key) * 0x9E3779B1) >>> 23 & (size - 1);
    }

    /** CoerceJavaToLua.coerce с кэшем по идентичности: Items/Tags/ItemStack/строки возвращаются скриптам каждый кадр. */
    static LuaValue wrap(Object value) {
        if (value == null) {
            return LuaValue.NIL;
        }
        if (value instanceof Boolean flag) {
            return LuaValue.valueOf(flag.booleanValue());
        }
        if (value instanceof Double number) {
            return LuaValue.valueOf(number.doubleValue());
        }
        if (value instanceof Integer number) {
            return LuaValue.valueOf(number.intValue());
        }
        if (value instanceof Float number) {
            return LuaValue.valueOf(number.doubleValue());
        }
        Wrapped[] cache = value instanceof String ? STRINGS : WRAPPED;
        int index = slot(value, cache.length);
        Wrapped entry = cache[index];
        if (entry != null && entry.key == value) {
            return entry.value;
        }
        LuaValue lua = CoerceJavaToLua.coerce(value);
        cache[index] = new Wrapped(value, lua);
        return lua;
    }

    private static final Wrapped[] JAVA_STRINGS = new Wrapped[256];

    /** LuaString -> String; строковые константы скрипта — это одни и те же объекты, поэтому кэш по идентичности почти всегда попадает. */
    private static String javaString(LuaValue arg) {
        if (arg.isnil()) {
            return null;
        }
        if (!arg.isstring()) {
            return arg.tojstring();
        }
        int index = slot(arg, JAVA_STRINGS.length);
        Wrapped entry = JAVA_STRINGS[index];
        if (entry != null && entry.key == arg) {
            return (String) ((org.luaj.vm2.LuaUserdata) entry.value).m_instance;
        }
        String text = arg.tojstring();
        JAVA_STRINGS[index] = new Wrapped(arg, new org.luaj.vm2.LuaUserdata(text));
        return text;
    }

    private static <T> T makeBinding(Class<T> iface, String name, Method method, Object instance, MethodType erased, MethodType instantiated) {
        try {
            MethodHandle target = LOOKUP.unreflect(method);
            java.lang.invoke.CallSite site = LambdaMetafactory.metafactory(LOOKUP, name,
                    MethodType.methodType(iface, instance.getClass()), erased, target, instantiated);
            return iface.cast(site.getTarget().invoke(instance));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final class Fast extends VarArgFunction {
        private final Object instance;
        private final LuaValue userdata;
        private final String name;
        private final Method[] byArity;
        private final Class<?>[][] parameterTypes;
        private final boolean[] voidReturn;
        private DoubleUnaryOperator d1;
        private D3 d3;
        private MatD md;

        Fast(Object instance, LuaValue userdata, String name, List<Method> methods) {
            this.instance = instance;
            this.userdata = userdata;
            this.name = name;
            int max = 0;
            for (Method method : methods) {
                max = Math.max(max, method.getParameterCount());
            }
            this.byArity = new Method[max + 1];
            this.parameterTypes = new Class<?>[max + 1][];
            this.voidReturn = new boolean[max + 1];
            boolean[] ambiguous = new boolean[max + 1];
            for (Method method : methods) {
                int count = method.getParameterCount();
                if (method.isVarArgs()) {
                    ambiguous[count] = true;
                }
                if (this.byArity[count] != null) {
                    ambiguous[count] = true;
                }
                this.byArity[count] = method;
            }
            for (int i = 0; i <= max; i++) {
                if (ambiguous[i]) {
                    this.byArity[i] = null;
                } else if (this.byArity[i] != null) {
                    this.byArity[i].setAccessible(true);
                    this.parameterTypes[i] = this.byArity[i].getParameterTypes();
                    this.voidReturn[i] = this.byArity[i].getReturnType() == void.class;
                }
            }
            this.initNative();
        }

        private void initNative() {
            Method m1 = this.byArity.length > 1 ? this.byArity[1] : null;
            if (m1 != null && m1.getReturnType() == double.class && m1.getParameterTypes()[0] == double.class) {
                this.d1 = makeBinding(DoubleUnaryOperator.class, "applyAsDouble", m1, this.instance,
                        MethodType.methodType(double.class, double.class), MethodType.methodType(double.class, double.class));
            }
            Method m3 = this.byArity.length > 3 ? this.byArity[3] : null;
            if (m3 != null && m3.getReturnType() == double.class && m3.getParameterTypes()[0] == double.class
                    && m3.getParameterTypes()[1] == double.class && m3.getParameterTypes()[2] == double.class) {
                this.d3 = makeBinding(D3.class, "apply", m3, this.instance,
                        MethodType.methodType(double.class, double.class, double.class, double.class),
                        MethodType.methodType(double.class, double.class, double.class, double.class));
            }
            Method m2 = this.byArity.length > 2 ? this.byArity[2] : null;
            if (m2 != null && m2.getReturnType() == void.class && m2.getParameterTypes()[0] == MatrixStack.class
                    && m2.getParameterTypes()[1] == double.class) {
                this.md = makeBinding(MatD.class, "apply", m2, this.instance,
                        MethodType.methodType(void.class, MatrixStack.class, double.class),
                        MethodType.methodType(void.class, MatrixStack.class, double.class));
            }
        }

        @Override
        public LuaValue call(LuaValue self, LuaValue x) {
            if (this.d1 != null && x.isnumber()) {
                return LuaValue.valueOf(this.d1.applyAsDouble(x.todouble()));
            }
            return this.invoke(LuaValue.varargsOf(self, x)).arg1();
        }

        @Override
        public LuaValue call(LuaValue self, LuaValue a, LuaValue b) {
            if (this.md != null && b.isnumber() && a.touserdata() instanceof MatrixStack stack) {
                this.md.apply(stack, b.todouble());
                return LuaValue.NIL;
            }
            return this.invoke(LuaValue.varargsOf(self, a, b)).arg1();
        }

        @Override
        public Varargs invoke(Varargs args) {
            int count = args.narg() - 1;
            if (count == 3 && this.d3 != null) {
                LuaValue a = args.arg(2);
                LuaValue b = args.arg(3);
                LuaValue c = args.arg(4);
                if (a.isnumber() && b.isnumber() && c.isnumber()) {
                    return LuaValue.valueOf(this.d3.apply(a.todouble(), b.todouble(), c.todouble()));
                }
            }
            Method method = count >= 0 && count < this.byArity.length ? this.byArity[count] : null;
            if (method == null) {
                return this.userdata.get(this.name).invoke(LuaValue.varargsOf(this.userdata, args.subargs(2)));
            }
            Class<?>[] types = this.parameterTypes[count];
            Object[] values = new Object[count];
            for (int i = 0; i < count; i++) {
                LuaValue arg = args.arg(i + 2);
                Class<?> type = types[i];
                if (type == double.class) {
                    values[i] = arg.checkdouble();
                } else if (type == float.class) {
                    values[i] = (float) arg.checkdouble();
                } else if (type == int.class) {
                    values[i] = arg.checkint();
                } else if (type == boolean.class) {
                    values[i] = arg.toboolean();
                } else if (type == String.class) {
                    values[i] = javaString(arg);
                } else if (arg.isnil()) {
                    values[i] = null;
                } else {
                    Object direct = arg.touserdata(type);
                    values[i] = direct != null ? direct : CoerceLuaToJava.coerce(arg, type);
                }
            }
            try {
                Object result = method.invoke(this.instance, values);
                return this.voidReturn[count] ? LuaValue.NONE : wrap(result);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                throw new LuaError(cause);
            } catch (IllegalAccessException | IllegalArgumentException e) {
                throw new LuaError(e);
            }
        }
    }
}

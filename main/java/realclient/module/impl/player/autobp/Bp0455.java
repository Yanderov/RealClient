package realclient.module.impl.player.autobp;


public class Bp0455 {
    public long f_T3d23BkzN6;

    public long a() {
        return System.currentTimeMillis() - this.f_T3d23BkzN6;
    }

    public boolean a(long l) {
        return this.a() >= l;
    }

    public Bp0455() {
        this.b();
    }

    public static Bp0455 A() {
        return new Bp0455();
    }

    public void b() {
        this.f_T3d23BkzN6 = System.currentTimeMillis();
    }

    public boolean A(long l) {
        boolean var3 = this.a() - l >= 0L;
        if (var3) {
            this.b();
        }

        return var3;
    }

    public boolean a(long l, boolean bl) {
        boolean var4 = this.a() >= l;
        if (var4 && bl) {
            this.b();
        }

        return var4;
    }

    public boolean B() {
        return this.f_T3d23BkzN6 != 0L;
    }

    public boolean a(double d) {
        return this.a() >= d;
    }

}

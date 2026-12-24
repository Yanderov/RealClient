package realclient.module.impl.player.autobp;


public class Bp0350 {
    public long f_CJblhmw7XS = System.currentTimeMillis();

    public boolean a(long l) {
        return System.currentTimeMillis() - this.f_CJblhmw7XS > l;
    }

    public boolean A(long l) {
        return System.currentTimeMillis() - this.f_CJblhmw7XS > l;
    }

    public boolean a(long l, boolean bl) {
        if (System.currentTimeMillis() - this.f_CJblhmw7XS > l) {
            if (bl) {
                this.b();
            }

            return true;
        } else {
            return false;
        }
    }

    public void b(long l) {
        this.f_CJblhmw7XS = l;
    }

    public long a() {
        return System.currentTimeMillis() - this.f_CJblhmw7XS;
    }

    public void A() {
        this.f_CJblhmw7XS = System.currentTimeMillis();
    }

    public void b() {
        this.f_CJblhmw7XS = System.currentTimeMillis();
    }

    public long B() {
        return this.f_CJblhmw7XS;
    }

}

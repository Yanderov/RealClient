package realclient.utils.math;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.utils.MathHelper;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easing;

public class ScrollUtil {
    private float target;
    private float scroll;
    private float max;
    private float speed = 10F;
    private boolean enabled;
    private float barHeight;
    private float fadeAlpha;
    private static final float SCROLL_MULTIPLIER = 10.0F;
    private static final float SMOOTHING = 0.08F;
    private final Animation2 scrollAnimation = new Animation2();
    private double animationDuration;
    private Easing scrollEasing;

    public void update() {
        float clampedTarget = Math.min(Math.max(target, max), 0);
        if (clampedTarget != target) {
            target = clampedTarget;
            animateToTarget();
        }

        if (usesEasingAnimation()) {
            scrollAnimation.update();
            scroll = scrollAnimation.get();
        } else {
            scroll = scroll + (target - scroll) * SMOOTHING;
        }
        float targetFade = enabled ? 1.0F : 0.0F;
        fadeAlpha = fadeAlpha + (targetFade - fadeAlpha) * 0.15F;
    }

    public void handleScroll(double scrollY) {
        if (this.enabled) {
            float wheel = (float) scrollY * speed;
            float nextTarget = Math.min(Math.max(target + wheel, max), 0);
            if (nextTarget != target) {
                target = nextTarget;
                animateToTarget();
            }
        }
    }

    public void setMax(float max, float height) {
        this.max = -max + height;
    }

    public float getScroll() {
        return scroll;
    }

    public void setScroll(float scroll) {
        this.scroll = scroll;
        this.target = scroll;
        this.scrollAnimation.set(scroll);
    }

    public void setSpeed(float speed) {
        this.speed = speed;
    }

    public ScrollUtil setAnimation(double duration, Easing easing) {
        this.animationDuration = Math.max(0.0, duration);
        this.scrollEasing = easing;
        this.scrollAnimation.set(scroll);
        return this;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void reset() {
        this.scroll = 0;
        this.target = 0;
        this.scrollAnimation.set(0);
    }

    private boolean usesEasingAnimation() {
        return scrollEasing != null && animationDuration > 0.0;
    }

    private void animateToTarget() {
        if (!usesEasingAnimation()) return;
        scrollAnimation.update();
        scroll = scrollAnimation.get();
        scrollAnimation.run(target, animationDuration, scrollEasing);
    }

    public void render(Renderer2D renderer2D, float x, float y, float width, float height, float alpha) {
        if (!(this.max >= 0.0F) && fadeAlpha > 0.01F) {
           float percentage = this.max != 0.0F ? this.scroll / this.max : 0.0F;
           float targetBarHeight = height - this.max / (this.max - height) * height;
           this.barHeight = MathHelper.interpolate(targetBarHeight, this.barHeight, 0.9F);
           boolean allowed = this.barHeight < height && this.barHeight > 0.0F;
           if (allowed) {
              float scrollY = y + height * percentage - this.barHeight * percentage;
              float combinedAlpha = alpha * fadeAlpha;
              int mainColor = Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1),
                    (int) MathHelper.clamp(255.0F * combinedAlpha, 0.0F, 255.0F));
              int mainColor20 = Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1),
                    (int) MathHelper.clamp(20.0F * combinedAlpha, 0.0F, 20.0F));
              renderer2D.rect(x, y, width, height, mainColor20);
              renderer2D.rect(x, scrollY, width, this.barHeight, 1.0F, mainColor);
           }
        }
    }
}

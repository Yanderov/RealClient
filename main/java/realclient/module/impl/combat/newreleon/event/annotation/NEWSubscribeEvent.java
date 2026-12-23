package realclient.module.impl.combat.newreleon.event.annotation;

import realclient.module.impl.combat.newreleon.event.types.NEWEventPriority;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface NEWSubscribeEvent {
    NEWEventPriority priority() default NEWEventPriority.NORMAL;

    boolean receiveCancelled() default false;
}

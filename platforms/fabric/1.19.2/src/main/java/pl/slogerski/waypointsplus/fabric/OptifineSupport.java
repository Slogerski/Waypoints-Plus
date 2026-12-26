package pl.slogerski.waypointsplus.fabric;

import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

final class OptifineSupport {
    private static boolean installed, resolved, failed;
    private static MethodHandle active, shadow;

    private OptifineSupport() { }

    static void initialize(boolean available) {
        installed = available;
    }

    static boolean active() {
        if (!installed || failed) return false;
        try {
            if (!resolved) {
                var lookup = MethodHandles.publicLookup();
                Class<?> config = Class.forName("net.optifine.Config");
                Class<?> shaders = Class.forName("net.optifine.shaders.Shaders");
                active = lookup.findStatic(config, "isShaders", MethodType.methodType(boolean.class));
                shadow = lookup.findStaticGetter(shaders, "isShadowPass", boolean.class);
                resolved = true;
            }
            return (boolean) active.invokeExact();
        } catch (Throwable failure) {
            return unavailable(failure);
        }
    }

    static boolean shadowPass() {
        if (!resolved || failed) return false;
        try {
            return (boolean) shadow.invokeExact();
        } catch (Throwable failure) {
            return unavailable(failure);
        }
    }

    private static boolean unavailable(Throwable failure) {
        if (failure instanceof Error error && !(error instanceof LinkageError)) throw error;
        failed = true;
        active = shadow = null;
        LoggerFactory.getLogger("Waypoints Plus").warn("OptiFine compatibility unavailable", failure);
        return false;
    }
}

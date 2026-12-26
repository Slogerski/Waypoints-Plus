package pl.slogerski.waypointsplus.fabric;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

final class IrisSupport {
    private static boolean installed, resolved, failed;
    private static MethodHandle active, shadow;

    private IrisSupport() { }

    static void initialize() {
        installed = FabricLoader.getInstance().isModLoaded("iris");
    }

    static boolean installed() { return installed; }

    static boolean active() {
        if (!installed || failed) return false;
        try {
            if (!resolved) {
                Class<?> api;
                try { api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"); }
                catch (ClassNotFoundException legacy) { api = Class.forName("net.coderbot.iris.api.v0.IrisApi"); }
                var lookup = MethodHandles.publicLookup();
                Object instance = lookup.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
                active = lookup.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
                shadow = lookup.findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class)).bindTo(instance);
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

    static void renderFailure(Throwable failure) {
        unavailable(failure);
    }

    private static boolean unavailable(Throwable failure) {
        if (failure instanceof Error error && !(error instanceof LinkageError)) throw error;
        failed = true;
        active = shadow = null;
        LoggerFactory.getLogger("Waypoints Plus").warn("Iris compatibility unavailable", failure);
        return false;
    }
}

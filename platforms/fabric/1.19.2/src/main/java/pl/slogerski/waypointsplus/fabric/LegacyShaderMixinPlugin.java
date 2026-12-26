package pl.slogerski.waypointsplus.fabric;

import net.fabricmc.loader.api.FabricLoader;

public final class LegacyShaderMixinPlugin extends ShaderMixinPlugin {
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return super.shouldApplyMixin(targetClassName, mixinClassName)
                || FabricLoader.getInstance().isModLoaded("optifabric");
    }
}

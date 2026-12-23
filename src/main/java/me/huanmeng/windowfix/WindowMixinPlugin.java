package me.huanmeng.windowfix;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class WindowMixinPlugin implements IMixinConfigPlugin {
    private static final String OS_NAME = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    static final boolean WINDOWS = OS_NAME.startsWith("windows");
    private static final boolean MAC = OS_NAME.contains("mac") || OS_NAME.contains("darwin");

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!WINDOWS && !MAC) {
            return false;
        }
        /*? if (>= 26.1) {*/
        if (mixinClassName.endsWith(".GlfwPollInvoker")) {
            return false;
        }
        /*?}*/
        /*? if (< 26.3) {*/
        /*if (mixinClassName.endsWith(".SDLEventHandlerMixin")) {
            return false;
        }
        *//*?}*/
        return true;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}

package me.huanmeng.windowfix.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import me.huanmeng.windowfix.WindowEventLoop;
import org.spongepowered.asm.mixin.Mixin;
/*? if (>= 26.3) {*/
import com.mojang.blaze3d.platform.SDLEventHandler;
/*?}*/
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderSystem.class)
public abstract class RenderSystemMixin {
    /*? if (>= 26.3) {*/
    @Inject(method = {"pollEvents", "pumpEvents"}, at = @At("HEAD"), cancellable = true)
    private static void windowfix$avoidRecursivePoll(SDLEventHandler handler, CallbackInfo ci) {
        if (WindowEventLoop.isTrackingFrameRunning()) {
            ci.cancel();
        }
    }
    /*?} else {*/
    /*@Inject(method = "pollEvents", at = @At("HEAD"), cancellable = true)
    private static void windowfix$avoidRecursivePoll(CallbackInfo ci) {
        if (WindowEventLoop.isTrackingFrameRunning()
            /^? if (< 26.1) {^/
            || WindowEventLoop.isDeferringGlfwEvents()
            /^?}^/
        ) {
            ci.cancel();
        }
    }
    *//*?}*/
}

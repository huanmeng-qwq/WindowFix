package me.huanmeng.windowfix.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
/*? if (>= 26.3) {*/
import me.huanmeng.windowfix.MacMessageFix;
import com.mojang.blaze3d.platform.SDLEventHandler;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/*?}*/

@Mixin(RenderSystem.class)
public abstract class MacRenderSystemMixin {
    /*? if (>= 26.3) {*/
    @Inject(method = {"pollEvents", "pumpEvents"}, at = @At("HEAD"), cancellable = true)
    private static void windowfix$avoidRecursivePoll(SDLEventHandler handler, CallbackInfo ci) {
        if (MacMessageFix.isCocoaFrameRunning()) {
            ci.cancel();
        }
    }
    /*?}*/
}

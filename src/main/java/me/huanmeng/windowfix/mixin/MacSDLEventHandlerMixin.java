package me.huanmeng.windowfix.mixin;

import org.spongepowered.asm.mixin.Mixin;
/*? if (>= 26.3) {*/
import com.mojang.blaze3d.platform.SDLEventHandler;
import me.huanmeng.windowfix.MacMessageFix;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SDLEventHandler.class)
public abstract class MacSDLEventHandlerMixin {
    @Inject(method = {"pollEvents", "pumpEvents", "flushInputEvents"}, at = @At("HEAD"), cancellable = true)
    private void windowfix$avoidRecursiveEventPump(CallbackInfo ci) {
        if (MacMessageFix.isCocoaFrameRunning()) {
            ci.cancel();
        }
    }
}
/*?} else {*/
/*import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class MacSDLEventHandlerMixin {
}
*//*?}*/

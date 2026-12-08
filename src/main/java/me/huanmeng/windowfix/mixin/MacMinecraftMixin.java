package me.huanmeng.windowfix.mixin;

import me.huanmeng.windowfix.MacMessageFix;
import me.huanmeng.windowfix.Windowfix;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
/*? if (>= 26.3) {*/
import com.mojang.blaze3d.platform.SDLEventHandler;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
/*?}*/

@Mixin(Minecraft.class)
public abstract class MacMinecraftMixin {
    /*? if (>= 26.3) {*/
    @Shadow
    private void runTick(boolean advanceTime) {
        throw new AssertionError("Mixin shadow was not transformed");
    }

    // Only the top-level poll precedes a frame. Polls inside loading/teardown are not safe boundaries.
    @Redirect(method = "run", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/systems/RenderSystem;pollEvents(Lcom/mojang/blaze3d/platform/SDLEventHandler;)V"))
    private void windowfix$pollWithTrackingFrames(SDLEventHandler handler) {
        if (!Windowfix.isMac()) {
            RenderSystem.pollEvents(handler);
            return;
        }
        MacMessageFix.beginMainLoopPoll(() -> runTick(true));
        try {
            RenderSystem.pollEvents(handler);
        } finally {
            MacMessageFix.endMainLoopPoll();
        }
    }
    /*?}*/
}

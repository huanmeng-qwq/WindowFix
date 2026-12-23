package me.huanmeng.windowfix.mixin;

import me.huanmeng.windowfix.WindowEventLoop;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
/*? if (>= 26.3) {*/
import com.mojang.blaze3d.platform.SDLEventHandler;
/*?}*/
/*? if (< 26.1) {*/
/*import org.spongepowered.asm.mixin.Unique;
*//*?}*/
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class WindowEventLoopMixin {
    @Shadow
    private void runTick(boolean advanceTime) {
        throw new AssertionError("Mixin shadow was not transformed");
    }

    // Only the top-level poll precedes a frame. Polls inside loading/teardown are not safe boundaries.
    /*? if (>= 26.3) {*/
    @Redirect(method = "run", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/systems/RenderSystem;pollEvents(Lcom/mojang/blaze3d/platform/SDLEventHandler;)V"))
    private void windowfix$pollWithTrackingFrames(SDLEventHandler handler) {
        WindowEventLoop.poll(() -> RenderSystem.pollEvents(handler), () -> runTick(true));
    }
    /*?} else if (>= 26.1) {*/
    /*@Redirect(method = "run", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/systems/RenderSystem;pollEvents()V"))
    private void windowfix$pollWithTrackingFrames() {
        WindowEventLoop.poll(RenderSystem::pollEvents, () -> runTick(true));
    }
    *//*?} else {*/
    /*@Unique
    private int windowfix$deferredFrameLimit;

    @Redirect(method = "run", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"))
    private void windowfix$runFrame(Minecraft minecraft, boolean advanceTime) {
        if (!WindowEventLoop.canDriveTrackingFrames()) {
            runTick(advanceTime);
            return;
        }

        // These versions poll GLFW during buffer swaps and the frame limiter.
        // Drain events after runTick has finished, so native tracking can safely run a frame.
        windowfix$deferredFrameLimit = 0;
        WindowEventLoop.runWithDeferredGlfwEvents(() -> runTick(advanceTime));
        int frameLimit = windowfix$deferredFrameLimit;
        WindowEventLoop.poll(() -> {
            GlfwPollInvoker.windowfix$pollEvents();
            if (frameLimit > 0) {
                RenderSystem.limitDisplayFPS(frameLimit);
            }
        }, () -> runTick(advanceTime));
    }

    @Redirect(method = "runTick", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/systems/RenderSystem;limitDisplayFPS(I)V"))
    private void windowfix$deferFrameLimiter(int frameLimit) {
        if (WindowEventLoop.isDeferringGlfwEvents()) {
            windowfix$deferredFrameLimit = frameLimit;
        } else if (!WindowEventLoop.isTrackingFrameRunning()) {
            RenderSystem.limitDisplayFPS(frameLimit);
        }
    }
    *//*?}*/
}

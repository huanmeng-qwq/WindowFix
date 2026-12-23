package me.huanmeng.windowfix.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
/*? if (< 26.1) {*/
/*import org.spongepowered.asm.mixin.gen.Invoker;
*//*?}*/

@Mixin(RenderSystem.class)
public interface GlfwPollInvoker {
    /*? if (< 26.1) {*/
    /*@Invoker("pollEvents")
    static void windowfix$pollEvents() {
        throw new AssertionError("Mixin invoker was not transformed");
    }
    *//*?}*/
}

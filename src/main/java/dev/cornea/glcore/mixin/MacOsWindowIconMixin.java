package dev.cornea.glcore.mixin;

import com.mojang.blaze3d.platform.Window;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips {@link Window#setIcon} on macOS, where LWJGL 3.3.1 raises
 * GLFW error 65548 ("Cocoa: Regular windows do not have icons on macOS").
 * Mirrors Mojang's fix in MC 1.18+; makes no OpenGL or rendering changes.
 */
@Mixin(Window.class)
public final class MacOsWindowIconMixin {
    @Inject(method = "setIcon", at = @At("HEAD"), cancellable = true)
    private void cornea$skipUnsupportedMacOsIcon(InputStream icon16, InputStream icon32, CallbackInfo ci) {
        if (Minecraft.ON_OSX) {
            ci.cancel();
        }
    }
}

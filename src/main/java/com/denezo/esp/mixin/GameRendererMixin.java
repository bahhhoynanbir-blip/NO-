package com.denezo.esp.mixin;

import com.denezo.esp.Extras;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.GameRenderer;

/**
 * FOV değiştirici ve zoom. Yalnızca dönüş değerini ölçekler; hedef bulunamazsa (require = 0) sessizce atlanır,
 * oyun açılışı bozulmaz. Dönüş tipi float veya double olabilir, ikisi de desteklenir.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void denezoesp$fov(CallbackInfoReturnable cir) {
        double k = Extras.fovScale();
        if (k == 1.0) return;
        Object v = cir.getReturnValue();
        if (v instanceof Float f) cir.setReturnValue((float) (f * k));
        else if (v instanceof Double d) cir.setReturnValue(d * k);
    }
}

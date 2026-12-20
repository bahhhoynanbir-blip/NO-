package com.denezo.esp.mixin;

import com.denezo.esp.Extras;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.LivingEntity;

/** El (vuruş) animasyon hızı: yalnızca kendi oyuncunun animasyon süresini değiştirir, sunucuya etkisi yoktur. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true, require = 0)
    private void denezoesp$swing(CallbackInfoReturnable cir) {
        if (!Extras.isLocalPlayer((Object) this)) return;
        Object v = cir.getReturnValue();
        if (v instanceof Integer i) cir.setReturnValue(Extras.swingDuration(i));
    }
}

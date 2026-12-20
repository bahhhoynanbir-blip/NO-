package com.denezo.esp.mixin;

import com.denezo.esp.Extras;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.entity.HumanoidArm;

/**
 * View model: elindeki eşyanın boyutu, konumu ve eğimi. Yalnızca birinci şahıs çizimini etkiler,
 * sunucuya hiçbir şey gitmez. Ayrı bir mixin ayar dosyasındadır ve zorunlu değildir:
 * hedef metot bu sürümde farklıysa bu ek atlanır, oyun ve diğer özellikler çalışmaya devam eder.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class HeldItemMixin {
    @Inject(method = "applyItemArmTransform", at = @At("TAIL"), require = 0)
    private void denezoesp$viewmodel(PoseStack pose, HumanoidArm arm, float equip, CallbackInfo ci) {
        if (!Extras.viewModelOn()) return;
        float side = arm == HumanoidArm.RIGHT ? 1f : -1f;
        pose.translate(Extras.vmX() * side, Extras.vmY(), Extras.vmZ());
        float rot = Extras.vmRot();
        if (rot != 0f) pose.mulPose(Axis.ZP.rotationDegrees(rot * side));
        float s = Extras.vmScale();
        if (s != 1f) pose.scale(s, s, s);
    }
}

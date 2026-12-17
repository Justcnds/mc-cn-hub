package com.cnhub.shell.mixin;

import com.cnhub.shell.EmfPaperdollGuard;
import net.minecraft.class_1309;
import net.minecraft.class_332;
import net.minecraft.class_490;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Temporarily locks Inventory/Creative paperdoll entity rendering to vanilla pose
 * during drawEntity so EMF player animation packs (FA+Player) cannot twitch in GUI.
 */
@Mixin(value = class_490.class, remap = false)
public abstract class InventoryPaperdollEmfMixin {
    @Unique
    private static final ThreadLocal<Object> CNHUB_LOCKED_EMF = new ThreadLocal<>();

    @Inject(
            method = "method_48472(Lnet/minecraft/class_332;FFILorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/class_1309;)V",
            at = @At("HEAD")
    )
    private static void cnhub$beforeDrawPaperdoll(
            class_332 ctx, float x, float y, int size, Vector3f offset,
            Quaternionf q1, Quaternionf q2, class_1309 entity, CallbackInfo ci
    ) {
        CNHUB_LOCKED_EMF.set(EmfPaperdollGuard.enter(entity));
    }

    @Inject(
            method = "method_48472(Lnet/minecraft/class_332;FFILorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/class_1309;)V",
            at = @At("RETURN")
    )
    private static void cnhub$afterDrawPaperdoll(
            class_332 ctx, float x, float y, int size, Vector3f offset,
            Quaternionf q1, Quaternionf q2, class_1309 entity, CallbackInfo ci
    ) {
        Object locked = CNHUB_LOCKED_EMF.get();
        CNHUB_LOCKED_EMF.remove();
        EmfPaperdollGuard.exit(locked);
    }
}

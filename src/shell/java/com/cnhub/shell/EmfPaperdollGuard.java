package com.cnhub.shell;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_1297;
import net.minecraft.class_1309;

import java.lang.reflect.Method;

/**
 * Prevents Entity Model Features (EMF) custom player physics/inertia animations
 * (such as FA+Player) from glitching and twitching the player's head inside
 * Inventory / Creative Inventory GUI paperdoll previews, while preserving full
 * EMF animations everywhere in the 3D world.
 */
public final class EmfPaperdollGuard {
    private static boolean initialized = false;
    private static boolean available = false;
    private static Method mEmfEntityOf;
    private static Method mLockVanilla;
    private static Method mUnlockVanilla;

    private EmfPaperdollGuard() {}

    private static synchronized void initIfNeeded() {
        if (initialized) return;
        initialized = true;
        if (!FabricLoader.getInstance().isModLoaded("entity_model_features")) {
            return;
        }
        try {
            Class<?> apiCls = Class.forName("traben.entity_model_features.EMFAnimationApi");
            Class<?> emfEntityCls = Class.forName("traben.entity_model_features.utils.EMFEntity");
            mEmfEntityOf = apiCls.getMethod("emfEntityOf", class_1297.class);
            mLockVanilla = apiCls.getMethod("lockEntityToVanillaModel", emfEntityCls);
            mUnlockVanilla = apiCls.getMethod("unlockEntityToVanillaModel", emfEntityCls);
            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
    }

    public static Object enter(class_1309 entity) {
        if (entity == null) return null;
        if (!initialized) initIfNeeded();
        if (!available) return null;
        try {
            Object emfEntity = mEmfEntityOf.invoke(null, entity);
            if (emfEntity != null) {
                mLockVanilla.invoke(null, emfEntity);
                return emfEntity;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static void exit(Object emfEntity) {
        if (emfEntity == null || !available) return;
        try {
            mUnlockVanilla.invoke(null, emfEntity);
        } catch (Throwable ignored) {}
    }
}

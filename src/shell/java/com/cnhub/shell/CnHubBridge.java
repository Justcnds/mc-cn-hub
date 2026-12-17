package com.cnhub.shell;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.class_1792;
import net.minecraft.class_2540;
import net.minecraft.class_2960;
import net.minecraft.class_304;
import net.minecraft.class_310;
import net.minecraft.class_3222;
import net.minecraft.class_437;
import net.minecraft.server.MinecraftServer;

import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class CnHubBridge {
    public static final String MOD_ID = "cnhub";
    public static final class_2960 S2C_STATES = new class_2960(MOD_ID, "s2c_states");
    public static final class_2960 S2C_RELOAD = new class_2960(MOD_ID, "s2c_reload");
    public static final class_2960 S2C_OPEN_UI = new class_2960(MOD_ID, "s2c_open_ui");
    public static final class_2960 C2S_ACTION = new class_2960(MOD_ID, "c2s_action");

    public static class_1792 HUB_EMBLEM;
    public static class_304 KEY_OPEN_HUB;

    public static volatile MinecraftServer LAST_SERVER;
    private static volatile CnHubHotEngine ENGINE;
    private static volatile ChildFirstHotLoader ACTIVE_LOADER;
    private static volatile String LAST_HOT_JAR_PATH;

    private CnHubBridge() {}

    public static CnHubHotEngine getEngine() {
        return ENGINE;
    }

    public static String getLastHotJarPath() {
        return LAST_HOT_JAR_PATH;
    }

    public static class_437 createDashboardScreen(class_437 parent) {
        CnHubHotEngine e = ENGINE;
        return e != null ? e.createDashboardScreen(parent) : null;
    }

    public static void openDashboardClient(class_437 parent) {
        class_310 mc = class_310.method_1551();
        if (mc == null) return;
        class_437 screen = createDashboardScreen(parent);
        if (screen != null) {
            mc.method_1507(screen);
        }
    }

    public static void sendC2SAction(String action, String targetModId, boolean enabled) {
        class_2540 buf = PacketByteBufs.create();
        buf.method_10814(action == null ? "" : action);
        buf.method_10814(targetModId == null ? "" : targetModId);
        buf.writeBoolean(enabled);
        if (ClientPlayNetworking.canSend(C2S_ACTION)) {
            ClientPlayNetworking.send(C2S_ACTION, buf);
        }
    }

    public static void sendS2CStates(class_3222 player, String json) {
        if (player == null) return;
        class_2540 buf = PacketByteBufs.create();
        buf.method_10814(json);
        ServerPlayNetworking.send(player, S2C_STATES, buf);
    }

    public static void sendS2CReload(class_3222 player) {
        if (player == null) return;
        ServerPlayNetworking.send(player, S2C_RELOAD, PacketByteBufs.create());
    }

    public static void sendS2COpenUi(class_3222 player) {
        if (player == null) return;
        ServerPlayNetworking.send(player, S2C_OPEN_UI, PacketByteBufs.create());
    }

    public static synchronized boolean loadHotJar(String jarPath, String reason) {
        if (jarPath == null || jarPath.isBlank()) return false;
        File src = new File(jarPath);
        if (!src.isFile()) return false;
        try {
            Path tempDir = Path.of(System.getProperty("java.io.tmpdir"), "cnhub-hot-cache");
            Files.createDirectories(tempDir);
            Path tempJar = tempDir.resolve("hot-" + System.currentTimeMillis() + ".jar");
            Files.copy(src.toPath(), tempJar, StandardCopyOption.REPLACE_EXISTING);

            CnHubHotEngine prev = ENGINE;
            ChildFirstHotLoader prevLoader = ACTIVE_LOADER;

            ChildFirstHotLoader nextLoader = new ChildFirstHotLoader(
                    new URL[]{tempJar.toUri().toURL()},
                    CnHubBridge.class.getClassLoader()
            );
            Class<?> impl = Class.forName("com.cnhub.hot.HotEngineImpl", true, nextLoader);
            CnHubHotEngine nextEngine = (CnHubHotEngine) impl.getDeclaredConstructor().newInstance();

            if (prev != null) {
                try { prev.shutdown(); } catch (Throwable ignored) {}
            }
            ENGINE = nextEngine;
            ACTIVE_LOADER = nextLoader;
            LAST_HOT_JAR_PATH = src.getAbsolutePath();
            nextEngine.onHotLoaded();

            if (prevLoader != null) {
                try { prevLoader.close(); } catch (Throwable ignored) {}
            }
            System.out.println("[CnHub] Loaded hot JAR (" + reason + "): " + src.getAbsolutePath());
            return true;
        } catch (Throwable t) {
            System.err.println("[CnHub] Failed loading hot JAR (" + reason + "): " + t.getMessage());
            t.printStackTrace(System.err);
            return false;
        }
    }
}

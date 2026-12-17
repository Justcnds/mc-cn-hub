package com.cnhub.hot;

import com.cnhub.shell.CnHubBridge;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.class_1011;
import net.minecraft.class_1043;
import net.minecraft.class_2960;
import net.minecraft.class_310;
import net.minecraft.class_332;
import net.minecraft.class_4587;

import java.io.File;
import java.io.FileInputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Pixel-art rendering helper for CN Hub Dashboard with live disk PNG hot-reload.
 */
public final class HubUiHelper {
    public static final class_2960 ATLAS = new class_2960(CnHubBridge.MOD_ID, "textures/gui/ui_atlas.png");
    public static final int ATLAS_SIZE = 256;

    public static final int PANEL_BRASS = 0;
    public static final int PANEL_EMERALD = 48;
    public static final int PANEL_CRIMSON = 96;
    public static final int PANEL_SLATE = 144;
    public static final int PANEL_AMETHYST = 192;

    public static final int ICON_CROWN = 0;
    public static final int ICON_CHECK = 1;
    public static final int ICON_CROSS = 2;
    public static final int ICON_WARN = 3;
    public static final int ICON_FOCUS = 4;

    private static final Map<String, class_2960> MOD_ICON_CACHE = new HashMap<>();
    private static volatile boolean diskLoaded = false;

    private HubUiHelper() {}

    public static class_2960 getModIcon(String modId) {
        String id = (modId == null || modId.isBlank()) ? "cnhub" : modId;
        return MOD_ICON_CACHE.computeIfAbsent(id, k -> {
            class_2960 hubIcon = new class_2960(CnHubBridge.MOD_ID, "textures/gui/icons/" + k + ".png");
            try {
                class_310 mc = class_310.method_1551();
                if (mc != null && mc.method_1478() != null && mc.method_1478().method_14486(hubIcon).isEmpty()) {
                    File diskF = new File("E:\\cursorProject\\mc-cn-hub\\src\\shell\\resources\\assets\\cnhub\\textures\\gui\\icons\\" + k + ".png");
                    if (!diskF.isFile()) {
                        class_2960 modOwnIcon = new class_2960(k, "icon.png");
                        if (mc.method_1478().method_14486(modOwnIcon).isPresent()) {
                            return modOwnIcon;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            return hubIcon;
        });
    }

    public static void reloadTexturesFromDisk() {
        class_310 mc = class_310.method_1551();
        if (mc == null || mc.method_1531() == null) return;
        if (!RenderSystem.isOnRenderThread()) {
            mc.execute(HubUiHelper::reloadTexturesFromDisk);
            return;
        }
        diskLoaded = true;

        String[] roots = {
                "E:\\cursorProject\\mc-cn-hub\\src\\shell\\resources\\assets\\cnhub\\textures\\gui",
                "config\\cn-hub\\textures\\gui"
        };
        File guiRoot = null;
        for (String r : roots) {
            File f = new File(r);
            if (f.isDirectory()) {
                guiRoot = f;
                break;
            }
        }
        if (guiRoot == null) return;

        registerDiskPng(mc, ATLAS, new File(guiRoot, "ui_atlas.png"));
        File iconsDir = new File(guiRoot, "icons");
        File[] files = iconsDir.listFiles((d, name) -> name.endsWith(".png"));
        if (files != null) {
            for (File f : files) {
                String id = f.getName().substring(0, f.getName().length() - 4);
                registerDiskPng(mc, getModIcon(id), f);
            }
        }
    }

    private static void ensureDiskLoaded() {
        if (!diskLoaded) {
            reloadTexturesFromDisk();
        }
    }

    private static void registerDiskPng(class_310 mc, class_2960 id, File file) {
        if (!file.isFile()) return;
        try (FileInputStream fis = new FileInputStream(file)) {
            class_1011 nativeImg = class_1011.method_4309(fis);
            class_1043 tex = new class_1043(nativeImg);
            mc.method_1531().method_4616(id, tex);
        } catch (Throwable ignored) {}
    }

    public static void drawPanel(class_332 ctx, int uOffset, int x, int y, int w, int h) {
        ensureDiskLoaded();
        if (w <= 0 || h <= 0) return;
        int b = Math.min(8, Math.min(w / 2, h / 2));
        int src = 48;
        int midW = Math.max(0, w - b * 2);
        int midH = Math.max(0, h - b * 2);
        int srcMid = src - b * 2;

        ctx.method_25293(ATLAS, x, y, b, b, uOffset, 0, b, b, ATLAS_SIZE, ATLAS_SIZE);
        ctx.method_25293(ATLAS, x + w - b, y, b, b, uOffset + src - b, 0, b, b, ATLAS_SIZE, ATLAS_SIZE);
        ctx.method_25293(ATLAS, x, y + h - b, b, b, uOffset, src - b, b, b, ATLAS_SIZE, ATLAS_SIZE);
        ctx.method_25293(ATLAS, x + w - b, y + h - b, b, b, uOffset + src - b, src - b, b, b, ATLAS_SIZE, ATLAS_SIZE);

        if (midW > 0) {
            ctx.method_25293(ATLAS, x + b, y, midW, b, uOffset + b, 0, srcMid, b, ATLAS_SIZE, ATLAS_SIZE);
            ctx.method_25293(ATLAS, x + b, y + h - b, midW, b, uOffset + b, src - b, srcMid, b, ATLAS_SIZE, ATLAS_SIZE);
        }
        if (midH > 0) {
            ctx.method_25293(ATLAS, x, y + b, b, midH, uOffset, b, b, srcMid, ATLAS_SIZE, ATLAS_SIZE);
            ctx.method_25293(ATLAS, x + w - b, y + b, b, midH, uOffset + src - b, b, b, srcMid, ATLAS_SIZE, ATLAS_SIZE);
        }
        if (midW > 0 && midH > 0) {
            ctx.method_25293(ATLAS, x + b, y + b, midW, midH, uOffset + b, b, srcMid, srcMid, ATLAS_SIZE, ATLAS_SIZE);
        }
    }

    public static void drawButtonFrame(class_332 ctx, int themeIdx, int stateIdx, int x, int y, int w, int h) {
        ensureDiskLoaded();
        int u = stateIdx * 24;
        int v = 56 + themeIdx * 24;
        int b = Math.min(4, Math.min(w / 2, h / 2));
        int src = 24;
        int midW = Math.max(0, w - b * 2);
        int midH = Math.max(0, h - b * 2);
        int srcMid = src - b * 2;

        ctx.method_25293(ATLAS, x, y, b, b, u, v, b, b, ATLAS_SIZE, ATLAS_SIZE);
        ctx.method_25293(ATLAS, x + w - b, y, b, b, u + src - b, v, b, b, ATLAS_SIZE, ATLAS_SIZE);
        ctx.method_25293(ATLAS, x, y + h - b, b, b, u, v + src - b, b, b, ATLAS_SIZE, ATLAS_SIZE);
        ctx.method_25293(ATLAS, x + w - b, y + h - b, b, b, u + src - b, v + src - b, b, b, ATLAS_SIZE, ATLAS_SIZE);

        if (midW > 0) {
            ctx.method_25293(ATLAS, x + b, y, midW, b, u + b, v, srcMid, b, ATLAS_SIZE, ATLAS_SIZE);
            ctx.method_25293(ATLAS, x + b, y + h - b, midW, b, u + b, v + src - b, srcMid, b, ATLAS_SIZE, ATLAS_SIZE);
        }
        if (midH > 0) {
            ctx.method_25293(ATLAS, x, y + b, b, midH, u, v + b, b, srcMid, ATLAS_SIZE, ATLAS_SIZE);
            ctx.method_25293(ATLAS, x + w - b, y + b, b, midH, u + src - b, v + b, b, srcMid, ATLAS_SIZE, ATLAS_SIZE);
        }
        if (midW > 0 && midH > 0) {
            ctx.method_25293(ATLAS, x + b, y + b, midW, midH, u + b, v + b, srcMid, srcMid, ATLAS_SIZE, ATLAS_SIZE);
        }
    }

    public static void drawIcon(class_332 ctx, int iconIdx, int x, int y, int size) {
        if (iconIdx < 0) return;
        ensureDiskLoaded();
        ctx.method_25293(ATLAS, x, y, size, size, iconIdx * 16, 184, 16, 16, ATLAS_SIZE, ATLAS_SIZE);
    }

    public static void drawModAvatar(class_332 ctx, String modId, int x, int y, int size, boolean enabled, long timeMs) {
        ensureDiskLoaded();
        int borderCol = enabled ? 0xFFF7D372 : 0xFF565E70;
        ctx.method_25294(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF0A0A0E);
        ctx.method_49601(x - 1, y - 1, size + 2, size + 2, borderCol);
        ctx.method_25293(getModIcon(modId), x, y, size, size, 0, 0, 64, 64, 64, 64);
        if (!enabled) {
            ctx.method_25294(x, y, x + size, y + size, 0x7A090B10);
        } else {
            drawShimmerBar(ctx, x, y, size, size, timeMs, 3400L, 0x22FFFFFF);
        }
    }

    public static void drawShimmerBar(class_332 ctx, int x, int y, int w, int h, long timeMs, long periodMs, int col) {
        long cycle = timeMs % periodMs;
        if (cycle < 480L) {
            float p = cycle / 480f;
            int sx = x + (int) (p * (w + 12)) - 6;
            int x0 = Math.max(x, sx);
            int x1 = Math.min(x + w, sx + 5);
            if (x1 > x0) {
                ctx.method_25294(x0, y + 1, x1, y + h - 1, col);
            }
        }
    }

    public static void pushOpenBounce(class_332 ctx, int cx, int cy, long openedAtMs) {
        long elapsed = Math.max(0L, System.currentTimeMillis() - openedAtMs);
        if (elapsed >= 220L) return;
        float t = elapsed / 220f;
        float easeOut = 1f - (float) Math.pow(1f - t, 3);
        float scale = 0.92f + 0.08f * easeOut;
        class_4587 matrices = ctx.method_51448();
        matrices.method_22903();
        matrices.method_46416(cx, cy, 0f);
        matrices.method_22905(scale, scale, 1f);
        matrices.method_46416(-cx, -cy, 0f);
    }

    public static void popOpenBounce(long openedAtMs, class_332 ctx) {
        long elapsed = Math.max(0L, System.currentTimeMillis() - openedAtMs);
        if (elapsed < 220L) {
            ctx.method_51448().method_22909();
        }
    }
}

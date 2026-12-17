package com.cnhub.hot;

import com.cnhub.api.CnHubApi;
import com.cnhub.shell.CnHubBridge;
import net.minecraft.class_2561;
import net.minecraft.class_304;
import net.minecraft.class_310;
import net.minecraft.class_332;
import net.minecraft.class_437;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pixel-art CN Game Mods Control Dashboard (F9 / /cn / ModMenu Config).
 * Uses a browser-style smooth vertical scroll container (scissor clipping, mouse wheel,
 * and draggable right-hand scrollbar thumb) so any number of gameplay mods stay cleanly framed.
 */
public class CnHubDashboardScreen extends class_437 {
    private static final int CARD_HEIGHT = 36;
    private static final int CARD_STEP = 40;
    private static final int SCROLLBAR_W = 8;

    private static final class CardRow {
        final CnHubApi.ModDescriptor desc;
        final int baseRelY;
        final HubPixelButton toggleBtn;
        final HubPixelButton focusBtn;
        final HubPixelButton menuBtn;

        CardRow(CnHubApi.ModDescriptor desc, int baseRelY, HubPixelButton toggleBtn, HubPixelButton focusBtn, HubPixelButton menuBtn) {
            this.desc = desc;
            this.baseRelY = baseRelY;
            this.toggleBtn = toggleBtn;
            this.focusBtn = focusBtn;
            this.menuBtn = menuBtn;
        }
    }

    private final class_437 parent;
    private final long openedAtMs;
    private final List<CardRow> cardRows = new ArrayList<>();
    private List<CnHubApi.ModDescriptor> gameplayMods = List.of();
    private List<CnHubApi.ModDescriptor> utilityMods = List.of();

    private double targetScrollY = 0.0;
    private double visualScrollY = 0.0;
    private long lastFrameMs = System.currentTimeMillis();
    private boolean draggingScrollbar = false;
    private double dragThumbOffsetY = 0.0;

    private int panelLeft;
    private int panelTop;
    private int panelW;
    private int panelH;
    private int listLeftX;
    private int listW;
    private int listTopY;
    private int listBottomY;
    private int utilTopY;
    private int totalContentH;
    private int maxScrollY;

    public CnHubDashboardScreen(class_437 parent) {
        super(class_2561.method_43470("西恩游戏模组总控台"));
        this.parent = parent;
        this.openedAtMs = System.currentTimeMillis();
    }

    @Override
    protected void method_25426() {
        super.method_25426();
        panelW = Math.min(508, this.field_22789 - 14);
        panelH = Math.min(286, this.field_22790 - 14);
        panelLeft = (this.field_22789 - panelW) / 2;
        panelTop = (this.field_22790 - panelH) / 2;

        List<CnHubApi.ModDescriptor> all = CnHubApi.getMods();
        gameplayMods = new ArrayList<>();
        utilityMods = new ArrayList<>();
        for (CnHubApi.ModDescriptor d : all) {
            if (d.category == CnHubApi.ModCategory.GAMEPLAY) {
                gameplayMods.add(d);
            } else {
                utilityMods.add(d);
            }
        }

        // Strict non-overlapping layout zones
        listTopY = panelTop + 66;
        utilTopY = panelTop + panelH - 48;
        listBottomY = utilTopY - 16;
        listLeftX = panelLeft + 10;

        totalContentH = gameplayMods.isEmpty() ? 0 : (gameplayMods.size() * CARD_STEP - (CARD_STEP - CARD_HEIGHT));
        int viewportH = Math.max(40, listBottomY - listTopY);
        maxScrollY = Math.max(0, totalContentH - viewportH);
        targetScrollY = Math.max(0.0, Math.min(maxScrollY, targetScrollY));
        visualScrollY = Math.max(0.0, Math.min(maxScrollY, visualScrollY));
        listW = (maxScrollY > 0) ? (panelW - 20 - SCROLLBAR_W - 4) : (panelW - 20);

        // Top-right quick toolbar
        int barY = panelTop + 8;
        int rx = panelLeft + panelW - 10;
        this.method_37063(new HubPixelButton(rx - 44, barY, 44, 18, "关闭", HubPixelButton.THEME_SLATE, -1, false,
                this::method_25419));
        rx -= 48;
        this.method_37063(new HubPixelButton(rx - 66, barY, 66, 18, "清理复位", HubPixelButton.THEME_AMETHYST, -1, false,
                () -> applyHubAction("cleanup_now", "", false)));
        rx -= 70;
        this.method_37063(new HubPixelButton(rx - 70, barY, 70, 18, "仅开基础", HubPixelButton.THEME_CRIMSON, -1, false,
                () -> applyHubAction("disable_gameplay", "", false)));
        rx -= 74;
        this.method_37063(new HubPixelButton(rx - 64, barY, 64, 18, "全部开启", HubPixelButton.THEME_EMERALD, -1, false,
                () -> applyHubAction("enable_all", "", true)));

        // Build scrollable Gameplay mod card rows (managed & scissored manually inside viewport)
        cardRows.clear();
        int relY = 0;
        for (CnHubApi.ModDescriptor d : gameplayMods) {
            boolean on = CnHubApi.isEnabled(d.modId);
            int bx = listLeftX + listW - 8;

            HubPixelButton menuBtn = new HubPixelButton(bx - 52, 0, 52, 20, "菜单", HubPixelButton.THEME_SLATE, -1, false, () -> {
                if (d.clientMenuOpener != null) {
                    this.field_22787.method_1507(null);
                    d.clientMenuOpener.run();
                }
            });
            menuBtn.field_22763 = (d.clientMenuOpener != null);
            bx -= 56;

            HubPixelButton focusBtn = new HubPixelButton(bx - 64, 0, 64, 20, "专注单开", HubPixelButton.THEME_GOLD, HubUiHelper.ICON_FOCUS, true,
                    () -> applyHubAction("focus", d.modId, true));
            bx -= 68;

            HubPixelButton toggleBtn = new HubPixelButton(bx - 56, 0, 56, 20,
                    on ? "已开启" : "已关闭",
                    on ? HubPixelButton.THEME_EMERALD : HubPixelButton.THEME_CRIMSON,
                    on ? HubUiHelper.ICON_CHECK : HubUiHelper.ICON_CROSS,
                    false,
                    () -> applyHubAction("toggle", d.modId, !on));

            cardRows.add(new CardRow(d, relY, toggleBtn, focusBtn, menuBtn));
            relY += CARD_STEP;
        }
        syncCardButtonPositions();

        // Utility mod compact cards (fixed horizontal grid at bottom)
        int count = Math.max(1, utilityMods.size());
        int gap = 6;
        int uw = (panelW - 20 - (count - 1) * gap) / count;
        for (int i = 0; i < utilityMods.size(); i++) {
            CnHubApi.ModDescriptor d = utilityMods.get(i);
            int ux = panelLeft + 10 + i * (uw + gap);
            boolean isHubSelf = CnHubBridge.MOD_ID.equals(d.modId);
            boolean on = CnHubApi.isEnabled(d.modId);

            if (!isHubSelf) {
                this.method_37063(new HubPixelButton(ux + uw - 44, utilTopY + 18, 40, 16,
                        on ? "开" : "关",
                        on ? HubPixelButton.THEME_EMERALD : HubPixelButton.THEME_CRIMSON,
                        -1, false,
                        () -> applyHubAction("toggle", d.modId, !on)));
            }
            if (d.clientMenuOpener != null && !isHubSelf) {
                this.method_37063(new HubPixelButton(ux + uw - 88, utilTopY + 18, 40, 16,
                        "面板", HubPixelButton.THEME_SLATE, -1, false, () -> {
                    this.field_22787.method_1507(null);
                    d.clientMenuOpener.run();
                }));
            }
        }
    }

    private void syncCardButtonPositions() {
        int scrollInt = (int) Math.round(visualScrollY);
        for (CardRow row : cardRows) {
            int btnY = listTopY + row.baseRelY - scrollInt + 8;
            row.toggleBtn.method_46419(btnY);
            row.focusBtn.method_46419(btnY);
            row.menuBtn.method_46419(btnY);
        }
    }

    private int scrollbarX() {
        return listLeftX + listW + 4;
    }

    private int thumbHeight() {
        int vp = Math.max(1, listBottomY - listTopY);
        if (totalContentH <= vp) return vp;
        return Math.max(22, (int) Math.round((vp * (double) vp) / totalContentH));
    }

    private int thumbY() {
        int vp = Math.max(1, listBottomY - listTopY);
        int th = thumbHeight();
        int trackSpan = Math.max(1, vp - th);
        double frac = maxScrollY > 0 ? (visualScrollY / maxScrollY) : 0.0;
        return listTopY + (int) Math.round(trackSpan * frac);
    }

    @Override
    public boolean method_25401(double mouseX, double mouseY, double hAmt, double vAmt) {
        if (maxScrollY > 0 && vAmt != 0) {
            targetScrollY = Math.max(0.0, Math.min(maxScrollY, targetScrollY - vAmt * 26.0));
            return true;
        }
        return super.method_25401(mouseX, mouseY, hAmt, vAmt);
    }

    @Override
    public boolean method_25402(double mouseX, double mouseY, int button) {
        if (button == 0 && maxScrollY > 0) {
            int sbX = scrollbarX();
            if (mouseX >= sbX - 2 && mouseX <= sbX + SCROLLBAR_W + 2 && mouseY >= listTopY && mouseY <= listBottomY) {
                int th = thumbHeight();
                int ty = thumbY();
                draggingScrollbar = true;
                if (mouseY >= ty && mouseY <= ty + th) {
                    dragThumbOffsetY = mouseY - ty;
                } else {
                    dragThumbOffsetY = th * 0.5;
                    scrollFromScrollbarMouseY(mouseY);
                }
                return true;
            }
        }
        if (mouseX >= listLeftX && mouseX <= listLeftX + listW && mouseY >= listTopY && mouseY < listBottomY) {
            syncCardButtonPositions();
            for (CardRow row : cardRows) {
                if (row.toggleBtn.method_25402(mouseX, mouseY, button)) return true;
                if (row.focusBtn.method_25402(mouseX, mouseY, button)) return true;
                if (row.menuBtn.method_25402(mouseX, mouseY, button)) return true;
            }
        }
        return super.method_25402(mouseX, mouseY, button);
    }

    @Override
    public boolean method_25403(double mouseX, double mouseY, int button, double dx, double dy) {
        if (draggingScrollbar && button == 0 && maxScrollY > 0) {
            scrollFromScrollbarMouseY(mouseY);
            return true;
        }
        return super.method_25403(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean method_25406(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return super.method_25406(mouseX, mouseY, button);
    }

    private void scrollFromScrollbarMouseY(double mouseY) {
        int vp = Math.max(1, listBottomY - listTopY);
        int th = thumbHeight();
        int trackSpan = Math.max(1, vp - th);
        double topPos = mouseY - dragThumbOffsetY - listTopY;
        double frac = Math.max(0.0, Math.min(1.0, topPos / trackSpan));
        targetScrollY = frac * maxScrollY;
        visualScrollY = targetScrollY;
        syncCardButtonPositions();
    }

    private void applyHubAction(String action, String targetModId, boolean flag) {
        class_310 mc = class_310.method_1551();
        if (mc != null && mc.method_1562() != null && mc.field_1687 != null) {
            CnHubBridge.sendC2SAction(action, targetModId, flag);
            if ("toggle".equals(action)) {
                CnHubApi.setEnabled(targetModId, flag, mc.method_1576(), mc.method_1542());
            } else if ("focus".equals(action)) {
                CnHubApi.focusGameplayMod(targetModId, mc.method_1576());
            } else if ("enable_all".equals(action)) {
                CnHubApi.setAllGameplay(true, mc.method_1576());
            } else if ("disable_gameplay".equals(action)) {
                CnHubApi.setAllGameplay(false, mc.method_1576());
            }
        } else {
            if ("toggle".equals(action)) {
                CnHubApi.setEnabled(targetModId, flag, null, true);
            } else if ("focus".equals(action)) {
                CnHubApi.focusGameplayMod(targetModId, null);
            } else if ("enable_all".equals(action)) {
                CnHubApi.setAllGameplay(true, null);
            } else if ("disable_gameplay".equals(action)) {
                CnHubApi.setAllGameplay(false, null);
            }
        }
        rebuild();
    }

    private void rebuild() {
        this.method_37067();
        this.method_25426();
    }

    @Override
    public void method_25419() {
        if (this.field_22787 != null) {
            this.field_22787.method_1507(parent);
        }
    }

    @Override
    public boolean method_25421() {
        return false;
    }

    private static Map<String, Set<String>> scanTrueConflicts(List<CnHubApi.ModDescriptor> mods, Map<String, String> conflictDisplayOut) {
        Map<String, List<CnHubApi.ModDescriptor>> byToken = new LinkedHashMap<>();
        for (CnHubApi.ModDescriptor d : mods) {
            if (!CnHubApi.isEnabled(d.modId)) continue;
            for (CnHubApi.KeyBindRef ref : d.clientKeyBinds) {
                String token = resolveToken(ref);
                if (token == null) continue;
                byToken.computeIfAbsent(token, k -> new ArrayList<>()).add(d);
                conflictDisplayOut.putIfAbsent(token, resolveDisplay(ref));
            }
        }
        Map<String, Set<String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<CnHubApi.ModDescriptor>> e : byToken.entrySet()) {
            Set<String> modNames = new LinkedHashSet<>();
            for (CnHubApi.ModDescriptor md : e.getValue()) modNames.add(md.displayName);
            if (modNames.size() >= 2) {
                out.put(e.getKey(), modNames);
            }
        }
        return out;
    }

    private static String resolveToken(CnHubApi.KeyBindRef ref) {
        if (ref.clientKeySupplier != null) {
            try {
                Object obj = ref.clientKeySupplier.get();
                if (obj instanceof class_304 kb) {
                    if (kb.method_1415()) return null;
                    String t = kb.method_1428();
                    if (t != null && !t.isEmpty()) return t;
                }
            } catch (Throwable ignored) {}
        }
        return "glfw_" + ref.defaultGlfwKey;
    }

    private static String resolveDisplay(CnHubApi.KeyBindRef ref) {
        if (ref.clientKeySupplier != null) {
            try {
                Object obj = ref.clientKeySupplier.get();
                if (obj instanceof class_304 kb) {
                    String s = kb.method_16007().getString();
                    if (s != null && !s.isBlank()) return s.toUpperCase();
                }
            } catch (Throwable ignored) {}
        }
        if (ref.defaultGlfwKey >= 65 && ref.defaultGlfwKey <= 90) return String.valueOf((char) ref.defaultGlfwKey);
        if (ref.defaultGlfwKey >= 290 && ref.defaultGlfwKey <= 301) return "F" + (ref.defaultGlfwKey - 289);
        return "KEY_" + ref.defaultGlfwKey;
    }

    @Override
    public void method_25394(class_332 ctx, int mouseX, int mouseY, float delta) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;
        visualScrollY += (targetScrollY - visualScrollY) * Math.min(1.0, dt * 18.0);
        if (Math.abs(targetScrollY - visualScrollY) < 0.25) visualScrollY = targetScrollY;
        syncCardButtonPositions();

        this.method_25420(ctx, mouseX, mouseY, delta);

        int cx = panelLeft + panelW / 2;
        int cy = panelTop + panelH / 2;
        HubUiHelper.pushOpenBounce(ctx, cx, cy, openedAtMs);

        HubUiHelper.drawPanel(ctx, HubUiHelper.PANEL_BRASS, panelLeft, panelTop, panelW, panelH);

        HubUiHelper.drawIcon(ctx, HubUiHelper.ICON_CROWN, panelLeft + 11, panelTop + 10, 14);
        ctx.method_25303(this.field_22793, "§6西恩游戏模组总控台 §8· §7专注切换 / 防撞键", panelLeft + 29, panelTop + 13, 0xFFFFE7A0);

        Map<String, String> tokenDisplay = new HashMap<>();
        List<CnHubApi.ModDescriptor> allMods = CnHubApi.getMods();
        Map<String, Set<String>> conflicts = scanTrueConflicts(allMods, tokenDisplay);

        int alertX = panelLeft + 10;
        int alertY = panelTop + 30;
        int alertW = panelW - 20;
        if (conflicts.isEmpty()) {
            ctx.method_25294(alertX, alertY, alertX + alertW, alertY + 15, 0x99122A1B);
            ctx.method_49601(alertX, alertY, alertW, 15, 0xFF3CB371);
            HubUiHelper.drawIcon(ctx, HubUiHelper.ICON_CHECK, alertX + 5, alertY + 2, 10);
            ctx.method_25303(this.field_22793, "§a热键安全检测：当前已开启模组无跨模组快捷键冲突", alertX + 19, alertY + 4, 0xFFBBFFCC);
        } else {
            ctx.method_25294(alertX, alertY, alertX + alertW, alertY + 15, 0xAA3A1114);
            ctx.method_49601(alertX, alertY, alertW, 15, 0xFFFF5555);
            HubUiHelper.drawIcon(ctx, HubUiHelper.ICON_WARN, alertX + 5, alertY + 2, 10);
            StringBuilder sb = new StringBuilder("§c跨模组冲突: ");
            int shown = 0;
            for (Map.Entry<String, Set<String>> ce : conflicts.entrySet()) {
                if (shown >= 2) break;
                if (shown > 0) sb.append(" | ");
                sb.append("[").append(tokenDisplay.getOrDefault(ce.getKey(), "?")).append("] ");
                sb.append(String.join("↔", ce.getValue()));
                shown++;
            }
            ctx.method_25303(this.field_22793, trimPixel(sb.toString(), alertW - 28), alertX + 19, alertY + 4, 0xFFFFCCCC);
        }

        // Section Label 1
        ctx.method_25303(this.field_22793,
                "§e▶ 玩法模组区 §8(共 " + gameplayMods.size() + " 个 · 滚轮或右侧滑块上下浏览)",
                panelLeft + 12, panelTop + 52, 0xFFE5CFA0);

        // Browser-style clipped scrollable viewport
        int scrollInt = (int) Math.round(visualScrollY);
        boolean mouseInViewport = mouseX >= listLeftX && mouseX <= listLeftX + listW && mouseY >= listTopY && mouseY < listBottomY;
        int effMouseX = mouseInViewport ? mouseX : -9999;
        int effMouseY = mouseInViewport ? mouseY : -9999;

        ctx.method_44379(listLeftX - 2, listTopY, listLeftX + listW + 2, listBottomY);
        for (CardRow row : cardRows) {
            int curY = listTopY + row.baseRelY - scrollInt;
            if (curY + CARD_HEIGHT < listTopY - 4 || curY > listBottomY + 4) continue;

            CnHubApi.ModDescriptor d = row.desc;
            boolean on = CnHubApi.isEnabled(d.modId);
            HubUiHelper.drawPanel(ctx, on ? HubUiHelper.PANEL_EMERALD : HubUiHelper.PANEL_SLATE, listLeftX, curY, listW, CARD_HEIGHT);
            HubUiHelper.drawModAvatar(ctx, d.modId, listLeftX + 6, curY + 5, 26, on, now);

            String statusTag = on ? "§a● 运行中" : "§7○ 已静默";
            ctx.method_25303(this.field_22793, (on ? "§f" : "§7") + d.displayName + "  " + statusTag,
                    listLeftX + 38, curY + 5, 0xFFFFFFFF);
            ctx.method_25303(this.field_22793, "§7" + d.subtitle,
                    listLeftX + 38, curY + 15, 0xFFBAC6D8);

            int kx = listLeftX + 38;
            for (CnHubApi.KeyBindRef ref : d.clientKeyBinds) {
                String tok = resolveToken(ref);
                String disp = resolveDisplay(ref);
                boolean isConf = tok != null && CnHubApi.isEnabled(d.modId) && conflicts.containsKey(tok);
                String chip = "[" + disp + "]";
                int cw = this.field_22793.method_1727(chip) + 6;
                if (kx + cw > listLeftX + listW - 190) break;
                int bg = isConf ? 0xCC701818 : (on ? 0x9920382C : 0x881A1E26);
                int border = isConf ? 0xFFFF6666 : (on ? 0xFF4FB87A : 0xFF475062);
                ctx.method_25294(kx, curY + 25, kx + cw, curY + 34, bg);
                ctx.method_49601(kx, curY + 25, cw, 9, border);
                ctx.method_25303(this.field_22793, chip, kx + 3, curY + 26, isConf ? 0xFFFFBBBB : 0xFFD9E4F2);
                kx += cw + 3;
            }

            row.toggleBtn.method_25394(ctx, effMouseX, effMouseY, delta);
            row.focusBtn.method_25394(ctx, effMouseX, effMouseY, delta);
            row.menuBtn.method_25394(ctx, effMouseX, effMouseY, delta);
        }
        ctx.method_44380();

        // Browser-style vertical scrollbar track & thumb on the right edge
        if (maxScrollY > 0) {
            int sbX = scrollbarX();
            int sbH = listBottomY - listTopY;
            ctx.method_25294(sbX, listTopY, sbX + SCROLLBAR_W, listBottomY, 0xCC0A0F18);
            ctx.method_49601(sbX, listTopY, SCROLLBAR_W, sbH, 0x55475062);

            int ty = thumbY();
            int th = thumbHeight();
            boolean sbHovered = draggingScrollbar || (mouseX >= sbX - 2 && mouseX <= sbX + SCROLLBAR_W + 2 && mouseY >= ty && mouseY <= ty + th);
            int thumbColor = draggingScrollbar ? 0xFFFBBF24 : (sbHovered ? 0xFFE2E8F0 : 0xFF94A3B8);
            int thumbInner = draggingScrollbar ? 0xFFF59E0B : (sbHovered ? 0xFFCBD5E1 : 0xFF64748B);
            ctx.method_25294(sbX + 1, ty, sbX + SCROLLBAR_W - 1, ty + th, thumbColor);
            ctx.method_25294(sbX + 2, ty + 1, sbX + SCROLLBAR_W - 2, ty + th - 1, thumbInner);
        }

        // Clean separator before Utility section
        ctx.method_25294(panelLeft + 10, utilTopY - 14, panelLeft + panelW - 10, utilTopY - 13, 0x5594A3B8);
        ctx.method_25303(this.field_22793, "§b▶ 底层工具区 §8(默认常开 · 联机同步与 AI 桥接保护)",
                panelLeft + 12, utilTopY - 10, 0xFFAEE2FF);

        int count = Math.max(1, utilityMods.size());
        int gap = 6;
        int uw = (panelW - 20 - (count - 1) * gap) / count;
        for (int i = 0; i < utilityMods.size(); i++) {
            CnHubApi.ModDescriptor d = utilityMods.get(i);
            int ux = panelLeft + 10 + i * (uw + gap);
            boolean on = CnHubApi.isEnabled(d.modId);
            HubUiHelper.drawPanel(ctx, HubUiHelper.PANEL_SLATE, ux, utilTopY, uw, 38);
            HubUiHelper.drawModAvatar(ctx, d.modId, ux + 5, utilTopY + 6, 22, on, now);
            ctx.method_25303(this.field_22793, trim(d.displayName, 8), ux + 31, utilTopY + 6, 0xFFEAF2FF);
            ctx.method_25303(this.field_22793, on ? "§a常驻开启" : "§c已停用", ux + 31, utilTopY + 22, 0xFFAAB8CC);
        }

        super.method_25394(ctx, mouseX, mouseY, delta);
        HubUiHelper.popOpenBounce(openedAtMs, ctx);
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private String trimPixel(String s, int maxPx) {
        if (s == null) return "";
        if (this.field_22793.method_1727(s) <= maxPx) return s;
        String out = s;
        while (out.length() > 4 && this.field_22793.method_1727(out + "...") > maxPx) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "...";
    }
}

package com.cnhub.hot;

import net.minecraft.class_2561;
import net.minecraft.class_310;
import net.minecraft.class_327;
import net.minecraft.class_332;
import net.minecraft.class_4185;

public class HubPixelButton extends class_4185 {
    public static final int THEME_SLATE = 0;
    public static final int THEME_EMERALD = 1;
    public static final int THEME_GOLD = 2;
    public static final int THEME_CRIMSON = 3;
    public static final int THEME_AMETHYST = 4;

    private final int theme;
    private final int iconIdx;
    private final boolean shimmer;
    private float hoverAnim = 0f;
    private long pressedUntilMs = 0L;
    private long lastFrameMs = System.currentTimeMillis();

    public HubPixelButton(int x, int y, int w, int h, String label, int theme, int iconIdx, boolean shimmer, Runnable action) {
        super(x, y, w, h, class_2561.method_43470(label), btn -> {
            if (btn instanceof HubPixelButton pb) {
                pb.pressedUntilMs = System.currentTimeMillis() + 120L;
            }
            action.run();
        }, class_4185.field_40754);
        this.theme = theme;
        this.iconIdx = iconIdx;
        this.shimmer = shimmer;
    }

    @Override
    protected void method_48579(class_332 ctx, int mouseX, int mouseY, float delta) {
        long now = System.currentTimeMillis();
        float dtSec = Math.min(0.1f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        boolean hovered = this.method_25367() && this.field_22763;
        hoverAnim += ((hovered ? 1f : 0f) - hoverAnim) * Math.min(1f, dtSec * 14f);

        boolean pressed = now < pressedUntilMs;
        int state = !this.field_22763 ? 3 : (pressed ? 2 : (hovered ? 1 : 0));

        int x = this.method_46426();
        int y = this.method_46427();
        int w = this.field_22758;
        int h = this.field_22759;

        if (hoverAnim > 0.05f && this.field_22763) {
            int alpha = (int) (hoverAnim * 0x88);
            int glow = switch (theme) {
                case THEME_GOLD -> 0xFFE26A;
                case THEME_EMERALD -> 0x56F5A8;
                case THEME_CRIMSON -> 0xFF6B7B;
                case THEME_AMETHYST -> 0xD28EFF;
                default -> 0x9CB4DF;
            };
            ctx.method_49601(x - 1, y - 1, w + 2, h + 2, (alpha << 24) | glow);
        }

        HubUiHelper.drawButtonFrame(ctx, theme, state, x, y, w, h);
        if (shimmer && this.field_22763) {
            HubUiHelper.drawShimmerBar(ctx, x, y, w, h, now, 3000L, 0x26FFFFFF);
        }

        class_327 tr = class_310.method_1551().field_1772;
        String text = this.method_25369().getString();
        int textW = tr.method_1727(text);
        int yOff = pressed ? 1 : 0;
        int textColor = !this.field_22763 ? 0xFF6D7689 : (hovered ? 0xFFFFFFFF : 0xFFF7F2E7);

        int iconSize = 10;
        if (iconIdx >= 0 && w >= textW + iconSize + 10) {
            int sx = x + (w - (iconSize + 4 + textW)) / 2;
            HubUiHelper.drawIcon(ctx, iconIdx, sx, y + (h - iconSize) / 2 + yOff, iconSize);
            ctx.method_25303(tr, text, sx + iconSize + 4, y + (h - 8) / 2 + yOff, textColor);
        } else {
            ctx.method_25303(tr, text, x + (w - textW) / 2, y + (h - 8) / 2 + yOff, textColor);
        }
    }
}

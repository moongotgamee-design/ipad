package net.ipadmod;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * An animated iPad. It is a normal (non-pausing) screen, so the mouse cursor is free
 * and the game keeps running behind it.
 */
public class IPadScreen extends Screen {

    private static final float OPEN_SECONDS = 0.42f;
    private static final float CLOSE_SECONDS = 0.24f;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a   EEE MMM d");

    private record App(String name, int rgb) {}

    private static final App[] APPS = {
            new App("Messages", 0x34C759), new App("Photos", 0xFF9F0A), new App("Camera", 0x8E8E93),
            new App("Maps", 0x30B0C7), new App("Music", 0xFF375F), new App("Notes", 0xFFD60A),
            new App("Safari", 0x0A84FF), new App("Mail", 0x0A84FF), new App("Calendar", 0xFF453A),
            new App("Clock", 0x2C2C2E), new App("Weather", 0x64D2FF), new App("Files", 0x5E9EFF),
            new App("Books", 0xFF9500), new App("Podcasts", 0xBF5AF2), new App("Store", 0x0A84FF),
            new App("Settings", 0x98989D), new App("Reminders", 0xFF6B6B), new App("Stocks", 0x1C1C1E),
    };
    private static final App[] DOCK = {
            new App("Phone", 0x34C759), new App("Safari", 0x0A84FF),
            new App("Messages", 0x30D158), new App("Music", 0xFF375F),
    };
    private static final int COLS = 6;
    private static final int ROWS = 3;
    private static final int TOTAL = APPS.length + DOCK.length;

    // animation state
    private float t = 0f;              // 0 = hidden, 1 = fully open
    private boolean closing = false;
    private long lastNanos = System.nanoTime();
    private float parX = 0f, parY = 0f; // smoothed parallax offset that follows the mouse
    private final float[] hover = new float[TOTAL];
    private final float[] pulse = new float[TOTAL];

    // layout from the last frame, used for click handling
    private final int[] ix = new int[TOTAL];
    private final int[] iy = new int[TOTAL];
    private final int[] is = new int[TOTAL];
    private int bodyX, bodyY, bodyW, bodyH;

    // when the key that opened the iPad is still held, wait for its release before allowing "press to close"
    private boolean closeKeyArmed;

    public IPadScreen(boolean openKeyStillHeld) {
        super(Component.translatable("screen.ipadmod.title"));
        this.closeKeyArmed = !openKeyStillHeld;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ closing

    @Override
    public void onClose() {
        closing = true; // actual close happens in tick() once the shrink animation is done
    }

    @Override
    public void tick() {
        super.tick();
        if (closing && t <= 0f) {
            this.minecraft.gui.setScreen(null);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (closeKeyArmed && IPadModClient.OPEN_KEY.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (IPadModClient.OPEN_KEY.matches(event)) {
            closeKeyArmed = true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) {
            return true;
        }
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();
            int hit = iconAt(mx, my);
            if (hit >= 0) {
                pulse[hit] = 1f;
                return true;
            }
            boolean insideBody = mx >= bodyX && mx < bodyX + bodyW && my >= bodyY && my < bodyY + bodyH;
            if (!insideBody) {
                onClose(); // click outside the iPad closes it
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private int iconAt(double mx, double my) {
        for (int i = 0; i < TOTAL; i++) {
            if (mx >= ix[i] && mx < ix[i] + is[i] && my >= iy[i] && my < iy[i] + is[i]) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);

        // frame-rate independent timing
        long now = System.nanoTime();
        float dt = Math.min((now - lastNanos) / 1_000_000_000f, 0.05f);
        lastNanos = now;

        if (closing) {
            t = Math.max(0f, t - dt / CLOSE_SECONDS);
        } else {
            t = Math.min(1f, t + dt / OPEN_SECONDS);
        }
        float e = closing ? easeInCubic(t) : easeOutBack(t); // springy open, quick smooth close
        float a = clamp01(t * 1.8f);                         // overall opacity
        float ta = clamp01((t - 0.55f) / 0.45f);             // text fades in last

        // parallax: the iPad drifts slightly toward the cursor
        float follow = Math.min(1f, dt * 8f);
        parX += (((mouseX - width / 2f) / width) * 16f - parX) * follow;
        parY += (((mouseY - height / 2f) / height) * 10f - parY) * follow;

        // dim the world behind it
        g.fill(0, 0, width, height, argb(0x000000, a * 0.35f));

        // ---- body geometry
        float scale = 0.78f + 0.22f * e;
        int ph = Math.round(Math.min(height * 0.80f, width * 0.86f / 1.36f) * scale);
        int pw = Math.round(ph * 1.36f);
        int cx = Math.round(width / 2f + parX);
        int cy = Math.round(height / 2f + parY + (1f - e) * height * 0.22f);
        int x = cx - pw / 2;
        int y = cy - ph / 2;
        bodyX = x;
        bodyY = y;
        bodyW = pw;
        bodyH = ph;

        int r = Math.max(6, pw / 28);
        for (int i = 3; i >= 1; i--) { // soft shadow
            fillRound(g, x - i * 2, y + i * 3, pw + i * 4, ph + i * 3, r + i * 2, argb(0x000000, a * 0.10f));
        }
        fillRound(g, x, y, pw, ph, r, argb(0x5A5A62, a));                 // aluminium edge
        fillRound(g, x + 1, y + 1, pw - 2, ph - 2, r - 1, argb(0x1C1C20, a)); // bezel

        int b = Math.max(4, ph / 28);
        int sx = x + b, sy = y + b, sw = pw - 2 * b, sh = ph - 2 * b;
        int sr = Math.max(3, r - b + 2);

        g.fill(cx - 1, y + b / 2 - 1, cx + 2, y + b / 2 + 2, argb(0x34343A, a)); // camera

        // ---- wallpaper (vertical gradient, rounded corners)
        for (int dy = 0; dy < sh; dy += 2) {
            float f = dy / (float) sh;
            int rgb = f < 0.5f ? lerpRgb(0x1E2A78, 0x7B3FA0, f * 2f) : lerpRgb(0x7B3FA0, 0xF0707A, (f - 0.5f) * 2f);
            int in = cornerInset(dy, sh, sr);
            g.fill(sx + in, sy + dy, sx + sw - in, sy + Math.min(dy + 2, sh), argb(rgb, a));
        }

        // ---- status bar
        if (ta > 0.03f) {
            g.text(this.font, CLOCK.format(LocalDateTime.now()), sx + 12, sy + 7, argb(0xFFFFFF, ta), true);
            int bx = sx + sw - 32, by = sy + 6;
            g.outline(bx, by, 20, 9, argb(0xFFFFFF, ta * 0.8f));
            g.fill(bx + 2, by + 2, bx + 2 + 14, by + 7, argb(0xFFFFFF, ta));
            g.fill(bx + 20, by + 3, bx + 22, by + 6, argb(0xFFFFFF, ta * 0.8f));
        }

        // ---- icon layout
        int margin = sw / 14;
        int gridTop = sy + (int) (sh * 0.17f);
        int gridBottom = sy + (int) (sh * 0.72f);
        int cellW = (sw - 2 * margin) / COLS;
        int cellH = (gridBottom - gridTop) / ROWS;
        int s = (int) Math.min(cellW * 0.62f, cellH * 0.60f);
        for (int i = 0; i < APPS.length; i++) {
            ix[i] = sx + margin + (i % COLS) * cellW + (cellW - s) / 2;
            iy[i] = gridTop + (i / COLS) * cellH + (cellH - s) / 2 - this.font.lineHeight / 2;
            is[i] = s;
        }

        // dock
        int dockH = (int) (sh * 0.17f);
        int dockW = (int) (sw * 0.46f);
        int dockX = sx + (sw - dockW) / 2;
        int dockY = sy + sh - dockH - (int) (sh * 0.04f);
        fillRound(g, dockX, dockY, dockW, dockH, dockH / 3, argb(0xFFFFFF, a * 0.22f));
        int ds = (int) (dockH * 0.70f);
        for (int k = 0; k < DOCK.length; k++) {
            int i = APPS.length + k;
            ix[i] = dockX + k * (dockW / DOCK.length) + (dockW / DOCK.length - ds) / 2;
            iy[i] = dockY + (dockH - ds) / 2;
            is[i] = ds;
        }

        // ---- icons
        float hoverFollow = Math.min(1f, dt * 16f);
        for (int i = 0; i < TOTAL; i++) {
            boolean over = !closing && mouseX >= ix[i] && mouseX < ix[i] + is[i]
                    && mouseY >= iy[i] && mouseY < iy[i] + is[i];
            hover[i] += ((over ? 1f : 0f) - hover[i]) * hoverFollow;
            pulse[i] = Math.max(0f, pulse[i] - dt * 3.5f);

            App app = i < APPS.length ? APPS[i] : DOCK[i - APPS.length];
            int grow = Math.round(hover[i] * 3f - pulse[i] * 3f);
            int size = is[i] + grow * 2;
            int rgb = lerpRgb(app.rgb(), 0xFFFFFF, hover[i] * 0.18f + pulse[i] * 0.25f);
            fillRound(g, ix[i] - grow, iy[i] - grow, size, size, size / 4, argb(rgb, a));

            if (ta > 0.03f) {
                String glyph = app.name().substring(0, 1);
                int gw = this.font.width(glyph);
                g.text(this.font, glyph, ix[i] + (is[i] - gw) / 2, iy[i] + (is[i] - this.font.lineHeight) / 2 + 1,
                        argb(0xFFFFFF, ta), true);
                if (i < APPS.length) {
                    int lw = this.font.width(app.name());
                    g.text(this.font, app.name(), ix[i] + (is[i] - lw) / 2, iy[i] + is[i] + 4,
                            argb(0xFFFFFF, ta), true);
                }
            }
        }

        // home indicator
        int hw = Math.max(20, sw / 6);
        g.fill(sx + (sw - hw) / 2, sy + sh - 6, sx + (sw + hw) / 2, sy + sh - 3, argb(0xFFFFFF, a * 0.85f));
    }

    // ------------------------------------------------------------------ helpers

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    private static float easeOutBack(float x) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float p = x - 1f;
        return 1f + c3 * p * p * p + c1 * p * p;
    }

    private static float easeInCubic(float x) {
        return x * x * x;
    }

    private static int lerpRgb(int a, int b, float f) {
        f = clamp01(f);
        int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * f);
        int gr = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * f);
        int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * f);
        return (r << 16) | (gr << 8) | bl;
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (clamp01(alpha) * 255f) << 24) | (rgb & 0xFFFFFF);
    }

    /** How many pixels to cut off the left/right of row {@code dy} so the corners look round. */
    private static int cornerInset(int dy, int h, int r) {
        int d = Math.min(dy, h - 1 - dy);
        if (d >= r) {
            return 0;
        }
        double k = r - d - 0.5;
        return (int) Math.ceil(r - Math.sqrt(Math.max(0.0, r * r - k * k)));
    }

    private static void fillRound(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int dy = 0; dy < r; dy++) {
            int in = cornerInset(dy, h, r);
            g.fill(x + in, y + dy, x + w - in, y + dy + 1, color);
            g.fill(x + in, y + h - 1 - dy, x + w - in, y + h - dy, color);
        }
        if (h > 2 * r) {
            g.fill(x, y + r, x + w, y + h - r, color);
        }
    }
}

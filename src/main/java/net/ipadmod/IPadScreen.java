package net.ipadmod;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * A black iPad that slides up from the bottom of the screen, held by your own Minecraft arms,
 * with a playable block-stacking game on it. Normal (non-pausing) screen, so the mouse is free.
 */
public class IPadScreen extends Screen {

    private static final float OPEN_SECONDS = 0.50f;
    private static final float CLOSE_SECONDS = 0.30f;

    /** Kept between opens, so closing the iPad just pauses your game. */
    private static final TetrisGame GAME = new TetrisGame();

    private static final int[] PIECE = {0x22D3EE, 0xFACC15, 0xA855F7, 0x4ADE80, 0xEF4444, 0x3B82F6, 0xFB923C};
    private static final String[] BTN_LABEL = {"<", ">", "ROT", "v", "DROP"};
    private static final int B_LEFT = 0, B_RIGHT = 1, B_ROT = 2, B_DOWN = 3, B_DROP = 4;

    private float t = 0f;
    private boolean closing = false;
    private long lastNanos = System.nanoTime();
    private boolean closeKeyArmed;

    private float startHover = 0f;
    private float startPress = 0f;
    private final float[] btnHover = new float[5];
    private final float[] btnPulse = new float[5];

    // layout from the last frame (for clicks)
    private int sbx, sby, sbw, sbh;
    private final int[] bX = new int[5];
    private final int[] bY = new int[5];
    private final int[] bW = new int[5];
    private final int[] bH = new int[5];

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
        closing = true;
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
        if (!closing) {
            int k = event.key();
            if (GAME.state != TetrisGame.State.PLAYING) {
                if (k == 257 || k == 335 || k == 32) { // Enter, keypad Enter, Space
                    startPress = 1f;
                    GAME.start();
                    return true;
                }
            } else {
                switch (k) {
                    case 263, 65 -> GAME.move(-1, 0);      // Left, A
                    case 262, 68 -> GAME.move(1, 0);       // Right, D
                    case 264, 83 -> GAME.softDrop();       // Down, S
                    case 265, 87, 88 -> GAME.rotate(true); // Up, W, X
                    case 90 -> GAME.rotate(false);         // Z
                    case 32 -> GAME.hardDrop();            // Space
                    default -> {
                        return super.keyPressed(event);
                    }
                }
                return true;
            }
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
            if (GAME.state != TetrisGame.State.PLAYING) {
                if (inside(mx, my, sbx, sby, sbw, sbh)) {
                    startPress = 1f;
                    GAME.start();
                    return true;
                }
            } else {
                for (int i = 0; i < 5; i++) {
                    if (inside(mx, my, bX[i], bY[i], bW[i], bH[i])) {
                        btnPulse[i] = 1f;
                        switch (i) {
                            case B_LEFT -> GAME.move(-1, 0);
                            case B_RIGHT -> GAME.move(1, 0);
                            case B_ROT -> GAME.rotate(true);
                            case B_DOWN -> GAME.softDrop();
                            default -> GAME.hardDrop();
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return w > 0 && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);

        long now = System.nanoTime();
        float dt = Math.min((now - lastNanos) / 1_000_000_000f, 0.05f);
        lastNanos = now;

        if (closing) {
            t = Math.max(0f, t - dt / CLOSE_SECONDS);
        } else {
            t = Math.min(1f, t + dt / OPEN_SECONDS);
            GAME.update(dt);
        }
        // open: glides up from below with a tiny overshoot. close: eases in, then drops away.
        float e = closing ? 1f - cube(1f - t) : easeOutBack(t);

        g.fill(0, 0, width, height, argb(0x000000, clamp01(t) * 0.45f));

        // ---- iPad body
        int ph = Math.round(Math.min(height * 0.80f, width * 0.86f / 1.36f));
        int pw = Math.round(ph * 1.36f);
        float offset = (1f - e) * (height / 2f + ph / 2f + 24f);
        int cx = width / 2;
        int cy = Math.round(height / 2f + offset);
        int x = cx - pw / 2;
        int y = cy - ph / 2;

        int r = Math.max(10, ph / 16);
        for (int i = 4; i >= 1; i--) {
            fillRoundAA(g, x - i * 2, y + i * 3, pw + i * 4, ph + i * 3, r + i * 2, 0x000000, 0.08f);
        }
        fillRoundAA(g, x, y, pw, ph, r, 0x2A2A30, 1f);               // thin dark rim
        fillRoundAA(g, x + 1, y + 1, pw - 2, ph - 2, r - 1, 0x000000, 1f); // black body

        int b = Math.max(5, ph / 26);
        int sx = x + b, sy = y + b, sw = pw - 2 * b, sh = ph - 2 * b;
        int sr = Math.max(5, r - b + 2);
        fillRoundAA(g, sx, sy, sw, sh, sr, 0x0B0B12, 1f);               // screen
        g.fill(cx - 1, y + b / 2 - 1, cx + 2, y + b / 2 + 2, argb(0x1E1E24, 1f)); // camera

        drawTetris(g, mouseX, mouseY, dt, sx, sy, sw, sh);

        // ---- your arms, holding the sides
        int aw = Math.round(ph * 0.20f);
        int ay = y + Math.round(ph * 0.42f);
        int ah = Math.max(aw * 3, height - ay + 4);
        int leftX = x - Math.round(aw * 0.72f);
        int rightX = x + pw - Math.round(aw * 0.28f);
        Identifier skin = skinTexture();
        drawArm(g, skin, 36, 52, 52, 52, leftX, ay, aw, ah);   // left arm (base layer, sleeve layer)
        drawArm(g, skin, 44, 20, 44, 36, rightX, ay, aw, ah);  // right arm
    }

    private Identifier skinTexture() {
        try {
            if (this.minecraft != null && this.minecraft.player != null) {
                return this.minecraft.player.getSkin().body().texturePath();
            }
        } catch (Throwable ignored) {
            // fall back to plain coloured arms
        }
        return null;
    }

    /** Draws the front of an arm from the skin, flipped so the hand is at the top. */
    private static void drawArm(GuiGraphicsExtractor g, Identifier tex, int u, int v, int uo, int vo,
                                int dx, int dy, int dw, int dh) {
        if (tex == null) {
            g.fill(dx, dy, dx + dw, dy + dh, argb(0x2AA6B8, 1f));
            g.fill(dx, dy, dx + dw, dy + dh / 3, argb(0xC99A7B, 1f));
            return;
        }
        for (int layer = 0; layer < 2; layer++) {
            int su = layer == 0 ? u : uo;
            int sv = layer == 0 ? v : vo;
            for (int k = 0; k < 12; k++) {
                int y0 = dy + Math.round(dh * k / 12f);
                int y1 = dy + Math.round(dh * (k + 1) / 12f);
                if (y1 <= y0) {
                    continue;
                }
                g.blit(RenderPipelines.GUI_TEXTURED, tex, dx, y0, (float) su, (float) (sv + (11 - k)),
                        dw, y1 - y0, 4, 1, 64, 64);
            }
        }
    }

    // ------------------------------------------------------------------ the game screen

    private void drawTetris(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt,
                            int sx, int sy, int sw, int sh) {
        int pad = Math.max(8, sw / 50);
        int cell = Math.max(4, (int) (sh * 0.90f) / TetrisGame.H);
        int bw = cell * TetrisGame.W;
        int bh = cell * TetrisGame.H;
        int bx = sx + (sw - bw) / 2;
        int by = sy + (sh - bh) / 2;
        int lh = this.font.lineHeight;

        // board
        g.fill(bx - 2, by - 2, bx + bw + 2, by + bh + 2, argb(0x2A2A36, 1f));
        g.fill(bx, by, bx + bw, by + bh, argb(0x07070C, 1f));
        for (int i = 1; i < TetrisGame.W; i++) {
            g.fill(bx + i * cell, by, bx + i * cell + 1, by + bh, argb(0x15151E, 1f));
        }
        for (int i = 1; i < TetrisGame.H; i++) {
            g.fill(bx, by + i * cell, bx + bw, by + i * cell + 1, argb(0x15151E, 1f));
        }
        for (int row = 0; row < TetrisGame.H; row++) {
            for (int col = 0; col < TetrisGame.W; col++) {
                int v = GAME.board[row][col];
                if (v != 0) {
                    drawCell(g, bx + col * cell, by + row * cell, cell, PIECE[v - 1]);
                }
            }
        }
        if (GAME.state == TetrisGame.State.PLAYING) {
            int gy = GAME.ghostY();
            for (int[] c : TetrisGame.SHAPES[GAME.type][GAME.rot]) {
                int yy = gy + c[1];
                if (yy >= 0) {
                    g.outline(bx + (GAME.px + c[0]) * cell + 1, by + yy * cell + 1, cell - 2, cell - 2,
                            argb(PIECE[GAME.type], 0.45f));
                }
            }
            for (int[] c : TetrisGame.SHAPES[GAME.type][GAME.rot]) {
                int yy = GAME.py + c[1];
                if (yy >= 0) {
                    drawCell(g, bx + (GAME.px + c[0]) * cell, by + yy * cell, cell, PIECE[GAME.type]);
                }
            }
        }

        // left panel: title + stats
        int lx = sx + pad;
        int ly = by + 2;
        String title = "TETRIS";
        int tx = lx;
        for (int i = 0; i < title.length(); i++) {
            String ch = title.substring(i, i + 1);
            g.text(this.font, ch, tx, ly, argb(PIECE[i % 7], 1f), true);
            tx += this.font.width(ch) + 1;
        }
        ly += lh * 2 + 4;
        ly = statLine(g, "SCORE", String.valueOf(GAME.score), lx, ly, lh);
        ly = statLine(g, "LINES", String.valueOf(GAME.lines), lx, ly, lh);
        ly = statLine(g, "LEVEL", String.valueOf(GAME.level), lx, ly, lh);
        int hy = by + bh - lh * 4 - 2;
        g.text(this.font, "A/D  move", lx, hy, argb(0x6B7280, 1f), false);
        g.text(this.font, "W  rotate", lx, hy + lh, argb(0x6B7280, 1f), false);
        g.text(this.font, "S  soft drop", lx, hy + lh * 2, argb(0x6B7280, 1f), false);
        g.text(this.font, "Space  drop", lx, hy + lh * 3, argb(0x6B7280, 1f), false);

        // right panel: next piece + touch buttons
        int rx = bx + bw + pad;
        int rw = sx + sw - rx - pad;
        g.text(this.font, "NEXT", rx, by + 2, argb(0x9CA3AF, 1f), false);
        int ncell = Math.max(3, Math.min(cell * 4 / 5, rw / 5));
        int bs = ncell * 4;
        int nx = rx;
        int ny = by + lh + 6;
        g.fill(nx, ny, nx + bs, ny + bs, argb(0x0E0E16, 1f));
        g.outline(nx, ny, bs, bs, argb(0x2A2A36, 1f));
        if (GAME.state == TetrisGame.State.PLAYING) {
            int[][] cells = TetrisGame.SHAPES[GAME.nextType][0];
            int minX = 9, maxX = -1, minY = 9, maxY = -1;
            for (int[] c : cells) {
                minX = Math.min(minX, c[0]);
                maxX = Math.max(maxX, c[0]);
                minY = Math.min(minY, c[1]);
                maxY = Math.max(maxY, c[1]);
            }
            int ox = nx + (bs - (maxX - minX + 1) * ncell) / 2;
            int oy = ny + (bs - (maxY - minY + 1) * ncell) / 2;
            for (int[] c : cells) {
                drawCell(g, ox + (c[0] - minX) * ncell, oy + (c[1] - minY) * ncell, ncell, PIECE[GAME.nextType]);
            }
        }

        int gap = 4;
        int btnH = Math.max(14, cell * 3 / 2);
        int half = (rw - gap) / 2;
        int top = ny + bs + 10;
        layoutButton(B_LEFT, rx, top, half, btnH);
        layoutButton(B_RIGHT, rx + half + gap, top, half, btnH);
        layoutButton(B_ROT, rx, top + btnH + gap, half, btnH);
        layoutButton(B_DOWN, rx + half + gap, top + btnH + gap, half, btnH);
        layoutButton(B_DROP, rx, top + 2 * (btnH + gap), rw, btnH);
        float follow = Math.min(1f, dt * 16f);
        boolean playing = GAME.state == TetrisGame.State.PLAYING;
        for (int i = 0; i < 5; i++) {
            boolean over = playing && !closing && inside(mouseX, mouseY, bX[i], bY[i], bW[i], bH[i]);
            btnHover[i] += ((over ? 1f : 0f) - btnHover[i]) * follow;
            btnPulse[i] = Math.max(0f, btnPulse[i] - dt * 5f);
            int col = lerpRgb(0x262633, 0x44445A, btnHover[i] * 0.7f + btnPulse[i]);
            fillRoundAA(g, bX[i], bY[i] + Math.round(btnPulse[i]), bW[i], bH[i], 4, col, 1f);
            centerText(g, BTN_LABEL[i], bX[i] + bW[i] / 2, bY[i] + (bH[i] - lh) / 2 + 1, argb(0xFFFFFF, 1f));
        }

        // start / game over overlay with the green button
        if (!playing) {
            g.fill(bx, by, bx + bw, by + bh, argb(0x000000, 0.68f));
            if (GAME.state == TetrisGame.State.OVER) {
                centerText(g, "GAME OVER", bx + bw / 2, by + (int) (bh * 0.28f), argb(0xEF4444, 1f));
                centerText(g, "Score " + GAME.score, bx + bw / 2, by + (int) (bh * 0.28f) + lh + 4, argb(0xFFFFFF, 1f));
            }
            sbw = (int) (bw * 0.82f);
            sbh = Math.max(20, cell * 2);
            sbx = bx + (bw - sbw) / 2;
            sby = by + bh / 2 - sbh / 2 + (int) (bh * 0.08f);
            boolean over = !closing && inside(mouseX, mouseY, sbx, sby, sbw, sbh);
            startHover += ((over ? 1f : 0f) - startHover) * Math.min(1f, dt * 16f);
            startPress = Math.max(0f, startPress - dt * 5f);
            int green = lerpRgb(0x34C759, 0x6EE79A, startHover * 0.55f);
            green = lerpRgb(green, 0x1F8F3A, startPress);
            int push = Math.round(startPress * 2f);
            fillRoundAA(g, sbx, sby + 3, sbw, sbh, sbh / 2, 0x167A30, 1f);     // button edge
            fillRoundAA(g, sbx, sby + push, sbw, sbh, sbh / 2, green, 1f);      // button face
            String label = GAME.state == TetrisGame.State.OVER ? "PLAY AGAIN" : "START";
            centerText(g, label, sbx + sbw / 2, sby + push + (sbh - lh) / 2 + 1, argb(0xFFFFFF, 1f));
        } else {
            sbw = 0;
            sbh = 0;
        }
    }

    private void layoutButton(int i, int x, int y, int w, int h) {
        bX[i] = x;
        bY[i] = y;
        bW[i] = w;
        bH[i] = h;
    }

    private int statLine(GuiGraphicsExtractor g, String label, String value, int x, int y, int lh) {
        g.text(this.font, label, x, y, argb(0x9CA3AF, 1f), false);
        g.text(this.font, value, x, y + lh + 1, argb(0xFFFFFF, 1f), true);
        return y + lh * 2 + 7;
    }

    private void centerText(GuiGraphicsExtractor g, String s, int cx, int y, int color) {
        g.text(this.font, s, cx - this.font.width(s) / 2, y, color, true);
    }

    private static void drawCell(GuiGraphicsExtractor g, int x, int y, int s, int rgb) {
        g.fill(x + 1, y + 1, x + s - 1, y + s - 1, argb(rgb, 1f));
        int light = lerpRgb(rgb, 0xFFFFFF, 0.45f);
        g.fill(x + 1, y + 1, x + s - 1, y + 2, argb(light, 1f));
        g.fill(x + 1, y + 1, x + 2, y + s - 1, argb(light, 1f));
    }

    // ------------------------------------------------------------------ helpers

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    private static float cube(float v) {
        return v * v * v;
    }

    private static float easeOutBack(float x) {
        float c1 = 0.9f;
        float c3 = c1 + 1f;
        float p = x - 1f;
        return 1f + c3 * p * p * p + c1 * p * p;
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

    /** Distance the rounded edge sits in from the left at height {@code yy} (0..r) of a corner. */
    private static double inset(double yy, int r) {
        double k = r - yy;
        return r - Math.sqrt(Math.max(0.0, (double) r * r - k * k));
    }

    private static float coverage(int c, int dy, int r) {
        int n = 0;
        for (int sy = 0; sy < 4; sy++) {
            for (int sx = 0; sx < 4; sx++) {
                double px = c + (sx + 0.5) / 4.0;
                double py = dy + (sy + 0.5) / 4.0;
                if (px >= inset(py, r)) {
                    n++;
                }
            }
        }
        return n / 16f;
    }

    /** Rounded rectangle with anti-aliased (smooth) corners. */
    private static void fillRoundAA(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int rgb, float alpha) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        int full = argb(rgb, alpha);
        if (r == 0) {
            g.fill(x, y, x + w, y + h, full);
            return;
        }
        for (int dy = 0; dy < r; dy++) {
            double a = inset(dy, r);
            double b = inset(dy + 1, r);
            int startFull = (int) Math.ceil(a);
            int firstPartial = (int) Math.floor(b);
            for (int c = firstPartial; c < startFull; c++) {
                float cov = coverage(c, dy, r);
                if (cov <= 0.01f) {
                    continue;
                }
                int col = argb(rgb, alpha * cov);
                g.fill(x + c, y + dy, x + c + 1, y + dy + 1, col);
                g.fill(x + w - 1 - c, y + dy, x + w - c, y + dy + 1, col);
                g.fill(x + c, y + h - 1 - dy, x + c + 1, y + h - dy, col);
                g.fill(x + w - 1 - c, y + h - 1 - dy, x + w - c, y + h - dy, col);
            }
            g.fill(x + startFull, y + dy, x + w - startFull, y + dy + 1, full);
            g.fill(x + startFull, y + h - 1 - dy, x + w - startFull, y + h - dy, full);
        }
        if (h > 2 * r) {
            g.fill(x, y + r, x + w, y + h - r, full);
        }
    }
}

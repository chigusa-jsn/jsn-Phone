package com.chigusa.jsnphone.client.art;

import com.chigusa.jsnphone.JsnPhone;
import com.chigusa.jsnphone.client.PhotoCache;
import com.chigusa.jsnphone.frame.PhotoFrames;
import com.chigusa.jsnphone.net.PhoneNet;
import com.chigusa.jsnphone.photo.PhotoService;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.UUID;

/**
 * 絵を描く画面。1マスあたり 128×128 点。
 * 道具：ペン（太さ）・消しゴム・塗りつぶし・スポイト。色は見本とカラーピッカー。Ctrl+Z / Ctrl+Y で戻す・やり直す。
 */
public class PaintScreen extends Screen {
    private static final int PPB = 128;   // 1マスあたりの点
    private static final int PEN = 0, ERASER = 1, FILL = 2, PICK = 3;
    private static final String[] TOOL_NAMES = {"ペン", "消しゴム", "塗りつぶし", "スポイト"};
    private static final int[] SWATCH = {
            0x000000, 0x404040, 0x808080, 0xC0C0C0, 0xFFFFFF, 0x7A4A2A,
            0xE02020, 0xF07020, 0xF0D020, 0x80D030, 0x20A040, 0x20B0B0,
            0x2070E0, 0x3030A0, 0x8040C0, 0xE060B0, 0xF8C8A8, 0xFFE8B0};
    private static final ResourceLocation TEX = JsnPhone.id("paint_canvas");
    private static final ResourceLocation PICKER = JsnPhone.id("paint_picker");

    private int sizeIdx = 2;   // PhotoFrames.SIZES の番号（はじめは 2×2）
    private int cw, ch;        // キャンバスの点の数
    private int[] pix;         // ARGB
    private DynamicTexture tex;
    private boolean dirty, touched;
    private final Deque<int[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

    private int tool = PEN, radius = 4;
    private float hue = 0F, sat = 0F, val = 0F;   // いまの色（HSV）
    private int color = 0x000000;
    private boolean drawing;
    private double lastX, lastY;

    // 画面の配置
    private int cx, cy;        // キャンバスの左上（画面）
    private float scale;       // 点 → 画面
    private int panelX;        // 右の道具の欄
    private EditBox title;
    private DynamicTexture pickerTex;
    /** ピッカーの大きさ（画面の高さに合わせる：32〜96） */
    private int PK = 96;
    /** 右の欄の下のボタンの上の端 */
    private int bottomY;
    private boolean saving;

    public PaintScreen() {
        super(Component.literal("お絵かき"));
        resize(sizeIdx);
    }

    private void resize(int idx) {
        sizeIdx = idx;
        int[] s = PhotoFrames.SIZES[idx];
        cw = s[0] * PPB;
        ch = s[1] * PPB;
        pix = new int[cw * ch];
        Arrays.fill(pix, 0xFFFFFFFF);
        undo.clear();
        redo.clear();
        touched = false;
        if (tex != null) tex.close();
        tex = new DynamicTexture(cw, ch, false);
        Minecraft.getInstance().getTextureManager().register(TEX, tex);
        dirty = true;
    }

    @Override
    protected void init() {
        panelX = width - 150;
        int availW = panelX - 20, availH = height - 28 - 16;   // 下の1行は説明用
        scale = Math.min(availW / (float) cw, availH / (float) ch);
        int dw = (int) (cw * scale), dh = (int) (ch * scale);
        cx = 10 + (availW - dw) / 2;
        cy = 28 + (availH - dh) / 2;
        String oldTitle = title == null ? "" : title.getValue();
        clearWidgets();
        int x = panelX, y = 8;
        // 道具
        for (int i = 0; i < 4; i++) {
            int t = i;
            addRenderableWidget(Button.builder(Component.literal(TOOL_NAMES[i]), b -> tool = t).bounds(x + (i % 2) * 70, y + (i / 2) * 20, 68, 18).build());
        }
        y += 44;
        addRenderableWidget(Button.builder(Component.literal("－"), b -> radius = Math.max(1, radius - (radius > 8 ? 2 : 1))).bounds(x, y, 20, 18).build());
        addRenderableWidget(Button.builder(Component.literal("＋"), b -> radius = Math.min(40, radius + (radius >= 8 ? 2 : 1))).bounds(x + 118, y, 20, 18).build());
        y += 24;
        bottomY = height - 66;
        int pk = Mth.clamp(swatchY() - 16 - pickerY(), 32, 96);
        if (pickerTex != null && pk != PK) {
            Minecraft.getInstance().getTextureManager().release(PICKER);
            pickerTex = null;
        }
        PK = pk;
        if (pickerTex == null) {
            pickerTex = new DynamicTexture(PK, PK, false);
            Minecraft.getInstance().getTextureManager().register(PICKER, pickerTex);
            redrawPicker();
        }
        // 見本の色は render で描く。下にボタン
        int by = bottomY;
        addRenderableWidget(Button.builder(Component.literal("↶ 戻す"), b -> undo()).bounds(x, by, 68, 18).build());
        addRenderableWidget(Button.builder(Component.literal("↷ やり直す"), b -> redo()).bounds(x + 70, by, 68, 18).build());
        title = new EditBox(font, x, by + 22, 138, 16, Component.literal("題名"));
        title.setMaxLength(24);
        title.setHint(Component.literal("§7題名（なくてもいい）"));
        title.setValue(oldTitle);
        addRenderableWidget(title);
        addRenderableWidget(Button.builder(Component.literal("§a§l保存"), b -> save()).bounds(x, by + 42, 68, 20).build());
        addRenderableWidget(Button.builder(Component.literal("やめる"), b -> onClose()).bounds(x + 70, by + 42, 68, 20).build());
        // 大きさ（描きはじめる前だけ）
        int sx = 10;
        for (int i = 0; i < PhotoFrames.SIZES.length; i++) {
            int idx = i;
            int[] s = PhotoFrames.SIZES[i];
            Button b = addRenderableWidget(Button.builder(Component.literal((i == sizeIdx ? "§e" : "") + s[0] + "×" + s[1]), x2 -> {
                if (touched) return;
                resize(idx);
                rebuildWidgets();
            }).bounds(sx, 6, 34, 16).build());
            b.active = !touched || i == sizeIdx;
            sx += 36;
        }
    }

    // ------------------------------------------------------------------ 色

    private void setHsv(float h, float s, float v) {
        hue = h;
        sat = s;
        val = v;
        color = Mth.hsvToRgb(h, s, v) & 0xFFFFFF;
    }

    private void setColor(int rgb) {
        color = rgb & 0xFFFFFF;
        float[] hsv = java.awt.Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        redrawPicker();
    }

    private void redrawPicker() {
        NativeImage img = pickerTex.getPixels();
        if (img == null) return;
        for (int y = 0; y < PK; y++)
            for (int x = 0; x < PK; x++) {
                int c = Mth.hsvToRgb(hue, x / (float) (PK - 1), 1F - y / (float) (PK - 1));
                img.setPixelRGBA(x, y, 0xFF000000 | (c & 255) << 16 | (c >> 8 & 255) << 8 | (c >> 16 & 255));
            }
        pickerTex.upload();
    }

    private int pickerY() {
        return 76 + 8;
    }

    /** 色の見本（9色×2段）の上の端：下のボタンのすぐ上 */
    private int swatchY() {
        return bottomY - 34;
    }

    // ------------------------------------------------------------------ 描く

    private void pushUndo() {
        undo.push(pix.clone());
        while (undo.size() > 30) undo.removeLast();
        redo.clear();
        touched = true;
    }

    private void undo() {
        if (undo.isEmpty()) return;
        redo.push(pix);
        pix = undo.pop();
        dirty = true;
    }

    private void redo() {
        if (redo.isEmpty()) return;
        undo.push(pix);
        pix = redo.pop();
        dirty = true;
    }

    /** 画面の点 → キャンバスの点（外なら NaN） */
    private double[] toCanvas(double mx, double my) {
        return new double[]{(mx - cx) / scale, (my - cy) / scale};
    }

    private boolean inCanvas(double mx, double my) {
        return mx >= cx && my >= cy && mx < cx + cw * scale && my < cy + ch * scale;
    }

    /** 丸いペン先を1つ押す（ふちはなめらかに） */
    private void dab(double px, double py) {
        int c = tool == ERASER ? 0xFFFFFF : color;
        double r = radius;
        int x0 = (int) Math.floor(px - r - 1), x1 = (int) Math.ceil(px + r + 1);
        int y0 = (int) Math.floor(py - r - 1), y1 = (int) Math.ceil(py + r + 1);
        for (int y = Math.max(0, y0); y <= Math.min(ch - 1, y1); y++)
            for (int x = Math.max(0, x0); x <= Math.min(cw - 1, x1); x++) {
                double d = Math.sqrt((x + 0.5 - px) * (x + 0.5 - px) + (y + 0.5 - py) * (y + 0.5 - py));
                double a = Mth.clamp(r + 0.5 - d, 0, 1);
                if (a <= 0) continue;
                int i = y * cw + x, o = pix[i];
                if (a >= 1) pix[i] = 0xFF000000 | c;
                else {
                    int rr = (int) ((o >> 16 & 255) * (1 - a) + (c >> 16 & 255) * a);
                    int gg = (int) ((o >> 8 & 255) * (1 - a) + (c >> 8 & 255) * a);
                    int bb = (int) ((o & 255) * (1 - a) + (c & 255) * a);
                    pix[i] = 0xFF000000 | rr << 16 | gg << 8 | bb;
                }
            }
        dirty = true;
    }

    private void stroke(double ax, double ay, double bx, double by) {
        double len = Math.hypot(bx - ax, by - ay);
        double step = Math.max(0.5, radius * 0.35);
        int n = Math.max(1, (int) Math.ceil(len / step));
        for (int i = 1; i <= n; i++) dab(ax + (bx - ax) * i / n, ay + (by - ay) * i / n);
    }

    /** 塗りつぶし（近い色もいっしょに。すきまの無い範囲） */
    private void fill(int sx, int sy) {
        if (sx < 0 || sy < 0 || sx >= cw || sy >= ch) return;
        int target = pix[sy * cw + sx] & 0xFFFFFF, rep = 0xFF000000 | color;
        if (target == color) return;
        boolean[] seen = new boolean[cw * ch];
        int[] stack = new int[cw * ch];
        int sp = 0;
        stack[sp++] = sy * cw + sx;
        seen[sy * cw + sx] = true;
        while (sp > 0) {
            int i = stack[--sp];
            pix[i] = rep;
            int x = i % cw, y = i / cw;
            int[] nb = {x > 0 ? i - 1 : -1, x < cw - 1 ? i + 1 : -1, y > 0 ? i - cw : -1, y < ch - 1 ? i + cw : -1};
            for (int j : nb) {
                if (j < 0 || seen[j]) continue;
                if (!close(pix[j] & 0xFFFFFF, target)) continue;
                seen[j] = true;
                stack[sp++] = j;
            }
        }
        dirty = true;
    }

    private static boolean close(int a, int b) {
        int dr = (a >> 16 & 255) - (b >> 16 & 255), dg = (a >> 8 & 255) - (b >> 8 & 255), db = (a & 255) - (b & 255);
        return dr * dr + dg * dg + db * db <= 48 * 48;
    }

    // ------------------------------------------------------------------ マウス・キー

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        // ピッカー
        int px = panelX, py = pickerY();
        if (mx >= px && mx < px + PK && my >= py && my < py + PK) {
            setHsv(hue, (float) ((mx - px) / (PK - 1)), 1F - (float) ((my - py) / (PK - 1)));
            return true;
        }
        if (mx >= px + PK + 8 && mx < px + PK + 22 && my >= py && my < py + PK) {
            setHsv((float) ((my - py) / PK), sat, val);
            redrawPicker();
            return true;
        }
        // 見本の色
        for (int i = 0; i < SWATCH.length; i++) {
            int sx = panelX + (i % 9) * 15, sy = swatchY() + (i / 9) * 15;
            if (mx >= sx && mx < sx + 14 && my >= sy && my < sy + 13) {
                setColor(SWATCH[i]);
                return true;
            }
        }
        if (button == 0 && inCanvas(mx, my)) {
            double[] c = toCanvas(mx, my);
            switch (tool) {
                case FILL -> {
                    pushUndo();
                    fill((int) c[0], (int) c[1]);
                }
                case PICK -> setColor(pix[(int) c[1] * cw + (int) c[0]]);
                default -> {
                    pushUndo();
                    drawing = true;
                    lastX = c[0];
                    lastY = c[1];
                    dab(c[0], c[1]);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (drawing) {
            double[] c = toCanvas(mx, my);
            stroke(lastX, lastY, c[0], c[1]);
            lastX = c[0];
            lastY = c[1];
            return true;
        }
        int px = panelX, py = pickerY();
        if (mx >= px - 4 && mx < px + PK + 4 && my >= py - 4 && my < py + PK + 4) {
            setHsv(hue, Mth.clamp((float) ((mx - px) / (PK - 1)), 0, 1), 1F - Mth.clamp((float) ((my - py) / (PK - 1)), 0, 1));
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        drawing = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        radius = Mth.clamp(radius + (sy > 0 ? 1 : -1), 1, 40);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (title != null && title.isFocused()) return super.keyPressed(key, scan, mods);
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (ctrl && key == GLFW.GLFW_KEY_Z) { undo(); return true; }
        if (ctrl && key == GLFW.GLFW_KEY_Y) { redo(); return true; }
        if (key == GLFW.GLFW_KEY_B) { tool = PEN; return true; }
        if (key == GLFW.GLFW_KEY_E) { tool = ERASER; return true; }
        if (key == GLFW.GLFW_KEY_G) { tool = FILL; return true; }
        if (key == GLFW.GLFW_KEY_I) { tool = PICK; return true; }
        return super.keyPressed(key, scan, mods);
    }

    // ------------------------------------------------------------------ 描画

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        if (dirty) {
            NativeImage img = tex.getPixels();
            if (img != null) {
                for (int i = 0; i < pix.length; i++) {
                    int c = pix[i];
                    img.setPixelRGBA(i % cw, i / cw, 0xFF000000 | (c & 255) << 16 | (c >> 8 & 255) << 8 | (c >> 16 & 255));
                }
                tex.upload();
            }
            dirty = false;
        }
        int dw = (int) (cw * scale), dh = (int) (ch * scale);
        g.fill(cx - 3, cy - 3, cx + dw + 3, cy + dh + 3, 0xFF6A4A2A);
        g.blit(TEX, cx, cy, dw, dh, 0, 0, cw, ch, cw, ch);
        // ペン先の丸
        if (inCanvas(mx, my) && (tool == PEN || tool == ERASER)) {
            int r = Math.max(1, (int) (radius * scale));
            g.renderOutline(mx - r, my - r, r * 2, r * 2, 0x80000000);
        }
        int x = panelX;
        g.drawString(font, "太さ " + radius, x + 50, 52 + 5, 0xFFFFFF);
        g.drawString(font, "§7いま：" + TOOL_NAMES[tool], x, 76, 0xFFFFFF);
        // ピッカー
        int py = pickerY();
        g.blit(PICKER, x, py, PK, PK, 0, 0, PK, PK, PK, PK);
        int sx = x + (int) (sat * (PK - 1)), sy = py + (int) ((1 - val) * (PK - 1));
        g.renderOutline(sx - 2, sy - 2, 5, 5, val > 0.5 ? 0xFF000000 : 0xFFFFFFFF);
        for (int i = 0; i < PK; i++) g.fill(x + PK + 8, py + i, x + PK + 22, py + i + 1, 0xFF000000 | Mth.hsvToRgb(i / (float) PK, 1F, 1F));
        int hy = py + (int) (hue * PK);
        g.fill(x + PK + 6, hy - 1, x + PK + 24, hy + 1, 0xFFFFFFFF);
        // いまの色
        g.fill(x + PK + 8, py + PK + 2, x + PK + 22, py + PK + 12, 0xFF000000 | color);
        for (int i = 0; i < SWATCH.length; i++) {
            int bx = x + (i % 9) * 15, by = swatchY() + (i / 9) * 15;
            g.fill(bx, by, bx + 14, by + 13, 0xFF202020);
            g.fill(bx + 1, by + 1, bx + 13, by + 12, 0xFF000000 | SWATCH[i]);
        }
        String help = "§8B ペン・E 消しゴム・G 塗る・I スポイト・ホイールで太さ・Ctrl+Z 戻す";
        if (font.width(help) > panelX - 14) help = "§8B ペン・E 消す・G 塗る・I スポイト・Ctrl+Z";
        g.drawString(font, help, 10, height - 12, 0xFFFFFF);
        if (saving) g.drawCenteredString(font, "§e保存中…", cx + dw / 2, cy + dh / 2, 0xFFFFFF);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF0302A24);
    }

    // ------------------------------------------------------------------ 保存

    private void save() {
        if (saving) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        saving = true;
        try {
            BufferedImage b = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB);
            b.setRGB(0, 0, cw, ch, pix, 0, cw);
            byte[] jpg = jpeg(b, 0.92F);
            if (jpg.length > PhotoService.MAX_BYTES) jpg = jpeg(b, 0.75F);
            if (jpg.length > PhotoService.MAX_BYTES) jpg = jpeg(b, 0.5F);
            String id = UUID.randomUUID().toString().replace("-", "");
            // 自分の画面にはすぐ出す
            NativeImage local = new NativeImage(cw, ch, false);
            for (int i = 0; i < pix.length; i++) {
                int c = pix[i];
                local.setPixelRGBA(i % cw, i / cw, 0xFF000000 | (c & 255) << 16 | (c >> 8 & 255) << 8 | (c >> 16 & 255));
            }
            PhotoCache.putLocal(id, local);
            int[] s = PhotoFrames.SIZES[sizeIdx];
            String t = title == null ? "" : title.getValue().replace(":", "：").replace("|", "｜").strip();
            String meta = cw + "|" + ch + "|art:" + s[0] + ":" + s[1] + ":" + t;
            int total = (jpg.length + PhotoService.CHUNK - 1) / PhotoService.CHUNK;
            for (int i = 0; i < total; i++) {
                byte[] part = Arrays.copyOfRange(jpg, i * PhotoService.CHUNK, Math.min(jpg.length, (i + 1) * PhotoService.CHUNK));
                PacketDistributor.sendToServer(new PhoneNet.PhotoUp(id, i, total, part, i == 0 ? meta : ""));
            }
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.VILLAGER_WORK_CARTOGRAPHER, 1.0F));
            onClose();
        } catch (Exception e) {
            JsnPhone.LOG.warn("絵を保存できなかった", e);
            saving = false;
        }
    }

    private static byte[] jpeg(BufferedImage b, float quality) throws Exception {
        ImageWriter wr = ImageIO.getImageWritersByFormatName("jpg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(out)) {
            wr.setOutput(ios);
            ImageWriteParam p = wr.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            wr.write(null, new IIOImage(b, null, null), p);
        } finally {
            wr.dispose();
        }
        return out.toByteArray();
    }

    @Override
    public void onClose() {
        if (touched && !saving && !confirmClose) {
            confirmClose = true;
            Minecraft.getInstance().player.displayClientMessage(Component.literal("§e保存しないで閉じる？ もう一度「やめる」かEscで閉じる"), true);
            return;
        }
        super.onClose();
    }

    private boolean confirmClose;

    @Override
    public void removed() {
        Minecraft.getInstance().getTextureManager().release(TEX);
        Minecraft.getInstance().getTextureManager().release(PICKER);
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

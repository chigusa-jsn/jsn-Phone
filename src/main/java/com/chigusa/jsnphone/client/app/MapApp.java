package com.chigusa.jsnphone.client.app;

import com.chigusa.jsnphone.JsnPhone;
import com.chigusa.jsnphone.client.PhoneClient;
import com.chigusa.jsnphone.client.map.MapTiles;
import com.chigusa.jsnphone.client.map.Nav;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** 地図：まわりの地形（見たことのある所）と、自分・フレンドの場所。押した所やフレンドへナビできる */
public class MapApp extends App {
    private static final float[] ZOOMS = {0.5F, 1, 2, 4};   // 1マスが何ピクセルか
    private static final ResourceLocation TEX = JsnPhone.id("map/view");
    private static int zoom = 2;
    private double cx, cz;
    private boolean follow = true;
    private DynamicTexture tex;
    private int tw, th, builtVersion = -1, builtZoom = -1;
    private double builtX = Double.NaN, builtZ;
    private Double pinX, pinZ;
    private String pickFriend, pickName;

    @Override
    public String title() {
        return "地図";
    }

    @Override
    public void open() {
        request("friends", "list", null);
    }

    @Override
    public void tick() {
        if (s.ticks % 40 == 0) request("friends", "list", null);
    }

    private float scale() {
        return ZOOMS[zoom];
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Player me = mc.player;
        int top = y + 18, mh = h - 18;
        g.fill(x, top, x + w, y + h, 0xFF1E1E24);
        if (me == null) return;
        if (follow) {
            cx = me.getX();
            cz = me.getZ();
        }
        build(w, mh);
        if (tex != null) g.blit(TEX, x, top, w, mh, 0, 0, tw, th, tw, th);
        float sc = scale();
        String myDim = me.level().dimension().location().toString();
        // 地図を押したら、そこに印（ピンやボタンは、あとで登録するのでそちらが先にきく）
        s.hot(x, top, w, mh, () -> tap(x, top, w, mh, mx, my));

        // フレンド
        JsonObject o = PhoneClient.CACHE.get("friends");
        if (o != null && o.has("friends")) {
            for (JsonElement el : o.getAsJsonArray("friends")) {
                JsonObject f = el.getAsJsonObject();
                if (!f.has("x") || !str(f, "dim").equals(myDim)) continue;
                int px = x + w / 2 + (int) Math.round((f.get("x").getAsDouble() - cx) * sc);
                int py = top + mh / 2 + (int) Math.round((f.get("z").getAsDouble() - cz) * sc);
                if (px < x + 2 || px > x + w - 2 || py < top + 2 || py > y + h - 2) continue;
                String id = str(f, "uuid"), name = str(f, "name");
                boolean sel = id.equals(pickFriend) || id.equals(Nav.friend());
                pin(g, px, py, sel ? 0xFFFFC030 : 0xFFE03C3C);
                g.pose().pushPose();
                g.pose().translate(px + 4, py - 12, 0);
                g.pose().scale(0.7F, 0.7F, 1);
                g.drawString(font, name, 0, 0, 0xFFFFFF, true);
                g.pose().popPose();
                s.hot(px - 5, py - 10, 10, 12, () -> {
                    pickFriend = id;
                    pickName = name;
                    pinX = pinZ = null;
                });
            }
        }
        // ナビの目的地・押した所
        double[] t = Nav.target();
        if (t != null && Nav.friend() == null) mark(g, x, top, w, mh, t[0], t[1], 0xFFFFC030);
        if (pinX != null) mark(g, x, top, w, mh, pinX, pinZ, 0xFF40A0FF);

        // 自分（青い点と向き）
        int ex = x + w / 2 + (int) Math.round((me.getX() - cx) * sc), ey = top + mh / 2 + (int) Math.round((me.getZ() - cz) * sc);
        if (ex >= x && ex < x + w && ey >= top && ey < y + h) {
            double yaw = Math.toRadians(me.getYRot());
            for (int i = 2; i <= 7; i++) {
                int lx = ex - (int) Math.round(Math.sin(yaw) * i), ly = ey + (int) Math.round(Math.cos(yaw) * i);
                g.fill(lx, ly, lx + 1, ly + 1, 0xC0FFFFFF);
            }
            g.fill(ex - 3, ey - 3, ex + 4, ey + 4, 0xFFFFFFFF);
            g.fill(ex - 2, ey - 2, ex + 3, ey + 3, 0xFF2F7BE8);
        }

        // 北の印・座標
        g.drawString(font, "§lN", x + 4, top + 3, 0xFFFFFFFF, true);
        String pos = (int) Math.floor(cx) + ", " + (int) Math.floor(cz);
        g.pose().pushPose();
        g.pose().translate(x + 4, top + 14, 0);
        g.pose().scale(0.7F, 0.7F, 1);
        g.drawString(font, pos, 0, 0, 0xFFFFFF, true);
        g.pose().popPose();

        // 右のボタン：拡大・縮小・自分の所へ
        int bx = x + w - 20;
        s.button(g, bx, top + 4, 16, 16, "＋", 0xC0303038, mx, my, () -> zoom = Math.min(ZOOMS.length - 1, zoom + 1));
        s.button(g, bx, top + 22, 16, 16, "－", 0xC0303038, mx, my, () -> zoom = Math.max(0, zoom - 1));
        s.button(g, bx, top + 40, 16, 16, follow ? "§b◎" : "◎", 0xC0303038, mx, my, () -> follow = true);

        // 下の帯：選んだ所へナビ／ナビ中
        int by = y + h - 20;
        if (pickFriend != null) {
            g.fill(x, by - 2, x + w, y + h, 0xE0101018);
            s.button(g, x + 4, by, w - 30, 16, "★ " + cut(pickName, w - 70) + " へナビ", 0xFF2F7BE8, mx, my, () -> {
                Nav.toFriend(pickFriend, pickName);
                pickFriend = null;
            });
            s.button(g, x + w - 22, by, 18, 16, "✕", 0xFF404048, mx, my, () -> pickFriend = null);
        } else if (pinX != null) {
            g.fill(x, by - 2, x + w, y + h, 0xE0101018);
            double px0 = pinX, pz0 = pinZ;
            s.button(g, x + 4, by, w - 30, 16, "★ ここへナビ（" + (int) Math.floor(px0) + ", " + (int) Math.floor(pz0) + "）", 0xFF2F7BE8, mx, my, () -> {
                Nav.toPoint(myDim, px0, pz0);
                pinX = pinZ = null;
            });
            s.button(g, x + w - 22, by, 18, 16, "✕", 0xFF404048, mx, my, () -> pinX = pinZ = null);
        } else if (Nav.active()) {
            g.fill(x, by - 2, x + w, y + h, 0xE0101018);
            g.drawString(font, cut("§eナビ中 §f" + Nav.label(), w - 30), x + 6, by + 4, 0xFFFFFF, false);
            s.button(g, x + w - 22, by, 18, 16, "✕", 0xFF803030, mx, my, Nav::stop);
        }

        header(g, x, y, w, title(), mx, my);
    }

    private void mark(GuiGraphics g, int x, int top, int w, int mh, double wx, double wz, int col) {
        int px = x + w / 2 + (int) Math.round((wx - cx) * scale()), py = top + mh / 2 + (int) Math.round((wz - cz) * scale());
        if (px < x || px >= x + w || py < top || py >= top + mh) return;
        pin(g, px, py, col);
    }

    /** ピン（下の先が場所） */
    private static void pin(GuiGraphics g, int px, int py, int col) {
        g.fill(px - 3, py - 10, px + 4, py - 4, 0xFF000000);
        g.fill(px - 2, py - 9, px + 3, py - 5, col);
        g.fill(px - 1, py - 4, px + 2, py - 2, col);
        g.fill(px, py - 2, px + 1, py, col);
        g.fill(px, py - 8, px + 1, py - 7, 0xFFFFFFFF);
    }

    /** 押した所に印をつける（ボタンなどは先に当たり判定がある） */
    @Override
    public boolean click(double mx, double my, int button) {
        return false;
    }

    private long tappedAt;

    @Override
    public boolean drag(double mx, double my, double dx, double dy) {
        if (System.currentTimeMillis() - tappedAt < 600) {   // 押してすぐひっぱった：印ではなく地図を動かしたい
            pinX = pinZ = null;
            tappedAt = 0;
        }
        follow = false;
        cx -= dx / scale();
        cz -= dy / scale();
        return true;
    }

    @Override
    public boolean scroll(double amount) {
        zoom = Math.max(0, Math.min(ZOOMS.length - 1, zoom + (int) Math.signum(amount)));
        return true;
    }

    /** 地形の絵を作り直す（動いたとき・新しい場所が見えたとき） */
    private void build(int w, int h) {
        boolean resize = tex == null || tw != w || th != h;
        boolean moved = Double.isNaN(builtX) || Math.abs(builtX - cx) * scale() >= 1 || Math.abs(builtZ - cz) * scale() >= 1;
        boolean fresh = builtVersion != MapTiles.version && s.ticks % 10 == 0;
        if (!resize && !moved && !fresh && builtZoom == zoom) return;
        Minecraft mc = Minecraft.getInstance();
        if (resize) {
            if (tex != null) mc.getTextureManager().release(TEX);
            tex = new DynamicTexture(w, h, false);
            mc.getTextureManager().register(TEX, tex);
            tw = w;
            th = h;
        }
        NativeImage img = tex.getPixels();
        if (img == null) return;
        float sc = scale();
        for (int py = 0; py < h; py++) {
            int wz = (int) Math.floor(cz + (py - h / 2 + 0.5) / sc);
            for (int px = 0; px < w; px++) {
                int wx = (int) Math.floor(cx + (px - w / 2 + 0.5) / sc);
                int c = MapTiles.color(wx, wz);
                img.setPixelRGBA(px, py, c == 0 ? 0xFF241E1E : c);
            }
        }
        tex.upload();
        builtX = cx;
        builtZ = cz;
        builtZoom = zoom;
        builtVersion = MapTiles.version;
    }

    @Override
    public boolean back() {
        if (pickFriend != null || pinX != null) {
            pickFriend = null;
            pinX = pinZ = null;
            return true;
        }
        return false;
    }

    /** 地図の空いている所を押したら、そこにピン */
    public void tap(int x, int top, int w, int mh, double mx, double my) {
        pinX = cx + (mx - (x + w / 2.0)) / scale();
        pinZ = cz + (my - (top + mh / 2.0)) / scale();
        pickFriend = null;
        tappedAt = System.currentTimeMillis();
    }
}

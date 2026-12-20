package com.chigusa.jsnphone.client.call;

import com.chigusa.jsnphone.JsnPhone;
import com.chigusa.jsnphone.client.PhoneClient;
import com.chigusa.jsnphone.net.PhoneNet;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ビデオ通話：自分が見ている景色（ふつうの視点のまま）を、絵（1秒に5コマくらい）にして相手へ送る。
 * 視点は変えないので、そのまま歩ける。相手の画面では、映像のすみに自分の顔（スキン）が出る。
 * どちらかがONにすると2人ともON、OFFにすると2人ともOFF（サーバーが決める）。
 * 相手から届いた絵は、画面の右上（スマホを開いているときは電話アプリの中）に出す。
 */
@EventBusSubscriber(modid = JsnPhone.MODID, value = Dist.CLIENT)
public final class VideoCall {
    private static final int W = 320, H = 180, EVERY = 4;   // 送る絵の大きさ・何 tick ごとに撮るか
    private static final ResourceLocation TEX = JsnPhone.id("video/partner");
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "jsn-phone video");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean BUSY = new AtomicBoolean(), DECODING = new AtomicBoolean();

    private static boolean on;
    private static int tick;
    private static boolean wantShot;
    /** 自分でON/OFFを押した時刻（サーバーの返事が来るまで、届いた古い状態で戻さない） */
    private static long changedAt;

    private static DynamicTexture partner;
    private static int pw, ph;
    private static long lastFrame;

    public static boolean on() {
        return on;
    }

    /** 相手の絵が今届いているか（2秒以内） */
    public static boolean receiving() {
        return partner != null && System.currentTimeMillis() - lastFrame < 2000;
    }

    public static ResourceLocation partnerTexture() {
        return TEX;
    }

    public static float partnerAspect() {
        return ph == 0 ? 9F / 16F : (float) ph / pw;
    }

    /** ビデオON（2人とも） */
    public static void start() {
        if (on) return;
        on = true;
        changedAt = System.currentTimeMillis();
        JsonObject o = new JsonObject();
        o.addProperty("on", true);
        PhoneClient.request("call", "video", o);
    }

    /** ビデオOFF（2人とも） */
    public static void stop() {
        if (!on) return;
        on = false;
        changedAt = System.currentTimeMillis();
        JsonObject o = new JsonObject();
        o.addProperty("on", false);
        PhoneClient.request("call", "video", o);
    }

    private static boolean talking() {
        JsonObject o = PhoneClient.CACHE.get("call");
        return o != null && o.has("state") && "talking".equals(o.get("state").getAsString());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            on = false;
            return;
        }
        if (!talking()) {
            if (on) stop();
            if (partner != null && System.currentTimeMillis() - lastFrame > 3000) clearPartner();
            return;
        }
        // 相手がONにした・OFFにした（サーバーが2人ぶんそろえる）
        JsonObject c = PhoneClient.CACHE.get("call");
        boolean want = c != null && c.has("myVideo") && c.get("myVideo").getAsBoolean();
        if (want != on && System.currentTimeMillis() - changedAt > 1500) {
            on = want;
            if (want) mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("§aビデオ通話になった（スマホの電話アプリでOFF）"), true);
        }
        if (on && ++tick % EVERY == 0) wantShot = true;
    }

    /** 世界を描き終わったところ（画面の文字やスマホを描く前）で撮る */
    @SubscribeEvent
    public static void shot(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !wantShot || !on) return;
        wantShot = false;
        if (BUSY.get()) return;   // 前のコマをまだ作っている
        Minecraft mc = Minecraft.getInstance();
        NativeImage full;
        try {
            full = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        } catch (Exception ex) {
            return;
        }
        // 小さく縮める。1点ずつ拾うとガビガビになるので、まわりの 3×3 点をならして色を決める
        int fw = full.getWidth(), fh = full.getHeight();
        int[] px = new int[W * H];
        float scale = Math.max(W / (float) fw, H / (float) fh);
        float cw = W / scale, ch = H / scale, ox = (fw - cw) / 2F, oy = (fh - ch) / 2F;
        float step = 1F / scale / 3F;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int rr = 0, gg = 0, bb = 0;
                for (int j = 0; j < 3; j++) {
                    int sy = Math.min(fh - 1, (int) (oy + y / scale + (j + 0.5F) * step));
                    for (int i = 0; i < 3; i++) {
                        int sx = Math.min(fw - 1, (int) (ox + x / scale + (i + 0.5F) * step));
                        int c = full.getPixelRGBA(sx, sy);   // ABGR
                        rr += c & 0xFF;
                        gg += c >> 8 & 0xFF;
                        bb += c >> 16 & 0xFF;
                    }
                }
                px[y * W + x] = (rr / 9) << 16 | (gg / 9) << 8 | bb / 9;
            }
        }
        full.close();
        BUSY.set(true);
        WORK.execute(() -> {
            try {
                BufferedImage b = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
                b.setRGB(0, 0, W, H, px, 0, W);
                byte[] jpg = jpeg(b, 0.75F);
                if (jpg.length > 30_000) jpg = jpeg(b, 0.5F);
                if (jpg.length > 30_000) jpg = jpeg(b, 0.3F);
                byte[] send = jpg;
                if (send.length <= 30_000) Minecraft.getInstance().execute(() -> {
                    if (on) PacketDistributor.sendToServer(new PhoneNet.VideoUp(send));
                });
            } catch (Exception ex) {
                JsnPhone.LOG.debug("ビデオのコマが作れなかった", ex);
            } finally {
                BUSY.set(false);
            }
        });
    }

    private static byte[] jpeg(BufferedImage b, float q) throws Exception {
        ImageWriter wr = ImageIO.getImageWritersByFormatName("jpg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(out)) {
            wr.setOutput(ios);
            ImageWriteParam p = wr.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(q);
            wr.write(null, new IIOImage(b, null, null), p);
        } finally {
            wr.dispose();
        }
        return out.toByteArray();
    }

    /** 相手から絵が届いた（通信のスレッドから呼ばれる） */
    public static void onFrame(byte[] jpg) {
        if (!DECODING.compareAndSet(false, true)) return;   // 前の絵をまだ読んでいるなら、このコマは飛ばす
        WORK.execute(() -> {
            try {
                BufferedImage b = ImageIO.read(new ByteArrayInputStream(jpg));
                if (b == null) return;
                int w = b.getWidth(), h = b.getHeight();
                int[] rgb = b.getRGB(0, 0, w, h, null, 0, w);
                Minecraft.getInstance().execute(() -> upload(w, h, rgb));
            } catch (Exception ex) {
                JsnPhone.LOG.debug("ビデオのコマが読めなかった", ex);
            } finally {
                DECODING.set(false);
            }
        });
    }

    private static void upload(int w, int h, int[] rgb) {
        Minecraft mc = Minecraft.getInstance();
        if (partner == null || pw != w || ph != h) {
            clearPartner();
            partner = new DynamicTexture(w, h, false);
            partner.setFilter(true, false);
            mc.getTextureManager().register(TEX, partner);
            pw = w;
            ph = h;
        }
        NativeImage img = partner.getPixels();
        if (img == null) return;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = rgb[y * w + x];
                img.setPixelRGBA(x, y, 0xFF000000 | (c & 0xFF) << 16 | (c & 0xFF00) | (c >> 16 & 0xFF));
            }
        partner.upload();
        lastFrame = System.currentTimeMillis();
    }

    private static void clearPartner() {
        if (partner != null) {
            Minecraft.getInstance().getTextureManager().release(TEX);
            partner = null;
            pw = ph = 0;
        }
    }

    /** 相手の映像を描く（枠つき）。すみに相手の顔（スキン） */
    public static void drawPartner(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        if (receiving()) {
            g.blit(TEX, x, y, w, h, 0, 0, pw, ph, pw, ph);
            JsonObject o = PhoneClient.CACHE.get("call");
            var conn = Minecraft.getInstance().getConnection();
            if (o != null && o.has("with") && conn != null) {
                try {
                    var info = conn.getPlayerInfo(java.util.UUID.fromString(o.get("with").getAsString()));
                    if (info != null) {
                        int fs = Math.max(12, Math.min(24, h / 4));
                        g.fill(x + w - fs - 3, y + 2, x + w - 1, y + fs + 4, 0xFF000000);
                        net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, info.getSkin(), x + w - fs - 2, y + 3, fs);
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        } else {
            g.fill(x, y, x + w, y + h, 0xFF202028);
            Font f = Minecraft.getInstance().font;
            String m = "§7相手のカメラはOFF";
            g.drawString(f, m, x + (w - f.width(m)) / 2, y + (h - 8) / 2, 0xFFFFFF, false);
        }
    }

    /** スマホを閉じているときは、画面の右上に相手を出す */
    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui || !talking()) return;
        if (!on && !receiving()) return;
        GuiGraphics g = e.getGuiGraphics();
        int sw = g.guiWidth();
        int w = Math.max(96, Math.min(200, sw / 4)), h = Math.round(w * partnerAspect());
        int x = sw - w - 6, y = 6;
        drawPartner(g, x, y, w, h);
        JsonObject o = PhoneClient.CACHE.get("call");
        String name = o != null && o.has("name") ? o.get("name").getAsString() : "";
        Font f = mc.font;
        g.drawString(f, "§a● §f" + name, x + 3, y + h - 10, 0xFFFFFF, true);
        if (on) {
            String a = "§c● REC §7ビデオ通話中", b = "§7OFFはスマホの電話アプリで";
            g.drawString(f, a, x + w - f.width(a), y + h + 4, 0xFFFFFF, true);
            g.drawString(f, b, x + w - f.width(b), y + h + 14, 0xFFFFFF, true);
        }
    }

    private VideoCall() {}
}

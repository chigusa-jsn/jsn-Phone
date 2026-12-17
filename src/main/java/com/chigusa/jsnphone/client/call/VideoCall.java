package com.chigusa.jsnphone.client.call;

import com.chigusa.jsnphone.JsnPhone;
import com.chigusa.jsnphone.client.PhoneClient;
import com.chigusa.jsnphone.net.PhoneNet;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.CameraType;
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
 * ビデオ通話（内カメラ）：カメラをONにすると、自分の前から自分を映す視点になり、
 * 自分の顔と後ろの景色を、小さな絵（1秒に4コマくらい）にして相手へ送る。
 * 相手から届いた絵は、画面の右上（スマホを開いているときは電話アプリの中）に出す。
 */
@EventBusSubscriber(modid = JsnPhone.MODID, value = Dist.CLIENT)
public final class VideoCall {
    private static final int W = 192, H = 108, EVERY = 5;   // 送る絵の大きさ・何 tick ごとに撮るか
    private static final ResourceLocation TEX = JsnPhone.id("video/partner");
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "jsn-phone video");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean BUSY = new AtomicBoolean(), DECODING = new AtomicBoolean();

    private static boolean on;
    private static CameraType before;
    private static int tick;
    private static boolean wantShot;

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

    /** カメラON：内カメラの視点にする */
    public static void start() {
        if (on) return;
        Minecraft mc = Minecraft.getInstance();
        on = true;
        before = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        JsonObject o = new JsonObject();
        o.addProperty("on", true);
        PhoneClient.request("call", "video", o);
    }

    /** カメラOFF：視点をもどす */
    public static void stop() {
        if (!on) return;
        on = false;
        Minecraft mc = Minecraft.getInstance();
        if (before != null) mc.options.setCameraType(before);
        before = null;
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
        if (on) {
            // ほかの理由で視点が変わったら、内カメラにもどす（F5 を押したときなど）
            if (mc.options.getCameraType() != CameraType.THIRD_PERSON_FRONT) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (++tick % EVERY == 0) wantShot = true;
        }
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
        // 小さく縮める（ここは速い：192×108 点だけ拾う）
        int fw = full.getWidth(), fh = full.getHeight();
        int[] px = new int[W * H];
        float scale = Math.max(W / (float) fw, H / (float) fh);
        float cw = W / scale, ch = H / scale, ox = (fw - cw) / 2F, oy = (fh - ch) / 2F;
        for (int y = 0; y < H; y++) {
            int sy = Math.min(fh - 1, (int) (oy + (y + 0.5F) / scale));
            for (int x = 0; x < W; x++) {
                int sx = Math.min(fw - 1, (int) (ox + (x + 0.5F) / scale));
                int c = full.getPixelRGBA(sx, sy);   // ABGR
                px[y * W + x] = (c & 0xFF) << 16 | (c & 0xFF00) | (c >> 16 & 0xFF);
            }
        }
        full.close();
        BUSY.set(true);
        WORK.execute(() -> {
            try {
                BufferedImage b = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
                b.setRGB(0, 0, W, H, px, 0, W);
                byte[] jpg = jpeg(b, 0.6F);
                if (jpg.length > 30_000) jpg = jpeg(b, 0.35F);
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

    /** 相手の映像を描く（枠つき） */
    public static void drawPartner(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        if (receiving()) {
            g.blit(TEX, x, y, w, h, 0, 0, pw, ph, pw, ph);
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
            g.drawString(f, "§c● REC §7あなたのカメラ：ON", x, y + h + 4, 0xFFFFFF, true);
            g.drawString(f, "§7スマホの電話アプリでカメラOFF", x, y + h + 14, 0xFFFFFF, true);
        }
    }

    private VideoCall() {}
}

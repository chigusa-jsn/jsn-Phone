package com.chigusa.jsnphone.client.map;

import com.chigusa.jsnphone.JsnPhone;
import com.chigusa.jsnphone.client.PhoneClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** ナビ：フレンドか地図のピンまで、画面の上に「★ ○○まで 15m」と方向を出す */
@EventBusSubscriber(modid = JsnPhone.MODID, value = Dist.CLIENT)
public final class Nav {
    private static boolean active, known;
    private static String friend, label = "";
    private static String dim = "";
    private static double tx, tz, ty;
    private static int t;

    public static boolean active() {
        return active;
    }

    public static String label() {
        return label;
    }

    public static String friend() {
        return friend;
    }

    public static void toFriend(String uuid, String name) {
        active = true;
        friend = uuid;
        label = name + " の位置";
        known = false;
        PhoneClient.request("friends", "list", null);
        ding(1.4F);
    }

    public static void toPoint(String dimension, double x, double z) {
        active = true;
        friend = null;
        dim = dimension;
        tx = x;
        tz = z;
        ty = Double.NaN;
        known = true;
        label = "ピン（" + (int) Math.floor(x) + ", " + (int) Math.floor(z) + "）";
        ding(1.4F);
    }

    public static void stop() {
        active = false;
        friend = null;
    }

    /** 目的地（地図の印用）。わからなければ null */
    public static double[] target() {
        if (!active || !known) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().toString().equals(dim)) return null;
        return new double[]{tx, tz};
    }

    private static void ding(float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 0.6F));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            stop();
            return;
        }
        if (friend != null) {
            if (++t % 40 == 0) PhoneClient.request("friends", "list", null);   // 2秒ごとに場所を聞く
            known = false;
            JsonObject o = PhoneClient.CACHE.get("friends");
            if (o != null && o.has("friends")) {
                for (JsonElement el : o.getAsJsonArray("friends")) {
                    JsonObject f = el.getAsJsonObject();
                    if (!f.has("uuid") || !f.get("uuid").getAsString().equals(friend)) continue;
                    if (f.has("x")) {
                        known = true;
                        dim = f.get("dim").getAsString();
                        tx = f.get("x").getAsDouble();
                        ty = f.get("y").getAsDouble();
                        tz = f.get("z").getAsDouble();
                    }
                }
            }
            return;
        }
        // ピン：着いたら終わり
        if (mc.level.dimension().location().toString().equals(dim)) {
            double dx = tx - mc.player.getX(), dz = tz - mc.player.getZ();
            if (dx * dx + dz * dz < 9) {
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("§a［地図］着いたよ！"), true);
                ding(2.0F);
                stop();
            }
        }
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null || mc.options.hideGui) return;
        GuiGraphics g = e.getGuiGraphics();
        Font f = mc.font;
        String text;
        if (!known) text = "§e★ §f" + label + " §7（場所がわからない）";
        else if (!mc.level.dimension().location().toString().equals(dim)) text = "§e★ §f" + label + " §7（ちがう世界にいるよ）";
        else {
            double dx = tx - mc.player.getX(), dz = tz - mc.player.getZ();
            int dist = (int) Math.sqrt(dx * dx + dz * dz);
            // 自分の向きから見た方向（0 = 前）
            double ang = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYRot();
            ang = ((ang % 360) + 540) % 360 - 180;
            String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
            String arrow = arrows[Math.floorMod((int) Math.round(ang / 45.0), 8)];
            String h = "";
            if (!Double.isNaN(ty) && Math.abs(ty - mc.player.getY()) >= 6) h = ty > mc.player.getY() ? " §7▲" + (int) (ty - mc.player.getY()) : " §7▼" + (int) (mc.player.getY() - ty);
            text = "§b" + arrow + " §e★ §f" + label + "  §a" + dist + "m" + h;
        }
        int w = f.width(text) + 10, x = (g.guiWidth() - w) / 2, y = 4;
        g.fill(x, y, x + w, y + 13, 0x90000000);
        g.drawString(f, text, x + 5, y + 3, 0xFFFFFF, true);
    }

    private Nav() {}
}

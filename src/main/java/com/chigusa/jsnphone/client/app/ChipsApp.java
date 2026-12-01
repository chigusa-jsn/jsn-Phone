package com.chigusa.jsnphone.client.app;

import com.chigusa.jsnphone.client.PhoneClient;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

/** チップ：カジノチップをスマホに入れて（チャージ）、カジノではそのまま使える。いつでも実物に戻せる */
public class ChipsApp extends App {
    private long amount;

    @Override
    public String title() {
        return "チップ";
    }

    @Override
    public void open() {
        request("chips", "get", null);
    }

    @Override
    public void tick() {
        if (s.ticks % 40 == 0) request("chips", "get", null);
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        g.fill(x, y, x + w, y + h, 0xFF0E1E14);
        JsonObject o = PhoneClient.CACHE.get("chips");
        int yy = y + 24;
        if (o == null) {
            g.drawCenteredString(font, "§7よみこみ中…", x + w / 2, yy + 30, 0xFFFFFF);
        } else if (o.has("error") && !o.has("bank")) {
            for (var l : wrap("§c" + str(o, "error"), w - 12)) {
                g.drawString(font, l, x + 6, yy + 10, 0xFFFFFF, false);
                yy += 10;
            }
        } else {
            long bank = lng(o, "bank"), items = lng(o, "items");
            // カード
            g.fill(x + 8, yy, x + w - 8, yy + 52, 0xFF1A7A40);
            g.fill(x + 8, yy, x + w - 8, yy + 16, 0xFF22944E);
            g.drawString(font, "§l♠ CASINO CHIPS", x + 14, yy + 4, 0xFFE6F8E0, false);
            g.drawString(font, "§7スマホの中", x + 14, yy + 20, 0xFFFFFF, false);
            String b = String.format("%,d 枚", bank);
            g.pose().pushPose();
            g.pose().translate(x + 14, yy + 32, 0);
            g.pose().scale(1.5F, 1.5F, 1);
            g.drawString(font, "§e§l" + b, 0, 0, 0xFFFFFF, false);
            g.pose().popPose();
            yy += 58;
            g.drawString(font, "§7持ち物のチップ： §f" + String.format("%,d 枚", items), x + 8, yy, 0xFFFFFF, false);
            yy += 13;
            boolean canCharge = items > 0;
            s.button(g, x + 6, yy, w - 12, 16, canCharge ? "§l持ち物のチップを全部入れる" : "§7持ち物にチップがないよ", canCharge ? 0xFF1A7A40 : 0xFF24302A, mx, my, () -> {
                if (canCharge) request("chips", "charge", null);
            });
            yy += 22;
            g.fill(x + 6, yy, x + w - 6, yy + 1, 0x30FFFFFF);
            yy += 5;
            g.drawString(font, "§7引き出す（実物のチップにする）", x + 8, yy, 0xFFFFFF, false);
            yy += 11;
            g.fill(x + 6, yy, x + w - 6, yy + 16, 0xFF06100A);
            g.drawCenteredString(font, "§e" + String.format("%,d", amount) + " 枚", x + w / 2, yy + 4, 0xFFFFFF);
            yy += 19;
            long[] steps = {1, 10, 100, 1000};
            int bw = (w - 12) / 4;
            for (int i = 0; i < 4; i++) {
                long v = steps[i];
                s.button(g, x + 6 + i * bw, yy, bw - 2, 14, "+" + v, 0xFF2A4A34, mx, my, () -> amount = Math.min(bank, amount + v));
            }
            yy += 16;
            s.button(g, x + 6, yy, (w - 12) / 2 - 1, 14, "§7クリア", 0xFF24302A, mx, my, () -> amount = 0);
            s.button(g, x + w / 2 + 1, yy, (w - 12) / 2 - 1, 14, "§7ぜんぶ", 0xFF24302A, mx, my, () -> amount = bank);
            yy += 18;
            boolean can = amount > 0 && amount <= bank;
            s.button(g, x + 6, yy, w - 12, 16, can ? "§l引き出す" : "§7引き出す", can ? 0xFFB08A20 : 0xFF24302A, mx, my, () -> {
                if (amount <= 0 || amount > bank) return;
                request("chips", "withdraw", obj("amount", amount));
                amount = 0;
            });
            yy += 22;
            boolean auto = bool(o, "auto");
            s.button(g, x + 6, yy, w - 12, 14, (auto ? "§a● " : "§7○ ") + "勝ったチップはスマホに入れる", auto ? 0xFF1A4A2A : 0xFF24302A, mx, my,
                    () -> request("chips", "auto", obj("amount", auto ? 0 : 1)));
            yy += 18;
            if (o.has("msg")) g.drawString(font, "§a" + cut(str(o, "msg"), w - 12), x + 6, yy, 0xFFFFFF, false);
            else if (o.has("error")) g.drawString(font, "§c" + cut(str(o, "error"), w - 12), x + 6, yy, 0xFFFFFF, false);
            else for (var l : wrap("§8カジノでは、スマホの中のチップから先に使われるよ", w - 12)) {
                g.drawString(font, l, x + 6, yy, 0xFFFFFF, false);
                yy += 10;
            }
        }
        header(g, x, y, w, title(), mx, my);
    }
}

package com.chigusa.jsnphone.client.app;

import net.minecraft.client.gui.GuiGraphics;

/** スマホチェスト：開くとすぐ箱の画面になる（どこからでも開ける自分だけの箱） */
public class ChestApp extends App {
    @Override
    public String title() {
        return "チェスト";
    }

    @Override
    public void open() {
        request("chest", "open", null);
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        g.fill(x, y, x + w, y + h, 0xFF1E1810);
        g.drawCenteredString(font, "§7チェストを開いています…", x + w / 2, y + 60, 0xFFFFFF);
        int yy = y + 90;
        for (var l : wrap("§8どこからでも開ける、自分だけの箱（27マス）。掲示板の納品物もここに届くよ", w - 16)) {
            g.drawString(font, l, x + 8, yy, 0xFFFFFF, false);
            yy += 10;
        }
        s.button(g, x + 20, y + h - 40, w - 40, 18, "もう一度開く", 0xFF6A4A20, mx, my, () -> request("chest", "open", null));
        header(g, x, y, w, title(), mx, my);
    }
}

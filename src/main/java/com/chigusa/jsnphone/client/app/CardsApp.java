package com.chigusa.jsnphone.client.app;

import net.minecraft.client.gui.GuiGraphics;

/** カード：装備中のカードバインダー（jsn-Craft）を開く */
public class CardsApp extends App {
    private boolean failed;

    @Override
    public String title() {
        return "カード";
    }

    @Override
    public void open() {
        failed = !openBinder();
    }

    private static boolean openBinder() {
        try {
            return (boolean) Class.forName("com.chigusa.jsncraft.client.card.CardClient").getMethod("openEquipped").invoke(null);
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        g.fill(x, y, x + w, y + h, 0xFF1E1630);
        int yy = y + 40;
        for (var l : wrap(failed ? "§cカードバインダーを装備していないよ。§7Curios の「カードバインダー」の枠につけると、ここから中身を見たり入れかえたりできるよ"
                : "§7バインダーを開いています…", w - 16)) {
            g.drawString(font, l, x + 8, yy, 0xFFFFFF, false);
            yy += 10;
        }
        s.button(g, x + 20, y + h - 40, w - 40, 18, "もう一度開く", 0xFF5A4A90, mx, my, () -> failed = !openBinder());
        header(g, x, y, w, title(), mx, my);
    }
}

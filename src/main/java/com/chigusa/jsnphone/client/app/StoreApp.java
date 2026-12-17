package com.chigusa.jsnphone.client.app;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import com.chigusa.jsnphone.JsnPhone;

/** アプリストア：ホーム画面に出すアプリを入れたり消したりする（消してもデータは消えない） */
public class StoreApp extends App {
    @Override
    public String title() {
        return "ストア";
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        g.fill(x, y, x + w, y + h, 0xFFF2F3F7);
        int yy = y + 22 - scroll;
        g.drawString(font, "§0§lアプリ", x + 6, yy, 0xFF000000, false);
        yy += 12;
        g.drawString(font, "§8入れたアプリがホーム画面に出るよ", x + 6, yy, 0xFF000000, false);
        yy += 14;
        for (Apps.Info a : Apps.ALL) {
            boolean core = HomeApp.core(a.id());
            boolean in = HomeApp.installed(a.id());
            g.fill(x + 4, yy, x + w - 4, yy + 26, 0xFFFFFFFF);
            g.blit(ResourceLocation.fromNamespaceAndPath(JsnPhone.MODID, "textures/gui/app/" + a.id() + ".png"), x + 7, yy + 3, 20, 20, 0, 0, 32, 32, 32, 32);
            g.drawString(font, "§0" + a.name(), x + 32, yy + 4, 0xFF000000, false);
            g.pose().pushPose();
            g.pose().translate(x + 32, yy + 15, 0);
            g.pose().scale(0.75F, 0.75F, 1);
            g.drawString(font, "§8" + Apps.desc(a.id()), 0, 0, 0xFF000000, false);
            g.pose().popPose();
            String id = a.id();
            if (core) {
                g.drawString(font, "§8いつも", x + w - 40, yy + 9, 0xFF000000, false);
            } else if (in) {
                s.button(g, x + w - 44, yy + 6, 38, 14, "消す", 0xFF9AA0AC, mx, my, () -> HomeApp.setInstalled(id, false));
            } else {
                s.button(g, x + w - 44, yy + 6, 38, 14, "§l入手", 0xFF2F7BE8, mx, my, () -> HomeApp.setInstalled(id, true));
            }
            yy += 28;
        }
        contentH = yy + scroll - y + 10;
        header(g, x, y, w, title(), mx, my);
    }
}

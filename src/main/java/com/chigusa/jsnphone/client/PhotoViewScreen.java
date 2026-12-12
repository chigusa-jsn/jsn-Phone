package com.chigusa.jsnphone.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 写真を画面いっぱいに大きく見る。クリックか Esc でスマホに戻る */
public class PhotoViewScreen extends Screen {
    private final Screen parent;
    private final String id;

    public PhotoViewScreen(Screen parent, String id) {
        super(Component.literal("写真"));
        this.parent = parent;
        this.id = id;
    }

    /** 今の画面（スマホ）から開く */
    public static void open(String id) {
        if (id == null || id.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new PhotoViewScreen(mc.screen, id));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF0000000);
        int m = 12;
        PhotoCache.draw(g, id, m, m, width - m * 2, height - m * 2 - 12, false);
        g.drawCenteredString(font, "§7クリック か Esc で戻る　｜　§bS§7 でパソコンに保存", width / 2, height - 16, 0xFFFFFF);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        onClose();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_S) {
            PhotoCache.export(id);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

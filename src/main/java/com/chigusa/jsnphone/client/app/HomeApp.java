package com.chigusa.jsnphone.client.app;

import com.chigusa.jsnphone.JsnPhone;
import com.chigusa.jsnphone.client.PhoneClient;
import com.chigusa.jsnphone.client.PhoneTheme;
import com.chigusa.jsnphone.client.PhoneTime;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** ホーム画面：時計と、アプリのアイコン */
public class HomeApp extends App {
    @Override
    public String title() {
        return "ホーム";
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        int wall = s.wallpaper();
        PhoneTheme.wallpaper(g, wall, x, y, w, h, s.ticks);
        int tc = PhoneTheme.textOn(wall);
        // 大きな時計
        g.pose().pushPose();
        g.pose().translate(x + w / 2F, y + 10, 0);
        g.pose().scale(2.4F, 2.4F, 1);
        String clock = PhoneTime.clock();
        g.drawString(font, clock, -font.width(clock) / 2, 0, tc, tc != 0xFF202020);
        g.pose().popPose();
        String day = PhoneTime.day() + "日目";
        g.drawString(font, day, x + w / 2 - font.width(day) / 2, y + 34, tc, false);
        // アイコン（ページに分けて並べる。並べ替えた順番は config/jsn_phone_home.txt に覚える）
        JsonObject home = PhoneClient.CACHE.get("home");
        JsonObject av = home != null && home.has("apps") ? home.getAsJsonObject("apps") : new JsonObject();
        List<Apps.Info> apps = ordered();
        int cols = 4, size = 26, rowH = size + 16, gapX = (w - cols * size) / (cols + 1), top = y + 52;
        int rows = Math.max(1, (h - 52 - 16) / rowH), per = cols * rows;
        int pages = Math.max(1, (apps.size() + per - 1) / per);
        page = Math.max(0, Math.min(pages - 1, page));
        for (int k = 0; k < per; k++) {
            int i = page * per + k;
            if (i >= apps.size()) break;
            Apps.Info info = apps.get(i);
            int cx = x + gapX + (k % cols) * (size + gapX), cy = top + (k / cols) * rowH;
            boolean usable = info.need().isEmpty() || bool(av, info.need());
            boolean hover = mx >= cx && mx < cx + size && my >= cy && my < cy + size;
            int wob = edit ? (int) Math.round(Math.sin((s.ticks + i * 7) * 0.6) * 1) : 0;
            if (edit && info.id().equals(picked)) g.fill(cx - 2, cy - 2, cx + size + 2, cy + size + 2, 0xC0FFD040);
            g.blit(ResourceLocation.fromNamespaceAndPath(JsnPhone.MODID, "textures/gui/app/" + info.id() + ".png"), cx + wob, cy - (hover ? 1 : 0), size, size, 0, 0, 32, 32, 32, 32);
            if (!usable) g.fill(cx, cy, cx + size, cy + size, 0x90000000);
            String n = info.name();
            g.pose().pushPose();
            g.pose().translate(cx + size / 2F, cy + size + 2, 0);
            g.pose().scale(0.75F, 0.75F, 1);
            g.drawString(font, n, -font.width(n) / 2, 0, tc, tc != 0xFF202020);
            g.pose().popPose();
            int badge = switch (info.id()) {
                case "messages" -> num(home, "messages");
                case "news" -> Math.min(99, num(home, "news"));
                case "friends" -> num(home, "friends");
                default -> 0;
            };
            if (badge > 0 && !edit) {
                String b = badge > 99 ? "99+" : String.valueOf(badge);
                int bw = Math.max(9, font.width(b) + 4);
                g.fill(cx + size - bw + 3, cy - 3, cx + size + 3, cy + 7, 0xFFE03030);
                g.drawCenteredString(font, b, cx + size - bw / 2 + 3, cy - 2, 0xFFFFFF);
            }
            String id = info.id();
            s.hot(cx, cy, size, size, () -> {
                if (!edit) {
                    s.openById(id);
                } else if (picked == null) {
                    picked = id;
                } else {
                    swap(picked, id);   // 2つ目を押したら入れかえ
                    picked = null;
                }
            });
        }
        // ページの印と、ページ送り
        int dy = y + h - 12;
        if (pages > 1) {
            int dw = pages * 8;
            for (int p = 0; p < pages; p++) {
                int px = x + w / 2 - dw / 2 + p * 8 + 2;
                g.fill(px, dy + 2, px + 4, dy + 6, p == page ? 0xFFFFFFFF : 0x80FFFFFF);
                int pp = p;
                s.hot(px - 2, dy - 2, 8, 12, () -> page = pp);
            }
            if (page > 0) {
                g.drawString(font, "◀", x + 4, dy, tc, false);
                s.hot(x, dy - 4, 16, 16, () -> page--);
            }
            if (page < pages - 1) {
                g.drawString(font, "▶", x + w - 12, dy, tc, false);
                s.hot(x + w - 16, dy - 4, 16, 16, () -> page++);
            }
        }
        // 並べ替えボタン（右上）
        String eb = edit ? "§a完了" : "✎";
        int ebw = font.width(eb) + 6;
        g.fill(x + w - ebw - 3, y + 3, x + w - 3, y + 14, edit ? 0xC0205020 : 0x60000000);
        g.drawString(font, eb, x + w - ebw, y + 5, 0xFFFFFF, false);
        s.hot(x + w - ebw - 3, y + 3, ebw, 11, () -> {
            edit = !edit;
            picked = null;
        });
        if (edit) {
            String hint = picked == null ? "入れかえるアプリを押してね" : "どこと入れかえる？（ページもめくれるよ）";
            g.fill(x, y + 44, x + w, y + 52, 0xA0000000);
            g.pose().pushPose();
            g.pose().translate(x + w / 2F, y + 45, 0);
            g.pose().scale(0.75F, 0.75F, 1);
            g.drawString(font, hint, -font.width(hint) / 2, 0, 0xFFFFD040, false);
            g.pose().popPose();
        }
    }

    // ---------------- ページ・並べ替え ----------------
    private static int page;
    private boolean edit;
    private String picked;
    private static List<String> order;

    private static java.nio.file.Path file() {
        return net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("jsn_phone_home.txt");
    }

    private static List<String> order() {
        if (order == null) {
            order = new java.util.ArrayList<>();
            try {
                if (java.nio.file.Files.exists(file()))
                    for (String l : java.nio.file.Files.readAllLines(file())) if (!l.isBlank()) order.add(l.trim());
            } catch (Exception ignored) {
            }
        }
        return order;
    }

    /** 覚えている順番 → まだ並べていない新しいアプリは後ろに（ストアで消したアプリは出さない） */
    private static List<Apps.Info> ordered() {
        List<Apps.Info> out = new java.util.ArrayList<>();
        for (String id : order()) for (Apps.Info a : Apps.ALL) if (a.id().equals(id)) out.add(a);
        for (Apps.Info a : Apps.ALL) if (!out.contains(a)) out.add(a);
        out.removeIf(a -> !installed(a.id()));
        return out;
    }

    // ---------------- ストアで入れる・消す ----------------
    private static java.util.Set<String> hidden;

    private static java.nio.file.Path hiddenFile() {
        return net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("jsn_phone_hidden.txt");
    }

    private static java.util.Set<String> hidden() {
        if (hidden == null) {
            hidden = new java.util.HashSet<>();
            try {
                if (java.nio.file.Files.exists(hiddenFile()))
                    for (String l : java.nio.file.Files.readAllLines(hiddenFile())) if (!l.isBlank()) hidden.add(l.trim());
            } catch (Exception ignored) {
            }
        }
        return hidden;
    }

    /** 消せないアプリ（設定・ストア） */
    public static boolean core(String id) {
        return id.equals("settings") || id.equals("store");
    }

    public static boolean installed(String id) {
        return core(id) || !hidden().contains(id);
    }

    public static void setInstalled(String id, boolean on) {
        if (core(id)) return;
        if (on) hidden().remove(id);
        else hidden().add(id);
        try {
            java.nio.file.Files.createDirectories(hiddenFile().getParent());
            java.nio.file.Files.write(hiddenFile(), hidden());
        } catch (Exception ignored) {
        }
    }

    private static void swap(String a, String b) {
        if (a.equals(b)) return;
        List<String> ids = new java.util.ArrayList<>();
        for (Apps.Info i : ordered()) ids.add(i.id());
        int ia = ids.indexOf(a), ib = ids.indexOf(b);
        if (ia < 0 || ib < 0) return;
        ids.set(ia, b);
        ids.set(ib, a);
        order = ids;
        try {
            java.nio.file.Files.createDirectories(file().getParent());
            java.nio.file.Files.write(file(), ids);
        } catch (Exception ignored) {
        }
    }

    /** ホイールでページをめくる */
    @Override
    public boolean scroll(double amount) {
        page = Math.max(0, page - (int) Math.signum(amount));
        return true;
    }

    @Override
    public boolean back() {
        if (edit) {
            edit = false;
            picked = null;
            return true;
        }
        return false;
    }

    @Override
    public void onData(String app, JsonObject o) {}
}

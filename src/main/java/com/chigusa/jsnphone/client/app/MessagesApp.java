package com.chigusa.jsnphone.client.app;

import com.chigusa.jsnphone.client.PhoneClient;
import com.chigusa.jsnphone.client.PhoneTime;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** メッセージ：会話の一覧 → 会話（吹き出し）。オフラインの人にも送れる */
public class MessagesApp extends App {
    private String with = "", withName = "";
    private boolean picking;   // 新しく送る相手を選ぶ
    private boolean grouping;  // グループに入れる人を選ぶ
    private final java.util.LinkedHashMap<String, String> chosen = new java.util.LinkedHashMap<>();
    private EditBox box;
    private boolean confirmLeave;

    public MessagesApp() {}

    /** いきなりこの人との会話を開く */
    public MessagesApp(String uuid, String name) {
        with = uuid;
        withName = name;
    }

    @Override
    public String title() {
        return "メッセージ";
    }

    @Override
    public void init() {
        box = null;
        if (!with.isEmpty()) {
            box = s.editBox(s.sx + 4, s.sy + s.sh - 18, s.sw - 34, 14, 200, "メッセージを入力");
        }
    }

    @Override
    public void open() {
        PhoneClient.CACHE.remove("messages");
        if (!with.isEmpty()) request("messages", "open", obj("with", with));
        else request("messages", "list", null);
    }

    private void openThread(String uuid, String name) {
        with = uuid;
        withName = name;
        picking = false;
        scroll = 0;
        s.clearWidgetsFor(this);
        init();
        request("messages", "open", obj("with", uuid));
    }

    @Override
    public boolean back() {
        if (grouping) {
            grouping = false;
            return true;
        }
        if (picking) {
            picking = false;
            return true;
        }
        if (!with.isEmpty()) {
            with = "";
            s.clearWidgetsFor(this);
            init();
            request("messages", "list", null);
            return true;
        }
        return false;
    }

    @Override
    public void onData(String app, JsonObject o) {
        // グループを作ったら、そのままその会話を開く
        if (app.equals("messages") && with.isEmpty() && o.has("group") && o.has("with")) openThread(str(o, "with"), str(o, "name"));
    }

    @Override
    public boolean enter() {
        if (box == null || box.getValue().isBlank()) return false;
        request("messages", "send", obj("to", with, "text", box.getValue()));
        box.setValue("");
        return true;
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        g.fill(x, y, x + w, y + h, 0xFF141418);
        JsonObject o = PhoneClient.CACHE.get("messages");
        if (!with.isEmpty()) {
            renderThread(g, x, y, w, h, mx, my, o);
            String title = o != null && str(o, "with").equals(with) && o.has("name") ? str(o, "name") : withName;
            header(g, x, y, w, title, mx, my);
            if (with.startsWith("g:")) {
                if (confirmLeave) {
                    s.button(g, x + w - 58, y + 2, 54, 12, "§l本当に抜ける", 0xFFC03030, mx, my, () -> {
                        request("messages", "group_leave", obj("id", with));
                        confirmLeave = false;
                        with = "";
                        s.clearWidgetsFor(this);
                        init();
                    });
                } else s.button(g, x + w - 30, y + 2, 26, 12, "抜ける", 0xFF404048, mx, my, () -> confirmLeave = true);
            }
            return;
        }
        int yy = y + 22 - scroll;
        if (grouping) {
            // グループ：2人以上えらぶ
            for (JsonElement e : arr(o, "people")) {
                JsonObject p = e.getAsJsonObject();
                String id = str(p, "uuid"), n = str(p, "name");
                boolean on = chosen.containsKey(id);
                row(g, x, yy, w, mx, my, (on ? "§a✔ " : "") + n, bool(p, "friend") ? "§b★フレンド" : "", 0, 0);
                s.hot(x, yy, w, 26, () -> {
                    if (chosen.containsKey(id)) chosen.remove(id);
                    else if (chosen.size() < 15) chosen.put(id, n);
                });
                yy += 28;
            }
            contentH = yy + scroll - y + 30;
            header(g, x, y, w, "グループに入れる人", mx, my);
            int n = chosen.size();
            s.button(g, x + 6, y + h - 22, w - 12, 18, n < 2 ? "§72人以上えらんでね" : "§l" + (n + 1) + "人でグループを作る", n < 2 ? 0xFF34343C : 0xFF30A050, mx, my, () -> {
                if (chosen.size() < 2) return;
                com.google.gson.JsonArray a = new com.google.gson.JsonArray();
                for (String u : chosen.keySet()) a.add(u);
                JsonObject req = new JsonObject();
                req.add("members", a);
                request("messages", "group_create", req);
                grouping = false;
                picking = false;
                with = "";
                chosen.clear();
            });
            return;
        }
        if (picking) {
            g.fill(x, yy, x + w, yy + 26, 0x2030A050);
            g.drawString(font, "§a§l◆ グループを作る", x + 10, yy + 9, 0xFFFFFF);
            s.hot(x, yy, w, 26, () -> {
                grouping = true;
                chosen.clear();
                scroll = 0;
            });
            yy += 28;
            for (JsonElement e : arr(o, "people")) {
                JsonObject p = e.getAsJsonObject();
                row(g, x, yy, w, mx, my, str(p, "name"), (bool(p, "online") ? "§aオンライン" : "§7オフライン") + (bool(p, "friend") ? " §b★フレンド" : ""), 0, 0);
                String id = str(p, "uuid"), n = str(p, "name");
                s.hot(x, yy, w, 26, () -> openThread(id, n));
                yy += 28;
            }
            if (arr(o, "people").isEmpty()) g.drawCenteredString(font, "§7送れる相手がいないよ", x + w / 2, yy + 10, 0xFFFFFF);
            contentH = yy + scroll - y;
            header(g, x, y, w, "だれに送る？", mx, my);
            return;
        }
        JsonArray threads = arr(o, "threads");
        for (JsonElement e : threads) {
            JsonObject t = e.getAsJsonObject();
            row(g, x, yy, w, mx, my, str(t, "name"), str(t, "last"), lng(t, "time"), num(t, "unread"));
            String id = str(t, "uuid"), n = str(t, "name");
            s.hot(x, yy, w, 26, () -> openThread(id, n));
            yy += 28;
        }
        if (threads.isEmpty()) g.drawCenteredString(font, "§7まだメッセージはないよ", x + w / 2, yy + 20, 0xFFFFFF);
        contentH = yy + scroll - y + 20;
        header(g, x, y, w, title(), mx, my);
        s.button(g, x + w - 30, y + h - 30, 24, 24, "§l＋", s.accent(), mx, my, () -> {
            picking = true;
            scroll = 0;
        });
    }

    private void row(GuiGraphics g, int x, int y, int w, int mx, int my, String name, String sub, long time, int unread) {
        if (mx >= x && mx < x + w && my >= y && my < y + 26) g.fill(x, y, x + w, y + 26, 0x20FFFFFF);
        avatar(g, name, x + 4, y + 3, 20);
        g.drawString(font, "§l" + cut(name, w - 70), x + 28, y + 3, 0xFFFFFF);
        g.drawString(font, cut(sub, w - 34), x + 28, y + 14, 0xFFB0B0B0);
        if (time > 0) {
            String t = PhoneTime.ago(time);
            g.drawString(font, "§8" + t, x + w - font.width(t) - 4, y + 3, 0xFFFFFF);
        }
        if (unread > 0) {
            g.fill(x + w - 14, y + 13, x + w - 4, y + 23, 0xFFE03030);
            g.drawCenteredString(font, String.valueOf(Math.min(9, unread)), x + w - 9, y + 14, 0xFFFFFF);
        }
        g.fill(x + 28, y + 26, x + w, y + 27, 0x20FFFFFF);
    }

    private void renderThread(GuiGraphics g, int x, int y, int w, int h, int mx, int my, JsonObject o) {
        JsonArray msgs = o != null && str(o, "with").equals(with) ? arr(o, "messages") : new JsonArray();
        long seen = lng(o, "seen");
        // 下から積む
        int bottom = y + h - 22, maxW = w * 2 / 3;
        int total = 0;
        for (JsonElement e : msgs) total += bubbleH(e.getAsJsonObject(), maxW) + 6 + (e.getAsJsonObject().has("from") ? 6 : 0);
        contentH = total + 24;
        int yy = bottom - total + scroll;
        for (int i = 0; i < msgs.size(); i++) {
            JsonObject m = msgs.get(i).getAsJsonObject();
            if (bool(m, "system")) {
                g.drawCenteredString(font, "§8" + str(m, "text"), x + w / 2, yy + 2, 0xFFFFFF);
                yy += bubbleH(m, maxW) + 6;
                continue;
            }
            boolean me = bool(m, "me");
            if (m.has("from")) {
                g.pose().pushPose();
                g.pose().translate(x + 6, yy - 1, 0);
                g.pose().scale(0.65F, 0.65F, 1);
                g.drawString(font, "§7" + str(m, "from"), 0, 0, 0xFFFFFF);
                g.pose().popPose();
                yy += 6;
            }
            String text = str(m, "text"), photo = str(m, "photo");
            List<FormattedCharSequence> lines = text.isEmpty() ? List.of() : wrap(text, maxW - 8);
            int bw = 0;
            for (FormattedCharSequence l : lines) bw = Math.max(bw, font.width(l));
            bw += 8;
            if (!photo.isEmpty()) bw = maxW;
            int bh = bubbleH(m, maxW);
            int bx = me ? x + w - bw - 4 : x + 4;
            g.fill(bx, yy, bx + bw, yy + bh, me ? s.accent() : 0xFF34343C);
            int ly = yy + 3;
            if (!photo.isEmpty()) {
                int ph = photoH(photo, maxW);
                com.chigusa.jsnphone.client.PhotoCache.draw(g, photo, bx + 2, yy + 2, bw - 4, ph, false);
                s.hot(bx + 2, yy + 2, bw - 4, ph, () -> com.chigusa.jsnphone.client.PhotoViewScreen.open(photo));
                // 右上の「保存」：自分のパソコンに保存
                int sx = bx + bw - 30, sy = yy + 4;
                g.fill(sx, sy, sx + 26, sy + 11, 0xC0000000);
                g.drawString(font, "§b保存", sx + 2, sy + 2, 0xFFFFFF, false);
                s.hot(sx, sy, 26, 11, () -> com.chigusa.jsnphone.client.PhotoCache.export(photo));
                ly += ph + 2;
            }
            for (FormattedCharSequence l : lines) {
                g.drawString(font, l, bx + 4, ly, 0xFFFFFF, false);
                ly += 9;
            }
            String meta = PhoneTime.ago(lng(m, "time")) + (me && lng(m, "time") <= seen ? " 既読" : "") + (me ? seenCount(o, lng(m, "time")) : "");
            g.pose().pushPose();
            g.pose().translate(me ? bx - 2 : bx + bw + 2, yy + bh - 6, 0);
            g.pose().scale(0.6F, 0.6F, 1);
            g.drawString(font, "§7" + meta, me ? -font.width(meta) : 0, 0, 0xFFFFFF);
            g.pose().popPose();
            yy += bh + 6;
        }
        if (msgs.isEmpty()) g.drawCenteredString(font, "§7最初のメッセージを送ってみよう", x + w / 2, y + h / 2, 0xFFFFFF);
        g.fill(x, y + h - 22, x + w, y + h, 0xFF202028);
        s.button(g, x + w - 28, y + h - 18, 24, 14, "送信", s.accent(), mx, my, this::enter);
    }

    private int photoH(String photo, int maxW) {
        return Math.round((maxW - 4) * com.chigusa.jsnphone.client.PhotoCache.aspect(photo));
    }

    /** グループで、このメッセージを読んだ人数 */
    private static String seenCount(JsonObject o, long time) {
        if (o == null || !o.has("seenBy")) return "";
        int n = 0;
        for (var e : o.getAsJsonObject("seenBy").entrySet()) if (e.getValue().getAsLong() >= time) n++;
        return n > 0 ? " 既読" + n : "";
    }

    private int bubbleH(JsonObject m, int maxW) {
        if (bool(m, "system")) return 6;
        String text = str(m, "text"), photo = str(m, "photo");
        int h = text.isEmpty() ? 0 : wrap(text, maxW - 8).size() * 9;
        if (!photo.isEmpty()) h += photoH(photo, maxW) + (text.isEmpty() ? -2 : 2);
        return h + 6;
    }

    @Override
    public boolean scroll(double amount) {
        if (!with.isEmpty()) {
            int max = Math.max(0, contentH - (s.sh - 22));
            scroll = Math.max(0, Math.min(max, scroll + (int) (amount * 16)));
            return true;
        }
        return super.scroll(amount);
    }
}

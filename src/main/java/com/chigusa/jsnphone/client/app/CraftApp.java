package com.chigusa.jsnphone.client.app;

import com.chigusa.jsnphone.client.PhoneClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

/** jsn-Craft：いまの職業・レベル・ステータス・スキル・カジノの記録 */
public class CraftApp extends App {
    private int tab;   // 0=職業 1=スキル 2=カジノ 3=弱点 4=武器
    private static final String[] TABS = {"職業", "スキル", "カジノ", "弱点", "武器"};
    private int weapon;   // 武器の図鑑で見ている武器

    @Override
    public String title() {
        return "jsn-Craft";
    }

    @Override
    public void open() {
        request("jsncraft", "get", null);
    }

    @Override
    public void tick() {
        if (s.ticks % 60 == 0) request("jsncraft", tab == 4 ? "evo" : "get", null);
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        g.fill(x, y, x + w, y + h, 0xFF16121E);
        JsonObject o = PhoneClient.CACHE.get("jsncraft");
        int n = TABS.length;
        int tw = w / n;
        for (int i = 0; i < n; i++) {
            int t = i;
            s.button(g, x + i * tw, y + 19, i == n - 1 ? w - tw * (n - 1) : tw, 14, TABS[i], tab == i ? 0xFF7A40C0 : 0xFF2A2434, mx, my, () -> {
                tab = t;
                scroll = 0;
                if (t == 4) request("jsncraft", "evo", null);
            });
        }
        if (tab == 4) o = PhoneClient.CACHE.get("jsncraft_evo");
        int top = y + 36;
        g.enableScissor(x, top, x + w, y + h);
        if (o == null) g.drawCenteredString(font, "§7よみこみ中…", x + w / 2, top + 30, 0xFFFFFF);
        else if (o.has("error")) g.drawCenteredString(font, "§c" + str(o, "error"), x + w / 2, top + 30, 0xFFFFFF);
        else switch (tab) {
            case 0 -> jobs(g, x, top, w, o);
            case 1 -> skills(g, x, top, w, o);
            case 2 -> casino(g, x, top, w, o);
            case 4 -> evo(g, x, top, w, h - 36, o, mx, my);
            default -> dex(g, x, top, w, o);
        }
        // スクロールの上限は「画面の高さ − 見出し22」で決まるので、タブの段（36）のぶんを足して、下まで見えるようにする
        if (o != null && !o.has("error")) contentH += 36 - 22;
        g.disableScissor();
        header(g, x, y, w, title(), mx, my);
    }

    private int bar(GuiGraphics g, int x, int y, int w, String label, long v, long max, int color) {
        g.drawString(font, label, x, y, 0xFFFFFF, false);
        String t = v + " / " + max;
        g.drawString(font, "§7" + t, x + w - font.width(t), y, 0xFFFFFF, false);
        g.fill(x, y + 10, x + w, y + 14, 0xFF000000);
        if (max > 0) g.fill(x, y + 10, x + (int) (w * Math.min(1, v / (double) max)), y + 14, color);
        return y + 18;
    }

    private void jobs(GuiGraphics g, int x, int y, int w, JsonObject o) {
        int yy = y + 4 - scroll;
        if (!str(o, "title").isEmpty()) {
            g.drawCenteredString(font, "§6《" + cut(str(o, "title"), w - 20) + "》", x + w / 2, yy, 0xFFFFFF);
            yy += 13;
        }
        String[][] kinds = {{"combat", "⚔ 戦闘職", "FFE05050"}, {"life", "⚒ 生活職", "FF50C070"}};
        for (String[] k : kinds) {
            JsonObject j = o.has(k[0]) ? o.getAsJsonObject(k[0]) : new JsonObject();
            g.fill(x + 4, yy, x + w - 4, yy + 40, 0xFF221C2E);
            g.fill(x + 4, yy, x + 6, yy + 40, (int) Long.parseLong(k[2], 16));
            g.drawString(font, "§7" + k[1], x + 10, yy + 3, 0xFFFFFF, false);
            if (!j.has("name")) {
                g.drawString(font, "§8まだ就いていない", x + 10, yy + 16, 0xFFFFFF, false);
            } else {
                g.drawString(font, "§l" + cut(str(j, "name"), w - 70), x + 10, yy + 14, 0xFFFFFF, false);
                String lv = "Lv." + num(j, "level") + (num(j, "level") >= num(j, "max") ? " §6MAX" : "");
                g.drawString(font, lv, x + w - 10 - font.width(lv), yy + 14, 0xFFFFFF, false);
                int next = num(j, "next");
                int bw = w - 20;
                g.fill(x + 10, yy + 28, x + 10 + bw, yy + 32, 0xFF000000);
                if (next > 0) g.fill(x + 10, yy + 28, x + 10 + (int) (bw * Math.min(1, num(j, "xp") / (double) next)), yy + 32, 0xFF9060F0);
                else g.fill(x + 10, yy + 28, x + 10 + bw, yy + 32, 0xFFE0B040);
            }
            yy += 44;
        }
        JsonObject st = o.has("stats") ? o.getAsJsonObject("stats") : new JsonObject();
        yy += 2;
        yy = bar(g, x + 6, yy, w - 12, "§c❤ HP", lng(st, "hp"), lng(st, "maxHp"), 0xFFE04040);
        yy = bar(g, x + 6, yy, w - 12, "§9❤ マナ", lng(st, "mana"), lng(st, "maxMana"), 0xFF4070F0);
        yy = bar(g, x + 6, yy, w - 12, "§e❤ スタミナ", lng(st, "stamina"), lng(st, "maxStamina"), 0xFFE0C030);
        g.drawString(font, "§a☘ 運 " + (st.has("luck") ? st.get("luck").getAsString() : "0"), x + 6, yy, 0xFFFFFF, false);
        yy += 14;
        g.drawString(font, "§7これまでの職業", x + 6, yy, 0xFFFFFF, false);
        yy += 11;
        for (JsonElement e : arr(o, "jobs")) {
            JsonObject j = e.getAsJsonObject();
            boolean combat = str(j, "type").equals("combat");
            g.drawString(font, (combat ? "§c⚔ " : "§a⚒ ") + "§f" + cut(str(j, "name"), w - 60), x + 8, yy, 0xFFFFFF, false);
            String lv = "§7Lv." + num(j, "level");
            g.drawString(font, lv, x + w - 8 - font.width(lv), yy, 0xFFFFFF, false);
            yy += 10;
        }
        contentH = yy + scroll - y + 10;
    }

    private void skills(GuiGraphics g, int x, int y, int w, JsonObject o) {
        int yy = y + 4 - scroll;
        g.drawString(font, "§7セットしているスキル", x + 6, yy, 0xFFFFFF, false);
        yy += 12;
        int i = 1;
        for (JsonElement e : arr(o, "skills")) {
            g.fill(x + 4, yy, x + w - 4, yy + 14, 0xFF221C2E);
            g.drawString(font, "§d" + i + " §f" + cut(e.getAsString(), w - 24), x + 8, yy + 3, 0xFFFFFF, false);
            yy += 16;
            i++;
        }
        if (arr(o, "skills").isEmpty()) g.drawString(font, "§8まだないよ（Kキーでスキルボード）", x + 6, yy, 0xFFFFFF, false);
        contentH = yy + scroll - y + 10;
    }

    private void casino(GuiGraphics g, int x, int y, int w, JsonObject o) {
        JsonObject c = o.has("casino") ? o.getAsJsonObject("casino") : new JsonObject();
        int yy = y + 6 - scroll;
        g.fill(x + 8, yy, x + w - 8, yy + 34, 0xFF3A1020);
        g.drawCenteredString(font, "§7持っているチップ", x + w / 2, yy + 4, 0xFFFFFF);
        g.drawCenteredString(font, "§6§l" + lng(c, "chips") + " 枚", x + w / 2, yy + 18, 0xFFFFFF);
        yy += 42;
        long bet = lng(c, "bet"), won = lng(c, "won");
        String[][] rows = {
                {"遊んだ回数", lng(c, "plays") + " 回"},
                {"かけた合計", bet + " 枚"},
                {"もどった合計", won + " 枚"},
                {"収支", (won - bet >= 0 ? "§a+" : "§c") + (won - bet) + " 枚"},
                {"いちばんの当たり", lng(c, "best") + " 枚"},
                {"大当たり", lng(c, "jackpots") + " 回"},
                {"還元率", bet > 0 ? String.format("%.1f%%", won * 100.0 / bet) : "-"}};
        for (String[] r : rows) {
            g.drawString(font, "§7" + r[0], x + 10, yy, 0xFFFFFF, false);
            g.drawString(font, r[1], x + w - 10 - font.width(r[1]), yy, 0xFFFFFF, false);
            g.fill(x + 8, yy + 11, x + w - 8, yy + 12, 0x20FFFFFF);
            yy += 15;
        }
        contentH = yy + scroll - y + 10;
    }

    /** 武器の図鑑：分岐ツリー。自分が進化台で作ったことのある武器だけ名前と絵が見える */
    private void evo(GuiGraphics g, int x, int y, int w, int h, JsonObject o, int mx, int my) {
        var ws = arr(o, "weapons");
        if (ws.isEmpty()) {
            g.drawCenteredString(font, "§7よみこみ中…", x + w / 2, y + 30, 0xFFFFFF);
            return;
        }
        weapon = Math.floorMod(weapon, ws.size());
        JsonObject wo = ws.get(weapon).getAsJsonObject();
        // 武器の切り替え（上に固定）
        g.fill(x, y, x + w, y + 16, 0xFF221C2E);
        s.button(g, x + 2, y + 2, 14, 12, "<", 0xFF3A3050, mx, my, () -> { weapon--; scroll = 0; });
        s.button(g, x + w - 16, y + 2, 14, 12, ">", 0xFF3A3050, mx, my, () -> { weapon++; scroll = 0; });
        String head = "§l" + str(wo, "label") + " §r§7" + num(wo, "found") + "/" + num(wo, "total");
        g.drawCenteredString(font, head, x + w / 2, y + 4, 0xFFFFFF);
        int top = y + 18;
        g.enableScissor(x, top, x + w, y + h);
        // ツリーを、はじまりから枝ごとに並べる
        java.util.Map<String, java.util.List<JsonObject>> kids = new java.util.HashMap<>();
        JsonObject root = null;
        for (JsonElement e : arr(wo, "nodes")) {
            JsonObject n = e.getAsJsonObject();
            String par = str(n, "parent");
            if (par.isEmpty()) root = n;
            else kids.computeIfAbsent(par, k -> new java.util.ArrayList<>()).add(n);
        }
        int[] yy = {top + 2 - scroll};
        if (root != null) row(g, x, w, root, kids, 0, yy, top, y + h);
        contentH = yy[0] + scroll - top + 24 + 18;   // 上に固定した武器の切り替え（18）のぶんも足す
        g.disableScissor();
    }

    private void row(GuiGraphics g, int x, int w, JsonObject n, java.util.Map<String, java.util.List<JsonObject>> kids, int depth, int[] yy, int top, int bottom) {
        int rx = x + 4 + depth * 6;
        int ry = yy[0];
        boolean known = bool(n, "known");
        if (ry > top - 14 && ry < bottom) {
            if (depth > 0) g.fill(rx - 4, ry + 6, rx - 1, ry + 7, 0xFF5A5070);
            if (known) {
                net.minecraft.world.item.Item it = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jsn_craft", str(n, "id")));
                g.pose().pushPose();
                g.pose().translate(rx, ry, 0);
                g.pose().scale(0.75F, 0.75F, 1);
                g.renderItem(new net.minecraft.world.item.ItemStack(it), 0, 0);
                g.pose().popPose();
            } else {
                g.fill(rx, ry, rx + 12, ry + 12, 0xFF2A2434);
                g.drawString(font, "§8?", rx + 3, ry + 2, 0xFFFFFF, false);
            }
            String col = known ? elemColor(str(n, "elem")) : "§8";
            String tag = str(n, "tag");
            g.drawString(font, col + cut(str(n, "name"), w - (rx - x) - 50), rx + 14, ry + 2, 0xFFFFFF, false);
            String t = "§8" + num(n, "tier") + (tag.isEmpty() ? "" : " " + tag);
            g.drawString(font, t, x + w - 4 - font.width(t), ry + 2, 0xFFFFFF, false);
        }
        yy[0] += 13;
        for (JsonObject c : kids.getOrDefault(str(n, "id"), java.util.List.of())) row(g, x, w, c, kids, depth + 1, yy, top, bottom);
    }

    private static String elemColor(String e) {
        return switch (e) {
            case "fire" -> "§c";
            case "light" -> "§e";
            case "earth" -> "§6";
            case "dark" -> "§5";
            case "water" -> "§9";
            case "ice" -> "§b";
            case "wind" -> "§a";
            case "thunder" -> "§e";
            case "kiwami" -> "§d";
            default -> "§f";
        };
    }

    /** 弱点の図鑑：自分が見つけた弱点・いまひとつだけ見える（ほかの人が見つけても「？？？」のまま） */
    private void dex(GuiGraphics g, int x, int y, int w, JsonObject o) {
        int yy = y + 4 - scroll;
        g.drawString(font, "§7戦って見つけた弱点", x + 6, yy, 0xFFFFFF, false);
        yy += 12;
        var list = arr(o, "dex");
        if (list.isEmpty()) {
            g.drawString(font, "§8まだないよ", x + 6, yy, 0xFFFFFF, false);
            g.drawString(font, "§8ボスを攻撃すると見つかる", x + 6, yy + 11, 0xFFFFFF, false);
            yy += 24;
        }
        for (JsonElement e : list) {
            JsonObject m = e.getAsJsonObject();
            String resist = str(m, "resist");
            int hgt = resist.isEmpty() ? 34 : 45;
            g.fill(x + 4, yy, x + w - 4, yy + hgt, 0xFF221C2E);
            g.drawString(font, "§f§l" + cut(str(m, "name"), w - 60), x + 8, yy + 3, 0xFFFFFF, false);
            String k = "§7倒した " + num(m, "kills");
            g.drawString(font, k, x + w - 8 - font.width(k), yy + 3, 0xFFFFFF, false);
            g.drawString(font, "§6弱点 §e" + cut(str(m, "weak"), w - 50), x + 8, yy + 15, 0xFFFFFF, false);
            if (!resist.isEmpty()) g.drawString(font, "§8いまひとつ §7" + cut(resist, w - 70), x + 8, yy + 26, 0xFFFFFF, false);
            yy += hgt + 3;
        }
        contentH = yy + scroll - y + 10;
    }
}

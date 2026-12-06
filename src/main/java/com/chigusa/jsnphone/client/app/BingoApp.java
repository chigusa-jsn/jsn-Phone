package com.chigusa.jsnphone.client.app;

import com.chigusa.jsnphone.client.PhoneClient;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

/** ビンゴ：週替わりのビンゴカード（jsn-Craft）。マスを押すとお題が見られる。週に1回だけ引き直しできる */
public class BingoApp extends App {
    private int selected = -1;
    private boolean confirm;

    @Override
    public String title() {
        return "ビンゴ";
    }

    @Override
    public void open() {
        selected = -1;
        confirm = false;
        request("bingo", "get", null);
    }

    @Override
    public void tick() {
        if (s.ticks % 60 == 0) request("bingo", "get", null);
    }

    private static int diffColor(int diff, boolean done) {
        if (done) return 0xFFE0A820;
        return switch (diff) {
            case 0 -> 0xFF2F6E4A;
            case 1 -> 0xFF2F4F8E;
            default -> 0xFF6E2F7E;
        };
    }

    private static String catShort(String cat) {
        return switch (cat) {
            case "戦闘" -> "戦";
            case "生活" -> "生";
            case "探検" -> "探";
            case "カジノ" -> "遊";
            case "交流" -> "交";
            default -> "？";
        };
    }

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, float pt) {
        g.fill(x, y, x + w, y + h, 0xFF2A1A12);
        JsonObject o = PhoneClient.CACHE.get("bingo");
        if (o == null) {
            g.drawCenteredString(font, "§7よみこみ中…", x + w / 2, y + 60, 0xFFFFFF);
        } else if (!o.has("cells")) {
            int yy = y + 40;
            for (var l : wrap("§c" + str(o, "error"), w - 12)) {
                g.drawString(font, l, x + 6, yy, 0xFFFFFF, false);
                yy += 10;
            }
        } else {
            JsonArray cells = arr(o, "cells");
            int cs = Math.min(27, (w - 12) / 5);
            int gx = x + (w - cs * 5) / 2, gy = y + 34;
            g.drawString(font, "§e★ " + num(o, "lines") + " ライン" + (bool(o, "full") ? "  §d§lパーフェクト！" : ""), x + 6, y + 22, 0xFFFFFF, false);
            g.fill(gx - 2, gy - 2, gx + cs * 5 + 2, gy + cs * 5 + 2, 0xFFF4E6C8);
            for (int i = 0; i < 25 && i < cells.size(); i++) {
                JsonObject c = cells.get(i).getAsJsonObject();
                int cx = gx + (i % 5) * cs, cy = gy + (i / 5) * cs;
                boolean done = bool(c, "done"), free = bool(c, "free");
                int col = free ? 0xFFE0A820 : diffColor(num(c, "diff"), done);
                g.fill(cx + 1, cy + 1, cx + cs - 1, cy + cs - 1, col);
                if (i == selected) {
                    g.fill(cx, cy, cx + cs, cy + 1, 0xFFFFFFFF);
                    g.fill(cx, cy + cs - 1, cx + cs, cy + cs, 0xFFFFFFFF);
                    g.fill(cx, cy, cx + 1, cy + cs, 0xFFFFFFFF);
                    g.fill(cx + cs - 1, cy, cx + cs, cy + cs, 0xFFFFFFFF);
                }
                if (free) {
                    g.drawCenteredString(font, "§lFREE", cx + cs / 2, cy + cs / 2 - 4, 0xFFFFFFFF);
                } else {
                    if (done) {
                        g.drawCenteredString(font, "§l◎", cx + cs / 2, cy + cs / 2 - 4, 0xFFC0203A);
                    } else {
                        g.drawCenteredString(font, catShort(str(c, "cat")), cx + cs / 2, cy + 5, 0xFFFFFFFF);
                        int need = Math.max(1, num(c, "need")), cur = num(c, "cur");
                        int bw = cs - 6;
                        g.fill(cx + 3, cy + cs - 6, cx + 3 + bw, cy + cs - 4, 0x60000000);
                        g.fill(cx + 3, cy + cs - 6, cx + 3 + bw * cur / need, cy + cs - 4, 0xFF7CFF9A);
                    }
                    if (bool(c, "common")) g.fill(cx + cs - 4, cy + 2, cx + cs - 2, cy + 4, 0xFFFFE070);
                }
                final int idx = i;
                s.hot(cx, cy, cs, cs, () -> {
                    selected = idx;
                    confirm = false;
                });
            }
            int yy = gy + cs * 5 + 6;
            if (selected >= 0 && selected < cells.size()) {
                JsonObject c = cells.get(selected).getAsJsonObject();
                if (bool(c, "free")) {
                    g.drawString(font, "§6FREE §7（はじめから開いてるマス）", x + 6, yy, 0xFFFFFF, false);
                } else {
                    String[] dn = {"§aかんたん", "§9ふつう", "§dむずかしい"};
                    int d = Math.max(0, Math.min(2, num(c, "diff")));
                    g.drawString(font, dn[d] + " §7" + str(c, "cat") + (bool(c, "common") ? " §e★みんな共通" : ""), x + 6, yy, 0xFFFFFF, false);
                    yy += 11;
                    for (var l : wrap("§f" + str(c, "label"), w - 12)) {
                        g.drawString(font, l, x + 6, yy, 0xFFFFFF, false);
                        yy += 10;
                    }
                    boolean done = bool(c, "done");
                    g.drawString(font, done ? "§6§l達成！" : "§7進み具合： §f" + num(c, "cur") + " / " + num(c, "need"), x + 6, yy, 0xFFFFFF, false);
                    yy += 12;
                    if (!done && bool(o, "reroll")) {
                        final int sel = selected;
                        s.button(g, x + 6, yy, w - 12, 14, confirm ? "§l本当に引き直す？（週1回）" : "このマスを引き直す（週1回）", confirm ? 0xFFB04030 : 0xFF5A3A2A, mx, my, () -> {
                            if (!confirm) {
                                confirm = true;
                                return;
                            }
                            confirm = false;
                            request("bingo", "reroll", obj("cell", sel));
                        });
                        yy += 17;
                    }
                }
            } else {
                for (var l : wrap("§7マスを押すとお題が見られるよ。1列そろうとチップ " + num(o, "lineChips") + " 枚＋職業の経験値、全部そろうと肩書《"
                        + str(o, "title") + "》とチップ " + num(o, "fullChips") + " 枚！ 毎週月曜の朝5時に新しいカード", w - 12)) {
                    g.drawString(font, l, x + 6, yy, 0xFFFFFF, false);
                    yy += 10;
                }
            }
            if (o.has("msg")) g.drawString(font, "§a" + cut(str(o, "msg"), w - 12), x + 6, y + h - 12, 0xFFFFFF, false);
            else if (o.has("error")) g.drawString(font, "§c" + cut(str(o, "error"), w - 12), x + 6, y + h - 12, 0xFFFFFF, false);
        }
        header(g, x, y, w, title(), mx, my);
    }
}

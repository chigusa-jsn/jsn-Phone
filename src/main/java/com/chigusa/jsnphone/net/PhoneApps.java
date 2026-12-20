package com.chigusa.jsnphone.net;

import com.chigusa.jsnphone.call.CallService;
import com.chigusa.jsnphone.compat.BankCompat;
import com.chigusa.jsnphone.data.PhoneData;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.UUID;

/** ほかのMODがあるときだけ使えるアプリ（電話・銀行・jsn-Craft）。 */
public final class PhoneApps {

    public static JsonObject available() {
        JsonObject o = new JsonObject();
        ModList m = ModList.get();
        o.addProperty("voicechat", m.isLoaded("voicechat"));
        o.addProperty("lightman", m.isLoaded("lightmanscurrency"));
        o.addProperty("jsncraft", m.isLoaded("jsn_craft"));
        return o;
    }

    static void handle(ServerPlayer p, PhoneData d, String app, String action, JsonObject in) {
        switch (app) {
            case "call" -> CallService.handle(p, action, in);
            case "bank" -> bank(p, d, action, in);
            case "jsncraft" -> {
                if (action.equals("evo")) jsnCraftEvo(p);
                else jsnCraft(p);
            }
            case "chest" -> com.chigusa.jsnphone.chest.PhoneChest.open(p);
            case "chips" -> chips(p, action, in);
            case "bingo" -> bingo(p, action, in);
            default -> {}
        }
    }

    // ================= 銀行（Lightman's Currency） =================
    static void bank(ServerPlayer p, PhoneData d, String action, JsonObject in) {
        if (!ModList.get().isLoaded("lightmanscurrency") || !BankCompat.ready()) {
            JsonObject o = new JsonObject();
            o.addProperty("error", "Lightman's Currency MODが入っていないよ");
            PhoneServer.send(p, "bank", o);
            return;
        }
        String msg = null, err = null;
        if (action.equals("send")) {
            String to = in.has("to") ? in.get("to").getAsString() : "";
            long amount = in.has("amount") ? in.get("amount").getAsLong() : 0;
            UUID toId;
            try {
                toId = UUID.fromString(to);
            } catch (Exception e) {
                toId = null;
            }
            if (toId == null || toId.equals(p.getUUID())) err = "送る相手をえらんでね";
            else {
                err = BankCompat.send(p, toId, amount);
                if (err == null) {
                    String text = BankCompat.text(amount);
                    String note = in.has("note") ? PhoneServer.clip(in.get("note").getAsString(), 40) : "";
                    d.addBankLog(p.getStringUUID(), to, amount, false, note);
                    d.addBankLog(to, p.getStringUUID(), amount, true, note);
                    msg = d.name(to) + " に " + text + " を送ったよ";
                    ServerPlayer o = PhoneServer.online(p.server, to);
                    if (o != null) {
                        PhoneServer.notify(o, "bank", "◆ 入金", p.getName().getString() + " から " + text + (note.isEmpty() ? "" : "「" + note + "」"));
                        bankState(o, d, null, null);
                    }
                }
            }
        }
        bankState(p, d, msg, err);
    }

    static void bankState(ServerPlayer p, PhoneData d, String msg, String err) {
        JsonObject o = new JsonObject();
        o.addProperty("balance", BankCompat.balance(p.getUUID()));
        o.addProperty("text", BankCompat.balanceText(p.getUUID()));
        // コインの単位（1, 10, 100…）が何と書かれるか
        JsonArray units = new JsonArray();
        for (long u = 1; u <= 100000; u *= 10) {
            JsonObject j = new JsonObject();
            j.addProperty("value", u);
            j.addProperty("text", BankCompat.text(u));
            units.add(j);
        }
        o.add("units", units);
        JsonArray log = new JsonArray();
        var list = d.c.bank == null ? null : d.c.bank.get(p.getStringUUID());
        if (list != null) for (PhoneData.BankLog l : list) {
            JsonObject j = new JsonObject();
            j.addProperty("name", d.name(l.with));
            j.addProperty("text", BankCompat.text(l.amount));
            j.addProperty("in", l.in);
            j.addProperty("time", l.time);
            j.addProperty("note", l.note == null ? "" : l.note);
            log.add(j);
        }
        o.add("log", log);
        o.add("people", PhoneServer.people(p, d));
        if (msg != null) o.addProperty("msg", msg);
        if (err != null) o.addProperty("error", err);
        PhoneServer.send(p, "bank", o);
    }

    // ================= jsn-Craft =================
    private static Method craftInfo;

    static void jsnCraft(ServerPlayer p) {
        JsonObject o;
        try {
            if (craftInfo == null) craftInfo = Class.forName("com.chigusa.jsncraft.compat.PhoneBridge").getMethod("info", ServerPlayer.class);
            o = JsonParser.parseString((String) craftInfo.invoke(null, p)).getAsJsonObject();
        } catch (Throwable t) {
            o = new JsonObject();
            o.addProperty("error", "jsn-Craft MODが入っていないよ");
        }
        PhoneServer.send(p, "jsncraft", o);
    }

    private static Method craftEvo;

    /** 武器の図鑑（分岐ツリー） */
    static void jsnCraftEvo(ServerPlayer p) {
        JsonObject o;
        try {
            if (craftEvo == null) craftEvo = Class.forName("com.chigusa.jsncraft.compat.PhoneBridge").getMethod("evo", ServerPlayer.class);
            o = JsonParser.parseString((String) craftEvo.invoke(null, p)).getAsJsonObject();
        } catch (Throwable t) {
            o = new JsonObject();
            o.addProperty("error", "jsn-Craft MODが新しくないよ");
        }
        PhoneServer.send(p, "jsncraft_evo", o);
    }

    /** フレンド一覧に出す職業（例「剣士 Lv12・料理人 Lv5」）。jsn-Craft がなければ空 */
    public static String jobLine(ServerPlayer op) {
        try {
            if (!ModList.get().isLoaded("jsn_craft")) return "";
            if (craftInfo == null) craftInfo = Class.forName("com.chigusa.jsncraft.compat.PhoneBridge").getMethod("info", ServerPlayer.class);
            JsonObject o = JsonParser.parseString((String) craftInfo.invoke(null, op)).getAsJsonObject();
            StringBuilder sb = new StringBuilder();
            for (String k : new String[]{"combat", "life"}) {
                if (!o.has(k)) continue;
                JsonObject j = o.getAsJsonObject(k);
                if (!j.has("name")) continue;
                if (sb.length() > 0) sb.append("・");
                sb.append(j.get("name").getAsString()).append(" Lv").append(j.get("level").getAsInt());
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    // ================= カジノチップ（jsn-Craft） =================
    private static Method craftChips;

    static void chips(ServerPlayer p, String action, JsonObject in) {
        JsonObject o;
        try {
            if (craftChips == null) craftChips = Class.forName("com.chigusa.jsncraft.compat.PhoneBridge").getMethod("chips", ServerPlayer.class, String.class, long.class);
            long amount = in.has("amount") ? in.get("amount").getAsLong() : 0;
            o = JsonParser.parseString((String) craftChips.invoke(null, p, action, amount)).getAsJsonObject();
        } catch (Throwable t) {
            o = new JsonObject();
            o.addProperty("error", "jsn-Craft MODが入っていないよ");
        }
        PhoneServer.send(p, "chips", o);
    }

    // ================= ビンゴ（jsn-Craft） =================
    private static Method craftBingo, craftBingoEvent;
    private static boolean bingoEventTried;

    static void bingo(ServerPlayer p, String action, JsonObject in) {
        JsonObject o;
        try {
            if (craftBingo == null) craftBingo = Class.forName("com.chigusa.jsncraft.compat.PhoneBridge").getMethod("bingo", ServerPlayer.class, String.class, long.class);
            long cell = in.has("cell") ? in.get("cell").getAsLong() : -1;
            o = JsonParser.parseString((String) craftBingo.invoke(null, p, action, cell)).getAsJsonObject();
        } catch (Throwable t) {
            o = new JsonObject();
            o.addProperty("error", "jsn-Craft MODが入っていないよ");
        }
        PhoneServer.send(p, "bingo", o);
    }

    /** ビンゴのお題（つぶやく・メッセージ・写真）を進める。jsn-Craft がなければ何もしない */
    public static void bingoEvent(ServerPlayer p, String key) {
        try {
            if (!bingoEventTried) {
                bingoEventTried = true;
                if (ModList.get().isLoaded("jsn_craft"))
                    craftBingoEvent = Class.forName("com.chigusa.jsncraft.compat.PhoneBridge").getMethod("bingoEvent", ServerPlayer.class, String.class);
            }
            if (craftBingoEvent != null) craftBingoEvent.invoke(null, p, key);
        } catch (Throwable ignored) {
        }
    }

    private PhoneApps() {}
}

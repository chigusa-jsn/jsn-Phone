package com.chigusa.jsnphone.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * スマホのデータ（ワールドに保存）。中身はまとめて JSON にして1つのタグに入れる。
 */
public class PhoneData extends SavedData {
    private static final Gson GSON = new GsonBuilder().create();
    public static final int MAX_POSTS = 300, MAX_NEWS = 200, MAX_MESSAGES = 200, MAX_MEMOS = 50;

    public static class Message { public String from; public String text; public long time; public String photo; }
    /** グループ（3人以上のメッセージ）。会話は threads の "g:<id>" */
    public static class Group { public String name; public String owner; public List<String> members = new ArrayList<>(); public long created; }

    public static class Thread { public List<Message> messages = new ArrayList<>(); public Map<String, Long> read = new HashMap<>(); }
    public static class Post {
        public long id; public String author; public String name; public String text; public long time;
        public Set<String> likes = new LinkedHashSet<>(); public long replyTo; public String photo;
        /** Discord に送ったメッセージの番号（送っていなければ null） */
        public String discord;
    }
    public static class News { public String text; public String kind; public long time; public String player; }
    public static class Photo { public String id; public String owner; public long time; public String place; public int w, h; }
    public static class BankLog { public String with; public long amount; public boolean in; public long time; public String note; }
    public static class Settings { public int theme = 0; public int wallpaper = 0; public boolean share = true; public boolean notify = true; }

    public static class Content {
        /** 会話：キーは2人のUUIDを並べたもの */
        public Map<String, Thread> threads = new HashMap<>();
        public List<Post> posts = new ArrayList<>();
        public long nextPost = 1;
        public List<News> news = new ArrayList<>();
        public Map<String, Set<String>> friends = new HashMap<>();
        public Map<String, Set<String>> requests = new HashMap<>();   // 受け取った人 → 申し込んだ人
        public Map<String, List<String>> memos = new HashMap<>();
        public Map<String, Settings> settings = new HashMap<>();
        public Map<String, String> names = new HashMap<>();
        public Map<String, Long> newsRead = new HashMap<>();
        public Map<String, List<BankLog>> bank = new HashMap<>();
        public List<Photo> photos = new ArrayList<>();
        public Map<String, Group> groups = new HashMap<>();
    }

    public Map<String, Group> groups() {
        if (c.groups == null) c.groups = new HashMap<>();
        return c.groups;
    }

    public Content c = new Content();

    public static PhoneData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(PhoneData::new, PhoneData::load, null), "jsn_phone");
    }

    private static PhoneData load(CompoundTag tag, HolderLookup.Provider reg) {
        PhoneData d = new PhoneData();
        try {
            String json;
            if (tag.contains("parts")) {   // 長いので分けて保存してある
                StringBuilder sb = new StringBuilder();
                for (net.minecraft.nbt.Tag t : tag.getList("parts", net.minecraft.nbt.Tag.TAG_STRING)) sb.append(t.getAsString());
                json = sb.toString();
            } else {
                json = tag.getString("json");
            }
            Content c = GSON.fromJson(json, Content.class);
            if (c != null) d.c = c;
        } catch (Exception ignored) {
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        // NBT の文字列は 64KB までしか保存できず、超えると中身が空で保存されて全部消えてしまう。
        // なので 1 万文字ずつ（日本語でも 30KB 以内）に分けて保存する
        String json = GSON.toJson(c);
        net.minecraft.nbt.ListTag parts = new net.minecraft.nbt.ListTag();
        int i = 0;
        while (i < json.length()) {
            int end = Math.min(json.length(), i + 10000);
            if (end < json.length() && Character.isHighSurrogate(json.charAt(end - 1))) end--;   // 絵文字を途中で切らない
            parts.add(net.minecraft.nbt.StringTag.valueOf(json.substring(i, end)));
            i = end;
        }
        tag.put("parts", parts);
        return tag;
    }

    public static String threadKey(String a, String b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    public Settings settings(String uuid) {
        return c.settings.computeIfAbsent(uuid, k -> new Settings());
    }

    public Set<String> friends(String uuid) {
        return c.friends.computeIfAbsent(uuid, k -> new LinkedHashSet<>());
    }

    public Set<String> requests(String uuid) {
        return c.requests.computeIfAbsent(uuid, k -> new LinkedHashSet<>());
    }

    public String name(String uuid) {
        return c.names.getOrDefault(uuid, "？？？");
    }

    public void addBankLog(String player, String with, long amount, boolean in, String note) {
        if (c.bank == null) c.bank = new HashMap<>();
        BankLog l = new BankLog();
        l.with = with;
        l.amount = amount;
        l.in = in;
        l.time = System.currentTimeMillis();
        l.note = note;
        List<BankLog> list = c.bank.computeIfAbsent(player, k -> new ArrayList<>());
        list.add(0, l);
        while (list.size() > 50) list.remove(list.size() - 1);
        setDirty();
    }

    public void addNews(String text, String kind, String player) {
        News n = new News();
        n.text = text;
        n.kind = kind;
        n.time = System.currentTimeMillis();
        n.player = player;
        c.news.add(0, n);
        while (c.news.size() > MAX_NEWS) c.news.remove(c.news.size() - 1);
        setDirty();
    }
}

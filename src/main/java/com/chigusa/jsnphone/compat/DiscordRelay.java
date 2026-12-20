package com.chigusa.jsnphone.compat;

import com.chigusa.jsnphone.data.PhoneData;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * スマホの投稿を Discord のチャンネルにも送る（Webhook）。
 * サーバーの config/jsn_phone_discord.txt に Webhook の URL を1行書くと動く。書いていなければ何もしない。
 * 送るのは別のスレッドで、1件ずつ順番に（サーバーは止まらない）。
 */
public final class DiscordRelay {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String FILE = "jsn_phone_discord.txt";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final ExecutorService SENDER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "jsn-phone-discord");
        t.setDaemon(true);
        return t;
    });

    private static String cachedUrl;
    private static long cachedAt;

    /** 投稿を送る。replyToName は返信先の名前（返信でなければ null）。送れたら post.discord に Discord のメッセージ番号を覚える */
    public static void post(MinecraftServer server, PhoneData.Post post, String replyToName, Runnable dirty) {
        String url = url(server);
        if (url == null) return;
        Path photo = post.photo == null ? null
                : server.getWorldPath(LevelResource.ROOT).resolve("jsn_phone_photos").resolve(post.photo + ".jpg");
        String name = post.name, author = post.author, content = content(post, replyToName);
        String avatar = avatar(server, author);
        SENDER.execute(() -> {
            String id = send(url, name, avatar, content, photo);
            if (id != null) server.execute(() -> {
                post.discord = id;
                dirty.run();
            });
        });
    }

    /** いいねの数が変わった：少し待ってから Discord のメッセージを書きかえる（連続のいいねは1回にまとめる） */
    public static void likes(MinecraftServer server, PhoneData.Post post, String replyToName) {
        String url = url(server);
        if (url == null || post.discord == null) return;
        String msg = post.discord;
        String content = content(post, replyToName);
        synchronized (PENDING) {
            boolean first = !PENDING.containsKey(msg);
            PENDING.put(msg, content);
            if (!first) return;
        }
        LATER.schedule(() -> {
            String c;
            synchronized (PENDING) { c = PENDING.remove(msg); }
            if (c == null) return;
            SENDER.execute(() -> edit(url, msg, c));
        }, 8, java.util.concurrent.TimeUnit.SECONDS);
    }

    /** 投稿を消したら Discord からも消す */
    public static void delete(MinecraftServer server, PhoneData.Post post) {
        String url = url(server);
        if (url == null || post.discord == null) return;
        String msg = post.discord;
        SENDER.execute(() -> request(url + "/messages/" + msg, "DELETE", null, null));
    }

    private static final java.util.Map<String, String> PENDING = new java.util.HashMap<>();
    private static final java.util.concurrent.ScheduledExecutorService LATER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "jsn-phone-discord-later");
        t.setDaemon(true);
        return t;
    });

    private static String content(PhoneData.Post post, String replyTo) {
        String text = post.text == null ? "" : post.text;
        String c = (replyTo != null ? "↩ " + replyTo + " さんへの返信\n" : "") + text;
        int n = post.likes == null ? 0 : post.likes.size();
        if (n > 0) c += (c.isEmpty() ? "" : "\n") + "-# ❤ " + n;
        return c;
    }

    private static void edit(String url, String msg, String content) {
        JsonObject j = new JsonObject();
        j.addProperty("content", content);
        JsonObject am = new JsonObject();
        am.add("parse", new JsonArray());
        j.add("allowed_mentions", am);
        request(url + "/messages/" + msg, "PATCH", "application/json", j.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** 送って、返事の本文を返す（失敗なら null） */
    private static String request(String url, String method, String type, byte[] body) {
        try {
            for (int tries = 0; tries < 3; tries++) {
                HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20));
                if (type != null) b.header("Content-Type", type);
                b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
                HttpResponse<String> res = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 429) {   // 送りすぎ：少し待ってもう一度
                    Thread.sleep(2000L * (tries + 1));
                    continue;
                }
                if (res.statusCode() >= 300) {
                    LOG.warn("[jsn-Phone] Discord に送れませんでした（{}）: {}", res.statusCode(), cut(res.body()));
                    return null;
                }
                return res.body();
            }
        } catch (Exception e) {
            LOG.warn("[jsn-Phone] Discord に送れませんでした: {}", e.toString());
        }
        return null;
    }

    /** 新しく送る。Discord のメッセージ番号を返す（失敗なら null） */
    /**
     * アイコンの画像URL。サーバーが知っている「今のスキン」の番号から作る（スキンを変えたばかりでも今のスキンになる）。
     * わからないときは UUID から。
     */
    private static String avatar(MinecraftServer server, String author) {
        try {
            UUID u = UUID.fromString(author);
            var sp = server.getPlayerList().getPlayer(u);
            if (sp != null) {
                for (var prop : sp.getGameProfile().getProperties().get("textures")) {
                    String json = new String(java.util.Base64.getDecoder().decode(prop.value()), StandardCharsets.UTF_8);
                    var tex = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures");
                    if (tex != null && tex.has("SKIN")) {
                        String skin = tex.getAsJsonObject("SKIN").get("url").getAsString();
                        String hash = skin.substring(skin.lastIndexOf('/') + 1);
                        if (hash.matches("[0-9a-fA-F]{16,}")) return "https://mc-heads.net/avatar/" + hash + "/64";
                    }
                }
            }
            return "https://mc-heads.net/avatar/" + u + "/64";
        } catch (Exception e) {
            return null;
        }
    }

    private static String send(String url, String name, String avatar, String content, Path photo) {
        try {
            JsonObject j = new JsonObject();
            j.addProperty("username", name + "（スマホ）");
            if (avatar != null) j.addProperty("avatar_url", avatar);
            j.addProperty("content", content);
            JsonObject am = new JsonObject();
            am.add("parse", new JsonArray());   // @everyone などで通知が飛ばないように
            j.add("allowed_mentions", am);

            byte[] img = null;
            if (photo != null && Files.isRegularFile(photo)) img = Files.readAllBytes(photo);

            String boundary = "----jsnphone" + Long.toHexString(System.nanoTime());
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            part(body, boundary, "Content-Disposition: form-data; name=\"payload_json\"\r\nContent-Type: application/json\r\n\r\n",
                    j.toString().getBytes(StandardCharsets.UTF_8));
            if (img != null) {
                part(body, boundary, "Content-Disposition: form-data; name=\"files[0]\"; filename=\"photo.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n", img);
            }
            body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

            String res = request(url + (url.contains("?") ? "&" : "?") + "wait=true", "POST",
                    "multipart/form-data; boundary=" + boundary, body.toByteArray());
            if (res == null) return null;
            var o = com.google.gson.JsonParser.parseString(res).getAsJsonObject();
            return o.has("id") ? o.get("id").getAsString() : null;
        } catch (Exception e) {
            LOG.warn("[jsn-Phone] Discord に送れませんでした: {}", e.toString());
            return null;
        }
    }

    private static void part(ByteArrayOutputStream out, String boundary, String head, byte[] data) {
        out.writeBytes(("--" + boundary + "\r\n" + head).getBytes(StandardCharsets.UTF_8));
        out.writeBytes(data);
        out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private static String cut(String s) {
        return s == null ? "" : s.length() > 200 ? s.substring(0, 200) : s;
    }

    /** config/jsn_phone_discord.txt の URL（1分ごとに読み直す。ファイルがなければ説明つきで作る） */
    private static synchronized String url(MinecraftServer server) {
        long now = System.currentTimeMillis();
        if (now - cachedAt < 60_000) return cachedUrl;
        cachedAt = now;
        cachedUrl = null;
        Path f = server.getServerDirectory().resolve("config").resolve(FILE);
        try {
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                Files.writeString(f, String.join("\n",
                        "# スマホの投稿を Discord に送る設定",
                        "# Discord のチャンネルの設定 → 連携サービス → ウェブフック → 新しいウェブフック → 「ウェブフックURLをコピー」",
                        "# コピーした URL を、下の行に貼ってください（# で始まる行は読みません）。空のままなら送りません。",
                        ""), StandardCharsets.UTF_8);
                return null;
            }
            List<String> lines = Files.readAllLines(f, StandardCharsets.UTF_8);
            for (String l : lines) {
                String s = l.trim();
                if (s.isEmpty() || s.startsWith("#")) continue;
                if (s.startsWith("https://discord.com/api/webhooks/") || s.startsWith("https://discordapp.com/api/webhooks/")
                        || s.startsWith("https://canary.discord.com/api/webhooks/") || s.startsWith("https://ptb.discord.com/api/webhooks/")) {
                    cachedUrl = s;
                }
                break;
            }
        } catch (Exception e) {
            LOG.warn("[jsn-Phone] {} を読めませんでした: {}", FILE, e.toString());
        }
        return cachedUrl;
    }

    private DiscordRelay() {}
}

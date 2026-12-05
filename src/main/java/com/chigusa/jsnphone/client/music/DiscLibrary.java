package com.chigusa.jsnphone.client.music;

import com.chigusa.jsnphone.JsnPhone;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.JukeboxSong;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * レコードから取りこんだ曲（config/jsn_phone_discs.txt に曲の ID を覚える）。
 * レコードはなくならない。スマホの音楽アプリで「レコード」として流せる。
 */
public final class DiscLibrary {
    private static Set<String> songs;

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("jsn_phone_discs.txt");
    }

    private static Set<String> songs() {
        if (songs == null) {
            songs = new LinkedHashSet<>();
            try {
                if (Files.exists(file())) for (String l : Files.readAllLines(file(), StandardCharsets.UTF_8)) if (!l.isBlank()) songs.add(l.trim());
            } catch (Exception e) {
                JsnPhone.LOG.warn("レコードの曲の記録が読めなかった", e);
            }
        }
        return songs;
    }

    /** レコードの曲を取りこむ（スマホのアイテムから呼ばれる） */
    public static void add(ResourceLocation song) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || song == null) return;
        if (song.getNamespace().equals("minecraft")) {
            mc.player.displayClientMessage(Component.literal("§7バニラのレコードはスマホに入れられないよ"), true);
            return;
        }
        if (!songs().add(song.toString())) {
            mc.player.displayClientMessage(Component.literal("§7この曲はもうスマホに入っているよ"), true);
            return;
        }
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), songs, StandardCharsets.UTF_8);
        } catch (Exception e) {
            JsnPhone.LOG.warn("レコードの曲の記録を書けなかった", e);
        }
        String name = song.getPath();
        JukeboxSong s = lookup(song);
        if (s != null) name = s.description().getString();
        mc.player.displayClientMessage(Component.literal("§a♪ スマホに曲を入れた：§f" + name), true);
        mc.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7F, 1.6F);
    }

    private static JukeboxSong lookup(ResourceLocation id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        return mc.level.registryAccess().registry(Registries.JUKEBOX_SONG).map(r -> r.get(id)).orElse(null);
    }

    /** 取りこんだ曲の一覧（今のサーバーにある曲だけ） */
    static List<MusicPlayer.Track> tracks() {
        List<MusicPlayer.Track> out = new ArrayList<>();
        for (String id : songs()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            JukeboxSong s = rl == null ? null : lookup(rl);
            if (s == null) continue;
            out.add(new MusicPlayer.Track("disc:" + id, s.description().getString(), "レコード", s.lengthInSeconds(),
                    s.soundEvent().value().getLocation().toString()));
        }
        return out;
    }

    private DiscLibrary() {}
}

package com.chigusa.jsnphone;

import com.chigusa.jsnphone.data.PhoneData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * ほかのMOD（jsn-Craft など）から使う入り口。
 * jsn-Craft は jsn-Phone がなくても動くように、リフレクションでここを呼ぶ：
 *   Class.forName("com.chigusa.jsnphone.PhoneApi").getMethod("news", ServerPlayer.class, String.class, String.class).invoke(null, p, "…", "level")
 */
public final class PhoneApi {

    /** お知らせに載せる。kind は絵の種類（level / item / boss / dungeon / casino / join / advancement / other） */
    public static void news(ServerPlayer player, String text, String kind) {
        PhoneData.get(player.server).addNews(text, kind, player.getStringUUID());
    }

    public static void news(MinecraftServer server, String text, String kind) {
        PhoneData.get(server).addNews(text, kind, "");
    }

    /**
     * スマホチェストに品物を届ける（オフラインの人にも届く）。入りきらなかった分を返す（全部入れば空）。
     * jsn-Craft の掲示板などからリフレクションで呼ぶ。
     */
    public static net.minecraft.world.item.ItemStack deposit(MinecraftServer server, java.util.UUID player, net.minecraft.world.item.ItemStack stack) {
        return com.chigusa.jsnphone.chest.PhoneChest.get(server).deposit(player, stack);
    }

    /** スマホに通知を出す（オンラインのときだけ） */
    public static void notify(ServerPlayer player, String kind, String title, String text) {
        com.chigusa.jsnphone.net.PhoneServer.notify(player, kind, title, text);
    }

    private PhoneApi() {}
}

package com.chigusa.jsnphone.client.map;

import com.chigusa.jsnphone.JsnPhone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * 地図アプリの地形：読みこまれているチャンクを少しずつ調べて、上から見た色を覚えておく（遊んでいる間だけ）。
 * 色は NativeImage と同じ ABGR。0 はまだ見ていない場所。
 */
@EventBusSubscriber(modid = JsnPhone.MODID, value = Dist.CLIENT)
public final class MapTiles {
    private static final Map<String, Map<Long, int[]>> DIMS = new HashMap<>();
    private static final Map<Long, Long> STAMP = new HashMap<>();
    private static String dim = "";
    private static int ring, step;
    /** 地図が変わったら増える（絵の作り直しの合図） */
    public static int version;

    private static Map<Long, int[]> tiles() {
        return DIMS.computeIfAbsent(dim, k -> new HashMap<>());
    }

    /** その場所の色（まだ見ていなければ 0） */
    public static int color(int wx, int wz) {
        int[] t = tiles().get(ChunkPos.asLong(wx >> 4, wz >> 4));
        return t == null ? 0 : t[(wz & 15) * 16 + (wx & 15)];
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        String d = level.dimension().location().toString();
        if (!d.equals(dim)) {
            dim = d;
            STAMP.clear();
            ring = step = 0;
        }
        // 自分のまわりから外へ、ぐるぐると。1 tick に 2 チャンクまで
        int view = Math.min(12, mc.options.getEffectiveRenderDistance());
        ChunkPos me = mc.player.chunkPosition();
        long now = level.getGameTime();
        for (int n = 0; n < 2; n++) {
            ChunkPos c = next(me, view);
            long key = c.toLong();
            Long last = STAMP.get(key);
            if (last != null && now - last < 400) continue;   // 20秒以内に調べた所は飛ばす
            LevelChunk ch = level.getChunkSource().getChunk(c.x, c.z, false);
            if (ch == null || ch.isEmpty()) continue;
            tiles().put(key, scan(level, ch, mc.player.getBlockY()));
            STAMP.put(key, now);
            version++;
        }
    }

    /** 自分を中心に、内側の輪から順番に（輪の上を1つずつ進む） */
    private static ChunkPos next(ChunkPos me, int view) {
        if (ring > view) ring = 0;
        int side = ring * 2 + 1, perim = ring == 0 ? 1 : side * 4 - 4;
        if (step >= perim) {
            step = 0;
            ring = ring >= view ? 0 : ring + 1;
            side = ring * 2 + 1;
            perim = ring == 0 ? 1 : side * 4 - 4;
        }
        int i = step++;
        if (ring == 0) return me;
        int x, z;
        int len = side - 1;
        if (i < len) { x = -ring + i; z = -ring; }
        else if (i < len * 2) { x = ring; z = -ring + (i - len); }
        else if (i < len * 3) { x = ring - (i - len * 2); z = ring; }
        else { x = -ring; z = ring - (i - len * 3); }
        return new ChunkPos(me.x + x, me.z + z);
    }

    private static int[] scan(ClientLevel level, LevelChunk ch, int playerY) {
        int[] out = new int[256];
        boolean ceiling = level.dimensionType().hasCeiling();
        int bx = ch.getPos().getMinBlockX(), bz = ch.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int[] heights = new int[17 * 16];   // 北どなり（z-1）の高さも
        for (int z = -1; z < 16; z++)
            for (int x = 0; x < 16; x++) heights[(z + 1) * 16 + x] = top(level, bx + x, bz + z, ceiling, playerY, p);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int y = heights[(z + 1) * 16 + x], north = heights[z * 16 + x];
                p.set(bx + x, y, bz + z);
                BlockState st = level.getBlockState(p);
                MapColor mc = st.getMapColor(level, p);
                MapColor.Brightness b;
                FluidState fl = st.getFluidState();
                if (mc == MapColor.WATER || !fl.isEmpty() && mc == MapColor.NONE) {
                    // 水：深いほど暗く
                    int depth = 0;
                    BlockPos.MutableBlockPos q = p.mutable();
                    while (depth < 10 && !level.getBlockState(q).getFluidState().isEmpty()) {
                        q.move(0, -1, 0);
                        depth++;
                    }
                    mc = MapColor.WATER;
                    b = depth < 3 ? MapColor.Brightness.HIGH : depth < 6 ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOW;
                } else {
                    b = y > north ? MapColor.Brightness.HIGH : y < north ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                }
                int c = mc == MapColor.NONE ? 0xFF303030 : mc.calculateRGBColor(b);
                out[z * 16 + x] = c | 0xFF000000;
            }
        }
        return out;
    }

    /** いちばん上の見えるブロックの高さ（天井のある世界は、自分の高さから下へさがす） */
    private static int top(ClientLevel level, int x, int z, boolean ceiling, int playerY, BlockPos.MutableBlockPos p) {
        if (!ceiling) return level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        // 自分の足元の高さから下へ、最初にある床
        int y = Math.min(level.getMaxBuildHeight() - 1, playerY + 1);
        p.set(x, y, z);
        while (y > level.getMinBuildHeight() && level.getBlockState(p.setY(y)).isAir()) y--;
        return y;
    }

    private MapTiles() {}
}

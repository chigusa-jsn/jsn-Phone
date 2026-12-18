package com.chigusa.jsnphone.chest;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * スマホチェスト：どこからでも開ける、自分だけの箱（27マス）。
 * 中身はワールドに保存（死んでも消えない）。ほかのMODからは {@link #deposit} で品物を届けられる。
 */
public final class PhoneChest extends SavedData {
    public static final int SIZE = 27;
    /** 今開いている箱（プレイヤーごと） */
    private static final Map<UUID, SimpleContainer> OPEN = new HashMap<>();
    private final Map<UUID, NonNullList<ItemStack>> boxes = new HashMap<>();
    private HolderLookup.Provider reg;

    public static PhoneChest get(MinecraftServer server) {
        PhoneChest c = server.overworld().getDataStorage().computeIfAbsent(new Factory<>(PhoneChest::new, PhoneChest::load, null), "jsn_phone_chest");
        c.reg = server.registryAccess();
        return c;
    }

    private static PhoneChest load(CompoundTag tag, HolderLookup.Provider reg) {
        PhoneChest c = new PhoneChest();
        for (String k : tag.getAllKeys()) {
            UUID id;
            try {
                id = UUID.fromString(k);
            } catch (Exception e) {
                continue;
            }
            NonNullList<ItemStack> list = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            ListTag l = tag.getList(k, Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) {
                CompoundTag t = l.getCompound(i);
                int slot = t.getByte("Slot") & 255;
                if (slot < SIZE) list.set(slot, ItemStack.parseOptional(reg, t));
            }
            c.boxes.put(id, list);
        }
        return c;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        for (Map.Entry<UUID, NonNullList<ItemStack>> e : boxes.entrySet()) {
            ListTag l = new ListTag();
            NonNullList<ItemStack> list = e.getValue();
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).isEmpty()) continue;
                CompoundTag t;
                try {
                    t = (CompoundTag) list.get(i).save(reg, new CompoundTag());
                } catch (Exception ex) {   // 1つ保存できなくても、ほかの人の箱が消えないように
                    com.mojang.logging.LogUtils.getLogger().error("スマホのチェストのアイテムを保存できませんでした: {}", list.get(i), ex);
                    continue;
                }
                t.putByte("Slot", (byte) i);
                l.add(t);
            }
            if (!l.isEmpty()) tag.put(e.getKey().toString(), l);
        }
        return tag;
    }

    public NonNullList<ItemStack> box(UUID id) {
        return boxes.computeIfAbsent(id, k -> NonNullList.withSize(SIZE, ItemStack.EMPTY));
    }

    /** 品物を届ける（同じものに重ねて、あいているマスへ）。入りきらなかった分を返す */
    public ItemStack deposit(UUID id, ItemStack stack) {
        // 開いている最中なら、開いている箱に入れる（箱を閉じたときに上書きされて消えないように）
        SimpleContainer openBox = OPEN.get(id);
        if (openBox != null) {
            ItemStack left = openBox.addItem(stack.copy());
            openBox.setChanged();
            return left;
        }
        NonNullList<ItemStack> list = box(id);
        ItemStack left = stack.copy();
        for (int i = 0; i < SIZE && !left.isEmpty(); i++) {
            ItemStack s = list.get(i);
            if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, left)) {
                int move = Math.min(left.getCount(), s.getMaxStackSize() - s.getCount());
                if (move > 0) {
                    s.grow(move);
                    left.shrink(move);
                }
            }
        }
        for (int i = 0; i < SIZE && !left.isEmpty(); i++) {
            if (list.get(i).isEmpty()) {
                int move = Math.min(left.getCount(), left.getMaxStackSize());
                list.set(i, left.split(move));
            }
        }
        setDirty();
        return left;
    }

    /** 開く。箱の中身を写した入れ物を使い、変わるたびに保存する */
    public static void open(ServerPlayer p) {
        PhoneChest data = get(p.server);
        NonNullList<ItemStack> list = data.box(p.getUUID());
        // 先に中身を入れてから箱を作る（入れている途中で保存が走ると、まだ入れていないマスが空で上書きされてしまうため）
        ItemStack[] init = new ItemStack[SIZE];
        for (int i = 0; i < SIZE; i++) init[i] = list.get(i);
        SimpleContainer box = new SimpleContainer(init) {
            @Override
            public void setChanged() {
                super.setChanged();
                for (int i = 0; i < SIZE; i++) list.set(i, getItem(i));
                data.setDirty();
            }

            @Override
            public boolean stillValid(Player player) {
                return player.isAlive();
            }

            @Override
            public void stopOpen(Player player) {
                super.stopOpen(player);
                setChanged();
                OPEN.remove(player.getUUID(), this);
                player.level().playSound(null, player.blockPosition(), SoundEvents.ENDER_CHEST_CLOSE, SoundSource.PLAYERS, 0.4F, 1.4F);
            }
        };
        OPEN.put(p.getUUID(), box);
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> ChestMenu.threeRows(id, inv, box), Component.literal("📦 スマホチェスト")));
        p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_CHEST_OPEN, SoundSource.PLAYERS, 0.4F, 1.4F);
    }

    /** 空いているマスの数（届ける前の確認用） */
    public int free(UUID id) {
        int n = 0;
        for (ItemStack s : box(id)) if (s.isEmpty()) n++;
        return n;
    }
}

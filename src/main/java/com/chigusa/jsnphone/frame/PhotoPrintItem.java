package com.chigusa.jsnphone.frame;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.List;

/** 印刷した写真。壁に右クリックで貼れる */
public class PhotoPrintItem extends Item {
    public PhotoPrintItem(Properties p) {
        super(p);
    }

    public static ItemStack make(String photo, int w, int h) {
        return make(photo, w, h, "", "");
    }

    /** 画架で描いた絵（題名と描いた人つき） */
    public static ItemStack make(String photo, int w, int h, String title, String by) {
        ItemStack s = new ItemStack(PhotoFrames.PRINT.get());
        CompoundTag t = new CompoundTag();
        t.putString("photo", photo);
        t.putInt("w", w);
        t.putInt("h", h);
        if (!title.isEmpty()) t.putString("title", title);
        if (!by.isEmpty()) t.putString("by", by);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        if (!title.isEmpty()) s.set(DataComponents.ITEM_NAME, Component.literal("絵「" + title + "」"));
        return s;
    }

    static CompoundTag data(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d == null ? new CompoundTag() : d.copyTag();
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Direction face = ctx.getClickedFace();
        if (face.getAxis().isVertical()) return InteractionResult.FAIL;
        ItemStack stack = ctx.getItemInHand();
        CompoundTag t = data(stack);
        String photo = t.getString("photo");
        int w = Math.max(1, t.getInt("w")), h = Math.max(1, t.getInt("h"));
        if (photo.isEmpty()) return InteractionResult.FAIL;
        BlockPos pos = ctx.getClickedPos().relative(face);
        Player p = ctx.getPlayer();
        if (p != null && !p.mayUseItemAt(pos, face, stack)) return InteractionResult.FAIL;
        Level level = ctx.getLevel();
        PhotoFrameEntity e = new PhotoFrameEntity(level, pos, face, photo, w, h);
        e.artTitle = t.getString("title");
        e.artBy = t.getString("by");
        if (!e.survives()) {
            if (p != null && !level.isClientSide)
                p.displayClientMessage(Component.literal("§cここには貼れない（" + w + "×" + h + " の壁が要るよ）"), true);
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            e.playPlacementSound();
            level.gameEvent(p, GameEvent.ENTITY_PLACE, e.position());
            level.addFreshEntity(e);
        }
        if (p == null || !p.getAbilities().instabuild) stack.shrink(1);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> tip, TooltipFlag f) {
        CompoundTag t = data(s);
        if (t.contains("by")) tip.add(Component.literal("描いた人：" + t.getString("by")).withStyle(ChatFormatting.GOLD));
        tip.add(Component.literal("大きさ：" + Math.max(1, t.getInt("w")) + "×" + Math.max(1, t.getInt("h")) + " マス").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("壁に右クリックで貼れる").withStyle(ChatFormatting.DARK_GRAY));
    }
}

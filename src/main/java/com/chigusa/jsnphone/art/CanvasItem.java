package com.chigusa.jsnphone.art;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** 真っ白なキャンバス。画架に持って右クリックすると絵が描ける */
public class CanvasItem extends Item {
    public CanvasItem(Properties p) {
        super(p);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> tip, TooltipFlag f) {
        tip.add(Component.literal("画架（イーゼル）に持って右クリックで、絵が描ける").withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("大きさは描くときに選べる（1×1〜4×3 マス）").withStyle(ChatFormatting.DARK_GRAY));
    }
}

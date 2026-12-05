package com.chigusa.jsnphone;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** スマートフォン。右クリック（またはPキー）で開く。 */
public class PhoneItem extends Item {
    public PhoneItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // もう片方の手にレコード：曲をスマホに取りこむ
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (other.has(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE)) {
            if (level.isClientSide) takeDisc(level, other);
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        if (level.isClientSide && JsnPhone.openClient != null) JsnPhone.openClient.run();
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** 持ち物でレコードをスマホの上に置く（クリック）と、曲を取りこむ。レコードは手元に残る */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack stack, ItemStack other, net.minecraft.world.inventory.Slot slot,
            net.minecraft.world.inventory.ClickAction action, Player player, net.minecraft.world.entity.SlotAccess access) {
        if (action != net.minecraft.world.inventory.ClickAction.PRIMARY || !other.has(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE)) return false;
        if (player.level().isClientSide) takeDisc(player.level(), other);
        return true;
    }

    private static void takeDisc(Level level, ItemStack disc) {
        var playable = disc.get(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE);
        if (playable == null || JsnPhone.discClient == null) return;
        playable.song().unwrap(level.registryAccess()).flatMap(h -> h.unwrapKey())
                .ifPresent(k -> JsnPhone.discClient.accept(k.location()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal("右クリック、または Pキーで開く").withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("持ち物か「スマホ」の枠に入れておくと、通知が届く").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.literal("レコードをスマホに重ねてクリック（またはもう片方の手に持って右クリック）で、曲をスマホに入れられる").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.literal("死んでもなくならない（生き返ると戻ってくる）").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.literal("中身はスマホではなく人ごと：ほかのスマホに替えても同じデータ").withStyle(ChatFormatting.DARK_GRAY));
    }
}

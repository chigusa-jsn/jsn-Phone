package com.chigusa.jsnphone.art;

import com.chigusa.jsnphone.JsnPhone;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * お絵かき：画架（イーゼル）に、真っ白なキャンバスを持って右クリックすると、絵を描く画面が開く。
 * 描いた絵はスマホの写真と同じしくみでサーバーに保存され、「壁に貼る写真」と同じように壁に飾れる。
 */
public final class ModArt {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(JsnPhone.MODID);

    public static final DeferredBlock<EaselBlock> EASEL = BLOCKS.register("easel", () -> new EaselBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> EASEL_ITEM = JsnPhone.ITEMS.registerSimpleBlockItem(EASEL);
    public static final DeferredItem<Item> CANVAS = JsnPhone.ITEMS.register("blank_canvas", () -> new CanvasItem(new Item.Properties().stacksTo(16)));

    /** 絵を描く画面を開く（クライアントがセットする） */
    public static Runnable openPaint;

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
    }

    private ModArt() {}
}

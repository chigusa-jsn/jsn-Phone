package com.chigusa.jsnphone.frame;

import com.chigusa.jsnphone.JsnPhone;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 壁に貼る写真（額縁）。スマホの写真アプリで「壁に貼る写真にする」と、このアイテムになる */
public final class PhotoFrames {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, JsnPhone.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<PhotoFrameEntity>> ENTITY = ENTITIES.register("photo_frame",
            () -> EntityType.Builder.<PhotoFrameEntity>of(PhotoFrameEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).build("photo_frame"));

    public static final DeferredItem<PhotoPrintItem> PRINT = JsnPhone.ITEMS.register("photo_print",
            () -> new PhotoPrintItem(new Item.Properties().stacksTo(16)));

    /** 選べる大きさ（横×縦、マス） */
    public static final int[][] SIZES = {{1, 1}, {2, 1}, {2, 2}, {3, 2}, {4, 2}, {4, 3}};

    public static boolean allowed(int w, int h) {
        for (int[] s : SIZES) if (s[0] == w && s[1] == h) return true;
        return false;
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
    }

    private PhotoFrames() {}
}

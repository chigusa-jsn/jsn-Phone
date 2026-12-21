package com.chigusa.jsnphone.art;

import com.chigusa.jsnphone.JsnPhone;
import com.chigusa.jsnphone.data.PhoneData;
import com.chigusa.jsnphone.frame.PhotoFrameEntity;
import com.chigusa.jsnphone.photo.PhotoService;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;

/**
 * 管理者（OP）用：見ている壁の絵・写真を調べる／消す
 *  /jsnart who   … 誰がいつ描いた（撮った）か
 *  /jsnart erase … その絵を消す（データも消すので、同じ絵の額は全部見えなくなる。近くの額ははずす）
 */
@EventBusSubscriber(modid = JsnPhone.MODID)
public final class ArtCommands {

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("jsnart").requires(s -> s.hasPermission(2))
                .then(Commands.literal("who").executes(c -> who(c)))
                .then(Commands.literal("erase").executes(c -> erase(c))));
    }

    private static PhotoFrameEntity looked(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getViewVector(1F).scale(12));
        EntityHitResult hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p.level(), p, eye, end,
                new AABB(eye, end).inflate(1), e -> e instanceof PhotoFrameEntity);
        return hit != null && hit.getEntity() instanceof PhotoFrameEntity f ? f : null;
    }

    private static int who(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        PhotoFrameEntity f = looked(p);
        if (f == null) {
            c.getSource().sendFailure(Component.literal("壁の絵・写真を見ながら使ってね"));
            return 0;
        }
        PhoneData.Photo ph = PhotoService.find(PhoneData.get(p.server), f.photo());
        if (ph == null) {
            c.getSource().sendSuccess(() -> Component.literal("この絵のデータはもう消えている"), false);
            return 1;
        }
        String name = p.server.getProfileCache() == null ? ph.owner
                : p.server.getProfileCache().get(UUID.fromString(ph.owner)).map(g -> g.getName()).orElse(ph.owner);
        String when = new SimpleDateFormat("yyyy/MM/dd HH:mm").format(new Date(ph.time));
        c.getSource().sendSuccess(() -> Component.literal("§e" + (ph.place == null ? "" : ph.place) + " §7／ 作った人：§f" + name + " §7／ " + when), false);
        return 1;
    }

    private static int erase(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        PhotoFrameEntity f = looked(p);
        if (f == null) {
            c.getSource().sendFailure(Component.literal("壁の絵・写真を見ながら使ってね"));
            return 0;
        }
        String id = f.photo();
        PhotoService.adminDelete(p.server, id);
        int n = 0;
        for (PhotoFrameEntity o : p.serverLevel().getEntitiesOfClass(PhotoFrameEntity.class, p.getBoundingBox().inflate(128))) {
            if (!o.photo().equals(id)) continue;
            o.discard();
            n++;
        }
        int removed = n;
        c.getSource().sendSuccess(() -> Component.literal("§a絵を消した（近くの額 " + removed + " 個もはずした）"), true);
        return 1;
    }

    private ArtCommands() {}
}

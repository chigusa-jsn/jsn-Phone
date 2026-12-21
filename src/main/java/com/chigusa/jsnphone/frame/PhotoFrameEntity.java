package com.chigusa.jsnphone.frame;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** 壁に貼った写真（絵画と同じしくみ。写真はスマホの写真のIDで、みんなの画面がサーバーから取ってくる） */
public class PhotoFrameEntity extends HangingEntity {
    private static final EntityDataAccessor<String> PHOTO = SynchedEntityData.defineId(PhotoFrameEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SIZE = SynchedEntityData.defineId(PhotoFrameEntity.class, EntityDataSerializers.INT);

    /** 画架で描いた絵の題名と、描いた人（はずしたときにアイテムへ戻す） */
    public String artTitle = "", artBy = "";

    public PhotoFrameEntity(EntityType<? extends PhotoFrameEntity> type, Level level) {
        super(type, level);
    }

    public PhotoFrameEntity(Level level, BlockPos pos, Direction dir, String photo, int w, int h) {
        super(PhotoFrames.ENTITY.get(), level, pos);
        entityData.set(PHOTO, photo);
        entityData.set(SIZE, w * 16 + h);
        setDirection(dir);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(PHOTO, "");
        b.define(SIZE, 17);
    }

    public String photo() {
        return entityData.get(PHOTO);
    }

    public int widthBlocks() {
        return Math.max(1, Math.min(8, entityData.get(SIZE) / 16));
    }

    public int heightBlocks() {
        return Math.max(1, Math.min(8, entityData.get(SIZE) % 16));
    }

    public Direction facing() {
        return direction;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key)) recalculateBoundingBox();
    }

    @Override
    protected AABB calculateBoundingBox(BlockPos pos, Direction dir) {
        Vec3 c = Vec3.atCenterOf(pos).relative(dir, -0.46875);
        int w = widthBlocks(), h = heightBlocks();
        Vec3 v = c.relative(dir.getCounterClockWise(), w % 2 == 0 ? 0.5 : 0.0).relative(Direction.UP, h % 2 == 0 ? 0.5 : 0.0);
        Direction.Axis axis = dir.getAxis();
        double sx = axis == Direction.Axis.X ? 0.0625 : w;
        double sz = axis == Direction.Axis.Z ? 0.0625 : w;
        return AABB.ofSize(v, sx, h, sz);
    }

    @Override
    public void dropItem(@Nullable Entity by) {
        if (!level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) return;
        playSound(SoundEvents.PAINTING_BREAK, 1.0F, 1.0F);
        if (by instanceof Player p && p.getAbilities().instabuild) return;
        spawnAtLocation(PhotoPrintItem.make(photo(), widthBlocks(), heightBlocks(), artTitle, artBy));
    }

    @Override
    public void playPlacementSound() {
        playSound(SoundEvents.PAINTING_PLACE, 1.0F, 1.0F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("photo", photo());
        tag.putInt("w", widthBlocks());
        tag.putInt("h", heightBlocks());
        tag.putByte("facing", (byte) direction.get2DDataValue());
        tag.putString("title", artTitle);
        tag.putString("by", artBy);
        super.addAdditionalSaveData(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(PHOTO, tag.getString("photo"));
        entityData.set(SIZE, Math.max(1, tag.getInt("w")) * 16 + Math.max(1, tag.getInt("h")));
        Direction d = Direction.from2DDataValue(tag.getByte("facing"));
        artTitle = tag.getString("title");
        artBy = tag.getString("by");
        super.readAdditionalSaveData(tag);
        setDirection(d);
    }

    @Override
    public void moveTo(double x, double y, double z, float yRot, float xRot) {
        setPos(x, y, z);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        setPos(x, y, z);
    }

    @Override
    public Vec3 trackingPosition() {
        return Vec3.atLowerCornerOf(getPos());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entity) {
        return new ClientboundAddEntityPacket(this, direction.get3DDataValue(), getPos());
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        setDirection(Direction.from3DDataValue(packet.getData()));
    }

    @Override
    public ItemStack getPickResult() {
        return PhotoPrintItem.make(photo(), widthBlocks(), heightBlocks(), artTitle, artBy);
    }
}

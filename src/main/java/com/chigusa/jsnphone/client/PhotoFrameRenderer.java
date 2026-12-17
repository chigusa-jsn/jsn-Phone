package com.chigusa.jsnphone.client;

import com.chigusa.jsnphone.frame.PhotoFrameEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** 壁の写真：木の額縁＋写真（枠いっぱいに、はみ出すところは切る） */
public class PhotoFrameRenderer extends EntityRenderer<PhotoFrameEntity> {
    private static final ResourceLocation WOOD = ResourceLocation.withDefaultNamespace("textures/block/dark_oak_planks.png");
    private static final ResourceLocation PAPER = ResourceLocation.withDefaultNamespace("textures/block/white_wool.png");

    public PhotoFrameRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(PhotoFrameEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        float w = e.widthBlocks(), h = e.heightBlocks();
        float hw = w / 2F, hh = h / 2F;
        float z = -1F / 32F;   // 壁から少しだけ浮かせる
        // 額縁（木）：外側いっぱい
        quad(pose, buf.getBuffer(RenderType.entityCutoutNoCull(WOOD)), -hw, -hh, hw, hh, z + 0.01F, 0, 0, w, h, light);
        // 額縁の厚み（横から見たとき）
        float b = 1F / 16F;   // 額縁の太さ
        PhotoCache.Tex t = PhotoCache.get(e.photo());
        if (t != null) {
            float fw = w - b * 2, fh = h - b * 2;
            float u0 = 0, v0 = 0, u1 = 1, v1 = 1;
            float tex = (float) t.w() / Math.max(1, t.h()), box = fw / fh;
            if (tex > box) {   // 写真のほうが横長：左右を切る
                float k = box / tex;
                u0 = (1 - k) / 2;
                u1 = 1 - u0;
            } else {
                float k = tex / box;
                v0 = (1 - k) / 2;
                v1 = 1 - v0;
            }
            quad(pose, buf.getBuffer(RenderType.entityCutoutNoCull(t.rl())), -hw + b, -hh + b, hw - b, hh - b, z, u0, v0, u1, v1, light);
        } else {
            quad(pose, buf.getBuffer(RenderType.entityCutoutNoCull(PAPER)), -hw + b, -hh + b, hw - b, hh - b, z, 0, 0, 1, 1, light);
        }
        pose.popPose();
        super.render(e, yaw, pt, pose, buf, light);
    }

    /** 前（-Z 向き）の四角。x0,y0 が左下。u は左→右、v は上→下 */
    private static void quad(PoseStack pose, VertexConsumer vc, float x0, float y0, float x1, float y1, float z,
                             float u0, float v0, float u1, float v1, int light) {
        PoseStack.Pose p = pose.last();
        // 見る人から見て左が +X（180 度回してあるので）
        vert(vc, p, x1, y0, z, u0, v1, light);
        vert(vc, p, x0, y0, z, u1, v1, light);
        vert(vc, p, x0, y1, z, u1, v0, light);
        vert(vc, p, x1, y1, z, u0, v0, light);
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, int light) {
        vc.addVertex(p, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0, -1);
    }

    @Override
    public ResourceLocation getTextureLocation(PhotoFrameEntity e) {
        return WOOD;
    }
}

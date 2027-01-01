package com.xiaojing.wheelcha.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xiaojing.wheelcha.entity.VoidBoltEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 虚空晶弹渲染器：画一个小的紫色发光晶球（用图元系统的顶点写入方式，但直接画一个菱形/ octahedron）。
 * 不用加载模型文件，直接代码生成顶点——晶弹就是个发光小晶体。
 */
public class VoidBoltRenderer extends EntityRenderer<VoidBoltEntity> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("wheelcha", "textures/entity/void_dragonkin.png");
    /** 晶弹大小（格） */
    private static final float SIZE = 0.25F;
    /** 紫色（gem 格子被 accent 染成虚空紫，这里直接用发光紫） */
    private static final int COLOR = 0x9E4DD9;

    public VoidBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(VoidBoltEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(VoidBoltEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        // 朝向：沿运动方向
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.rotLerp(partialTick, entity.xRotO, entity.getXRot());
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(pitch));
        // 旋转动画：绕自身轴转，看起来在飞
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(entity.tickCount * 12.0F));

        // 画一个 octahedron（两个四棱锥底对底）——晶弹造型
        VertexConsumer vc = bufferSource.getBuffer(RenderType.eyes(TEXTURE));
        float r = ((COLOR >> 16) & 0xFF) / 255.0F;
        float g = ((COLOR >> 8) & 0xFF) / 255.0F;
        float b = (COLOR & 0xFF) / 255.0F;
        emitOctahedron(poseStack.last(), vc, r, g, b, packedLight);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    /** 画一个八面体晶弹：上下两个顶点 + 中间正方形四个顶点 */
    private void emitOctahedron(PoseStack.Pose pose, VertexConsumer vc, float r, float g, float b, int light) {
        float s = SIZE;
        // 8 个三角面：上 4 个 + 下 4 个
        // 顶点：上(0,s,0) 下(0,-s,0) 前(0,0,s) 后(0,0,-s) 左(-s,0,0) 右(s,0,0)
        float[][] v = {
                {0, s, 0}, {0, -s, 0}, {0, 0, s}, {0, 0, -s}, {-s, 0, 0}, {s, 0, 0}
        };
        // 上 4 面：上-前-右, 上-右-后, 上-后-左, 上-左-前
        tri(pose, vc, v[0], v[2], v[5], r, g, b, light);
        tri(pose, vc, v[0], v[5], v[3], r, g, b, light);
        tri(pose, vc, v[0], v[3], v[4], r, g, b, light);
        tri(pose, vc, v[0], v[4], v[2], r, g, b, light);
        // 下 4 面：下-右-前, 下-后-右, 下-左-后, 下-前-左
        tri(pose, vc, v[1], v[5], v[2], r, g, b, light);
        tri(pose, vc, v[1], v[3], v[5], r, g, b, light);
        tri(pose, vc, v[1], v[4], v[3], r, g, b, light);
        tri(pose, vc, v[1], v[2], v[4], r, g, b, light);
    }

    private void tri(PoseStack.Pose pose, VertexConsumer vc, float[] a, float[] b, float[] c,
                     float r, float g, float b2, int light) {
        vtx(pose, vc, r, g, b2, a[0], a[1], a[2], light);
        vtx(pose, vc, r, g, b2, b[0], b[1], b[2], light);
        vtx(pose, vc, r, g, b2, c[0], c[1], c[2], light);
    }

    private void vtx(PoseStack.Pose pose, VertexConsumer vc, float r, float g, float b,
                     float x, float y, float z, int light) {
        vc.vertex(pose.pose(), x, y, z)
                .color(r, g, b, 1.0F)
                .uv(0.5F, 0.5F)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(pose.normal(), 0.0F, 1.0F, 0.0F)
                .endVertex();
    }
}
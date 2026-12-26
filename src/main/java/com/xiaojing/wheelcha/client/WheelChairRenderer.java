package com.xiaojing.wheelcha.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.entity.WheelChairEntity;
import com.xiaojing.wheelcha.item.WheelchairTier;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * 轮椅渲染器：用代码直接拼几何体（盒子 + 圆柱），黑金配色，
 * 不依赖外部模型文件；贴图只是一张纯白 1×1，颜色由顶点色给。
 * 模型局部坐标：前方 -Z，上方 +Y，单位 = 方块。
 */
public class WheelChairRenderer extends EntityRenderer<WheelChairEntity> {

    private static final ResourceLocation TEXTURE = new ResourceLocation(WheelchaMod.MODID, "textures/entity/wheelchair.png");

    // 配色（RGB 0~1）
    private static final float[] CARBON = {0.055f, 0.055f, 0.065f}; // 碳黑：坐垫、靠背、轮胎
    // 点缀色（车架/扶手/轮毂）按阶段变，见 render()

    public WheelChairRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public @Nullable ResourceLocation getTextureLocation(WheelChairEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(WheelChairEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot())));
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));

        // 点缀色取自阶段配置（accent_color，0xRRGGBB）
        int color = entity.getTier().stats().accentColor;
        float[] accent = {((color >> 16) & 0xFF) / 255.0f, ((color >> 8) & 0xFF) / 255.0f, (color & 0xFF) / 255.0f};
        float[] accentDark = {accent[0] * 0.55f, accent[1] * 0.55f, accent[2] * 0.55f};
        final float[] GOLD = accent;
        final float[] GOLD_DARK = accentDark;
        // ---- 大轮（左右各一，沿 X 轴的圆柱）----
        for (int side = -1; side <= 1; side += 2) {
            float wx = side * 0.36f;
            cylinderX(pose, vc, wx, 0.30f, 0.08f, 0.30f, 0.035f, CARBON, packedLight);
            // 轮毂 + 轮圈
            cylinderX(pose, vc, wx, 0.30f, 0.08f, 0.075f, 0.055f, GOLD, packedLight);
            cylinderX(pose, vc, wx, 0.30f, 0.08f, 0.265f, 0.020f, GOLD_DARK, packedLight);
            // 辐条（两根交叉的细条，让轮子看起来在转的时候有层次）
            box(pose, vc, wx - 0.045f, 0.29f, -0.16f, wx + 0.045f, 0.31f, 0.32f, GOLD_DARK, packedLight);

            // ---- 前小轮（万向脚轮）----
            cylinderX(pose, vc, side * 0.28f, 0.10f, -0.40f, 0.10f, 0.028f, CARBON, packedLight);

            // ---- 车架：连接大轮和前轮的侧梁 ----
            box(pose, vc, side * 0.30f - 0.02f, 0.30f, -0.42f, side * 0.30f + 0.02f, 0.34f, 0.14f, GOLD, packedLight);
            // 轮椅扶手
            box(pose, vc, side * 0.27f, 0.82f, -0.20f, side * 0.32f, 0.86f, 0.22f, GOLD, packedLight);
            // 扶手支撑
            box(pose, vc, side * 0.29f, 0.58f, 0.18f, side * 0.31f, 0.82f, 0.22f, GOLD_DARK, packedLight);
            // 脚踏
            box(pose, vc, side * 0.03f, 0.12f, -0.58f, side * 0.20f, 0.15f, -0.40f, GOLD, packedLight);
        }

        // ---- 坐垫 ----
        box(pose, vc, -0.27f, 0.52f, -0.28f, 0.27f, 0.58f, 0.22f, CARBON, packedLight);
        // ---- 靠背 ----
        box(pose, vc, -0.27f, 0.58f, 0.22f, 0.27f, 1.10f, 0.28f, CARBON, packedLight);
        // 靠背顶部金边 + 推手
        box(pose, vc, -0.29f, 1.10f, 0.20f, 0.29f, 1.14f, 0.30f, GOLD, packedLight);
        box(pose, vc, -0.29f, 1.14f, 0.27f, 0.29f, 1.17f, 0.32f, GOLD_DARK, packedLight);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    // ==================== 几何工具 ====================

    /** 画一个轴对齐盒子，六个面同色 */
    private static void box(PoseStack.Pose pose, VertexConsumer vc,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            float[] rgb, int light) {
        float r = rgb[0], g = rgb[1], b = rgb[2];
        // -Z 面（前）
        quad(pose, vc, light, r, g, b, 0, 0, -1,
                x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
        // +Z 面（后）
        quad(pose, vc, light, r, g, b, 0, 0, 1,
                x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        // -X 面
        quad(pose, vc, light, r, g, b, -1, 0, 0,
                x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        // +X 面
        quad(pose, vc, light, r, g, b, 1, 0, 0,
                x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
        // -Y 面（底）
        quad(pose, vc, light, r, g, b, 0, -1, 0,
                x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        // +Y 面（顶）
        quad(pose, vc, light, r, g, b, 0, 1, 0,
                x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
    }

    /** 沿 X 轴的圆柱（轮子），cx 为轴心 x，cy/cz 为圆心，radius 半径，halfW 半宽 */
    private static void cylinderX(PoseStack.Pose pose, VertexConsumer vc,
                                  float cx, float cy, float cz, float radius, float halfW,
                                  float[] rgb, int light) {
        float r = rgb[0], g = rgb[1], b = rgb[2];
        final int sides = 16;
        for (int i = 0; i < sides; i++) {
            float a0 = (float) (Math.PI * 2 * i / sides);
            float a1 = (float) (Math.PI * 2 * (i + 1) / sides);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float y0 = cy + radius * c0, z0 = cz + radius * s0;
            float y1 = cy + radius * c1, z1 = cz + radius * s1;
            // 侧面
            quad(pose, vc, light, r, g, b, 0, c0, s0,
                    cx - halfW, y0, z0, cx + halfW, y0, z0, cx + halfW, y1, z1, cx - halfW, y1, z1);
            // 两个端面（扇形，用退化四边形拼）
            quad(pose, vc, light, r, g, b, 1, 0, 0,
                    cx + halfW, cy, cz, cx + halfW, y1, z1, cx + halfW, y0, z0, cx + halfW, y0, z0);
            quad(pose, vc, light, r, g, b, -1, 0, 0,
                    cx - halfW, cy, cz, cx - halfW, y0, z0, cx - halfW, y1, z1, cx - halfW, y1, z1);
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vc, int light,
                             float r, float g, float b, float nx, float ny, float nz,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3) {
        vertex(pose, vc, light, r, g, b, nx, ny, nz, x0, y0, z0);
        vertex(pose, vc, light, r, g, b, nx, ny, nz, x1, y1, z1);
        vertex(pose, vc, light, r, g, b, nx, ny, nz, x2, y2, z2);
        vertex(pose, vc, light, r, g, b, nx, ny, nz, x3, y3, z3);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer vc, int light,
                               float r, float g, float b, float nx, float ny, float nz,
                               float x, float y, float z) {
        vc.vertex(pose.pose(), x, y, z)
                .color(r, g, b, 1.0f)
                .uv(0.5f, 0.5f)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(pose.normal(), nx, ny, nz)
                .endVertex();
    }
}

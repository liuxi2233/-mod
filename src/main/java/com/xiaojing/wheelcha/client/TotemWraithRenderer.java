package com.xiaojing.wheelcha.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.entity.TotemWraithEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 图腾怨灵渲染器：复用轮椅那套图元模型系统（WheelChairModel + WheelChairRenderer.renderModel），
 * 模型 assets/wheelcha/models/entity/totem_wraith.json，贴图复用钻石轮椅的冰蓝图集
 * （tint 材质由 accent 染成青灰；gem/glow 图腾芯/晶棘自发光也是青色）。
 * 点缀色固定青色 0x8FD9D9。
 * <p>
 * 动画（全部在这里按实体状态 + 时间算出来，不存任何动画文件）：
 * <ul>
 *   <li>悬浮：整体上下漂浮（±0.10 格），左右袍片绕肩部前后飘（相位错开），移动时袍片往后拖；</li>
 *   <li>神环（sun_disc）持续绕自身中心旋转（每秒约 30°），面具缓慢点头；</li>
 *   <li>触碰：前摇时面具后仰、袍片外张，命中刻身体前冲 0.5 格、袍片向前甩，再收回；</li>
 *   <li>瞬移：前 8 刻越缩越小并急转，瞬移后放大现身。</li>
 * </ul>
 */
public class TotemWraithRenderer extends EntityRenderer<TotemWraithEntity> {

    private static final int ACCENT_COLOR = 0x8FD9D9;
    private static final String MODEL_BASE_NAME = "totem_wraith";
    private static final String HALO = "sun_disc";
    private static final String MASK = "mask";
    private static final String MANTLE_LEFT = "mantle-1";
    private static final String MANTLE_RIGHT = "mantle1";
    /** 神环中心（模型空间）：神环组包围盒 x±0.80、y 1.08~2.72、z 0.23~0.35 的中心 */
    private static final float HALO_X = 0.0F;
    private static final float HALO_Y = 1.90F;
    private static final float HALO_Z = 0.29F;
    /** 面具枢轴：面具组底部 */
    private static final float MASK_Y = 1.56F;
    private static final float MASK_Z = 0.05F;
    /** 袍片枢轴：肩部（袍片组顶部 y=1.79），左右各一个 */
    private static final float MANTLE_X = 0.50F;
    private static final float MANTLE_Y = 1.79F;
    private static final float MANTLE_Z = 0.15F;
    /** 整体俯仰/缩放的枢轴高度（模型中心） */
    private static final float BODY_PIVOT_Y = 1.30F;

    public TotemWraithRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(TotemWraithEntity entity) {
        return WheelChairModel.getEntityModel(WheelchaMod.MODID, MODEL_BASE_NAME).texture;
    }

    @Override
    public void render(TotemWraithEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        WheelChairModel model = WheelChairModel.getEntityModel(WheelchaMod.MODID, MODEL_BASE_NAME);
        float age = entity.tickCount + partialTick;
        Vec3 v = entity.getDeltaMovement();
        float move = BossAnim.moveAmount(v.x, v.z, 0.15);

        // 悬浮 + 移动前倾（模型车头朝 -Z：负角 = 往前压）
        float bob = Mth.sin(age * 0.12F) * 0.10F;
        float pitch = -5.0F * move;
        float offZ = 0.0F;
        float scale = 1.0F;
        float spinY = 0.0F;

        // 袍片：绕 X 轴，正角 = 下摆往身前（-Z）甩；移动时往后拖（负）
        float mantleXL = Mth.sin(age * 0.10F) * 5.0F - 10.0F * move;
        float mantleXR = Mth.sin(age * 0.10F + 0.9F) * 5.0F - 10.0F * move;
        // 袍片外张（绕 Z：右半正 = 下摆往 +X，左半取负 = 往 -X）
        float spread = 0.0F;
        float mask = Mth.sin(age * 0.07F) * 4.0F;
        // 神环：绕 Z 轴持续旋转
        float halo = age * 1.5F;

        // 触碰：前摇面具后仰、袍片外张；命中刻前冲、袍片向前甩
        int attack = entity.getAttackTime();
        if (attack >= 0) {
            float s = BossAnim.strike(attack + partialTick,
                    TotemWraithEntity.ATTACK_HIT_TICK - 1.0F, 2.0F,
                    TotemWraithEntity.ATTACK_TOTAL_TICKS);
            if (s >= 0.0F) {
                mask += s * 12.0F;
                pitch += s * 8.0F;
                offZ = s * 0.10F;
                spread = s * 12.0F;
            } else {
                mask += s * 10.0F;
                pitch += s * 12.0F;
                offZ = s * 0.50F;
                spread = -s * 6.0F;
                mantleXL += -s * 18.0F;
                mantleXR += -s * 18.0F;
            }
        }

        // 瞬移：前 8 刻越缩越小并急转，之后放大现身
        int blink = entity.getBlinkTime();
        if (blink >= 0) {
            float bt = blink + partialTick;
            float hit = TotemWraithEntity.BLINK_HIT_TICK;
            if (bt <= hit) {
                float p = BossAnim.windup(bt, hit);
                scale = 1.0F - 0.72F * p;
                spinY = p * 220.0F;
                halo += p * 300.0F;
            } else {
                float p = (bt - hit) / (TotemWraithEntity.BLINK_TOTAL_TICKS - hit);
                scale = 0.28F + 0.72F * p;
                spinY = (1.0F - p) * 120.0F;
                halo += (1.0F - p) * 180.0F;
            }
        }

        // 技能 1 虚化：神环急转、袍片外张、身形抖动缩小（渲染不支持半透明，用这些来表现"虚"）
        int phase = entity.getPhaseTime();
        if (phase >= 0) {
            float pt = phase + partialTick;
            float left = 1.0F - pt / TotemWraithEntity.PHASE_TICKS;   // 1 → 0
            halo += pt * 22.0F;
            scale *= 0.92F + 0.05F * Mth.sin(pt * 1.9F);
            spread += 7.0F * left;
            spinY += Mth.sin(pt * 2.6F) * 6.0F;
        }

        poseStack.pushPose();
        // 和轮椅渲染器同一套朝向约定：模型车头朝 -Z，按实体 yRot 转过来
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot())));
        poseStack.translate(0.0F, bob, offZ);
        poseStack.translate(0.0F, BODY_PIVOT_Y, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(spinY));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.scale(scale, scale, scale);
        poseStack.translate(0.0F, -BODY_PIVOT_Y, 0.0F);
        WheelChairRenderer.renderModel(model, poseStack, bufferSource, packedLight, ACCENT_COLOR, 0.0F,
                WheelChairRenderer.GroupPose.rotZ(HALO, HALO_X, HALO_Y, HALO_Z, halo),
                WheelChairRenderer.GroupPose.rotX(MASK, 0.0F, MASK_Y, MASK_Z, mask),
                new WheelChairRenderer.GroupPose(MANTLE_LEFT, -MANTLE_X, MANTLE_Y, MANTLE_Z,
                        mantleXL, 0.0F, -spread, 0.0F, 0.0F, 0.0F),
                new WheelChairRenderer.GroupPose(MANTLE_RIGHT, MANTLE_X, MANTLE_Y, MANTLE_Z,
                        mantleXR, 0.0F, spread, 0.0F, 0.0F, 0.0F));
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}

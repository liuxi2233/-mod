package com.xiaojing.wheelcha.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.entity.SoulforgeOverseerEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 铸魂铁匠渲染器：复用轮椅那套图元模型系统（WheelChairModel + WheelChairRenderer.renderModel），
 * 模型 assets/wheelcha/models/entity/soulforge_overseer.json，贴图复用下界合金轮椅的黑金图集
 * （tint 材质由 accent 染成熔岩橙；gem/glow 锻造核心/晶棘自发光也是橙）。
 * 点缀色固定熔岩橙 0xFF7A1A。
 * <p>
 * 动画（全部在这里按实体状态 + 时间算出来，不存任何动画文件）：
 * <ul>
 *   <li>悬浮：整体上下呼吸（±0.07 格）、面罩缓慢点头；</li>
 *   <li>移动：按水平速度前倾（最多 6°），逼近时像被拽着往前压；</li>
 *   <li>铸锤下砸：{@code anvil_maul} 组绕握柄枢轴举锤 +55° → 落锤 -70° → 回弹收招，身体跟着后仰/前压；</li>
 *   <li>近战推击：前摇时锤子后拉、身体后仰，出手刻锤子前送 -35°、身体前冲 0.35 格，再收回。</li>
 * </ul>
 */
public class SoulforgeOverseerRenderer extends EntityRenderer<SoulforgeOverseerEntity> {

    private static final int ACCENT_COLOR = 0xFF7A1A;
    private static final String MODEL_BASE_NAME = "soulforge_overseer";
    /** 铸锤组名（soulforge_overseer.json 里的组），砸锤/推击动画只转这一组 */
    private static final String HAMMER_GROUP = "anvil_maul";
    /** 面罩组名：点头用 */
    private static final String VISOR_GROUP = "visor";
    /** 铸锤握柄枢轴（模型空间）：锤柄（x 中心 0.9375，z 中心 -0.75）在 y≈1.70 的握持高度 */
    private static final float HAMMER_PIVOT_X = 0.9375F;
    private static final float HAMMER_PIVOT_Y = 1.70F;
    private static final float HAMMER_PIVOT_Z = -0.75F;
    /** 面罩枢轴：面罩组底部（y=1.88）靠后一点 */
    private static final float VISOR_PIVOT_Y = 1.88F;
    private static final float VISOR_PIVOT_Z = -0.10F;
    /** 整体俯仰/前后冲的枢轴高度（模型中心） */
    private static final float BODY_PIVOT_Y = 1.30F;

    public SoulforgeOverseerRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(SoulforgeOverseerEntity entity) {
        return WheelChairModel.getEntityModel(WheelchaMod.MODID, MODEL_BASE_NAME).texture;
    }

    @Override
    public void render(SoulforgeOverseerEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        WheelChairModel model = WheelChairModel.getEntityModel(WheelchaMod.MODID, MODEL_BASE_NAME);
        float age = entity.tickCount + partialTick;
        Vec3 v = entity.getDeltaMovement();
        float move = BossAnim.moveAmount(v.x, v.z, 0.15);

        // 悬浮呼吸 + 移动前倾（模型车头朝 -Z：负角 = 往前压）
        float bob = Mth.sin(age * 0.10F) * 0.07F;
        float pitch = -6.0F * move;
        float offZ = 0.0F;

        // 铸锤下砸：锤子角度由实体给出（已含插值），身体跟着后仰/前压
        float hammer = entity.getSlamAngleDeg(partialTick);
        if (hammer > 0.0F) {
            pitch += hammer / 55.0F * 5.0F;
        } else {
            pitch += hammer / 70.0F * 6.0F;
        }

        // 近战推击：前摇后拉（+20°）、出手前送（-35°），身体后仰再前冲
        int attack = entity.getAttackTime();
        if (attack >= 0) {
            float s = BossAnim.strike(attack + partialTick,
                    SoulforgeOverseerEntity.ATTACK_HIT_TICK - 1.0F, 2.0F,
                    SoulforgeOverseerEntity.ATTACK_TOTAL_TICKS);
            if (s >= 0.0F) {
                hammer += s * 20.0F;
                pitch += s * 6.0F;
                offZ = s * 0.12F;
            } else {
                hammer += s * 35.0F;
                pitch += s * 10.0F;
                offZ = s * 0.35F;
            }
        } else {
            // 待机时锤子轻微晃动
            hammer += Mth.sin(age * 0.07F + 1.3F) * 2.5F;
        }
        float visor = Mth.sin(age * 0.09F) * 3.0F;

        poseStack.pushPose();
        // 和轮椅渲染器同一套朝向约定：模型车头朝 -Z，按实体 yRot 转过来
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot())));
        poseStack.translate(0.0F, bob, offZ);
        poseStack.translate(0.0F, BODY_PIVOT_Y, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.translate(0.0F, -BODY_PIVOT_Y, 0.0F);
        WheelChairRenderer.renderModel(model, poseStack, bufferSource, packedLight, ACCENT_COLOR, 0.0F,
                WheelChairRenderer.GroupPose.rotX(HAMMER_GROUP, HAMMER_PIVOT_X, HAMMER_PIVOT_Y, HAMMER_PIVOT_Z, hammer),
                WheelChairRenderer.GroupPose.rotX(VISOR_GROUP, 0.0F, VISOR_PIVOT_Y, VISOR_PIVOT_Z, visor));
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}

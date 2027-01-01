package com.xiaojing.wheelcha.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xiaojing.wheelcha.WheelchaMod;
import com.xiaojing.wheelcha.entity.VoidDragonkinEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 坠月龙嗣渲染器：复用轮椅那套图元模型系统（WheelChairModel + WheelChairRenderer.renderModel），
 * 模型 assets/wheelcha/models/entity/void_dragonkin.json，贴图暂时复用龙轮椅的图集
 * （图集材质是通用的，点缀色/晶棘颜色由 accent 染出来；专属贴图以后再说）。
 * 点缀色固定虚空紫 0x9E4DD9：tint 材质染成虚空紫，gem/glow 晶棘自发光也是紫晶色。
 * <p>
 * 动画（全部在这里按实体状态 + 时间算出来，不存任何动画文件）：
 * <ul>
 *   <li>飞行：双翼绕翼根上下扇动（周期约 1 秒；飞得越快幅度越大；左翼是断翅，幅度小且相位滞后），
 *       身体随扇翅起伏，按垂直速度俯仰（俯冲时压低、爬升时抬头），尾巴左右摆；</li>
 *   <li>撕咬：前摇后仰蓄力、双翼张开，命中刻前冲 0.6 格并压低，再收回；</li>
 *   <li>虚空晶弹：蓄力时抬头、双翼高举，发射刻身体前送回弹；</li>
 *   <li>蚀月状态：扇翅幅度更大。</li>
 * </ul>
 */
public class VoidDragonkinRenderer extends EntityRenderer<VoidDragonkinEntity> {

    private static final int ACCENT_COLOR = 0x9E4DD9;
    private static final String MODEL_BASE_NAME = "void_dragonkin";
    /** 左翼（断翅）/ 右翼 / 尾巴组名 */
    private static final String LEFT_WING = "torn_wing-1";
    private static final String RIGHT_WING = "torn_wing1";
    private static final String TAIL = "scythe";
    /** 翼根枢轴（模型空间）：左右对称，在翼臂根部 */
    private static final float WING_ROOT_X = 0.42F;
    private static final float WING_ROOT_Y = 1.75F;
    private static final float WING_ROOT_Z = -0.19F;
    /** 尾根枢轴 */
    private static final float TAIL_ROOT_X = 0.0F;
    private static final float TAIL_ROOT_Y = 1.10F;
    private static final float TAIL_ROOT_Z = 0.60F;
    /** 整体俯仰/前后冲的枢轴高度（模型中心） */
    private static final float BODY_PIVOT_Y = 1.20F;

    public VoidDragonkinRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(VoidDragonkinEntity entity) {
        return WheelChairModel.getEntityModel(WheelchaMod.MODID, MODEL_BASE_NAME).texture;
    }

    @Override
    public void render(VoidDragonkinEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        WheelChairModel model = WheelChairModel.getEntityModel(WheelchaMod.MODID, MODEL_BASE_NAME);
        float age = entity.tickCount + partialTick;
        Vec3 v = entity.getDeltaMovement();
        float move = BossAnim.moveAmount(v.x, v.z, 0.25);
        boolean eclipsed = entity.isEclipsed();

        // 扇翅：相位固定速率，幅度随速度变化（避免变速时相位跳变）
        float phase = age * 0.30F;
        float amp = 9.0F + 13.0F * move + (eclipsed ? 7.0F : 0.0F);
        float wingR = 5.0F + amp * Mth.sin(phase);
        float wingL = 5.0F + amp * 0.6F * Mth.sin(phase - 0.6F);   // 断翅：幅度小、相位滞后
        float bob = -Mth.sin(phase - 1.0F) * (0.04F + 0.07F * move);

        // 飞行姿态：俯冲（vy<0）压低、爬升抬头，飞得越快越前倾（模型车头朝 -Z：负角 = 压低）
        float pitch = BossAnim.clamp((float) v.y * 100.0F, -24.0F, 16.0F) - 8.0F * move;
        float offZ = 0.0F;

        // 撕咬：前摇后仰 + 双翼张开，命中刻前冲压低
        int attack = entity.getAttackTime();
        if (attack >= 0) {
            float s = BossAnim.strike(attack + partialTick,
                    VoidDragonkinEntity.ATTACK_HIT_TICK - 1.0F, 2.0F,
                    VoidDragonkinEntity.ATTACK_TOTAL_TICKS);
            if (s >= 0.0F) {
                pitch += s * 12.0F;
                offZ = s * 0.25F;
                wingR += s * 10.0F;
                wingL += s * 6.0F;
            } else {
                pitch += s * 14.0F;
                offZ = s * 0.60F;
                wingR += s * 6.0F;
                wingL += s * 4.0F;
            }
        }

        // 晶弹：蓄力抬头、双翼高举，发射刻前送回弹
        int bolt = entity.getBoltTime();
        if (bolt >= 0) {
            float s = BossAnim.strike(bolt + partialTick,
                    VoidDragonkinEntity.BOLT_HIT_TICK - 1.0F, 2.0F,
                    VoidDragonkinEntity.BOLT_TOTAL_TICKS);
            if (s >= 0.0F) {
                pitch += s * 14.0F;
                wingR += s * 20.0F;
                wingL += s * 12.0F;
            } else {
                pitch += s * 6.0F;
                wingR += s * 8.0F;
                wingL += s * 5.0F;
            }
        }

        float tail = Mth.sin(age * 0.14F) * 6.0F;

        poseStack.pushPose();
        // 和轮椅渲染器同一套朝向约定：模型车头朝 -Z，按实体 yRot 转过来
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot())));
        poseStack.translate(0.0F, bob, offZ);
        poseStack.translate(0.0F, BODY_PIVOT_Y, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.translate(0.0F, -BODY_PIVOT_Y, 0.0F);
        // 绕 Z 轴：右翼（+X 一侧）正角抬高；左翼在 -X 一侧，正角会把翼尖压下去，所以取负
        WheelChairRenderer.renderModel(model, poseStack, bufferSource, packedLight, ACCENT_COLOR, 0.0F,
                WheelChairRenderer.GroupPose.rotZ(RIGHT_WING, WING_ROOT_X, WING_ROOT_Y, WING_ROOT_Z, wingR),
                WheelChairRenderer.GroupPose.rotZ(LEFT_WING, -WING_ROOT_X, WING_ROOT_Y, WING_ROOT_Z, -wingL),
                WheelChairRenderer.GroupPose.rotY(TAIL, TAIL_ROOT_X, TAIL_ROOT_Y, TAIL_ROOT_Z, tail));
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}

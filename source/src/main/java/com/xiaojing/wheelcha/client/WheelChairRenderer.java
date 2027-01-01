package com.xiaojing.wheelcha.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xiaojing.wheelcha.entity.WheelChairEntity;
import com.xiaojing.wheelcha.item.WheelchairTier;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * 轮椅渲染器：画 tools/gen_entity_models.py 生成的实体模型（JSON 图元 + 128×128 贴图图集）。
 * <ul>
 *   <li>三个阶段各有一份模型和贴图：钻石（冰蓝竞速）/ 下界合金（黑金装甲带挡泥板）/ 龙（龙翼+龙角+发光核心）；</li>
 *   <li>带 tint 的材质（车架、轮毂、装饰、宝石）是灰度图，运行时乘阶段配置的 accent_color，
 *       所以数据包改点缀色、附属模组新阶段（没有自己的模型时退回下界合金外观）都能跟着变色；</li>
 *   <li>自发光件（gem/glow）用 {@link RenderType#eyes} 单独画一遍，不受光照影响，夜里也是亮的；</li>
 *   <li>后大轮和前万向轮是独立的 spin 组：按实体在水平面上走过的距离累计转角（转角 = 距离 / 半径），推着走轮子会转。</li>
 * </ul>
 * 模型局部坐标：1 = 1 格，地面 y=0，车头朝 -Z，上方 +Y。
 */
public class WheelChairRenderer extends EntityRenderer<WheelChairEntity> {

    private static final float RAD_TO_DEG = 180.0F / (float) Math.PI;
    /** 圆柱侧面 / 圆环的 UV 密度（每格多少像素），和 preview_entity_models.py 一致 */
    private static final float P_CYL = 64.0F;

    /** 实体 id → 累计滚动距离（用 getId 当键，实体卸载后偶尔清一次表） */
    private final Map<Integer, Travel> travels = new HashMap<>();

    private static final class Travel {
        double x, z;
        float dist;
        boolean init;
    }

    public WheelChairRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(WheelChairEntity entity) {
        return WheelChairModel.get(entity.getTierId()).texture;
    }

    @Override
    public void render(WheelChairEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        WheelChairModel model = WheelChairModel.get(entity.getTierId());
        // 点缀色取自阶段配置（accent_color，0xRRGGBB）
        WheelchairTier.Stats stats = entity.getTier().stats();
        float travel = this.updateTravel(entity);

        poseStack.pushPose();
        // 先转 yaw（水平朝向），再转 pitch（俯仰）——飞行时轮椅要跟着玩家视线低头/抬头
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.rotLerp(partialTick, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        renderModel(model, poseStack, bufferSource, packedLight, stats.accentColor, travel);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    /**
     * 把模型画到当前 poseStack 上。调用方负责实体朝向（yaw）等变换，这里不再动朝向。
     * 两遍画，而且必须「先全部写普通缓冲、再取自发光缓冲」：
     * MultiBufferSource.BufferSource 对非 fixed 的 RenderType 共用同一个 BufferBuilder，
     * 再取一次别的 RenderType 的缓冲会把上一个批次结束掉并复用同一个构建器。
     * 所以不能同时持有两个 VertexConsumer —— 否则整个模型都会写进第二遍（眼睛层：叠加发光、不写深度），
     * 游戏里看起来就是一团半透明的发光线条（2026-12-26 实测踩过）。
     *
     * @param accentColor 点缀色 0xRRGGBB；tint 材质（accent* / hub / glow / gem）乘这个颜色
     * @param travel      轮子滚动用的累计距离；没有 spin 组的模型（如坠月龙嗣）传 0 即可
     */
    public static void renderModel(WheelChairModel model, PoseStack poseStack, MultiBufferSource bufferSource,
                                   int packedLight, int accentColor, float travel, GroupPose... poses) {
        ResourceLocation texture = model.texture;
        float ar = ((accentColor >> 16) & 0xFF) / 255.0F;
        float ag = ((accentColor >> 8) & 0xFF) / 255.0F;
        float ab = (accentColor & 0xFF) / 255.0F;
        emitPass(model, poseStack, bufferSource.getBuffer(RenderType.entityCutoutNoCull(texture)),
                false, ar, ag, ab, travel, packedLight, poses);
        emitPass(model, poseStack, bufferSource.getBuffer(RenderType.eyes(texture)),
                true, ar, ag, ab, travel, packedLight, poses);
    }

    /**
     * 单组姿态：把名为 {@code group} 的组先平移 (offX,offY,offZ)，再绕模型空间枢轴 (px,py,pz) 旋转。
     * 旋转顺序 X → Y → Z（度）。模型车头朝 -Z（与轮椅朝向约定一致）、上方 +Y、右手边 +X：
     * <ul>
     *   <li>绕 X：正 = 顶部往后倒（举锤），负 = 顶部往前砸（落锤）；</li>
     *   <li>绕 Z：正 = 右侧（+X）抬高，适合右翼上扇；左翼上扇用负角；</li>
     *   <li>绕 Y：正 = 前端（-Z）朝 +X 转。</li>
     * </ul>
     * 同一个组可以给多个姿态，按传入顺序依次叠加（先平移再旋转）。
     */
    public record GroupPose(String group, float px, float py, float pz,
                            float rotXDeg, float rotYDeg, float rotZDeg,
                            float offX, float offY, float offZ) {

        /** 只绕 X 轴转 */
        public static GroupPose rotX(String group, float px, float py, float pz, float deg) {
            return new GroupPose(group, px, py, pz, deg, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        }

        /** 只绕 Y 轴转 */
        public static GroupPose rotY(String group, float px, float py, float pz, float deg) {
            return new GroupPose(group, px, py, pz, 0.0F, deg, 0.0F, 0.0F, 0.0F, 0.0F);
        }

        /** 只绕 Z 轴转 */
        public static GroupPose rotZ(String group, float px, float py, float pz, float deg) {
            return new GroupPose(group, px, py, pz, 0.0F, 0.0F, deg, 0.0F, 0.0F, 0.0F);
        }
    }

    /** 画一遍模型：emissivePass=false 画普通件（受光照、写深度），true 只画自发光件（gem/glow） */
    private static void emitPass(WheelChairModel model, PoseStack poseStack, VertexConsumer vc, boolean emissivePass,
                                 float ar, float ag, float ab, float travel, int packedLight,
                                 GroupPose[] poses) {
        for (WheelChairModel.Group g : model.groups) {
            poseStack.pushPose();
            if (g.spin) {
                // 往前滚（车头 -Z）时，绕 +X 轴要往负方向转，顶部才朝 -Z 走
                poseStack.translate(g.spinX, g.spinY, g.spinZ);
                poseStack.mulPose(Axis.XP.rotationDegrees(-travel / g.spinR * RAD_TO_DEG));
                poseStack.translate(-g.spinX, -g.spinY, -g.spinZ);
            }
            for (GroupPose p : poses) {
                if (!g.name.equals(p.group())) {
                    continue;
                }
                // 先平移、再绕枢轴（握柄/肩位/翼根等）旋转这一组，其它组不动
                poseStack.translate(p.offX(), p.offY(), p.offZ());
                poseStack.translate(p.px(), p.py(), p.pz());
                poseStack.mulPose(Axis.XP.rotationDegrees(p.rotXDeg()));
                poseStack.mulPose(Axis.YP.rotationDegrees(p.rotYDeg()));
                poseStack.mulPose(Axis.ZP.rotationDegrees(p.rotZDeg()));
                poseStack.translate(-p.px(), -p.py(), -p.pz());
            }
            for (WheelChairModel.Part p : g.parts) {
                if (p.emissive != emissivePass) {
                    continue;
                }
                boolean rotated = p.kind == WheelChairModel.Kind.BOX && p.rotated;
                if (rotated) {
                    // 与生成脚本一致：先绕 Z、再绕 Y、再绕 X（M = T(o)·Rz·Ry·Rx·T(-o)）
                    poseStack.pushPose();
                    poseStack.translate(p.ox, p.oy, p.oz);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(p.rz));
                    poseStack.mulPose(Axis.YP.rotationDegrees(p.ry));
                    poseStack.mulPose(Axis.XP.rotationDegrees(p.rx));
                    poseStack.translate(-p.ox, -p.oy, -p.oz);
                }
                float cr, cg, cb;
                if (p.color >= 0) {
                    // 固定色部件：不跟 accent 走（BOSS 用它在一只身上混两种点缀色，比如橙色熔岩 + 紫色骨刺）
                    cr = ((p.color >> 16) & 0xFF) / 255.0F;
                    cg = ((p.color >> 8) & 0xFF) / 255.0F;
                    cb = (p.color & 0xFF) / 255.0F;
                } else {
                    cr = p.tinted ? ar : 1.0F;
                    cg = p.tinted ? ag : 1.0F;
                    cb = p.tinted ? ab : 1.0F;
                }
                PoseStack.Pose pose = poseStack.last();
                switch (p.kind) {
                    case BOX -> emitBox(pose, vc, model, p, cr, cg, cb, packedLight);
                    case CYL -> emitCylinder(pose, vc, model, p, cr, cg, cb, packedLight);
                    case TORUS -> emitTorus(pose, vc, model, p, cr, cg, cb, packedLight);
                }
                if (rotated) poseStack.popPose();
            }
            poseStack.popPose();
        }
    }

    /** 累计实体走过的水平距离（给车轮转角用）。传送之类的大跳变不算 */
    private float updateTravel(WheelChairEntity entity) {
        if (this.travels.size() > 512) {
            this.travels.clear();   // 只是防卸载实体把表撑大；清掉后轮子角度从 0 重新算，无伤大雅
        }
        Travel t = this.travels.computeIfAbsent(entity.getId(), id -> new Travel());
        double x = entity.getX();
        double z = entity.getZ();
        if (!t.init) {
            t.init = true;
            t.x = x;
            t.z = z;
            return 0.0F;
        }
        double dx = x - t.x;
        double dz = z - t.z;
        t.x = x;
        t.z = z;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > 0.004 && d < 1.0) {
            t.dist += (float) d;
            if (t.dist > 4096.0F) t.dist -= 4096.0F;
        }
        return t.dist;
    }

    // ==================== 图元 ====================

    private static void emitBox(PoseStack.Pose pose, VertexConsumer vc, WheelChairModel m, WheelChairModel.Part p,
                                float r, float g, float b, int light) {
        float x0 = p.x0, y0 = p.y0, z0 = p.z0, x1 = p.x1, y1 = p.y1, z1 = p.z1;
        quad(pose, vc, m, p, r, g, b, light, -1, 0, 0, 'x',
                x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(pose, vc, m, p, r, g, b, light, 1, 0, 0, 'x',
                x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
        quad(pose, vc, m, p, r, g, b, light, 0, -1, 0, 'y',
                x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(pose, vc, m, p, r, g, b, light, 0, 1, 0, 'y',
                x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        quad(pose, vc, m, p, r, g, b, light, 0, 0, -1, 'z',
                x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        quad(pose, vc, m, p, r, g, b, light, 0, 0, 1, 'z',
                x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
    }

    private static void emitCylinder(PoseStack.Pose pose, VertexConsumer vc, WheelChairModel m, WheelChairModel.Part p,
                                     float r, float g, float b, int light) {
        int ai = p.axis == 'x' ? 0 : (p.axis == 'y' ? 1 : 2);
        // 轴向单位向量、径向基向量（与预览脚本一致：x→(y,z)，y→(z,x)，z→(x,y)）
        float ax = ai == 0 ? 1 : 0, ay = ai == 1 ? 1 : 0, az = ai == 2 ? 1 : 0;
        float e0x, e0y, e0z, e1x, e1y, e1z;
        if (ai == 0) {
            e0x = 0; e0y = 1; e0z = 0; e1x = 0; e1y = 0; e1z = 1;
        } else if (ai == 1) {
            e0x = 0; e0y = 0; e0z = 1; e1x = 1; e1y = 0; e1z = 0;
        } else {
            e0x = 1; e0y = 0; e0z = 0; e1x = 0; e1y = 1; e1z = 0;
        }
        float cx = p.cx, cy = p.cy, cz = p.cz, rad = p.r, hw = p.hw;
        float u0 = tu(m, p, 0.0F);
        float u1 = tu(m, p, 2.0F * hw * P_CYL);
        for (int i = 0; i < p.sides; i++) {
            double a0 = Math.PI * 2.0 * i / p.sides;
            double a1 = Math.PI * 2.0 * (i + 1) / p.sides;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float d0x = e0x * c0 + e1x * s0, d0y = e0y * c0 + e1y * s0, d0z = e0z * c0 + e1z * s0;
            float d1x = e0x * c1 + e1x * s1, d1y = e0y * c1 + e1y * s1, d1z = e0z * c1 + e1z * s1;
            float v0 = tv(m, p, (float) (a0 * rad * P_CYL));
            float v1 = tv(m, p, (float) (a1 * rad * P_CYL));
            // 侧面
            vtx(pose, vc, r, g, b, d0x, d0y, d0z, cx - ax * hw + d0x * rad, cy - ay * hw + d0y * rad, cz - az * hw + d0z * rad, u0, v0, light);
            vtx(pose, vc, r, g, b, d0x, d0y, d0z, cx + ax * hw + d0x * rad, cy + ay * hw + d0y * rad, cz + az * hw + d0z * rad, u1, v0, light);
            vtx(pose, vc, r, g, b, d1x, d1y, d1z, cx + ax * hw + d1x * rad, cy + ay * hw + d1y * rad, cz + az * hw + d1z * rad, u1, v1, light);
            vtx(pose, vc, r, g, b, d1x, d1y, d1z, cx - ax * hw + d1x * rad, cy - ay * hw + d1y * rad, cz - az * hw + d1z * rad, u0, v1, light);
            // 两个端盖（扇形，用退化四边形当三角形用）
            for (int k = 0; k < 2; k++) {
                float sg = k == 0 ? -1.0F : 1.0F;
                float nx = ax * sg, ny = ay * sg, nz = az * sg;
                float ccx = cx + ax * hw * sg, ccy = cy + ay * hw * sg, ccz = cz + az * hw * sg;
                capVertex(pose, vc, m, p, r, g, b, light, nx, ny, nz, ccx, ccy, ccz);
                capVertex(pose, vc, m, p, r, g, b, light, nx, ny, nz, ccx + d0x * rad, ccy + d0y * rad, ccz + d0z * rad);
                capVertex(pose, vc, m, p, r, g, b, light, nx, ny, nz, ccx + d1x * rad, ccy + d1y * rad, ccz + d1z * rad);
                capVertex(pose, vc, m, p, r, g, b, light, nx, ny, nz, ccx + d1x * rad, ccy + d1y * rad, ccz + d1z * rad);
            }
        }
    }

    private static void emitTorus(PoseStack.Pose pose, VertexConsumer vc, WheelChairModel m, WheelChairModel.Part p,
                                  float r, float g, float b, int light) {
        float cx = p.cx, cy = p.cy, cz = p.cz;
        for (int i = 0; i < p.sides; i++) {
            double p0 = Math.PI * 2.0 * i / p.sides;
            double p1 = Math.PI * 2.0 * (i + 1) / p.sides;
            float cp0 = (float) Math.cos(p0), sp0 = (float) Math.sin(p0);
            float cp1 = (float) Math.cos(p1), sp1 = (float) Math.sin(p1);
            float u0 = tu(m, p, (float) (p.ring * p0 * P_CYL));
            float u1 = tu(m, p, (float) (p.ring * p1 * P_CYL));
            for (int j = 0; j < p.seg; j++) {
                double s0 = Math.PI * 2.0 * j / p.seg;
                double s1 = Math.PI * 2.0 * (j + 1) / p.seg;
                float v0 = tv(m, p, (float) (p.tube * s0 * P_CYL));
                float v1 = tv(m, p, (float) (p.tube * s1 * P_CYL));
                torusVertex(pose, vc, cx, cy, cz, cp0, sp0, (float) Math.cos(s0), (float) Math.sin(s0), p.ring, p.tube, r, g, b, u0, v0, light);
                torusVertex(pose, vc, cx, cy, cz, cp0, sp0, (float) Math.cos(s1), (float) Math.sin(s1), p.ring, p.tube, r, g, b, u0, v1, light);
                torusVertex(pose, vc, cx, cy, cz, cp1, sp1, (float) Math.cos(s1), (float) Math.sin(s1), p.ring, p.tube, r, g, b, u1, v1, light);
                torusVertex(pose, vc, cx, cy, cz, cp1, sp1, (float) Math.cos(s0), (float) Math.sin(s0), p.ring, p.tube, r, g, b, u1, v0, light);
            }
        }
    }

    /** 圆环上的点：环在 YZ 平面（绕 X 轴），cpsi=cos(ψ) 沿管截面径向，spsi=sin(ψ) 沿轴向(X) */
    private static void torusVertex(PoseStack.Pose pose, VertexConsumer vc, float cx, float cy, float cz,
                                    float cphi, float sphi, float cpsi, float spsi, float ring, float tube,
                                    float r, float g, float b, float u, float v, int light) {
        float rx = 0.0F, ry = cphi, rz = sphi;
        float nx = rx * cpsi + spsi;
        float ny = ry * cpsi;
        float nz = rz * cpsi;
        float x = cx + 0.0F + tube * spsi;
        float y = cy + ry * (ring + tube * cpsi);
        float z = cz + rz * (ring + tube * cpsi);
        vtx(pose, vc, r, g, b, nx, ny, nz, x, y, z, u, v, light);
    }

    // ==================== 顶点与 UV ====================

    private static void quad(PoseStack.Pose pose, VertexConsumer vc, WheelChairModel m, WheelChairModel.Part p,
                             float r, float g, float b, int light, float nx, float ny, float nz, char axis,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        vtx(pose, vc, r, g, b, nx, ny, nz, ax, ay, az, tu(m, p, lu(axis, ax, ay, az) * m.px), tv(m, p, lv(axis, ax, ay, az) * m.px), light);
        vtx(pose, vc, r, g, b, nx, ny, nz, bx, by, bz, tu(m, p, lu(axis, bx, by, bz) * m.px), tv(m, p, lv(axis, bx, by, bz) * m.px), light);
        vtx(pose, vc, r, g, b, nx, ny, nz, cx, cy, cz, tu(m, p, lu(axis, cx, cy, cz) * m.px), tv(m, p, lv(axis, cx, cy, cz) * m.px), light);
        vtx(pose, vc, r, g, b, nx, ny, nz, dx, dy, dz, tu(m, p, lu(axis, dx, dy, dz) * m.px), tv(m, p, lv(axis, dx, dy, dz) * m.px), light);
    }

    /** 端盖顶点：UV 按端盖法线所在轴把模型坐标投影到图集（与盒子同规则） */
    private static void capVertex(PoseStack.Pose pose, VertexConsumer vc, WheelChairModel m, WheelChairModel.Part p,
                                  float r, float g, float b, int light, float nx, float ny, float nz,
                                  float x, float y, float z) {
        char axis = Math.abs(nx) > 0.5F ? 'x' : (Math.abs(ny) > 0.5F ? 'y' : 'z');
        vtx(pose, vc, r, g, b, nx, ny, nz, x, y, z, tu(m, p, lu(axis, x, y, z) * m.px), tv(m, p, lv(axis, x, y, z) * m.px), light);
    }

    /** 面的投影坐标：u 取哪个模型轴（和预览脚本 face_uv 一致） */
    private static float lu(char axis, float x, float y, float z) {
        return axis == 'x' ? z : x;
    }

    /** 面的投影坐标：v 取哪个模型轴（x/z 面取 -y，让贴图正着） */
    private static float lv(char axis, float x, float y, float z) {
        return axis == 'y' ? z : -y;
    }

    /** 局部像素坐标 → 图集 u（按材质格取模铺贴，超出格子也收在格内） */
    private static float tu(WheelChairModel m, WheelChairModel.Part p, float px) {
        float lu = px % m.tile;
        if (lu < 0) lu += m.tile;
        return (p.tileX * m.tile + lu) / m.texSize;
    }

    /** 局部像素坐标 → 图集 v */
    private static float tv(WheelChairModel m, WheelChairModel.Part p, float px) {
        float lv = px % m.tile;
        if (lv < 0) lv += m.tile;
        return (p.tileY * m.tile + lv) / m.texSize;
    }

    private static void vtx(PoseStack.Pose pose, VertexConsumer vc, float r, float g, float b,
                            float nx, float ny, float nz, float x, float y, float z, float u, float v, int light) {
        vc.vertex(pose.pose(), x, y, z)
                .color(r, g, b, 1.0F)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(pose.normal(), nx, ny, nz)
                .endVertex();
    }
}

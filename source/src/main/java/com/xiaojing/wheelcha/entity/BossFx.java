package com.xiaojing.wheelcha.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

/**
 * BOSS 特效小工具：主题色粉尘、圆环/爆发/常驻粒子。
 * <p>
 * 三个 BOSS 的配色各用「主题色粉尘」（{@link #dust}，颜色直接写 RGB）来统一观感，
 * 再配各自的原版粒子：铸魂铁匠用火焰/熔岩、坠月龙嗣用传送门/龙息、图腾怨灵用魂焰。
 * 命中、召唤、死亡这类和玩法绑定的爆发走服务端（{@code ServerLevel.sendParticles}，范围内玩家都能看到）；
 * 常驻的余烬/微尘走客户端（{@link #mote}，每刻几颗，不占网络）。
 */
public final class BossFx {

    private BossFx() {
    }

    /**
     * 主题色粉尘粒子。RGB 取 0~1；scale 越大粒子越大、寿命越长
     * （寿命 = 8 ÷ (0.2~1.0 随机) × scale 刻：scale 1.0 约 0.4~2 秒，1.4 约 0.6~2.8 秒）。
     * <p>
     * 注意：粉尘粒子会把初始速度再乘 0.1，所以粉尘的速度参数要给到期望值的 10 倍
     * （例如想要每刻上升 0.03 格，{@code up} / {@code speed} 要写 0.3）；普通粒子不受影响。
     */
    public static DustParticleOptions dust(float r, float g, float b, float scale) {
        return new DustParticleOptions(new Vector3f(r, g, b), scale);
    }

    /** 水平圆环：count 颗粒子均匀排在一圈上（冲击波、召唤圈） */
    public static void ring(ServerLevel level, ParticleOptions type,
                            double x, double y, double z, double radius, int count, double speed) {
        for (int i = 0; i < count; i++) {
            double a = i / (double) count * Math.PI * 2.0;
            level.sendParticles(type, x + Math.cos(a) * radius, y, z + Math.sin(a) * radius,
                    1, 0.0, 0.0, 0.0, speed);
        }
    }

    /** 球形爆发：count 颗粒子在半径 spread 内随机出现，带随机方向的速度 */
    public static void burst(ServerLevel level, ParticleOptions type,
                             double x, double y, double z, int count, double spread, double speed) {
        level.sendParticles(type, x, y, z, count, spread, spread * 0.6, spread, speed);
    }

    /**
     * 客户端常驻粒子：在 (x, y..y+ry, z) 的扁盒子里随机位置放一颗，缓慢上浮/下沉（up 为负则下沉）。
     * {@code Level.addParticle} 在服务端是空实现，所以只能从客户端 tick 里调用。
     */
    public static void mote(Level level, RandomSource random, ParticleOptions type,
                            double x, double y, double z, double rx, double ry, double rz, double up) {
        level.addParticle(type,
                x + (random.nextDouble() - 0.5) * 2.0 * rx,
                y + random.nextDouble() * ry,
                z + (random.nextDouble() - 0.5) * 2.0 * rz,
                (random.nextDouble() - 0.5) * 0.02, up, (random.nextDouble() - 0.5) * 0.02);
    }
}

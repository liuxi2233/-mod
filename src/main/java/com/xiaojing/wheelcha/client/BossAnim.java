package com.xiaojing.wheelcha.client;

/**
 * BOSS 动画用的几条通用曲线（客户端渲染器调用）。
 * <p>
 * 时间一律用「刻」：实体把动画时间放在同步数据里（-1 = 没在播），渲染器拿到后加上 partialTick 做帧间插值。
 * 同一个「前摇 → 命中 → 收招」的节奏，三个 BOSS 都用它，只是刻数和幅度不同。
 */
public final class BossAnim {

    private BossAnim() {
    }

    /** 前摇进度 0→1（先快后慢）：t 从 0 到 windupTicks。超过后保持 1。 */
    public static float windup(float t, float windupTicks) {
        if (t <= 0.0F) {
            return 0.0F;
        }
        float p = Math.min(t / windupTicks, 1.0F);
        return 1.0F - (1.0F - p) * (1.0F - p);
    }

    /**
     * 「前摇 → 命中 → 收招」曲线：前摇阶段 0→+1（蓄力/后仰），到 windupTicks 时快速甩到 -1（出手），
     * 保持 holdTicks，再缓入缓出回到 0。t >= totalTicks 或 t < 0 时返回 0。
     * 用法：正数乘「后仰/抬起」幅度，负数乘「前冲/砸下」幅度。
     */
    public static float strike(float t, float windupTicks, float holdTicks, float totalTicks) {
        if (t < 0.0F || t >= totalTicks) {
            return 0.0F;
        }
        if (t <= windupTicks) {
            return windup(t, windupTicks);
        }
        float hitEnd = windupTicks + holdTicks;
        if (t <= hitEnd) {
            float p = (t - windupTicks) / holdTicks;          // 1 刻内甩过去，其余时间停在出手位
            return 1.0F - 2.0F * Math.min(p * holdTicks, 1.0F);
        }
        float p = (t - hitEnd) / (totalTicks - hitEnd);
        float ease = 0.5F - 0.5F * (float) Math.cos(Math.PI * p);
        return -1.0F * (1.0F - ease);
    }

    /** 把 v 夹到 [min, max] */
    public static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    /** 水平速度（格/刻）→ 0..1 的「移动强度」，speed 达到 fullSpeed 时为 1 */
    public static float moveAmount(double dx, double dz, double fullSpeed) {
        double s = Math.sqrt(dx * dx + dz * dz);
        return clamp((float) (s / fullSpeed), 0.0F, 1.0F);
    }
}

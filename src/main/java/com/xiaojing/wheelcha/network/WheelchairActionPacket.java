package com.xiaojing.wheelcha.network;

/** 客户端 → 服务端：玩家按了 V。只带一个动作编号，见 WheelchairNetwork 的常量 */
public final class WheelchairActionPacket {
    public final int action;

    public WheelchairActionPacket(int action) {
        this.action = action;
    }
}

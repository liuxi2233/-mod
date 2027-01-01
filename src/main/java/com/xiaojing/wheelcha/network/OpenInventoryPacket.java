package com.xiaojing.wheelcha.network;

/**
 * 服务端 → 客户端：告诉客户端打开玩家自己的背包。
 * 骑乘时按 E，客户端把「开背包」发给服务端，服务端再回这条消息让客户端开界面
 * （开界面只能在客户端做）。空消息，收到就开。
 */
public class OpenInventoryPacket {
}
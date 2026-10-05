package me.arasple.mc.trchat.util.proxy.common;

import me.arasple.mc.trchat.util.proxy.ProxyUtilKt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A1 的向后兼容契约：`BroadcastRaw` **只能在末尾追加 channelId（index 9）**。
 *
 * <p>后端 {@code BukkitProxyProcessor} 与 Bungee 端 {@code ListenerBungeeTransfer} 都按
 * {@code data[1..8]} 读取、index ≥ 6 一律用 getOrElse 兜底，所以：
 * <ul>
 *   <li>新后端发出的 10 元素报文，旧读取端仍能解析出 index 1..8 的原义（额外字段被忽略）；</li>
 *   <li>旧后端发出的 9 元素报文，新读取端 {@code getOrElse(9)} 得到空串（＝非频道消息）。</li>
 * </ul>
 * 本测试在「组包 → 分包 → 解包」的真实链路上钉住这一点（含需要分包的大报文）。
 */
class BroadcastRawWireCompatTest {

    /** 与两端读取端一致的取值方式：index ≥ 6 用 getOrElse 兜底。 */
    private static String getOrElse(String[] data, int index) {
        return index < data.length ? data[index] : "";
    }

    private static String[] roundTrip(String... payload) {
        List<byte[]> packets = ProxyUtilKt.buildMessage(payload);
        Message message = null;
        for (byte[] packet : packets) {
            message = MessageReader.INSTANCE.read(packet);
        }
        assertTrue(message != null && message.isCompleted(), "应当能从分包中还原出完整报文");
        return message.build();
    }

    @Test
    @DisplayName("新后端：10 元素报文里 channelId 落在 index 9，index 1..8 原义不变")
    void tenElementPayloadCarriesChannelIdAtTail() {
        String[] data = roundTrip("BroadcastRaw", "uuid-1", "raw-2", "perm-3", "true", "25565",
                "fallback-6", "sender-7", "mentioned-8", "Global");

        assertEquals(10, data.length);
        assertArrayEquals(new String[]{"BroadcastRaw", "uuid-1", "raw-2", "perm-3", "true", "25565",
                "fallback-6", "sender-7", "mentioned-8", "Global"}, data);
        assertEquals("Global", getOrElse(data, 9));
    }

    @Test
    @DisplayName("旧后端：9 元素报文在新读取端解析为 channelId=\"\"（非频道消息），其余字段不变")
    void nineElementPayloadStillReadsWithEmptyChannelId() {
        String[] data = roundTrip("BroadcastRaw", "uuid-1", "raw-2", "perm-3", "false", "",
                "fallback-6", "sender-7", "mentioned-8");

        assertEquals(9, data.length);
        assertEquals("", getOrElse(data, 9), "旧报文没有 index 9 → getOrElse 兜底为空串");
        assertEquals("uuid-1", getOrElse(data, 1));
        assertEquals("raw-2", getOrElse(data, 2));
        assertEquals("perm-3", getOrElse(data, 3));
        assertEquals("false", getOrElse(data, 4));
        assertEquals("fallback-6", getOrElse(data, 6));
        assertEquals("sender-7", getOrElse(data, 7));
        assertEquals("mentioned-8", getOrElse(data, 8));
    }

    @Test
    @DisplayName("大报文（触发 30000 字节分包）里追加的 channelId 依然不丢")
    void channelIdSurvivesPacketSplitting() {
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 20000; i++) {
            big.append('x');
        }
        String[] data = roundTrip("BroadcastRaw", "uuid-1", big.toString(), "", "true", "",
                big.toString(), "sender-7", "", "Staff");

        assertEquals(10, data.length, "分包重组后元素个数不变");
        assertEquals(big.toString(), getOrElse(data, 2));
        assertEquals(big.toString(), getOrElse(data, 6));
        assertEquals("Staff", getOrElse(data, 9));
    }
}

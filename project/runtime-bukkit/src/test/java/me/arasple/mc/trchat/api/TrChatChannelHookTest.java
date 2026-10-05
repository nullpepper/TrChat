package me.arasple.mc.trchat.api;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * TrChatChannelHook（A3）行为契约：
 * 注册 → 分发能拿到正确的 channelId/player/uuid/component；回调抛异常被吞掉且不影响其它监听器与调用方。
 *
 * <p>不需要服务端实现：测试里 Player 一律传 null（控制台频道消息的语义），组件用 Adventure 原生构建。
 */
class TrChatChannelHookTest {

    @Test
    @DisplayName("注册后分发能收到正确的 channelId / player / uuid / component")
    void dispatchDeliversPayload() {
        int before = TrChatChannelHook.listenerCount();
        UUID uuid = UUID.randomUUID();
        Component component = Component.text("hello");
        List<Object[]> received = new ArrayList<>();
        TrChatChannelHook hook = (channelId, player, from, message) ->
                received.add(new Object[]{channelId, player, from, message});

        TrChatChannelHook.register(hook);
        try {
            assertEquals(before + 1, TrChatChannelHook.listenerCount());
            TrChatChannelHook.dispatch("Global", null, uuid, component);

            assertEquals(1, received.size(), "监听器应当收到一次回调");
            assertEquals("Global", received.get(0)[0], "channelId 必须原样透传");
            assertNull(received.get(0)[1], "控制台频道消息的 player 为 null");
            assertEquals(uuid, received.get(0)[2], "uuid 必须原样透传");
            assertSame(component, received.get(0)[3], "component 必须原样透传");
        } finally {
            TrChatChannelHook.unregister(hook);
        }
        assertEquals(before, TrChatChannelHook.listenerCount(), "注销后注册表恢复原状");
    }

    @Test
    @DisplayName("回调抛异常被吞掉：不影响其它监听器，也不抛回调用方")
    void hookExceptionIsSwallowed() {
        List<String> seen = new ArrayList<>();
        TrChatChannelHook broken = (channelId, player, uuid, component) -> {
            throw new IllegalStateException("boom");
        };
        TrChatChannelHook healthy = (channelId, player, uuid, component) -> seen.add(channelId);

        TrChatChannelHook.register(broken);
        TrChatChannelHook.register(healthy);
        try {
            assertDoesNotThrow(() ->
                    TrChatChannelHook.dispatch("Global", null, UUID.randomUUID(), Component.text("x")));
            assertEquals(List.of("Global"), seen, "先注册的监听器抛异常后，后续监听器仍应收到回调");
        } finally {
            TrChatChannelHook.unregister(broken);
            TrChatChannelHook.unregister(healthy);
        }
    }

    @Test
    @DisplayName("同一实例重复注册只保留一份，注销一次即彻底移除")
    void registerIsIdempotent() {
        int before = TrChatChannelHook.listenerCount();
        int[] calls = {0};
        TrChatChannelHook hook = (channelId, player, uuid, component) -> calls[0]++;

        TrChatChannelHook.register(hook);
        TrChatChannelHook.register(hook);
        try {
            assertEquals(before + 1, TrChatChannelHook.listenerCount(), "重复注册不应产生第二份");
        } finally {
            TrChatChannelHook.unregister(hook);
        }
        assertEquals(before, TrChatChannelHook.listenerCount());

        TrChatChannelHook.dispatch("Global", null, UUID.randomUUID(), Component.text("x"));
        assertEquals(0, calls[0], "注销后不应再收到回调");
    }

    @Test
    @DisplayName("没有监听器时分发是安全空操作")
    void dispatchWithoutListenersIsNoOp() {
        assertDoesNotThrow(() ->
                TrChatChannelHook.dispatch("Global", null, UUID.randomUUID(), Component.text("x")));
    }
}

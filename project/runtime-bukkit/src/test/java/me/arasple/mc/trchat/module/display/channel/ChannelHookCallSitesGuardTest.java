package me.arasple.mc.trchat.module.display.channel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * {@code Channel.execute} 的「形状守卫」：把「两个重载的代理分支与本地分支都通知 hook、
 * 且同一条消息只通知一次」这条不变量钉死在源码层面。
 *
 * <p><b>为什么是源码扫描而不是运行时断言</b>：驱动 {@code Channel.execute} 需要真实的
 * Player / onlinePlayers / 事件系统，而本模块的测试刻意不引入 MockBukkit（只依赖
 * paper-api + adventure + junit）。形状守卫的代价是对格式敏感、对「把分支逻辑抽成独立
 * 函数」这类重构不友好——将来若做那种重构，请同步改写本测试，而不是删掉它。
 *
 * <p>它守的是两个具体回归：
 * <ol>
 *   <li>删掉本地分支的 {@code notifyChannelHook} —— 后果：频道一旦关掉 Proxy，监听方
 *       <b>静默失效</b>（比显式报错更难发现）；</li>
 *   <li>去掉代理分支的 {@code return} —— 后果：同一条消息触发两次 hook，QQ 侧重复转发。</li>
 * </ol>
 */
class ChannelHookCallSitesGuardTest {

    private static final Path SOURCE = Path.of(
            "src/main/kotlin/me/arasple/mc/trchat/module/display/channel/Channel.kt");

    private static final String COMMAND_SENDER_CALL = "notifyChannelHook(id, null, nilUUID, component)";
    private static final String PLAYER_CALL = "notifyChannelHook(id, player, player.uniqueId, component)";
    private static final String PROXY_RETURN = "return ChannelExecuteResult.success(component)";
    private static final String DEFINITION = "private fun notifyChannelHook(";

    /** 源码中的 notifyChannelHook 调用点（排除函数定义所在行）。 */
    private static List<String> callSiteLines() {
        if (!Files.isRegularFile(SOURCE)) {
            fail("找不到 " + SOURCE.toAbsolutePath()
                    + " —— 测试工作目录变了？形状守卫必须读到源码才有意义");
        }
        try {
            return Files.readAllLines(SOURCE, StandardCharsets.UTF_8).stream()
                    .filter(line -> line.contains("notifyChannelHook("))
                    .filter(line -> !line.contains(DEFINITION))
                    .toList();
        } catch (IOException e) {
            throw new AssertionError("读取 Channel.kt 失败", e);
        }
    }

    private static int occurrences(String haystack, String needle) {
        int count = 0;
        int from = 0;
        while (true) {
            int at = haystack.indexOf(needle, from);
            if (at < 0) {
                return count;
            }
            count++;
            from = at + needle.length();
        }
    }

    @Test
    @DisplayName("两个重载各自的代理分支与本地分支都通知 hook：每个重载恰好 2 处")
    void everyBranchNotifiesOnce() {
        List<String> calls = callSiteLines();

        assertEquals(4, calls.size(),
                "notifyChannelHook 应当恰好有 4 个调用点（两个重载 × 代理/本地分支），实际："
                        + calls.size() + " —— 少了意味着某个分支又变成静默不通知了");
        assertEquals(2, calls.stream().filter(l -> l.contains(COMMAND_SENDER_CALL)).count(),
                "CommandSender 重载应当有 2 处通知（代理分支 + 本地分支）");
        assertEquals(2, calls.stream().filter(l -> l.contains(PLAYER_CALL)).count(),
                "Player 重载应当有 2 处通知（代理分支 + 本地分支）");
    }

    @Test
    @DisplayName("Player 重载：代理分支在本地通知之前 return，因此同一条消息不会通知两次")
    void playerOverloadReturnsBeforeLocalNotify() {
        String src = String.join("\n", readSourceLines());

        int proxyCall = src.indexOf(PLAYER_CALL);
        int localCall = src.lastIndexOf(PLAYER_CALL);
        assertTrue(proxyCall >= 0 && localCall > proxyCall,
                "Player 重载应当先有代理分支通知、后有本地分支通知");

        String between = src.substring(proxyCall, localCall);
        assertEquals(1, occurrences(between, PROXY_RETURN),
                "代理分支与本地通知之间应当恰好有一个 `" + PROXY_RETURN + "` —— "
                        + "没有它意味着代理分支会继续往下走，同一条消息会触发两次 hook");

        // 锚点校验：第一处 PLAYER_CALL 确实是「代理分支」那处——它紧跟在 sendBroadcastRaw 之后。
        // 若这个锚点失效（例如有人调换了顺序），上面那条断言就守错了对象，必须让它响。
        String beforeProxyCall = src.substring(Math.max(0, proxyCall - 800), proxyCall);
        assertTrue(beforeProxyCall.contains("sendBroadcastRaw"),
                "第一处 PLAYER_CALL 之前应当就是 sendBroadcastRaw —— "
                        + "若不含，说明测试锚点已失效、这条守卫形同虚设");
    }

    @Test
    @DisplayName("守卫自身的锚点仍然有效：channelId = id 与两处 sendBroadcastRaw 都还在")
    void guardAnchorsStillExist() {
        String src = String.join("\n", readSourceLines());
        assertTrue(src.contains("channelId = id"),
                "Channel.execute 的发送调用应当继续传 channelId = id，否则 hook 拿不到频道身份");
        assertTrue(occurrences(src, "sendBroadcastRaw(") >= 2,
                "两个重载都应当各自发送一次；少于 2 处说明结构已变，请复核本守卫");
    }

    private static List<String> readSourceLines() {
        try {
            return Files.readAllLines(SOURCE, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("读取 Channel.kt 失败", e);
        }
    }
}

package me.arasple.mc.trchat.api

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import taboolib.common.platform.function.warning
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * TrChat 频道消息钩子（后端侧 SPI）。
 *
 * 每当一条**频道消息**经代理发出（即 `BukkitProxyManager.sendBroadcastRaw` 被调用）之后回调，
 * 携带频道 ID、发送者与最终渲染完成的组件，让其它插件以「频道消息」为统一入口接管转发，
 * 而不必去监听 `AsyncPlayerChatEvent`（后者既拿不到频道信息，也会把公会/职员频道一并漏出）。
 *
 * 契约（对实现方）：
 * - 回调在调用方线程上**同步**执行，且**不保证是主线程**：玩家聊天走 `AsyncPlayerChatEvent` /
 *   Paper `AsyncChatEvent`，因此是**异步聊天线程**；`/global` 等频道命令与控制台是主线程。
 *   实现方不得在回调里调用只允许主线程的 Bukkit API（需要时自行切线程），也不要做重活；
 * - 回调抛出的任何异常都会被吞掉并记一条警告，**绝不影响 TrChat 原有的广播行为，也不影响其它监听器**；
 * - 注册 / 注销线程安全，同一实例重复注册只保留一份；
 * - 这是纯新增接口，不改变 TrChat 任何既有行为。
 *
 * 代理侧对应事件：[me.arasple.mc.trchat.api.event.TrChatProxyBroadcastEvent]（Velocity）。
 */
fun interface TrChatChannelHook {

    /**
     * @param channelId 频道 ID（与 `Channel.id` 一致，例如 `Global` / `Staff`）；
     *                  非频道来源（`/broadcast` 类管理命令）为空串，实现方应当忽略。
     * @param player    触发者；由控制台发出的频道消息为 `null`。
     * @param uuid      触发者 UUID；控制台为 `nilUUID`。
     * @param component 最终渲染完成的消息组件（Adventure）。
     */
    fun onChannelMessage(channelId: String, player: Player?, uuid: UUID, component: Component)

    companion object {

        private val listeners = CopyOnWriteArrayList<TrChatChannelHook>()

        /** 注册监听器（线程安全、幂等）。 */
        @JvmStatic
        fun register(listener: TrChatChannelHook) {
            if (!listeners.contains(listener)) {
                listeners.add(listener)
            }
        }

        /** 注销监听器（线程安全）。 */
        @JvmStatic
        fun unregister(listener: TrChatChannelHook) {
            listeners.remove(listener)
        }

        /** 当前监听器数量（诊断用）。 */
        @JvmStatic
        fun listenerCount(): Int = listeners.size

        /**
         * 分发一条频道消息。单个监听器抛出的异常在此被吞掉并记警告，
         * 既不影响其它监听器，也不会把异常抛回 TrChat 的广播流程。
         */
        @JvmStatic
        fun dispatch(channelId: String, player: Player?, uuid: UUID, component: Component) {
            if (listeners.isEmpty()) {
                return
            }
            for (listener in listeners) {
                try {
                    listener.onChannelMessage(channelId, player, uuid, component)
                } catch (t: Throwable) {
                    // 记警告本身也不允许影响广播
                    runCatching {
                        warning("TrChat channel hook ${listener.javaClass.name} threw an exception: $t")
                    }
                }
            }
        }
    }
}

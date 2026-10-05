package me.arasple.mc.trchat.api.event

import net.kyori.adventure.text.Component
import java.util.UUID

/**
 * TrChat 广播事件（**代理侧**，Velocity）。
 *
 * 每当代理收到后端进取的 `BroadcastRaw` 频道消息时触发，字段与后端钩子
 * [me.arasple.mc.trchat.api.TrChatChannelHook] 对齐，用途是让「加子服后把监听搬到代理」
 * 成为可能：监听器在代理侧就能拿到频道 ID、发送者与渲染完成的组件，而不必逐个后端装插件。
 *
 * 约定：
 * - 事件是**旁路**：没有监听器时零影响；触发异常被吞掉并记警告，绝不影响原有的中继/广播逻辑；
 * - [channelId] 为空串表示非频道来源（`/broadcast` 类管理命令），监听方应当忽略；
 * - 由代理的 `trchat:proxy` 插件消息分支同步触发（Velocity 的事件总线语义）。
 */
class TrChatProxyBroadcastEvent(
    /** 频道 ID（与后端 `Channel.id` 一致，例如 `Global` / `Staff`）；非频道来源为空串。 */
    val channelId: String,
    /** 发送者 UUID；协议里的 UUID 串无法解析时为 `null`。 */
    val uuid: UUID?,
    /** 渲染完成的消息组件。 */
    val component: Component,
    /** 接收方需要的权限节点（空串表示不限）。 */
    val listenPermission: String,
    /** 发送者名（空串表示未提供，例如控制台）。 */
    val senderName: String
)

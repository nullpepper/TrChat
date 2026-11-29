dependencies {
    compileOnly(project(":project:common"))
    compileOnly(project(":project:module-adventure"))
    compileOnly(project(":project:module-chat"))
    compileOnly(project(":project:module-compat"))
    compileOnly(project(":project:module-nms"))
    compileOnly("ink.ptms.core:v260100:260100")
    compileOnly("net.md-5:bungeecord-chat:1.21-R0.3")
    compileOnly(fileTree(rootDir.resolve("libs")))
    compileOnly("me.clip:placeholderapi:2.12.2") { isTransitive = false }
    // SLF4JLoggerSuppressor 需要 slf4j-api。原先由 discordSRV 传递提供，
    // 移除 DiscordSRV 支持后改为直接声明（服务器端本就自带 slf4j，故 compileOnly）。
    compileOnly("org.slf4j:slf4j-api:2.0.16") { isTransitive = false }
}

// TrChatChannelHook（api 包）的单元测试：只需要一份 Bukkit API（libs/paper-api）＋ Adventure ＋ JUnit，
// 不加载任何服务端实现（测试里 Player 一律传 null）。
dependencies {
    testImplementation(fileTree(rootDir.resolve("libs")))
    testImplementation("net.kyori:adventure-api:4.26.1")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.2")
    // BroadcastRaw 线上兼容测试需要 common 的组包/解包（MessageBuilder / MessageReader）
    testImplementation(project(":project:common"))
    testImplementation("com.google.code.gson:gson:2.8.5")
    testImplementation("com.google.guava:guava:21.0")
    // common 的 UUID 编解码用 FastUUID（插件 jar 里会被 relocate，模块级测试用原始坐标）
    testImplementation("com.eatthepath:fast-uuid:0.2.0")
}

tasks.test {
    useJUnitPlatform()
    // 仓库根的 buildFinished 会清掉 buildDir（含测试报告），故把逐用例结果打到控制台留存证据。
    testLogging { events("passed", "failed", "skipped") }
}

taboolib { subproject = true }

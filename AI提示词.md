# 从最新 Telegram Android 稳定源码重建 Smart

把下面的要求当作执行任务。交付修改后的 Android 源码和用原 Smart 密钥签名的 ARM64 APK。现有行为以本地 Smart R17 为参考，涵盖 R16 及以前的改动。先核对最新稳定上游的源码和实际构建要求，再按功能移植。旧代码的类名和文件名可作为查找线索。

## 工作目录和升级约束

- 上游为官方 `DrKLO/Telegram`。从官方仓库核对最新稳定标签、提交及其子模块。用独立检出保留现有 Smart 源码，并先编译上游基线。记录上游标签、提交和构建要求。保留上游许可证及署名。
- Windows 项目根目录为 `D:\tg`。现有源码在 `D:\tg\Telegram-Android`，便携开发环境与缓存放 `D:\tg\tools`，私有输入放 `D:\tg\private`，成品放 `D:\tg\output`。将 JDK、SDK、NDK、CMake、Gradle、构建缓存及临时文件留在 D 盘。只设置当前构建进程的环境变量。开发工具由我决定何时清理。
- 应用显示名称统一为 **Smart**，可覆盖安装的发行包固定为 `com.smart.client`。保持现有签名证书及 Android 会话数据。按新上游选择合理的实际 APK `versionCode`，至少能覆盖当前发行的 73469，并检查 ABI 与设备兼容性。Java 源码包命名沿用上游。
- Telegram API 使用 `D:\tg\private\telegram-api.properties` 中我自己的 API 配置，签名使用 `D:\tg\private\signing.properties` 及其引用的原 keystore。用程序读取配置，输出只报告是否存在、是否匹配及证书指纹。不要公开配置值、验证码、两步验证密码、会话文件、签名密钥或令牌。缺少必须输入时说明具体文件。
- 本地参考版本为 `Smart-13.3.1-arm64-r16-icon.apk`。外部链接版本为 `Smart-13.3.1-arm64-r17-links.apk`。当前用 `:TMessagesProj_AppStandalone:assembleAfatStandalone` 构建并限制 `arm64-v8a`，参考脚本是 `D:\tg\build-smart.ps1`。JDK 17、Gradle 8.13、SDK 36、NDK 27.2.12479018 是当时的配置。新上游以其实际兼容要求为准。确保发行 APK 可常规安装，签名通过，且符合构建所需的 ZIP 对齐。
- 如我明确要求 GitHub Actions 构建，沿用项目已有的云签名方案，从 Secrets 注入 Android Firebase 客户端配置、API 与原签名材料。核对下载产物的签名、包名、版本及架构。将私钥和配置排除出 Git、日志与公开产物。仅在我要求时推送或触发云构建。

## 图标与开屏

- 图标唯一源文件为 `D:\tg\private\icon.svg`。从它生成首页 Logo、Android 各密度 launcher 图标、自适应背景和前景、主题单色图标。更新 Java/XML 引用的源码资源。确保主应用及所有桌面 Activity alias，包括手机正在使用的 `VintageIcon`，都渲染新图标。检查桌面、应用抽屉和 Android「应用信息」页。不要依赖已删除的 `D:\tg\assets` 下的旧文件。
- 消息通知使用 Smart 的状态栏小图标资源。小图标按 Android 要求使用不透明图形和透明背景，并适配各密度。更换图标后测试通知仍会发布，检查普通消息、汇总通知和 FCM 默认图标的引用。
- 开屏为深色背景。居中图标和 **Smart** 标题的位置沿用 R16，现有布局用 120dp 图标和 32sp 标题。打开时转动加载圆环，随机 5–10 秒后替换为原文 `Unable to connect to the node server`。这段显示由本地计时驱动。页脚固定在可视高度约 87.5%，小字原文为 `© Smart · All rights reserved.`。
- 只点页脚里的 `All` 连续三次进入聊天界面。它的颜色、字体和按下样式与其余文字一致。相邻点击间隔超过一秒时重新计数，离开开屏时清除未完成的点击。使用单调时钟。
- 冷启动及界面会话已结束时，从桌面或 Smart 消息通知打开都先到开屏。已进入聊天且界面会话仍在时，桌面入口直接回到聊天，通知打开对应会话或主题。后台收到推送本身不会打开界面。开屏转交通知或深链时原样保留目标账号、会话和主题。
- 参考 `SmartWelcomeActivity`、`SmartEntryTapCounter`、`SmartEntrySession`、`SmartTelegramActivity`。开屏使用独立的 `.entry` task，可从最近任务排除。聊天用独立的 `.main` task 并正常显示在最近任务列表。转发 Intent 时清除继承的 `FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS` 及干扰任务复用的 flags。实际检查最近任务卡片，进程存活与任务卡片可见是两项验证。
- Android「应用信息」中的清理数据走系统流程。移除指向 Smart 自己存储页面的自定义管理入口。应用内仍保留存储管理。隔离 Android 账号类型和通讯录同步权限域，保证与官方 Telegram 并装时互不影响。

## 外部链接注册（R17）

- 从 Android Manifest 删除允许其他 App 或浏览器通过隐式 Intent 打开 Smart 的 URL 入口。覆盖 tg://、t.me、telegram.me、telegram.dog 的 HTTP/HTTPS 关联，以及 tgb://、tonsite://、ton://transfer/…、tc://。移除游戏分数分享 Activity 的外部 URL 注册，应用内通过显式组件调用。Android 的对外应用查询声明和 Wear 服务的消息过滤器不属于浏览器链接入口。
- 保留 App 内点链接的行为。聊天、设置和应用内 WebView 继续通过 Browser、LinkManager 或显式组件做内部路由，不能依赖已删除的外部注册。普通网页和原有外部浏览器选项继续按用户设置处理。
- 保留扫码登录按钮、二维码中的 tg://login?token= 编码及 Telegram 服务端授权流程。二维码内容与 Android 对外协议注册独立。保留消息通知 PendingIntent 的显式入口、账号及会话或主题参数，以及前面规定的冷启动和已有会话行为。
- 验收时检查签名 APK 合并后的 Manifest，并在设备查询中确认 Smart 不再是这些外部链接的处理应用。另测应用内链接、二维码生成及扫码授权、通知冷热启动和目标会话跳转。R17 真机已验证外部链接查询、内部设备页与添加账号页、二维码生成及倒计时，以及模拟通知点击。真实扫码授权和 FCM 投递在该次测试中未重测。

## 登录、WEB Proxy 与推送

- 登录页提供明确的 `Log in with QR code`。让用户用已登录的官方 Telegram 扫码授权。采用 Telegram 的登录令牌流程，包含 `auth.exportLoginToken`、令牌更新、跨数据中心的 `auth.importLoginToken`、成功后的正常登录收尾，以及需要时接入原有两步验证。过期按服务端时间刷新，二维码有效期以服务端返回为准。弹窗关闭或页面退出时取消任务、请求和监听。保留手机号登录。首次真机验证弹窗不会闪退，使用测试账户需由我授权。
- 保留现有 WEB Proxy 和 MTProto 路由，允许输入 `abc.com/tgws` 这类带路径的地址，斜杠和合法路径不会让保存按钮消失。验证解析、保存、重开显示、实际 WebSocket 握手路径及带代理扫码登录。覆盖原先支持的纯域名、端口和旧记录，避免路径重复编码。浏览器和小程序的 WebView 流量不属于此项，除非我另行要求。
- FCM 客户端配置从 `D:\tg\private\google-services.json` 读取，取匹配 `com.smart.client` 的客户端条目。确认 Telegram API 应用的 **FCM service account** 在 Telegram 后台绑定的是同一个 Firebase 项目。服务账号 JSON 只用于服务器端配置，APK 只包含 Android 所需客户端配置。Web Push 的密钥和 Android FCM 客户端配置用途不同。
- 保留 Google Play 服务取令牌、Telegram 设备注册、令牌更新及后台接收后的通知分发流程。通知和声音页面提供 Push status，显示 Firebase 配置、Play 服务、通知权限、FCM 令牌状态、Telegram 注册状态、最近信号和通知提交等诊断。日志仅包含状态和必要错误类别。验证 `token obtained`、`device registration`、实际收到 FCM、系统实际显示通知及点击行为。这几项分别测试。

## 存储与迁移

- 设置 → 数据和存储 → 存储使用情况 → 缓存大小限制，提供 **100 MB、1 GB、5 GB、16 GB、32 GB、无限制**。保存选项的值并接入实际自动清理。兼容旧版本保存的选项。
- Smart 自有的 `Android/data/com.smart.client/files/Smart/` 使用 `Images`、`Video`、`Audio`、`Documents`、`Files`、`Stories`。公开媒体路径包括 `Android/media/com.smart.client/Smart/Images/` 和 `Video/`。点击保存到相册使用 `Pictures/Smart/`。按媒体类型在适用的系统共享目录下使用 Smart 子目录。
- 私有数据以 Android 当前用户提供的应用数据根目录为准，主用户示例 `/data/user/0/com.smart.client/`。真实的偏好设置目录为 `prefs/`。保留 Android 使用的相对符号链接 `shared_prefs → prefs`。在 Firebase 等 ContentProvider 打开偏好设置前完成兼容链接。旧目录和新目录同时存在时保留两边。设备拒绝创建链接时恢复原路径，让旧配置仍可读取。
- 账号配置根据账号位置使用 `prefs/user1.xml`、`user2.xml`、`user3.xml` 等，兼容原来的 `userconfing.xml`、`userconfig1.xml` 等名称及其 `.bak`。主账号数据在 `files/`，其他账号原 `account1/`、`account2/` 改为 `usr1/`、`usr2/`，按账号编号扩展。Java 和原生 tgnet 都读取 `net.dat` 及 `net.dat.bak`，迁移前兼容 `tgnet.dat` 和它的备份。保留需要的数据库、WAL、SHM 和其他配置。
- 旧媒体仅检查 Smart 自有外部路径下真实存在的 `Telegram/` 目录，映射到 `Smart/` 及以上媒体子目录。对于共享相册等公共位置，Android 10 及以上通过 MediaStore 的相对路径和所有者筛选，迁移明确归属 Smart 且已经写完的条目。公共位置残留的空目录可以保留。
- 启动只做针对旧目录的快速探测。仅在旧路径匹配时遍历该目录。以实体 `shared_prefs` 作为旧偏好设置目录的线索，已建立的符号链接直接走快速路径。记录成功的迁移，失败后可以重试。目标已存在时避免覆盖，并在迁移未完成时保留读取旧数据的能力。把迁移独立标记，方便确认升级覆盖范围后再移除。参考 `SmartStorageMigration`、`SmartStorage`、`FilePathDatabase` 和 `ConnectionsManager.cpp`。
- 文件搬迁后维护保存过的绝对路径和附件数据库。只重写属于 Smart 的已知旧路径，并验证目标实际存在。避免扫描全盘、读取会话内容或操作其他应用的文件。迁移和数据库更新要能重复执行，兼容中断恢复。
- 下载动画贴纸和动画表情时，仅将 Smart 内部缓存落盘名的 `.tgs` 换成 `.gs`，处理 `.enc` 和 `.enc.key` 配套名称。保留 Telegram 媒体类型、下载请求、通知回调键、公开文件格式和贴纸导入导出兼容性。旧缓存只改 Smart 自有缓存里符合生成命名规则的文件，例如数字 ID 对或 32 位十六进制摘要。加密文件优先迁移对应密钥，目标冲突保留原文件。按存储卷保存迁移完成标记，已完成的卷启动时跳过扫描。检查写盘、读取、删除、缓存分类和数据库引用，确保聊天及收藏共用的动画加载链能按文件内容解码并逐帧播放。参考 `SmartStickerCache`、`FileLoader`、`FileLoadOperation`、`ImageLoader` 和 `CacheControlActivity`。

## 验收与交付

真机测试结束后，关闭本次测试专用的 ADB 服务，并确认端口已停止监听。

1. 记录官方基线构建结果、移植后源文件变更和需要上游适配的差异。不要在旧 APK 上手工替换资源来代替修改源码。
2. 检查最终 APK 的包名、显示名、ABI、版本、签名和对齐。检查产物与仓库均无服务端私钥。给出 APK 本机绝对路径和 SHA-256。
3. 使用单独的测试环境验证首次安装和从 Smart R16 或更早版本的覆盖安装。检查原账号可直接进入、开屏布局及 5–10 秒切换、`All` 的快点及超时、桌面和通知冷热入口以及最近任务列表。
4. 验证旧目录、旧账号文件、公开相册和贴纸缓存迁移。核对迁移前后文件内容校验，检查新保存使用新目录，新贴纸写成 `.gs` 并能播放。确认二次启动跳过已完成的重活。
5. 验证标准登录与扫码登录、WEB Proxy 带路径、FCM 注册和后台真实来消息通知、缓存选项持久化及清理效果。只按授权使用真机和现有账户，不发送测试消息或改动真实账户设置。把源码核对、模拟测试和真机实测结果区分写明。未执行的用例说明原因。

# Smart Android 源码维护与云端构建提示词

把下面的要求当作执行任务。默认在 `wang-store/tg` 的 `main` 源码上直接修改。先理解现有实现并保持可覆盖安装，交付变更说明、验证结果及用原 Smart 密钥签名的 ARM64 APK。只有我指定升级上游时才更换 Telegram 基线。

## 当前基线与工作目录

- 当前版本为 **Smart 13.4.4 ARM64**，包名 `com.smart.client`、APK 版本代码 `74079`，源版本代码 `7407`。从官方 `TelegramMessenger/Telegram-Android` 提交 `7606ec2c479e52973bb7f6bee76ce30dfa925370` 移植 R17 的行为。保留官方许可证和署名。每项 Smart 移植涉及的 84 个文件及用途见 [移植改动清单](Smart-13.4.4-移植改动.md)。仓库根目录是 Gradle 工程，`TMessagesProj` 是核心模块，`TMessagesProj_AppStandalone` 负责 APK。子模块用 `.gitmodules` 与 Git 固定到指定提交，克隆后运行 `git submodule update --init --recursive`，不要用 `--remote` 漂移版本。
- Windows 源码在 `D:\tg\tg13.4.4`，便携开发环境、缓存和临时文件放 `D:\tg\tools`，私有输入放 `D:\tg\private`，APK 放 `D:\tg\output`。旧参考源码是 `D:\tg\Telegram-Android`。只设置当前进程环境，保留开发工具。当前配置为 JDK 17、Gradle 9.9.2、AGP 9.5.2、SDK 36、Build Tools 36.0.0、CMake 3.22.1、主工程 NDK 27.2.12479018 和 Media3 NDK 28.2.13676358。Windows 的 WebRTC CMake 为头文件映射使用目录联接，其他主机使用上游符号链接。
- 可覆盖安装的包名固定为 `com.smart.client`，显示名固定为 Smart，Java 包名沿用上游。升级时保证版本代码递增。当前由 `TelegramBuildAppPlugin` 将 `APP_VERSION_CODE` 乘 10，再按 `afat` 变体加 9。签名的公开证书 SHA-256 为 `ab8d3add51d0678ca92c17025e67347ff5190953463375bc2bb053d464babe67`。保留已有账号和数据。
- 构建命令是 `./gradlew :TMessagesProj_AppStandalone:assembleAfatStandalone -Pandroid.injected.build.abi=arm64-v8a -Pandroid.injected.testOnly=false --no-daemon --console=plain --max-workers=4`。Windows 可使用 D 盘安装的同版 `gradle.bat` 运行同样的任务。AGP 9 的 `resValues` 用于 `smart-firebase.gradle` 生成 Firebase 客户端资源。输出位置在 `TMessagesProj_AppStandalone/build/intermediates/apk/afat/standalone/app.apk`，验证后再复制改名。
- 本机独立配置为 `D:\tg\private\telegram-api.properties`、`google-services.json`、`signing.properties` 和原 keystore。发布流水线的 `SMART_CLOUD_CONFIG` 和 `SMART_RELEASE_SIGNING` 已设置。仓库是公开的，禁止提交用户配置、令牌、签名私钥、服务账号文件、会话、数据库、构建目录和缓存，也禁止将这些内容写入日志或公开产物。

## GitHub 上修改与构建

- 在源码中查找入口并直接修改相应 Java、C++、资源或 Gradle 文件。保留上游布局和接口。若需要升级，记录新上游提交和子模块，先确认上游基线能构建，再逐项移植和验证，解决本清单涉及的行为回归。旧补丁方案只用于查历史。
- 发布工作流为 `.github/workflows/build-smart-release.yml`。可在 `main` 手动运行，源码变更合入 `main` 时也可触发。先恢复 Android SDK、Gradle 依赖和原生 ccache。SDK 和 Gradle 依赖命中精确缓存且有同工具链的原生缓存可用时，跳过预编译，直接读取实际 Telegram 与 Firebase 客户端配置构建，再用原 Smart 密钥签名。缺少这些缓存时，先用临时配置和临时证书预编译，并在载入实际配置前保存缺失的缓存。Java、布局和普通资源改动不改变依赖键；原生文件改动可恢复同工具链下最近的 ccache，由 ccache 判断哪些编译对象可复用。Android SDK 缓存键应匹配 SDK、Build Tools、两版 NDK 和 CMake，Gradle 键覆盖构建脚本和 Wrapper，ccache 键跟随原生源码树与工具链。配置和签名材料不进入缓存。依赖版本变化时更新键并由预编译生成新缓存。
- 正式任务核对原签名、包名、版本、ARM64 ABI 和 16 KB ZIP 对齐。公开 Actions 保留加密产物 `Smart-arm64-encrypted-release`。用授权机器已有的私钥解密并校验 APK，再复制到 `D:\tg\output`。密钥和用户的实际客户端配置始终留在 Secrets 或本机私有目录。仅按当前任务授权推送、触发构建或测试设备。
- 对不同修改列出实际改过的文件和原因。把源码检查、模拟测试、打包验签、真机实测区分开。涉及本机配置的输出只写是否存在和通过，避免读取登录验证码、两步验证密码及会话内容。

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
- 验收时检查签名 APK 合并后的 Manifest，并在设备查询中确认 Smart 不接管这些系统外部链接。另测应用内链接、二维码生成及扫码授权、通知冷热启动和目标会话跳转。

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

## 改代码时的入口索引

| 要改的功能 | 先看这些入口 |
| --- | --- |
| 启动、通知点击、最近任务 | `SmartWelcomeActivity`、`SmartEntryTapCounter`、`SmartEntrySession`、`SmartTelegramActivity`、`LaunchActivity`、`NotificationsController`、两份 `AndroidManifest` |
| 内部链接 | `Browser`、`LinkManager`、`WebviewActivity` |
| 二维码与两步验证 | `LoginActivity`、`SmartQrLoginDialog`、`SmartQrUiDiagnostics`、`TLRPC`、`ConnectionsManager` |
| WebSocket 地址、保存和传输 | `ProxySettingsActivity`、`ProxySettings`、`WebProxyTransport` |
| Firebase、系统通知和诊断 | `smart-firebase.gradle`、`GcmPushListenerService`、`PushListenerController`、`NotificationsController`、`SmartPushStatus`、`NotificationsSettingsActivity` |
| 账号与存储迁移 | `ApplicationLoader`、`SmartStorage`、`SmartStorageMigration`、`UserConfig`、`FilePathDatabase`、原生 `ConnectionsManager.cpp` |
| 动画缓存与自动清理 | `SmartStickerCache`、`FileLoader`、`FileLoadOperation`、`ImageLoader`、`CacheControlActivity`、`AutoDeleteMediaTask` |
| 应用与状态栏图标 | `smart_launcher*`、`smart_logo*`、`smart_notification*`、`smart_styles.xml` 及清单中的引用 |

## 验收与交付

13.4.4 的真机覆盖安装已确认原账号仍可访问。用户确认原 WEB Proxy 可联网、后台推送正常。本地回归另覆盖开屏三击与会话、模拟二维码流程和代理地址解析。真实扫码授权、代理握手抓取、完整迁移和通知点击的各分支需要单独安排设备用例。

真机测试结束后，关闭本次测试专用的 ADB 服务，并确认端口已停止监听。

1. 记录官方基线构建结果、移植后源文件变更和需要上游适配的差异。不要在旧 APK 上手工替换资源来代替修改源码。
2. 检查最终 APK 的包名、显示名、ABI、版本、签名和对齐。检查产物与仓库均无服务端私钥。给出 APK 本机绝对路径和 SHA-256。
3. 使用单独的测试环境验证首次安装和从当前已发行 Smart 版本的覆盖安装。检查原账号可直接进入、开屏布局及 5–10 秒切换、`All` 的快点及超时、桌面和通知冷热入口以及最近任务列表。
4. 验证旧目录、旧账号文件、公开相册和贴纸缓存迁移。核对迁移前后文件内容校验，检查新保存使用新目录，新贴纸写成 `.gs` 并能播放。确认二次启动跳过已完成的重活。
5. 验证标准登录与扫码登录、WEB Proxy 带路径、FCM 注册和后台真实来消息通知、缓存选项持久化及清理效果。只按授权使用真机和现有账户，不发送测试消息或改动真实账户设置。把源码核对、模拟测试和真机实测结果区分写明。未执行的用例说明原因。

### 公开仓库的构建配置

仓库省略上游随附的测试签名文件和 Firebase 客户端 JSON。Smart Standalone 的本地构建从同级 `private` 目录读取实际的 Firebase、Telegram 配置和签名属性，GitHub 预编译使用临时输入，正式发布从已有 Secrets 注入。若另外构建上游官方渠道的 APK，请自行提供对应渠道配置和签名。

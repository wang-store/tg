# Smart 13.4.4 移植改动清单

源码目录为 `D:/tg/tg13.4.4`。基线为官方 Telegram Android 13.4.4（7407），提交 `7606ec2c479e52973bb7f6bee76ce30dfa925370`。Smart 参考版本为 R17。

下表按用途列出与官方源码不同的 **84 个文件**。按官方提交补齐的第三方子模块及本地构建缓存属于依赖。

## 13.4.4 适配

- 合并新版构建配置和旧版 Smart API、签名与 Firebase 注入。使用 Gradle 9.9.2、AGP 9.5.2、JDK 17、SDK 36 和 CMake 3.22.1。应用原生代码使用 NDK 27.2.12479018，Media3 按上游配置使用 NDK 28.2.13676358。
- 独立版启用 AGP 9 的 resValues 功能，供 Firebase 客户端资源生成。保留新版 TelegramBuildAppPlugin 的 APK 命名及版本计算。
- 应用内静态图标、Manifest 入口和缓存读写跟随 13.4.4 的上游调整合并。

## 构建、包名与签名

保留 13.4.4 的 Gradle 和 AGP 9 构建方式。使用 com.smart.client、13.4.4 版本号和原发布证书。读取 D 盘独立配置，生成 API 与 Firebase 客户端资源。

| 状态 | 文件 |
| --- | --- |
| 修改 | `TMessagesProj/build.gradle` |
| 修改 | `TMessagesProj/proguard-rules.pro` |
| 修改 | `TMessagesProj_AppStandalone/build.gradle` |
| 新增 | `TMessagesProj_AppStandalone/smart-firebase.gradle` |
| 修改 | `gradle.properties` |

## Android 清单与入口

桌面与通知在冷启动时先进入 Smart 开屏，打开会话后保留应用内通知目标。沿用 R17 开屏动画和进入逻辑。移除系统的 tg://、t.me 等外部链接关联及 Telegram 自定义清理数据入口。

| 状态 | 文件 |
| --- | --- |
| 修改 | `TMessagesProj/config/release/AndroidManifest_standalone.xml` |
| 修改 | `TMessagesProj/src/main/AndroidManifest.xml` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/ui/SmartEntrySession.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/ui/SmartEntryTapCounter.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/ui/SmartTelegramActivity.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/ui/SmartWelcomeActivity.java` |

## 应用内链接

用内部路由和显式组件维持聊天、设置、WebView 及游戏比分链接，配合去掉外部链接关联。

| 状态 | 文件 |
| --- | --- |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/browser/Browser.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/ui/LinkManager.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/ui/WebviewActivity.java` |

## 扫码登录

增加二维码入口、令牌有效期和自动刷新、跨数据中心及两步验证支持。接入登录更新事件和安全诊断。

| 状态 | 文件 |
| --- | --- |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/NotificationCenter.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/tgnet/TLRPC.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/ui/Components/SmartQrLoginDialog.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/ui/Components/SmartQrUiDiagnostics.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/ui/LoginActivity.java` |

## WEB Proxy

解析、验证并传递带路径的 WebSocket 代理地址，如 abc.com/tgws。

| 状态 | 文件 |
| --- | --- |
| 修改 | `TMessagesProj/src/main/java/org/telegram/ui/ProxySettingsActivity.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/utils/proxy/WebProxyTransport.java` |

## FCM 与通知

保留设备注册、后台推送、状态栏图标和通知点击路由，提供配置、令牌、最近信号及通知提交的诊断。

| 状态 | 文件 |
| --- | --- |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/GcmPushListenerService.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/NotificationsController.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/PushListenerController.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/messenger/SmartPushStatus.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/ui/NotificationsSettingsActivity.java` |

## 账号与通讯录隔离

隔离 Android 联系人账号类型，防止与官方客户端的系统账号配置混用。

| 状态 | 文件 |
| --- | --- |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/ContactsController.java` |
| 修改 | `TMessagesProj/src/main/res/xml/auth.xml` |
| 修改 | `TMessagesProj/src/main/res/xml/auth_menu.xml` |
| 修改 | `TMessagesProj/src/main/res/xml/contacts.xml` |
| 修改 | `TMessagesProj/src/main/res/xml/sync_contacts.xml` |

## 存储布局、迁移与缓存限制

使用 Smart 媒体目录、prefs、usrN 和 net.dat，保留旧路径读取和按条件启动迁移。设置提供 100 MB、1 GB 和原有的缓存限制。动画贴纸只改内部缓存后缀为 .gs，读取、播放、清理和路径引用同时适配。

| 状态 | 文件 |
| --- | --- |
| 修改 | `TMessagesProj/jni/tgnet/ConnectionsManager.cpp` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/AndroidUtilities.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/AutoDeleteMediaTask.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/FileLoadOperation.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/FileLoader.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/FilePathDatabase.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/FilesMigrationService.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/ImageLoader.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/MessagesStorage.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/SharedConfig.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/messenger/SmartStickerCache.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/messenger/SmartStorage.java` |
| 新增 | `TMessagesProj/src/main/java/org/telegram/messenger/SmartStorageMigration.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/StatsController.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/messenger/UserConfig.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/ui/CacheControlActivity.java` |
| 修改 | `TMessagesProj/src/main/java/org/telegram/ui/Components/ChatAttachAlertDocumentLayout.java` |

## 图标、主题与文案

移植新版紫色图标、各密度桌面和通知资源、主题单色图标、开屏主题及本地化文案。

| 状态 | 文件 |
| --- | --- |
| 新增 | `TMessagesProj/src/main/res/drawable-hdpi/smart_notification.png` |
| 新增 | `TMessagesProj/src/main/res/drawable-mdpi/smart_notification.png` |
| 新增 | `TMessagesProj/src/main/res/drawable-nodpi/smart_logo.png` |
| 新增 | `TMessagesProj/src/main/res/drawable-nodpi/smart_logo_adaptive.png` |
| 新增 | `TMessagesProj/src/main/res/drawable-nodpi/smart_logo_monochrome.png` |
| 新增 | `TMessagesProj/src/main/res/drawable-xhdpi/smart_notification.png` |
| 新增 | `TMessagesProj/src/main/res/drawable-xxhdpi/smart_notification.png` |
| 新增 | `TMessagesProj/src/main/res/drawable-xxxhdpi/smart_notification.png` |
| 新增 | `TMessagesProj/src/main/res/drawable/smart_icon_background.xml` |
| 新增 | `TMessagesProj/src/main/res/mipmap-anydpi-v26/smart_launcher.xml` |
| 新增 | `TMessagesProj/src/main/res/mipmap-hdpi/smart_launcher.png` |
| 新增 | `TMessagesProj/src/main/res/mipmap-mdpi/smart_launcher.png` |
| 新增 | `TMessagesProj/src/main/res/mipmap-xhdpi/smart_launcher.png` |
| 新增 | `TMessagesProj/src/main/res/mipmap-xxhdpi/smart_launcher.png` |
| 新增 | `TMessagesProj/src/main/res/mipmap-xxxhdpi/smart_launcher.png` |
| 修改 | `TMessagesProj/src/main/res/values-ar/strings.xml` |
| 修改 | `TMessagesProj/src/main/res/values-de/strings.xml` |
| 修改 | `TMessagesProj/src/main/res/values-es/strings.xml` |
| 修改 | `TMessagesProj/src/main/res/values-it/strings.xml` |
| 修改 | `TMessagesProj/src/main/res/values-ko/strings.xml` |
| 修改 | `TMessagesProj/src/main/res/values-nl/strings.xml` |
| 修改 | `TMessagesProj/src/main/res/values-pt-rBR/strings.xml` |
| 修改 | `TMessagesProj/src/main/res/values-ru/strings.xml` |
| 修改 | `TMessagesProj/src/main/res/values-uk/strings.xml` |
| 新增 | `TMessagesProj/src/main/res/values-v31/smart_styles.xml` |
| 新增 | `TMessagesProj/src/main/res/values-zh-rCN/smart_strings.xml` |
| 新增 | `TMessagesProj/src/main/res/values/smart_strings.xml` |
| 新增 | `TMessagesProj/src/main/res/values/smart_styles.xml` |
| 修改 | `TMessagesProj/src/main/res/values/strings.xml` |

## 其他构建适配

为在 Windows 本地完成 13.4.4 的构建而调整。

- 修改 `TMessagesProj/jni/voip/CMakeLists.txt`。在 Windows 上用目录联接映射 WebRTC 依赖头文件路径，适应当前机器的文件系统权限。其他主机继续按上游方式创建链接。

## 交付验证

- 本地 ARM64 构建成功。APK 的包名为 `com.smart.client`，版本为 `13.4.4`，版本代码为 `74079`。签名证书与 R17 相同，通过 APK 签名和 16 KB ZIP 对齐检查。
- 已检查 APK 中的桌面与通知图标、Firebase 客户端资源和 Telegram API 配置，以及合并后的 Android 清单。
- 开屏三击时序 9 项、会话生命周期 11 项、二维码流程 26 项和 WEB Proxy 地址解析 24 项本地回归断言通过。二维码网络交互使用模拟服务。
- 真机已覆盖安装并确认原账号仍可访问。用户确认原 WEB Proxy 可联网、后台推送正常。真实扫码授权、代理握手抓取和完整通知跳转用例留待单独验证。

APK SHA-256 为 `1FA9346CA2C1FE6438C22485F1B5F476614309A762C72F2C674677D47615FA9B`。

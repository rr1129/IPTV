# IPTV（SoloIPTV）

一个**完全单机运行**的 Android IPTV 直播播放器：不依赖任何服务器、账号或云配置，直播源全部由用户自己导入并保存在本机。

## 功能一览

- **直播源输入**：手动填写 M3U/M3U8/TXT 订阅地址，直接粘贴频道列表内容，或**手机扫码输入**——由设备在屏幕上弹出二维码，手机扫码后在页面里填写/粘贴地址并提交，直接写入设备（无需电脑、无需外网服务器）
- **多直播源 + 自由切换**：可保存任意多个直播源（地址 / 粘贴内容 / 手机扫码都行），互不覆盖；三种切换入口——① 首页顶栏点「直播源：xxx ▾」弹出切换列表，遥控器上下选、OK 即换；② 播放页按 OK 呼出面板后点「切换源」，换源后自动续播（优先同名频道，其次该源上次观看的频道）；③「直播源管理」里整行选中按 OK 或点“启用”
- **频道列表**：分组（分类）标签、关键词搜索、收藏、长按收藏/取消
- **播放内核**：ExoPlayer 2.18（HLS/m3u8、TS、MP4、RTSP 均支持；带 `|User-Agent=xxx&Referer=xxx` 的地址会自动带上请求头）
- **遥控器支持**：方向键上下切台、OK 呼出频道面板、返回退出，适配 Android TV / 盒子（已声明 LEANBACK 入口）
- **断网可用**：解析结果缓存在本地，无网时仍能打开频道列表
- **播放容错**：出错自动重试一次，仍失败则自动切下一个频道（可关闭）；若源格式无法识别，会自动按 **默认推断 → HLS → TS** 依次换播放方式重试（解决“地址不带 .m3u8/.ts 后缀”导致的 `PARSING_CONTAINER_UNSUPPORTED`）
- **启动续播**：冷启动或从后台回到 App 时自动全屏播放上次观看的频道（可在设置里关闭；地址变了会按频道名重新定位，找不到则播第一个）
- **画面比例**：适应 / 裁剪 / 拉伸 三档切换并记忆
- **应用名**：IPTV（原“单机IPTV”），包名仍为 `com.solo.iptv`，覆盖安装不丢数据

## 更新记录

- **1.0.8**：多直播源正式开放——新增直播源切换弹窗（首页顶栏点击即弹、播放页面板「切换源」同款），每行显示频道数与地址、当前源标「使用中」，遥控器上下选 + OK 即切；新增直播源后自动启用，不再需要手动“启用”；换源自动清空旧源的分组/收藏/搜索筛选，播放中换源优先同名频道、其次该源上次看过的频道，无缓存时即时拉取
- **1.0.7**：设置里新增「为爱发电 · 请作者喝杯咖啡」，点开显示微信赞赏码（纯自愿，不涉及任何付费功能/激活限制）
- **1.0.6**：设置新增「开机自动启动并全屏播放」开关（默认关闭）——开启后系统启动完成自动拉起 App 并直接全屏续播上次频道（走 `BOOT_COMPLETED` / `QUICKBOOT_POWERON` 广播，延迟 2.5s 等系统就绪）；开机启动时即使关闭了「启动续播」也会强制续播
- **1.0.5**：修复「启动自动全屏续播」不生效——设置项换用独立键值（默认开启，不再被旧版本残留的关闭状态挡住）；冷启动/从后台回到 App 都会续播，从播放页返回列表不会被反复弹出；没有播放记录或原频道已下线时退回第一个频道
- **1.0.4**：启动即续播——默认开启「自动播放上次频道」并直接全屏进入（地址变更时按频道名兜底，刷新失败也会用缓存续播）
- **1.0.3**：修复分组标签（全部/收藏/公告/体育…）用遥控器无法选中的问题——标签容器不再抢占焦点、标签支持方向键聚焦（带高亮描边与放大反馈）、OK/ENTER/BUTTON_A 均可触发选中，选中重建后自动恢复焦点；同时放大横向拖拽拦截阈值，解决鼠标遥控点击标签偶尔失效
- **1.0.2**：应用名改为「IPTV」；扫码方向调整——设备显示二维码，手机扫码后在网页填写直播源并直接提交到设备（嵌入极简局域网接收服务，端口 8765 起自动顺延，临时 token 校验）；移除摄像头权限与相机扫码依赖，APK 体积更小
- **1.0.1**：新增播放格式自动回退（默认推断 / HLS / TS 三种方式依次尝试），显著减少“格式不支持”无法播放；错误提示改为可读中文；过滤 `udp://`、`rtmp://` 等不支持协议并给出明确提示
- **1.0.0**：首个版本

## 权限

- `INTERNET`、`ACCESS_NETWORK_STATE`：拉取直播源、本机局域网接收页
- `RECEIVE_BOOT_COMPLETED`：设置里开启「开机自动启动并全屏播放」时用于开机拉起
- 不再申请相机权限（扫码由手机完成）

## 兼容性

| 项目 | 说明 |
| --- | --- |
| 最低系统 | Android 4.4（API 19），覆盖新旧机型与老电视盒子 |
| 目标版本 | Android 13（API 33） |
| 架构 | 纯 Java，无 ndk 依赖，arm64-v8a / armeabi-v7a / x86 / x86_64 通用 |
| 明文 HTTP | 已开启 `usesCleartextTraffic` + network security config（IPTV 源几乎都是 http） |
| 屏幕 | 手机竖屏列表 + 播放页固定横屏；TV 大屏自动 4/6/8 列自适应 |
| 中文编码 | 自动识别 UTF-8 / GBK / GB18030（大量国内列表是 GBK） |

## 构建

### 方式一：Android Studio（推荐）

1. 用 Android Studio 打开本目录（`SoloIPTV/`）
2. 等待 Gradle 同步完成（AGP 7.4.2 + Gradle 7.6，JDK 11 或以上）
3. `Run` 或 `Build > Build APK(s)`

### 方式二：命令行

```bash
# 需要 JDK 11+ 与 Android SDK（platform 33、build-tools 33.0.2）
echo "sdk.dir=/你的/Android/Sdk" > local.properties
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

安装：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

电视盒子也可以把 APK 拷到 U 盘，用文件管理器安装。

### 签名（可选）

仓库自带一个个人测试签名（`keystore/solo-release.jks`，别名 `solo`，口令 `solo2024`），正式分发请自行更换：

```bash
./gradlew assembleRelease
$ANDROID_HOME/build-tools/33.0.2/zipalign -f 4 app/build/outputs/apk/release/app-release-unsigned.apk aligned.apk
$ANDROID_HOME/build-tools/33.0.2/apksigner sign \
  --ks keystore/solo-release.jks --ks-pass pass:solo2024 --key-pass pass:solo2024 \
  --out SoloIPTV-release.apk aligned.apk
```

已构建好的签名包在 `dist/SoloIPTV-1.0.8.apk`。

## 使用

1. 首次启动点「手动添加」或「扫码添加」
2. 手动方式：填名称（可留空自动生成）、填直播源地址，或把频道列表内容整段粘进输入框
3. 扫码方式（手机扫码输入）：点「手机扫码输入」后，设备屏幕弹出二维码；手机与设备连同一个 Wi-Fi，用相机/微信扫码打开页面，填写地址或粘贴列表内容并提交，设备端自动解析并保存
4. 可先点「测试解析」确认能解析出频道，再点「保存」
5. 回到列表，点频道即开始播放
6. 想换源：点顶部「直播源：xxx ▾」弹出切换列表，遥控器选一个按 OK 即切换；要编辑/删除/再添加，长按顶栏或点弹窗里的「管理」进直播源管理

播放页按键：

| 操作 | 遥控器 | 手机 |
| --- | --- | --- |
| 上一个 / 下一个频道 | 上 / 下（或左 / 右） | 上下左右滑动区域点击 |
| 呼出频道面板 | OK / 菜单键 | 点屏幕 |
| 面板内切台 | 方向键 + OK | 点频道 |
| 返回 | 返回键 | 返回 |

播放页底部按钮：收藏、分组、画面比例、重新加载、切换源、退出。

## 支持的直播源格式

```
#EXTM3U
#EXTINF:-1 tvg-name="CCTV1" tvg-logo="http://..." group-title="央视",CCTV-1 综合
http://example.com/cctv1.m3u8
```

也支持纯文本列表：

```
央视,#genre#
CCTV-1,http://example.com/cctv1.m3u8
CCTV-2 http://example.com/cctv2.ts
http://example.com/xx.m3u8
```

以及单个直播流地址（`.m3u8` / `.ts` / `.mp4`）直接当成一个频道。

## 支持作者

应用完全免费、无广告、无内购限制。如果它帮你省了事，可以在 App「设置 → 为爱发电」里扫码请作者喝杯咖啡（纯自愿，不影响任何功能）：

<img src="app/src/main/res/drawable-nodpi/donate_qr.png" width="220" alt="微信赞赏码">

## 项目结构

```
app/src/main/java/com/solo/iptv/
├── App.java                      Application
├── model/    Channel, Source     数据模型
├── data/     SourceStore         直播源持久化（SharedPreferences + JSON）
│            ChannelCache         频道缓存 / 本地列表文本
│            ChannelRepository    读缓存、在线刷新
│            Prefs                设置、收藏、上次播放
├── util/     M3UParser           M3U / TXT 解析（含 GBK、相对路径、#genre#）
│            HttpText             拉取文本（重定向、编码识别、体积限制）
│            LogoLoader           台标缩略加载（LRU）
│            QrUtil               二维码生成
│            NetUtil              取设备局域网 IPv4
├── net/      LanServer           极简 HTTP 服务（手机扫码提交直播源）
└── ui/       MainActivity        频道列表
             PlayerActivity      播放页 + 悬浮面板
             SourceActivity      直播源管理（增删改 + 切换）
             SourceSwitchDialog  快速切换弹窗（首页/播放页共用）
             AddSourceActivity   添加/编辑 + 显示二维码供手机扫码
```

## 二次开发提示

- **换包名**：改 `app/build.gradle` 里的 `namespace` / `applicationId`，并同步 `AndroidManifest.xml` 中的 Activity 名称（`com.solo.iptv.ui.*`）
- **默认 UA**：很多 IPTV 源校验 UA，默认 `VLC/3.0.18 LibVLC/3.0.18`，可在 App「设置」里改，或改 `Prefs.DEFAULT_UA`
- **加密/特殊协议**：`udp://` 组播、`rtmp` 推流、DRM 加密流不在 ExoPlayer 默认能力内，需要自行扩展
- **EPG 节目单**：可在 `Source` 上增加 `epgUrl`，用 XMLTV 解析后挂到频道

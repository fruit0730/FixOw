# FixOw

LSPosed 模块：为 OPPO Watch（ColorOS Watch / Android 11，实测 OWW221）补全通知显示，并把部分系统界面改成 X2 风格的白玻璃 UI。

> 仅供个人学习与研究使用。修改系统 UI 存在风险，请自行备份并可随时停用模块回滚。

## 3.0 正式版

在 OWW221 A.291 上，轻点充电画面即可回到原来的页面。开关位于 **电源与显示 → 轻点关闭充电动画**，默认开启，关闭后恢复系统的点击行为。只关闭本次动画，充电、锁屏和充电异常提醒由系统继续处理。此功能要求 HeySystemUI 版本为 `3.0.0_5b0396d_260914`，OWW211/212 暂不显示该开关。

正式包为 `cn.classfruit.fixow`，versionCode 12。请在 LSPosed 中启用正式包并确认作用域包含 HeySystemUI，重启后生效。原有设置保存在 Settings.Secure 中。Android 常规覆盖安装要求签名兼容，请妥善保管签名密钥。

## 2.9 手表设置界面

模块设置参照 OWW221 A.291 原生设置的黑底、灰色圆角列表和蓝色开关重新整理。首页分为通知提醒、玻璃外观、电源与显示、系统兼容、测试与使用、兼容状态，并提供独立关于页面。界面升级保留原有 Settings.Secure 配置。

关于页显示运行时版本、项目维护 fruit0730、ow211 分支贡献 Furruka、AI 辅助开发说明，以及项目主页和复制地址操作。兼容状态仅展示固件与系统应用的版本检查结果，实际 Hook 加载情况仍需查看 LSPosed。

兼容机制属于启动时选择已知映射并动态检查版本，部分资源按名称查找。混淆类名、字段与部分资源 ID 仍依赖已知系统版本，OTA 后可能需要重新适配。详见 [手表界面与兼容说明](docs/WATCH-UI.md)。

## OWW221 A.291 / 2.8

基于 ow211 分支，合并 OWW211/212 新增功能并适配 OWW221_11_A.291。通知和玻璃界面继续使用 OWW221 独立映射，三个系统应用均检查完整版本。设置、系统框架、网络栈与存储管理器兼容范围及实测记录见 [OWW221 A.291](docs/OWW221-A291.md)。

版本为 2.8 / versionCode 10，保留 Settings.Secure 中原有配置。新增系统兼容开关沿用 ow211 分支的默认开启状态。

Windows 支持 PowerShell 构建，配置环境变量后运行 `./build.ps1`。只构建未签名正式包可运行 `./build.ps1 -Unsigned`。

## OWW211 / OWW212 A.142

ow211 分支原 2.7 版本保持 versionCode 9。OWW211 和 OWW212 共用 [A.142 的三套应用映射](docs/OWW212.md)。FixOw 逐个核对系统应用版本，跳过版本不同的应用。OWW221 沿用原映射。

两台 A.142 手表共用四个默认关闭的通知选项。全放行包括包名白名单和系统通知黑名单。模式开关影响勿扰时的振动、游泳时的弹窗及睡眠或勿扰时的微信来电卡片。A.142 没有找到 OWW221 的静音位，对应开关改为“仅历史通知也弹窗”。摘腕开关只处理通知振动。详见 [OWW212 测试步骤](docs/OWW212.md#通知测试)。下文的混淆类名和资源 ID 以 OWW221 为准。

## 功能

1. **通知白名单解除**：Hook HeySystemUI 的包名闸门（`w4.y.b`），让任意应用的通知都能显示。
2. **通知图标兜底**：通知缺少 `largeIcon` 时，自动用该应用图标补上（列表 / 详情 / 弹窗统一生效）。
3. **X2 风格玻璃 UI**（可开关）：
   - 控制中心磁贴：白色 11% / 选中 80% 玻璃 + 图标反色
   - 通知中心卡片、"全部清除"按钮
   - 通知详情卡片（SystemUI `e5.c`）
   - 音量卡（宽版 `LauncherToggleButton`）与 SystemUI 音量条
   - 健康中心文字按钮（查看详情 / 测量压力 / 助眠冥想 / 睡眠模式等）
   - 锁屏 PIN 数字键盘
4. **SystemUI 行为定制**（每项独立开关，**全部默认关闭**）：
   - 电源菜单四个条目（关机 / 重启 / 轻智能模式 / 紧急呼叫）各自可设为：跟随系统 / 仅解锁显示 / 仅锁屏显示 / 始终隐藏。这些规则只隐藏条目，保留系统本身的显示限制。
   - 拦截电源菜单中的滑动关机。A.142 同时处理日常菜单、首次设置菜单，系统主动关机仍由系统负责
   - canPost 全放行（连系统 `notification_forbidden_list` 黑名单一起绕开）
   - OWW221 的勿扰 / 睡眠 / 运动 / 锁屏 / 学校模式不再拦截横幅与振动铃声（单点 `p5.g.b`）
   - 无视通知静音标记（OWW212 为仅历史通知也弹窗）、摘腕仍提醒、AOD 横幅不自动收起、超过 10s 的旧通知仍可显示、卖场模式不清空通知
   - 强开彩色 AOD、低电量进轻智能模式的提示不弹
5. **系统框架兼容**（A.142）：
   - **FuckPMS**（默认开）：跳过 A.142 在返回已安装应用列表前额外加的厂商运行时权限 `com.android.permission.GET_INSTALLED_APPS`；应用列表仍按 Android 原生的包可见性规则（`QUERY_ALL_PACKAGES` / `<queries>`）过滤。关闭后恢复 OPPO 的单独授权检查。
   - **无线调试确认弹窗**：A.142 缺少 `WifiDebuggingActivity`，由 FixOw 在「设置」进程中补上网络确认弹窗。
   - **所有文件访问设置页**：A.142 仍保留原生“所有文件访问”页面，但两个 activity 被设为 `exported=false`；FixOw 只在 system_server 放行这两个原生页面的外部启动，应用调用标准 `MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` 会直接打开原生页面，不再被拒或闪退。
   - **媒体投影授权页（录屏 / 投屏 / 截屏）**：A.142 没有 `com.android.systemui`，框架的 `MediaProjectionPermissionActivity` 缺失，使用 MediaProjection 的第三方应用会闪退；FixOw 移植了 AOSP 的授权对话框和布局/文案，并在 system_server 只把缺失的组件重定向到这个 Activity，应用走标准 `createScreenCaptureIntent()` 流程即可弹出原生风格授权框。
   - **FuckTheme**（默认开）：解锁 AOSP 原生设置页的日/夜主题，让原生设置跟随系统深色模式；同时恢复原生浅色主题下被错误覆盖的 `colorPrimaryDark`（关于页“机主”容器、电池页头部）并覆盖到移动网络等非 `SettingsActivity` 页面。OPPO 自己的主设置/桌面/SystemUI 仍保持 OPPO 深色。只需要「设置」作用域。
   - **FuckSettings**（默认开）：在 OPPO 设置主界面（`SettingsMainActivity`）列表最底部注入「原生设置」入口，点击进入 AOSP 顶层 `SubSettings`。需要「设置」作用域；入口点击的 action 重定向还需要「系统框架」作用域。
   - **FuckTemp**（默认开）：OPPO 的 `WatchTempController` 在高温时会调用 `TelephonyManager.setRadioPower(false)` 切断基带；FuckTemp 拦截该动作，保留基带和降亮度，并把 HeySystemUI 的「手表温度较高」弹窗替换为一条系统通知（标题沿用 `temp_high_title`，内容为“将暂时调低亮度以降低手表温度。你可以尝试停止使用一些应用，如音乐、导航类应用。”）。需要「系统框架」+ HeySystemUI 作用域；更高温的自动关机倒计时、低温/充电电池告警仍保留。
6. **可配置**（模块内 UI）：
   - 选择背景照片（取不到表盘的页面用这张照片做高斯模糊底）
   - 模糊强度（0–24）
   - 玻璃风格（浅色 / 深色 / 极简）
   - 各功能开关

## 原理与限制

- Android 11 没有实时背景模糊 API（`RenderEffect`/`BlurBehind` 是 Android 12+），本模块的背景是**预渲染的静态高斯模糊图**，不是实时模糊。
- 程序列表（`id_app_list_view_3d`）是 GL/3D 表面，Xposed 层无法在其背后插入背景。
- 锁屏上并没有"紧急呼叫"入口（全 dex 只在电源菜单出现一次 `CALL_EMERGENCY`）；状态栏图标归 Launcher 进程，SystemUI 侧改不到；通知条数上限与"2 分钟旧通知丢弃"是内联常量 / `static final` 字段，安全 hook 点不存在。详见 [docs/HANDOVER.md](docs/HANDOVER.md) 第 12 节。
- Hook 点依赖当前系统版本（ColorOS Watch V5 / HeySystemUI 3.0.0_5b0396d_260914、HeyLauncher 2.0.2_7141fbb_260930、HeyHealthCenter 4.0.3）。OTA 后类名/字段可能变化，需要重新适配。

## 环境

- 手表：OPPO Watch（OWW221 实测），Android 11，已 Root + Magisk + LSPosed
- 作用域：`com.heytap.wearable.systemui`、`com.heytap.wearable.launcher`、`com.heytap.wearable.healthcenter`；A.142 的无线调试确认弹窗、FuckTheme、FuckSettings 和所有文件访问设置页的开关需要「设置」（`com.android.settings`）作用域；FuckPMS、所有文件访问设置页、媒体投影授权页、亮度重定向、FuckSettings 入口点击的 action 重定向以及 FuckTemp 需要「系统框架」作用域（`system`）；FuckTemp 还需要 HeySystemUI 作用域
- 权限：安装后需授予 `WRITE_SECURE_SETTINGS`（用于保存配置）：

```bash
adb shell pm grant cn.classfruit.fixow android.permission.WRITE_SECURE_SETTINGS
```

## 构建

需要 Android SDK build-tools（aapt2 / d8 / zipalign / apksigner）与 android.jar：

```bash
export ANDROID_JAR=/path/to/android.jar
export BUILD_TOOLS=/path/to/build-tools
export KS=/path/to/your.jks KS_PASS=yourpass KS_ALIAS=youralias KS_KEY_PASS=yourpass
./build.sh
```

`build.sh` 会编译 `src/`、打包 `res/` 与 `assets/`、生成并签名 `FixOw.apk`。仓库不包含任何签名密钥与已编译 APK。

## 安装

```bash
adb install -r FixOw.apk
adb shell pm grant cn.classfruit.fixow android.permission.WRITE_SECURE_SETTINGS
```

在 LSPosed 中启用模块并勾选三个作用域包，然后重启 SystemUI / Launcher / 健康中心进程（或重启设备）。A.142 的无线调试确认弹窗另需勾选「设置」；FuckPMS、所有文件访问设置页和媒体投影授权页另需勾选「系统框架」（作用域 `system`）并整机重启；所有文件访问设置页的开关另需「设置」作用域。

## 配置项（Settings.Secure）

| key | 含义 |
| --- | --- |
| `fixow_bypass` | 通知白名单解除（默认 1） |
| `fixow_icon` | 通知图标兜底（默认 1） |
| `fixow_pms` | FuckPMS：A.142 忽略厂商读取应用列表权限检查（默认 1，需系统框架） |
| `fixow_theme` | FuckTheme：解锁原生设置日/夜主题（默认 1，需设置作用域） |
| `fixow_settings` | FuckSettings：在 OPPO 设置主页底部加入原生设置入口（默认 1，需设置作用域；点击还需系统框架） |
| `fixow_temp` | FuckTemp：高温时不切断基带，并把「手表温度较高」弹窗改为系统通知（默认 1，需系统框架 + HeySystemUI） |
| `fixow_sw_tiles` | 控制中心磁贴玻璃（默认 1） |
| `fixow_sw_bg` | 面板模糊背景（默认 1） |
| `fixow_sw_notif` | 通知中心卡片玻璃（默认 1） |
| `fixow_sw_detail` | 通知详情卡片玻璃（默认 1） |
| `fixow_sw_vol` | 音量条玻璃（默认 1） |
| `fixow_sw_lock` | 锁屏键盘玻璃（默认 1） |
| `fixow_sw_lock_bg` | 锁屏背景模糊（默认 0，透出表盘） |
| `fixow_glass_hc` | 健康中心玻璃（默认 1） |
| `fixow_bg` | 背景照片（Base64 JPEG） |
| `fixow_blur` | 模糊强度（默认 16） |
| `fixow_style` | 玻璃风格 0/1/2（浅色/深色/极简） |
| `fixow_pm_shutdown` / `_restart` / `_smart` / `_sos` | 电源菜单条目 0 跟随系统 / 1 仅解锁 / 2 仅锁屏 / 3 始终隐藏（默认 0） |
| `fixow_pm_nopoweroff` | 禁止执行关机动作（默认 0） |
| `fixow_ntf_canpost` | canPost 全放行，含系统黑名单（默认 0） |
| `fixow_ntf_nomode` | 忽略模式限制（默认 0，OWW212 的适用场景见上文） |
| `fixow_ntf_nomute` | 无视静音标记（OWW212 为仅历史通知也弹窗，默认 0） |
| `fixow_ntf_offwrist` | 摘腕仍提醒（默认 0） |
| `fixow_ntf_keepopen` | AOD 横幅不自动收起（默认 0） |
| `fixow_ntf_stale` | 超过 10s 的旧通知仍可显示（默认 0） |
| `fixow_ntf_nosellclear` | 卖场模式不清空通知（默认 0） |
| `fixow_aod_color` | 强开彩色 AOD（默认 0） |
| `fixow_norlowbatt` | 低电量进轻智能模式提示不弹（默认 0） |

SystemUI 行为开关默认全部关闭。玻璃 UI 除锁屏背景模糊外默认开启。升级保留原有设置。若 Launcher 启动时关闭了通知中心卡片玻璃，开启后需要重启 Launcher 才能自动处理动态添加的卡片。

## 2.7 更新

- 新增 OWW212 A.142 映射和版本检查。可发送普通、仅历史两种测试通知，长按普通测试按钮可延时 10 秒。
- 控制中心和通知中心共用 30 秒模糊缓存。截图失败或过暗时使用预设照片，淘汰旧表盘。连续调节参数时丢弃过时的计算结果。
- 配置按需读取并监听变化，音量卡和音量条复用背景，玻璃渐变仅在尺寸或位置变化时重建。
- PIN 数字键与锁屏背景分别控制。关闭后恢复模块改动过的背景，保留系统后来设置的新背景。
- 电源菜单默认选项改名为“跟随系统”。选取大图时先降采样，再裁剪到 189×248。
- A.142 新增「设置」作用域的无线调试网络确认弹窗，以及「系统框架」作用域的 FuckPMS：只跳过厂商的 `GET_INSTALLED_APPS` 检查，应用列表仍按 Android 原生包可见性过滤。
- A.142 原生设置兼容：Wi-Fi 旧入口改到 `WifiSettings2`；已连接设备/连接偏好设置修复 Slice 布局与打印服务空指针；亮度行改到 OPPO 显示页；护眼模式 SeekBar 兼容；无 OPP 蓝牙文件接收页时自动隐藏“通过蓝牙收到的文件”入口；FuckTheme 解锁原生设置日/夜主题；FuckSettings 在 OPPO 设置主页底部加入原生设置入口。
- A.142 高温温控：FuckTemp 拦截 system_server `WatchTempController.turnOffModem()`，不再切断基带；HeySystemUI 的「手表温度较高」弹窗改为系统通知，保留降亮度、超高温关机倒计时及电池/低温告警。
- 同一「系统框架」作用域会放行原生「所有文件访问」设置页的外部启动，修复应用请求该权限时被 exported 检查拒绝并闪退的问题。
- A.142 补回 MediaProjection 授权弹窗（移植 AOSP 的 `MediaProjectionPermissionActivity` 及其布局/图标/中英文案），修复第三方录屏、投屏和基于 MediaProjection 的截屏应用闪退。

## License

MIT

## 交接与维护

- 详细交接文档（环境、hook 清单、配置项、已知坑、回滚、排障）：[docs/HANDOVER.md](docs/HANDOVER.md)
- Magisk 守护模块源码：[guard/](guard/)

## 回归测试

Linux 下设置好上文的 `ANDROID_JAR` 和 `BUILD_TOOLS` 后，用 JDK 17 或 21 运行 `python3 tests/run.py`。首次运行会从 Maven Central 和 Google Maven 下载约 350 MB 的测试依赖，校验 SHA-256 后缓存到 `~/.cache/fixow-tests`。测试不需要签名密钥，依赖不会打包进 APK。

Robolectric 使用 Android 11 模拟环境，覆盖设置页、通知测试按钮、模拟 Hook 回调的线程和嵌套隔离、配置、缓存、异步结果、背景绘制、锁屏还原和电源菜单规则。发布前仍需在目标固件上验证 LSPosed 挂载、通知刷新、表盘截取和锁屏交互。


## 2026-12-15 更新

- MediaProjection 授权弹窗恢复 AOSP 正常字号/图标/间距（内容超出可滚动到按钮）。
- 原生设置「热点和网络共享」隐藏不可用的 WLAN 热点行（vendor HAL 无法创建 SoftAP），保留 USB/蓝牙/以太共享。
- FuckTemp 真机验证通过充电 49°C 模拟：弹窗被拦截、基带断电被拦截并发出系统通知（标题“手表温度较高”，指定正文）。
- 新增 FuckWLAN 开关（离线实现，默认开，需系统框架+设置）：尝试阻止 NetworkStack 触发的无网络自动断开并抑制 no_internet 错误弹窗；尚待真机验证。

- FuckWLAN（离线精确版）：反汇编 InProcessNetworkStack 后确认 OPPO 在 `NetworkMonitor$CheckThread.run()` 里对非 204 探测结果执行 `WifiManager.disableNetwork`+`disconnect`+`WifiErrorDialog`；FuckWLAN 开启时跳过该线程，保留 Wi-Fi 连接且不弹断开提示。可按需勾选 `com.android.networkstack.inprocess` 作用域（in-process 场景 system 已够）。

- 热点抢救：对接 `root_hot_point`（热点管家 `cn.classfruit.hotpoint`）。安装热点管家后，原生设置「热点和网络共享」会保留 WLAN 热点行并改为点击打开热点管家（root AP 引擎）；未安装时仍隐藏该行。

- 内置热点：不再依赖热点管家 App；把 root_hot_point 引擎并入 FixOw，原生 WLAN 热点页开关/名字/密码/安全性照常使用，底层由 FixOw root 引擎启停（首次需给 FixOw 授 root）。
- 存储空间管理器：原生存储 → 管理存储空间 闪退修复，需在 LSPosed 额外勾选 `com.android.storagemanager` 作用域。

- 热点进阶修复：开启后修改 SSID/密码/安全性会自动用新配置重启内置引擎；TetherSettings 的 WLAN 热点摘要与 NetworkDashboard 的「热点和网络共享」摘要会随引擎状态同步（已开启热点/已连接/正在开启等）。

- 热点后 Wi-Fi 恢复：关闭热点时卸载 AP 模式 bcmdhd 驱动并让 vendor HAL 重新加载默认 STA 驱动；热点前 Wi-Fi 开着会自动重新打开并连回，Wi-Fi 无需重启即可恢复。

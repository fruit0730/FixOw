# 配置键参考

适用于 FixOw 3.0。所有项目保存在 Android `Settings.Secure` 中，正常使用建议通过 FixOw 界面修改。默认值只在对应配置尚未保存时使用，升级保留原值。

保存需要 `android.permission.WRITE_SECURE_SETTINGS`，生效还需要匹配固件与 LSPosed 作用域。详细解释与风险提示见 [功能说明](../README.md#全部功能说明)。

## 通知提醒

| 配置键 | 默认值 | 含义 |
| --- | --- | --- |
| `fixow_bypass` | `1` | 解除通知包名白名单 |
| `fixow_icon` | `1` | 缺少 largeIcon 时补全应用图标 |
| `fixow_ntf_canpost` | `0` | 放宽 canPost 与厂商通知禁止列表 |
| `fixow_ntf_nomode` | `0` | 放宽已适配模式拦截，A.142 与 OWW221 覆盖场景有差异 |
| `fixow_ntf_nomute` | `0` | OWW221 忽略静音标记，A.142 为仅历史通知也弹窗 |
| `fixow_ntf_offwrist` | `0` | 摘腕提醒，A.142 仅调整振动 |
| `fixow_ntf_keepopen` | `0` | AOD 横幅不自动收起 |
| `fixow_ntf_stale` | `0` | 放宽约 10 秒的通知时效检查 |
| `fixow_ntf_nosellclear` | `0` | 卖场模式保留通知 |

## 玻璃外观

| 配置键 | 默认值 | 含义 |
| --- | --- | --- |
| `fixow_sw_tiles` | `1` | 控制中心磁贴玻璃 |
| `fixow_sw_bg` | `1` | 面板背景模糊 |
| `fixow_sw_notif` | `1` | 通知中心卡片玻璃 |
| `fixow_sw_detail` | `1` | 通知详情卡片玻璃 |
| `fixow_sw_vol` | `1` | 音量卡与音量条玻璃 |
| `fixow_glass_hc` | `1` | 健康中心玻璃 |
| `fixow_sw_lock` | `1` | 锁屏 PIN 数字键玻璃 |
| `fixow_sw_lock_bg` | `0` | 锁屏背景模糊 |
| `fixow_bg` | 未选择 | 备用背景照片，Base64 JPEG，由界面处理保存 |
| `fixow_blur` | `16` | 模糊强度，范围 0–24 |
| `fixow_style` | `0` | 0 浅色、1 深色、2 极简 |

## 电源与显示

| 配置键 | 默认值 | 含义 |
| --- | --- | --- |
| `fixow_charge_tap` | `1` | OWW221 A.291 轻点关闭充电动画，点击时读取开关 |
| `fixow_pm_shutdown` | `0` | 关机条目显示方式 |
| `fixow_pm_restart` | `0` | 重启条目显示方式 |
| `fixow_pm_smart` | `0` | 轻智能模式条目显示方式 |
| `fixow_pm_sos` | `0` | 紧急呼叫条目显示方式 |
| `fixow_pm_nopoweroff` | `0` | 拦截电源菜单滑动关机 |
| `fixow_aod_color` | `0` | 强制彩色 AOD |
| `fixow_norlowbatt` | `0` | 隐藏低电量切换轻智能模式提示 |

四个菜单条目共用取值规则，`0` 跟随系统、`1` 仅解锁显示、`2` 仅锁屏显示、`3` 始终隐藏。系统自身限制仍生效。

## 系统兼容

| 配置键 | 默认值 | 含义 |
| --- | --- | --- |
| `fixow_pms` | `1` | 厂商应用列表权限兼容，Android 包可见性仍生效 |
| `fixow_theme` | `1` | 原生设置日夜主题 |
| `fixow_settings` | `1` | OPPO 设置中显示原生设置入口 |
| `fixow_temp` | `1` | 高温基带策略与提醒调整，请阅读 README 风险提示 |
| `fixow_wlan` | `1` | 无互联网探测响应时保持 WLAN，抑制对应错误提示 |

自动兼容修复、热点页及授权页没有对应的独立首页配置键。未知固件的隐藏开关无法通过写配置来获得已验证的兼容支持。

## 查看配置

以下只读命令用于排查保存状态。

```bash
adb shell settings get secure fixow_charge_tap
adb shell settings get secure fixow_wlan
```

返回 `null` 表示尚未显式保存该配置，代码使用默认值。调整样式后重新打开对应页面，部分初始化路径需要重启相关进程。更改 LSPosed 作用域后重启手表。

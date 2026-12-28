# FoldNav

面向 **Xiaomi 18 Fold（`lhasa` / HyperOS 4 / Android API 35+）** 展开内屏的界面优化工具，由两个独立组件组成：

- **FoldNav（LSPosed 模块，v0.9）**：仅勾选「系统界面」（`com.android.systemui`），负责隐藏小白条、去除底部留白、仅内屏旋转建议与内屏布局同步。
- **FoldNav-InnerBar110（KernelSU 模块，v1.0，可选）**：将内屏全局状态栏高度从 `140 px` 收窄至 `110 px`，无需逐个勾选普通应用。

## 主要功能

- **隐藏小白条并去除底部留白**：视觉隐藏底部手势横条、消除应用底部占位，同时保留手势操作与系统旋转建议。
- **仅内屏旋转建议**：支持「仅内屏（默认）/ 关闭 / 全部」三档切换，合盖瞬间自动收起按钮，避免拖慢切外屏速度。
- **内屏状态栏收窄至 `110 px`**：配套 KernelSU 静态 RRO 模块全局收回 `30 px` 顶部空间，无需逐个勾选普通应用；外屏（`126 px`）与硬件挖孔保持原厂，超级岛动画自动对齐。
- **轻量原生设置界面**：深浅色自适应，右上角悬浮菜单支持约 2 秒重启系统界面，实时显示配置同步状态与屏幕参数。

## 界面预览

| 主界面（深色自适应） | 右上角浮动重启菜单 |
| :---: | :---: |
| ![FoldNav 主界面](docs/screenshots/main.png) | ![FoldNav 浮动菜单](docs/screenshots/popup.png) |

## 安装与使用

### 1. 前置设置（保留旋转建议的关键）
进入 **系统设置 → 桌面 → 系统导航方式 → 全面屏手势**，**关闭系统自带的「隐藏手势提示线」**（保持系统侧小白条开启，否则系统不会触发旋转建议；视觉隐藏与去底部留白交由 FoldNav 处理）。

### 2. 安装 FoldNav LSPosed 模块
1. 从 [Releases](https://github.com/Lcmagi/FoldNav/releases) 下载 `FoldNav-v0.9.apk` 并安装。
2. 在 **LSPosed** 中启用 `FoldNav`，作用域**仅勾选「系统界面」（`com.android.systemui`）**。
3. 打开 FoldNav，按需开启「隐藏手势横条」「移除底部导航栏占位」，旋转建议保持默认「仅内屏」，点击右上角电源键 → **重启系统界面**（约 2 秒生效）。

### 3. 安装全局内屏 `110 px` 模块（可选）
1. 从 [Releases](https://github.com/Lcmagi/FoldNav/releases) 下载 `FoldNav-InnerBar110-KSU-v1.0.zip`。
2. 在 **KernelSU** 管理器中刷入，下次带 Root 启动时自动生效；可在模块页点击 **操作（Action）** 查看挂载与生效高度。
3. 在 FoldNav 中开启「调整内屏四向布局」，并保持状态栏高度为 `110 px` 以与模块对齐（偏离 `110 px` 时界面会给出提醒）。

### 4. 卸载与回退
- **FoldNav**：在 LSPosed 停用或直接卸载 App，重启系统界面即可恢复。
- **InnerBar110 模块**：在 KernelSU 中卸载（自动清理 `@idmap` 缓存），重启后恢复原厂 `140 px`。

## 适配与安全提醒

> [!WARNING]
> **切勿修改硬件挖孔字符串（`config_mainBuiltInDisplayCutout` / `config_secondaryBuiltInDisplayCutout`）！**
> 实测修改外屏挖孔下沿值在 HyperOS 软重启后会导致 `mSystemBooted=false`、卡开机动画且无法触控。本项目 RRO 已严格避开所有挖孔参数。

- **机型适配范围**：当前配置针对 Xiaomi 18 Fold（内屏物理分辨率 `1672×2364`、`sw550dp` / HyperOS 4 / API 35+）。其他折叠屏机型使用前需自行核对分辨率、`sw` 阈值及状态栏高度资源。
- **临时 Root 友好**：不写入 `/system`、`/product` 或 `/vendor` 实体分区。硬重启恢复无 Root 状态后 KernelSU 不会加载模块，系统自动完整还原。
- **日常无需软重启**：HyperOS 上 `setprop ctl.restart zygote` 偶发卡开机动画；日常修改 FoldNav 配置只需点击「重启系统界面」。

## 实现原理与实测数据

<details>
<summary>展开查看 Hook 细节、RRO 机制与切屏耗时实测</summary>

### 手势条与底栏占位
- 在 HyperOS 中，开启系统自带「隐藏手势提示线」会停用导航栏手势条视图链，连带使 `NavigationBar.onRotationProposal` / `RotationButtonController` 旋转建议失效。
- FoldNav 在系统侧保留小白条开启的前提下，仅 Hook `NavigationHandle.onDraw` 跳过绘制，并将导航栏窗口 `providedInsets` 中的 `WindowInsets.Type.navigationBars()` 设为 `Insets.NONE`（保持手势窗口原尺寸，仅在全面屏手势模式下生效）。

### 折叠感知旋转建议
- 监听 `com.android.systemui.statusbar.phone.FoldStateListener.onDeviceStateChanged(DeviceState)`（通过 `hasProperty(11)` 判断合盖态）。
- 合盖瞬间于主线程同步调用 `RotationButtonController.setRotateSuggestionButtonState(false, true)`，跳过 100 ms 淡出动画并立即触发 `FloatingRotationButton.hide()` → `removeViewImmediate()`。
- 在 `NavigationBar.onRotationProposal` 与 `RotationButtonController.setRotateSuggestionButtonState` 拦截外屏/合盖态的新增弹出请求。
- **实测效果**：消除展开态弹出 `FloatingRotationButton` 后直接合盖导致的 `DequeueBuffer` 超时拖慢，内→外切屏 `FoldScreenListenerStubImpl: Screen on took ... ms.(full stage)` 由 `704–777 ms` 降至 **`480 ms`**。

### 全局内屏 `110 px` 静态 RRO
- 部分应用（如使用 `ImmersionBar` 的应用）会同时读取 `context.getResources()` 与 `zygote` 的 `Resources.getSystem()` 并取较大值；运行时 `.frro` 无法被 `zygote64` 加载。
- 配套 `rro-overlay` 为静态 RRO（`priority=1100`，`isStatic=true`），仅覆盖 `res/values-sw550dp/dimens.xml` 中的 `status_bar_height_default` 与 `status_bar_height_portrait` 为 `110px`。
- `ksu-module` 采用 `skip_mount` + `post-fs-data.sh` 在 `zygote` 启动前通过 `overlayfs` 只读挂载到 `/product/overlay`，兼容 KernelSU `NO_METAMODULE` 环境。
- **实测效果（未勾选任何普通 App 作用域）**：微博横屏下 `status_bar_view` 从 `140 px` 降至 `110 px`，`main_toolbar` 整体上移 `30 px`，`main_tab_viewpager` 可视高度净增 `30 px`；内屏展开时 `FoldNav` 同步对齐 `DynamicIslandBaseContentView` 超级岛收起终点。

### 性能与可靠性设计
- 通过 `ContentObserver`、`DisplayManager.DisplayListener` 与 `FoldStateListener` 异步缓存状态，**热路径零同步 IPC**。
- 设置界面通过 `Display.getMode()` 读取物理分辨率判断内外屏，分屏/小窗下同样准确；通过 `SharedPreferences` 监听实时刷新同步状态。

</details>

## 源码结构

```text
.
├── AndroidManifest.xml          # FoldNav v0.9 清单（包名 local.foldnav）
├── FoldNav.java                 # SystemUI Hook 主逻辑
├── ConfigProvider.java          # 仅限 SystemUI 读取的跨进程配置提供者
├── MainActivity.java            # 深浅色自适应原生设置界面与浮动重启菜单
├── assets/xposed_init           # Xposed 入口声明
├── res/                         # 图标、主题样式与默认作用域
├── rro-overlay/                 # 内屏 sw550dp 110px 静态 RRO 源码
├── ksu-module/                  # KernelSU 模块脚本（skip_mount + overlayfs）
├── scripts/build.ps1            # PowerShell 可复现构建脚本
└── docs/screenshots/            # 实机界面截图
```

## 自行编译

需要 JDK 17+、`android-35.jar`、Xposed `api-82.jar`、`aapt2`、`zipalign`、`r8.jar`（D8）、`apksigner.jar` 以及你自己的签名 keystore：

```powershell
.\scripts\build.ps1 `
    -AndroidJar C:\path\to\android-35.jar `
    -XposedApiJar C:\path\to\api-82.jar `
    -Aapt2 C:\path\to\aapt2.exe `
    -Zipalign C:\path\to\zipalign.exe `
    -R8Jar C:\path\to\r8.jar `
    -ApkSignerJar C:\path\to\apksigner.jar `
    -Keystore C:\path\to\your-keystore.jks `
    -KeyAlias your-alias `
    -KeyPass your-pass `
    -BuildKsuModule
```

产物输出至 `dist/`（可通过 `-OutDir` 自定义）。

## 开源协议与致谢

- 本项目以 **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** 协议开源。
- 感谢 **[HyperCeiler（西米露）](https://github.com/ReChronoRain/HyperCeiler)**（AGPL-3.0）在**隐藏小白条、移除底栏占位与保留旋转建议**三个功能方向上的方案参考与启发。经逐文件核对源码，FoldNav 全部为面向 AOSP / HyperOS SystemUI 的独立实现，**未直接复用 HyperCeiler 的源代码**：

| 功能 | HyperCeiler 实现方式 | FoldNav 实现方式 |
| :--- | :--- | :--- |
| 隐藏小白条 | 替换 `navigation_bar_home_handle_{light,dark}_color` 资源为透明 | Hook `NavigationHandle.onDraw` 跳过绘制 |
| 移除底栏占位 | 替换 `navigation_bar_height` / `navigation_bar_frame_height` 等 `dimen` | 修改导航栏窗口 `providedInsets` 的 `navigationBars` 为 `Insets.NONE` |
| 旋转建议 | 监听 `rotation_button_data` 强制触发显示 | 监听 `FoldStateListener` 实现仅内屏启用、外屏拦截与合盖瞬时同步移除 |

- 感谢 **LSPosed** 与 **KernelSU** 开源社区。

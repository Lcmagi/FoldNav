# FoldNav

针对 **Xiaomi 18 Fold（`lhasa` / HyperOS 4 / Android API 35+）** 展开内屏体验优化的双层工具：

- **LSPosed 模块（`FoldNav` v0.9）**：仅勾选 **系统界面（`com.android.systemui`）**，提供隐藏手势小白条、移除底部导航栏占位、**仅内屏旋转建议（合盖瞬时同步摘除按钮）**、内屏状态栏布局调整与超级岛动画对齐。
- **KernelSU 静态 RRO 模块（`FoldNav-InnerBar110-KSU` v1.0）**：仅覆盖 `sw550dp` 的系统静态维度，将内屏全局状态栏高度由 `140 px` 收窄到 `110 px`，**无需逐个勾选普通应用**，同时保持外屏（`126 px`）与硬件挖孔参数原样不变。

## 界面预览

| 主界面（深色自适应） | 右上角浮动重启菜单 |
| :---: | :---: |
| ![FoldNav 主界面](docs/screenshots/main.png) | ![FoldNav 浮动菜单](docs/screenshots/popup.png) |

## 核心功能

### 1. 仅内屏旋转建议 + 合盖瞬时同步摘除
- 三态分段控制：**仅内屏（默认推荐） / 关闭 / 全部**。
- 监听 `com.android.systemui.statusbar.phone.FoldStateListener.onDeviceStateChanged(DeviceState)`（通过 `hasProperty(11)` 判断合盖态），在合盖瞬间于主线程同步调用 `RotationButtonController.setRotateSuggestionButtonState(false, true)`，跳过 100 ms 淡出动画并立即执行 `FloatingRotationButton.hide()` → `removeViewImmediate()`。
- 在 `NavigationBar.onRotationProposal` 与 `RotationButtonController.setRotateSuggestionButtonState` 中拦截外屏/合盖态的新增弹出请求。
- **实测效果**：消除展开态弹出 `FloatingRotationButton` 后直接合盖导致的 `DequeueBuffer` 超时拖慢，内→外切屏 `FoldScreenListenerStubImpl: Screen on took ... ms.(full stage)` 由 `704–777 ms` 降至 **`480 ms`**。

### 2. 隐藏手势小白条 & 移除底部占位（保留旋转建议的关键前提）
- **为什么需要 FoldNav 来隐藏小白条？** 在 HyperOS 中，如果直接打开系统设置自带的 **「隐藏手势提示线」**，系统会直接停用导航栏手势条视图链，导致系统的旋转建议按钮（`NavigationBar.onRotationProposal` / `RotationButtonController`）一并失效。
- **FoldNav 的无损实现**：请保持**系统自带的「隐藏手势提示线」处于关闭状态**（即系统侧开启小白条），由 FoldNav 接管：
  - Hook `NavigationHandle.onDraw` 仅跳过绘制小白条，不销毁视图，保留完整手势触发区与旋转建议链路；
  - 仅将导航栏窗口的 `WindowInsets.Type.navigationBars()` 占位清零（窗口本身保持原尺寸，仅全面屏手势模式下生效）。
- 使用 `ContentObserver` 与 `DisplayManager.DisplayListener` / `FoldStateListener` 异步缓存状态，**热路径零同步 IPC**。

### 3. 全局内屏状态栏 `140 px → 110 px`
- 经实测，部分应用（如使用 `ImmersionBar` 的应用）会同时读取 `context.getResources()` 与 `zygote` 的 `Resources.getSystem()` 并取较大值；仅靠运行时 `.frro` 无法被 `zygote64` 加载。
- 配套的 `rro-overlay` 静态 RRO（`priority=1100`，`isStatic=true`）**仅**覆盖 `res/values-sw550dp/dimens.xml` 中的 `status_bar_height_default` 与 `status_bar_height_portrait` 为 `110px`。
- **实测效果（未勾选任何普通 App 作用域）**：微博横屏下 `status_bar_view` 从 `140 px` 降至 `110 px`，`main_toolbar` 整体上移 `30 px`，`main_tab_viewpager` 可视高度净增 `30 px`；内屏展开时 `FoldNav` 同步调整 `SystemUI` 顶部内边距及 `DynamicIslandBaseContentView` 超级岛收起终点。
- **无 metamodule 依赖**：`ksu-module` 使用 `skip_mount` + `post-fs-data.sh` 在 `zygote` 启动前通过 `overlayfs` 只读挂载到 `/product/overlay`，兼容 KernelSU `NO_METAMODULE` 环境。

### 4. 现代原生设置界面
- 原生深浅色自适应界面，Hero 状态卡实时监听 `SharedPreferences` 同步状态（翡翠绿=已同步、琥珀色=待应用、中性=暂停/等待）。
- 右上角 KernelSU 风格锚定圆角浮动菜单（`22dp` 圆角、细描边、缩放淡入）及圆角确认弹窗，日常调参**仅需「重启系统界面」**（约 2 秒生效）。
- 顶部 `状态栏 / 底占位 / 内屏|外屏` 实时遥测标签（通过 `Display.getMode()` 获取物理分辨率，分屏/小窗下同样准确）。

## 重要适配与安全提醒

> [!WARNING]
> **切勿修改硬件挖孔字符串（`config_mainBuiltInDisplayCutout` / `config_secondaryBuiltInDisplayCutout`）！**
> 实测修改外屏挖孔下沿值在 HyperOS 软重启后会导致 `mSystemBooted=false`、卡开机动画且无法触控。本仓库中的 RRO 已严格避开所有挖孔参数。

- **机型适配范围**：当前 `FoldNav.java` 中 `innerSize()` 匹配 `1672×2364`，`rro-overlay` 针对 `sw550dp`（Xiaomi 18 Fold `lhasa` / HyperOS 4 / Android API 35+）。其他折叠屏机型使用前请核对物理分辨率、`sw` 阈值及系统状态栏高度资源后再行编译。
- **临时 Root 友好**：不会修改 `/system`、`/product` 或 `/vendor` 实体分区。保持临时 Root 时，硬重启回到无 Root 状态后 KernelSU 不会加载 `/data/adb/modules`，系统自动完整还原，不影响日常正常开机使用。
- **避免频繁软重启 `zygote`**：HyperOS 上 `setprop ctl.restart zygote` 自身偶发卡开机动画；修改 FoldNav 配置后仅点击「重启系统界面」即可。

## 安装与使用

### A. 安装 FoldNav LSPosed 模块
1. **前置系统设置（如需使用旋转建议）**：进入系统设置 → 桌面 → 系统导航方式 → 全面屏手势，**关闭系统自带的「隐藏手势提示线」**（保持系统侧小白条开启，否则系统不会触发旋转建议；视觉隐藏与去底部留白交由 FoldNav 处理）。
2. 从 [Releases](https://github.com/Lcmagi/FoldNav/releases) 下载 `FoldNav-v0.9.apk` 并安装。
3. 在 **LSPosed** 中启用 `FoldNav`，作用域**仅勾选「系统界面」（`com.android.systemui`）**，无需勾选微博或其他普通应用。
4. 打开 FoldNav App，开启「隐藏手势横条」「移除底部导航栏占位」，旋转建议保持默认「仅内屏」，点击右上角电源键 → **重启系统界面**（约 2 秒生效）。

### B. 安装全局内屏 110 px 模块（可选）
1. 从 [Releases](https://github.com/Lcmagi/FoldNav/releases) 下载 `FoldNav-InnerBar110-KSU-v1.0.zip`。
2. 在 **KernelSU** 管理器中刷入该模块，下次带 Root 启动时自动通过 `post-fs-data.sh` 只读挂载生效。
3. 可在 KernelSU 模块页面点击 **操作（Action）** 按钮查看当前 `/product/overlay` 挂载、overlay 状态与 `status_bar_height` 生效值。
4. **启用配套滑块**：在 FoldNav App 中开启「调整内屏四向布局」，并保持状态栏高度为 `110 px` 以与 RRO 对齐（若偏离 `110 px`，界面会显示琥珀色提醒）。

### 回退 / 卸载
- **卸载 FoldNav**：在 LSPosed 中停用或直接卸载 App，重启系统界面即可恢复。
- **卸载 KSU RRO 模块**：在 KernelSU 中卸载 `FoldNav Inner StatusBar 110px (RRO)`（`uninstall.sh` 会自动清理 `@idmap` 缓存），重启后即完全恢复原厂 `140 px`。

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

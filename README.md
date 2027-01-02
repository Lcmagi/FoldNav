# FoldNav

面向 **Xiaomi 18 Fold（`lhasa` / HyperOS 4 / Android API 35+）** 展开内屏与外屏的界面优化模块，已将 **LSPosed 模块**与**全局状态栏高度 KernelSU 静态 RRO（内屏竖/横屏 + 可选外屏借位预设）**整合为单一应用（**v1.6**），无需单独刷入额外 ZIP 包。

## 主要功能

### 1. 折叠屏旋转建议与手势导航（支持热切换）
- **独立开关 + 免写系统库**：旋转建议拥有独立开关，开启后可在「**仅内屏（推荐）** / **内外屏全部**」间切换；在 `system_server` 内存接管 `MiuiOrientationImpl.getShowRotationSuggestion()`，不写入 `Settings.Secure` 数据库。
- **合盖即时隐藏**：选「仅内屏」时，合盖瞬间同步隐藏悬浮旋转按钮，避免拖慢内→外切屏。
- **配套隐藏小白条与去底部占位**：系统侧保持小白条开启以保住旋转建议，由 FoldNav 视觉隐藏小白条并移除底部导航栏占位（收回 `66 px`），不影响手势触发。
- **免重启热切换**：首次重启系统界面加载后，切换旋转建议开关、切换仅内屏/全部、以及隐藏/显示手势横条均实时生效，无需再重启系统界面。

### 2. 全局状态栏收窄（内屏 4 档联动 + 外屏借位模式）
- **内置 KernelSU 静态 RRO 管理**：应用内一键开启/切换/卸载全局状态栏高度模块，无需为普通应用逐个勾选作用域；`/product/overlay` 挂载目录采用系统资源缓存路径并延后至软重启前原子切换，改善部分应用（如大疆系）兼容性并降低切换档位时的重启风险。
- **内屏 4 档横竖屏联动预设**：提供 **舒适（`110 / 92 px`）**、**紧凑 · 推荐（`96 / 76 px`）**、**超紧凑（`88 / 66 px`）**、**极致（`80 / 56 px`）** 四档一键切换，折叠抽屉内保留收紧至安全区间的「高级微调」（竖 `76–120 px`、横 `54–100 px`，文字位置上限随当前高度动态联动，竖横差 `> 24 px` 自动预警）。
- **外屏状态栏借位收窄（实验）**：提供 **`88 px 稳妥` / `76 px 推荐` / `64 px 极致`** 三档（原厂 `126 px`）。视觉窗口维持 `92 px` 使时间与居中挖孔、超级岛齐平，仅收窄系统上报高度与 `safeInsetTop` 以收回应用额头留白。
- **竖屏挖孔安全区同步 + 超级岛对齐**：勾选「系统框架」后，仅在竖屏（`ROTATION_0`）下将 `DisplayCutout.safeInsetTop` 同步对齐到激活的 RRO 高度（不改动硬件挖孔几何定义），并自动居中对齐内屏超级岛悬浮胶囊。

### 3. 双屏显示缩放（DPI）与通知栏宽度补偿
- **4 档内外屏联动缩放**：提供 **原厂 `440 dpi (2.75×)`**、**微调 `416 dpi (2.60×)`**、**均衡 · 推荐 `400 dpi (2.50×)`**、**原比例 `384 dpi (2.40×)`** 四档预设，避开折叠屏 `sw550dp / sw600dp / sw720dp` 布局断点，调用系统原生 `wm density` 同步双屏并即时生效，无需软重启。
- **通知栏原厂宽度补偿（独立开关，默认关闭）**：降 DPI 后如觉得通知中心与锁屏通知变窄，可按需开启此开关将内外屏通知中心与锁屏通知补回原厂像素宽（外屏 `1093 px` 观感改善最明显，内屏同步补偿；不修改控制中心）。
- **说明**：原生 `wm density` 会随系统保存，意外硬重启或未还原就卸载时不会自动切回 `440`。恢复方式很简单：在 FoldNav 内点「原厂 440」（临时 Root 意外重启后重新获取 Root 同样可用），或免 Root 在「开发者选项 → 最小宽度」改回外屏 `425` / 内屏 `608`，亦可走 ADB 执行 `adb shell wm density reset -d 1 && adb shell wm density reset -d 0`。

> 采用 **Fluent 2 × Miuix** 三标签页折叠屏自适应架构（**导航** / **显示** / **设置**），原生 `RenderNode` 120Hz 实时渐进毛玻璃顶栏：外屏配备随滑动缩放形变的底部悬浮胶囊，内屏支持左上角悬浮胶囊与左侧常驻侧边栏并排切换；支持配置回撤检测、分栏生效状态卡、6 套主题配色、运行环境自检、按需抓取的**诊断日志查看与导出**（仅点击时读取，无后台监听）、前台轻量检查更新（每 24 小时仅在打开应用时检测一次，优先走大陆 `jsDelivr CDN`）与一键还原原厂。

## 界面预览

| 主界面与旋转建议 | 内屏状态栏 4 档联动 | 设置与环境自检 |
| :---: | :---: | :---: |
| ![FoldNav 主界面](docs/screenshots/main.png) | ![FoldNav 联动档位](docs/screenshots/tiers.png) | ![FoldNav 设置](docs/screenshots/settings.png) |

## 安装与使用

### 1. 前置设置（保留旋转建议的关键）
进入 **系统设置 → 桌面 → 系统导航方式 → 全面屏手势**，**关闭系统自带的「隐藏手势提示线」**（保持系统侧小白条开启，否则系统不会触发旋转建议；视觉隐藏与移除底部占位交由 FoldNav 处理）。

### 2. 安装与启用 FoldNav v1.6
1. 从 [Releases](https://github.com/Lcmagi/FoldNav/releases) 下载 `FoldNav-v1.6.apk` 并安装（旧版用户可在应用内「设置 → 立即检查更新」获取更新；已启用旧版状态栏模块的用户打开后按弹窗提示点一次「一键更新」并软重启即可完成挂载路径升级）。
2. 在 **LSPosed** 中启用 `FoldNav`，作用域勾选：
   - **「系统界面」（`com.android.systemui`）**（必需）
   - **「系统框架」（`android`）**（推荐：用于内存接管折叠屏旋转建议默认开关，以及同步竖屏挖孔安全区避免顶栏压字）
3. 打开 FoldNav（新装所有功能默认关闭，首次开启会有对应提示）：
   - 打开 **「启用 FoldNav」** 总开关；
   - **导航与旋转**：按需开启「系统旋转建议」「隐藏手势横条」「移除底部导航栏占位」；
   - **显示与状态栏**：按需开启「全局状态栏高度模块（KernelSU RRO）」选择内屏档位（推荐 **紧凑：`竖 96 / 横 76 px`**）与可选外屏借位，点击顶部 **「立即软重启生效」**；双屏 DPI 缩放可直接在「显示」页即时切换。

### 3. 卸载与恢复原厂
- **推荐步骤**：卸载本应用前，先切至 **「设置」页 → 「一键还原原厂」**（自动卸载 KernelSU 模块、恢复内外屏原厂 DPI `440`、清理 `show_rotation_suggestions` 键值并关闭全部开关）→ 软重启（或卸载后重启手机）。
- **临时 Root 设备已丢失 Root 的情况**：
  - 状态栏 RRO 与 LSPosed Hook 在硬重启后会自动恢复原厂；
  - 若此前改过双屏 DPI，可用无 Root 方式还原：系统「开发者选项 → 最小宽度」外屏改回 `425` / 内屏改回 `608`，或执行 `adb shell wm density reset -d 1 && adb shell wm density reset -d 0`。

## 适配与安全提醒

> [!WARNING]
> **切勿通过 RRO 修改硬件挖孔字符串（`config_mainBuiltInDisplayCutout` / `config_secondaryBuiltInDisplayCutout`）！**
> 实测修改外屏挖孔下沿值在 HyperOS 软重启后会导致 `mSystemBooted=false`、卡开机动画且无法触控。FoldNav 的静态 RRO 严格只覆盖 `status_bar_height_*`，竖屏挖孔安全区同步仅在内存中轻量调整 `DisplayCutout.safeInsetTop`，不触碰硬件挖孔定义。

- **机型适配范围**：当前预设针对 Xiaomi 18 Fold（内屏 `1672×2364`、外屏 `1168×1712` / HyperOS 4 / API 35+）。其他折叠屏机型使用前需自行核对分辨率、`sw` 阈值及状态栏高度资源。
- **不写入系统实体分区**：所有 RRO 均通过只读 `overlayfs` 挂载，不修改 `/system`、`/product` 或 `/vendor`。
- **重启区分**：切换全局状态栏高度档位需要一次「软重启 Android」（建议一次选好档位再重启，临时 Root 请避免短时间反复软重启）；修改底栏占位、文字位置或通知栏宽度补偿只需「重启系统界面」（约 2 秒，请避免连续快点以防触发 LSPosed 安全模式）；切换旋转建议、隐藏小白条与双屏 DPI 均即时生效。

## 源码结构

```text
.
├── AndroidManifest.xml          # FoldNav v1.6 清单（包名 local.foldnav）
├── FoldNav.java                 # SystemUI 与 system_server Hook 逻辑
├── ConfigProvider.java          # 仅限 SystemUI 读取的跨进程配置提供者（含热重载与回撤指纹）
├── KsuModuleManager.java        # 内置 KernelSU 静态 RRO 模块部署、原子切换与原生 DPI 管理
├── LogExporter.java             # 按需抓取的诊断日志采集与文件导出（无后台常驻监听）
├── UpdateChecker.java           # 大陆直连 CDN + GitHub API 多源检查更新
├── SwipePager.java              # 原生 120Hz 横向分页容器
├── MainActivity.java            # 中英双语 Fluent 2 × Miuix 三标签自适应界面
├── update.json                  # 在线版本清单与大陆下载镜像配置
├── assets/xposed_init           # Xposed 入口声明
├── res/                         # 图标、主题样式与默认作用域（SystemUI + 系统框架）
├── rro-overlay/                 # 静态 RRO 模板参考源码
├── ksu-module/                  # KernelSU 模块脚本参考源码
├── scripts/build.ps1            # PowerShell 可复现构建脚本（含 RRO 构建缓存）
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
    -KeyPass your-pass
```

## 开源协议与致谢

本项目以 **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** 协议开源。

> FoldNav 在开发过程中参考了以下开源项目，感谢开发者们的贡献与支持（排名不分先后）：

- **[HyperCeiler（西米露）](https://github.com/ReChronoRain/HyperCeiler)**
- **[LSPosed](https://github.com/LSPosed/LSPosed)**
- **[KernelSU](https://github.com/tiann/KernelSU)**

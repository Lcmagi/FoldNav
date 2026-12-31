# FoldNav

面向 **Xiaomi 18 Fold（`lhasa` / HyperOS 4 / Android API 35+）** 展开内屏与外屏的界面优化模块，已将 **LSPosed 模块**与**全局状态栏高度 KernelSU 静态 RRO（内屏竖/横屏 + 可选外屏借位预设）**整合为单一应用（**v1.5**），无需单独刷入额外 ZIP 包。

## 主要功能

FoldNav 聚焦解决小米 18 Fold 的两项核心痛点：

### 1. 折叠屏旋转建议（独立开关 · 零数据库残留 · 兼顾无损隐藏小白条）
- **独立开关 + 纯新机开箱即用**：旋转建议拥有独立总开关，开启后可在「**仅内屏（推荐）** / **内外屏全部**」间切换；通过在 `system_server` 内存接管 `MiuiOrientationImpl.getShowRotationSuggestion()`（不写入 `Settings.Secure` 数据库），纯新折叠屏无需西米露或 ADB 即可生效，且卸载后零残留。
- **合盖瞬时销毁**：选「仅内屏」时，合盖瞬间同步销毁悬浮旋转按钮，消除切外屏卡顿。
- **配套隐藏小白条与去底部留白**：HyperOS 开启系统自带的「隐藏手势提示线」会导致系统旋转建议一并失效；FoldNav 提供无损替代开关——系统侧保持小白条开启以保住旋转建议，由 FoldNav 视觉隐藏小白条并清零底部占位（收回 `66 px`），不影响手势触发。

### 2. 全局状态栏收窄（内屏 4 档联动 + 外屏借位模式）
- **内置 KernelSU 静态 RRO 管理**：应用内一键开启/切换/卸载全局状态栏高度模块，普通应用无需逐个勾选作用域即可全局生效。
- **内屏 4 档横竖屏联动预设**：提供 **舒适（`110 / 92 px`）**、**紧凑 · 推荐（`96 / 76 px`）**、**超紧凑（`88 / 66 px`）**、**极致（`80 / 56 px`）** 四档一键切换，自动同步下沉文字位置留足顶部呼吸感，并默认折叠「高级微调」抽屉供进阶自定义（竖屏 `72–136 px`、横屏 `48–136 px`）。
- **外屏状态栏借位收窄（实验）**：提供 **`88 px 稳妥` / `76 px 推荐` / `64 px 极致`** 三档（原厂 `126 px`，分别收回 `38 / 50 / 62 px`）。视觉窗口维持 `92 px` 让状态栏时间与外屏居中挖孔、超级岛保持齐平，仅收窄系统上报高度与 `safeInsetTop` 以大幅压缩应用额头冗余留白。
- **竖屏挖孔安全区同步 + 超级岛对齐**：勾选「系统框架」后，仅在竖屏（`ROTATION_0`）下将 `DisplayCutout.safeInsetTop` 同步对齐到激活的 RRO 高度，解决酷安等遵循 `displayCutout` 的应用竖屏顶栏压字问题（保留硬件挖孔几何定义不动）；同时自动居中对齐内屏超级岛悬浮胶囊。
- **总开关一关全关 + 首次开启提示**：新装默认所有功能关闭，首次开启核心功能时弹出前置/风险提醒；关闭「启用 FoldNav」总开关将自动联动卸载 KernelSU 高度模块并停用全部功能。

> 采用 **Fluent 2 × Miuix** 三标签页折叠屏自适应架构（**导航** / **状态栏** / **设置**），原生零依赖硬件 `RenderNode` 120Hz 实时渐进毛玻璃沉浸顶栏：外屏配备随滑动缩放形变的底部悬浮毛玻璃胶囊，内屏支持左上角悬浮胶囊与左侧常驻侧边栏无缝并排切换；支持**配置回撤检测**（点回原状态自动取消待重启提醒）、导航/状态栏**分栏独立生效状态卡**、6 套主题配色、**运行环境自检**、**前台轻量自动检查更新**（每 24 小时走大陆 `jsDelivr CDN` 静默检测，零后台耗电）与**一键彻底还原原厂**。

## 界面预览

| 主界面与旋转建议 | 内屏状态栏 4 档联动 | 右上角齿轮设置菜单 |
| :---: | :---: | :---: |
| ![FoldNav 主界面](docs/screenshots/main.png) | ![FoldNav 联动档位](docs/screenshots/tiers.png) | ![FoldNav 设置](docs/screenshots/settings.png) |

## 安装与使用

### 1. 前置设置（保留旋转建议的关键）
进入 **系统设置 → 桌面 → 系统导航方式 → 全面屏手势**，**关闭系统自带的「隐藏手势提示线」**（保持系统侧小白条开启，否则系统不会触发旋转建议；视觉隐藏与去底部留白交由 FoldNav 处理）。

### 2. 安装与启用 FoldNav v1.5
1. 从 [Releases](https://github.com/Lcmagi/FoldNav/releases) 下载 `FoldNav-v1.5.apk` 并安装（旧版用户可在应用内「设置 → 立即检查更新」直连更新）。
2. 在 **LSPosed** 中启用 `FoldNav`，作用域勾选：
   - **「系统界面」（`com.android.systemui`）**（必需）
   - **「系统框架」（`android`）**（推荐：用于内存接管折叠屏旋转建议默认开关，以及同步竖屏挖孔安全区避免顶栏压字）
3. 打开 FoldNav（新装所有功能默认关闭，首次开启会有对应提示）：
   - 打开 **「启用 FoldNav」** 总开关；
   - **仅需旋转建议与去底栏**：按需开启「系统旋转建议（默认仅内屏）」「隐藏手势横条」「移除底部导航栏占位」，首次开启建议软重启一次（后续修改仅需 2 秒重启系统界面）；
   - **开启全局状态栏收窄**：打开「全局状态栏高度模块（KernelSU RRO）」（授予 Root 权限），选择内屏档位（推荐 **紧凑：`竖 96 / 横 76 px`**），可选开启「外屏状态栏收窄（推荐 **`76 px`** 借位模式）」，点击顶部 **「立即软重启生效」**（约 12 秒）。

### 3. 彻底卸载与恢复原厂（免输命令）
- **推荐步骤**：打开 FoldNav → 切至 **「设置」页 → 「一键彻底还原原厂」**（自动卸载 KernelSU 高度模块、清理 `@idmap` 缓存、清除 `show_rotation_suggestions` 键值并关闭全部开关）→ 软重启（或卸载本应用后重启手机）即可 **100% 恢复出厂原厂状态，无任何残留**。
- **若已直接卸载旧版仍有残留**：可临时装回 v1.3 点一次「一键彻底还原原厂」，或在 KernelSU 管理器卸载 `FoldNav 全局状态栏高度 (RRO)`、用 SetEdit 删除 `Secure → show_rotation_suggestions`（或执行 `settings put secure show_rotation_suggestions 0`）后重启。
- **临时 Root 用户**：直接硬重启回到无 Root 状态即可 100% 恢复原厂状态栏与系统行为。

## 适配与安全提醒

> [!WARNING]
> **切勿通过 RRO 修改硬件挖孔字符串（`config_mainBuiltInDisplayCutout` / `config_secondaryBuiltInDisplayCutout`）！**
> 实测修改外屏挖孔下沿值在 HyperOS 软重启后会导致 `mSystemBooted=false`、卡开机动画且无法触控。FoldNav 的静态 RRO 严格只覆盖 `status_bar_height_*`，竖屏挖孔安全区同步仅在内存中轻量调整 `DisplayCutout.safeInsetTop`，不触碰硬件挖孔定义与外屏参数。

- **机型适配范围**：当前配置针对 Xiaomi 18 Fold（内屏物理分辨率 `1672×2364`、`sw550dp` / HyperOS 4 / API 35+）。其他折叠屏机型使用前需自行核对分辨率、`sw` 阈值及状态栏高度资源。
- **临时 Root 友好**：不写入 `/system`、`/product` 或 `/vendor` 实体分区。
- **重启区分**：切换全局高度档位需要一次「软重启 Android」（让框架重新扫描 `/product/overlay` 静态 RRO）；仅修改旋转建议、小白条或图标上下位置只需「重启系统界面」（2 秒，不关后台应用，请避免短时间连续多次重启系统界面以防触发 LSPosed 安全模式）。

## 实现原理与实测数据

<details>
<summary>展开查看 Hook 细节、双 RRO 机制、耗电评估与切屏实测</summary>

### 手势条与底栏占位
- 在 HyperOS 中，开启系统自带「隐藏手势提示线」会停用导航栏手势条视图链，连带使 `NavigationBar.onRotationProposal` / `RotationButtonController` 旋转建议失效。
- FoldNav 在系统侧保留小白条开启的前提下，仅 Hook `NavigationHandle.onDraw` 跳过绘制，并将导航栏窗口 `providedInsets` 中的 `WindowInsets.Type.navigationBars()` 设为 `Insets.NONE`（保持手势窗口原尺寸，仅在全面屏手势模式下生效）。

### 折叠感知旋转建议
- 监听 `com.android.systemui.statusbar.phone.FoldStateListener.onDeviceStateChanged(DeviceState)`（通过 `hasProperty(11)` 判断合盖态）。
- 合盖瞬间于主线程同步调用 `RotationButtonController.setRotateSuggestionButtonState(false, true)`，跳过 100 ms 淡出动画并立即触发 `FloatingRotationButton.hide()` → `removeViewImmediate()`。
- **实测效果**：消除展开态弹出 `FloatingRotationButton` 后直接合盖导致的 `DequeueBuffer` 超时拖慢，内→外切屏 `FoldScreenListenerStubImpl: Screen on took ... ms.(full stage)` 由 `704–777 ms` 降至 **`480 ms`**。

### 内置双静态 RRO（竖/横屏独立高度）
- `FoldNav.apk` 内置 33 组竖屏（`72–136 px`）与 45 组横屏（`48–136 px`）已签名静态 RRO（`priority=1100/1101`，`isStatic=true`），均仅限定 `res/values-sw550dp/dimens.xml`：
  - `local.foldnav.overlay.innerbar` 覆盖 `status_bar_height_default` 与 `status_bar_height_portrait`；
  - `local.foldnav.overlay.innerbar.land` 覆盖 `status_bar_height_landscape`。
- 通过内置 `KsuModuleManager` 自动生成 KernelSU 模块并经 `/data/adb/ksud module install` 持久化，采用 `skip_mount` + `post-fs-data.sh` 在 `zygote` 启动前以 `overlayfs` 只读挂载到 `/product/overlay`（兼容 `NO_METAMODULE`），同时在 PID 1 命名空间切换挂载目录以支持软重启即刻生效。
- **实测效果（紧凑档：竖 `96 px` / 横 `76 px`）**：横屏顶部收回 `64 px` + 底部收回 `66 px` = **整屏有效内容区净增 `130 px`（`+11.9%`）**；普通应用无需勾选作用域，超级岛悬浮胶囊居中对齐至时钟行且保留至少 `12 px` 顶边安全距离。

### 内屏竖屏挖孔安全区同步（零额外耗电）
- 在 `system_server` 中仅 Hook `com.android.server.wm.DisplayFrames.update(...)`，且仅当 `rotation == ROTATION_0 && width == 1672 && height == 2364` 时，通过 `DisplayCutout.replaceSafeInsets(Rect)` 将 `safeInsetTop` 同步钳位为当前激活的竖屏 RRO 高度，完整保留 `boundingRect`（挖孔水平宽度 `164 px`）、横屏右侧 `140 px` 挖孔与外屏 `126 px` 挖孔不变。
- **耗电评估**：`DisplayFrames.update` 仅在开机、折叠或旋转时调用一次（亮屏滑动、游戏、息屏期间零调用），并缓存 `DisplayCutout` 实例避免重复分配，实测无额外耗电与切屏开销。

</details>

## 源码结构

```text
.
├── AndroidManifest.xml          # FoldNav v1.5 清单（包名 local.foldnav）
├── FoldNav.java                 # SystemUI 与 system_server 轻量 Hook 逻辑
├── ConfigProvider.java          # 仅限 SystemUI 读取的跨进程配置提供者（含回撤指纹）
├── KsuModuleManager.java        # 内置 KernelSU 双静态 RRO 模块部署与挂载管理
├── UpdateChecker.java           # 大陆直连 CDN + GitHub API 多源检查更新
├── SwipePager.java              # 零依赖 120Hz 横向分页容器
├── MainActivity.java            # 原生中英双语 Fluent 2 × Miuix 三标签自适应界面（含 120Hz 实时毛玻璃）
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

脚本会自动编译并签名全部 78 组竖/横屏静态 RRO 预设打入 `FoldNav.apk`（首次约 1 分钟，后续增量编译借助 `build/rro_cache` 仅需约 5 秒），产物输出至 `dist/`（可通过 `-OutDir` 自定义）。

## 开源协议与致谢

本项目以 **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** 协议开源。

> FoldNav 在开发过程中参考了以下开源项目，感谢开发者们的贡献与支持（排名不分先后）：

- **[HyperCeiler（西米露）](https://github.com/ReChronoRain/HyperCeiler)**
- **[LSPosed](https://github.com/LSPosed/LSPosed)**
- **[KernelSU](https://github.com/tiann/KernelSU)**

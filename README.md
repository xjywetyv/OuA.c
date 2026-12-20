# OuA.c

**本机智能助手 · On-device AI Assistant**

OuA.c 是一款运行在设备本地的 AI 智能助手。它把自然语言指令翻译成设备操作，支持自带 API Key（BYOK）、多模型服务商、无障碍与 Shizuku 双通道操控，所有对话、配置与记忆均保存在本机。

> 本项目的部分设计灵感与功能模块参考自开源项目 [Eta](https://github.com/Mangi-11/Eta)（GPL-3.0），详见 [NOTICE](NOTICE)。

## 核心能力

| 类别 | 能力 |
|------|------|
| **AI 引擎** | 多协议接入（OpenAI Chat / Responses、Anthropic Messages、Gemini），自动故障转移，429 限额退避恢复，免费额度厂商预设 |
| **模型获取** | 从服务商 `/models` 端点一键拉取模型列表（免密网关无需填 Key），或手动输入英文逗号分隔的模型；候选模型点击即选，支持快捷切换 |
| **设备操控** | 无障碍点击/滑动/输入/读屏/启动应用；Shizuku 执行 shell、安装/卸载应用、截图 |
| **系统状态** | 亮度、音量、勿扰、WiFi、蓝牙、手电筒、屏幕超时、应用列表、通知读取 |
| **扩展能力** | 联网搜索、长期记忆、定时任务、本地技能库、**可安装 Skills** |
| **技能安装** | 技能中心支持从 GitHub raw 链接 / 本地 ZIP / 粘贴 SKILL.md 安装、启停与卸载技能，AI 通过 `list_skills` / `use_skill` 调用 |
| **启动引导** | 首次启动多页引导，逐项授权无障碍 / Shizuku / 通知 / 悬浮窗等，授权完成即可使用 |
| **免 Root 高权限** | 所有需要 Root 的能力统一走 Shizuku（ADB/Root 二选一激活），App 本身不需要 Root |
| **AI 执行沙盒** | 双模式：轻量沙盒（虚拟文件系统、受限 shell、危险命令拦截、路径越界防护、全量审计日志）+ **真实 Linux 发行版沙盒** |
| **真实 Linux 沙盒** | 下载 Alpine Linux minirootfs（约 4MB），内置 Termux proot 运行时（GPLv2），在真实 Linux 用户态运行 `/bin/sh`、`apk`、coreutils；支持自动/轻量/真实三种模式切换 |
| **安全** | 三级风险分级 + 危险操作二次确认（C++ 本地风险引擎 `libouac-risk.so`） |
| **代码高亮** | 内置多语言语法高亮器（关键字/字符串/注释/数字/函数/类型分色），聊天中的 ``` 代码块自动渲染为科技风卡片（斜线纹理头 + 深色霓虹配色） |
| **代码运行** | 聊天代码块一键「运行」：Python / JavaScript / Shell 在真实 Linux 沙盒中安装解释器并真实执行，输出可折叠查看；未装发行版时提示安装 |
| **HTML 预览** | 聊天中的 HTML 代码块一键「预览」，内置 WebView 直接渲染，无需跳转外部应用 |
| **内置字体** | 全局 15 个排版样式 + 全局兜底全部内置，不依赖系统字体：JetBrains Mono（斜线零等宽科技风，代码/终端/数字/标题）+ Noto Sans SC（中文正文，裁剪至常用字集） |
| **小组件** | 桌面 AppWidget（问候/时间/电量 + 对话/技能/沙盒/设置快捷入口）+ 首页应用内卡片（问候时间卡、快捷磁贴、设备状态卡），既能用又装饰 |
| **外观** | Eta 风格界面：浅灰画布 + 白色圆角卡片 + 彩色图标 + 汉堡抽屉 + 药丸输入框；8 强调色 + 5 配色风格 + 纯黑 AMOLED + Material 3 动态主题；代码块高亮结果缓存，滚动流畅 |

## 技术栈

- **Kotlin** — 主体逻辑、Jetpack Compose UI、Agent 引擎
- **Java** — Shizuku AIDL 生成类
- **C++** — 本地风险判定引擎（JNI → `.so`，含 arm64-v8a / armeabi-v7a / x86_64）

## 构建

环境要求：JDK 17、Android SDK Platform 34、NDK 26.3、CMake 3.22.1。

```bash
./gradlew assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

## 首次使用

1. 安装 APK（debug 包需信任来源）
2. **启动引导页**：按提示逐项授权（无障碍为必需；Shizuku 用于替代 Root，需先安装 [Shizuku](https://github.com/RikkaApps/Shizuku) 并经 ADB/Root 激活；其它为可选增强）
3. 授权完成后进入主界面，用自然语言下达指令
4. 默认已启用 OpenCode Zen 免密网关；如需接自己的 API，到「设置 → 模型服务商」添加
5. 首页可看到小组件：问候时间卡、快捷磁贴（对话/技能/沙盒/联网/深度思考/设置，点击直接生效）、设备状态卡；长按桌面添加「OuA.c 助手」小组件可在桌面直接使用
6. 底部快捷栏「深度思考 / 联网搜索」点击会直接发起对应指令（不再是摆设），「全部技能 / 沙盒终端」一键直达
7. 点击主界面顶部的终端图标进入「AI 沙盒」：可交互执行命令、浏览虚拟文件系统、查看审计日志
8. 在「AI 沙盒 → 发行版」标签下载安装 **Alpine Linux**（约 4MB，需联网 + Shizuku 授权），安装后终端即运行在真实 Linux 用户态，可用 `apk add` 装包；执行模式可选自动/轻量/真实
9. 从侧边抽屉或「设置 → 技能中心」进入技能中心，安装 Skills 后即可在对话中使用

## 模型拉取与选择

在「设置 → LLM 提供商 → 编辑 / 添加自定义 API」中：

- **从远端拉取**：填好 Base URL（免密网关无需 Key），点「拉取」，App 从 `/models` 端点自动获取全部模型，免去手填
- **手动导入**：在「手动模型」框里用**英文逗号**分隔多个模型（如 `gpt-4o,gpt-4o-mini,deepseek-chat`）
- **点击选择**：拉取与手填的候选模型合并去重，点选其中一个作为当前使用模型
- **快捷切换**：服务商列表中点模型名一行，可直接在弹窗里切换或现场拉取补充

支持 OpenAI Chat / Responses、Anthropic、Gemini 常见模型列表端点；免密网关自动使用 `Bearer public`。

## 技能（Skills）安装

技能以 `SKILL.md` 描述：YAML 头部写 `name` / `description`，正文为技能指令。技能中心提供三种安装方式：

- **粘贴**：直接粘贴 SKILL.md 全文（离线可用）
- **链接**：填入 GitHub raw 或任意 SKILL.md 直链，App 自动下载解析
- **ZIP**：选择本地 zip 包，自动查找其中的 `SKILL.md`

安装后的技能可随时启用/停用或卸载，全部存储在本机。AI 通过 `list_skills` 发现、`use_skill` 加载其指令。该机制的设计灵感源自开源项目 Eta（GPL-3.0）。

## AI 沙盒说明

沙盒提供两种执行模式，危险命令（如 `rm -rf /`、`reboot`、格式化）与系统敏感路径在两种模式下都会被拦截，所有命令写入审计日志；需要系统级能力的操作仍走 Shizuku 专用工具并向你二次确认。

**1. 轻量沙盒（lite）**
把 AI 的 shell 操作限制在应用私有目录内：工作目录锁定、环境变量最小化、路径越界防护。提供「隔离目录 + 虚拟文件系统 + 命令执行 + 历史」体验，使用 Android 自带 `sh`，不依赖下载。

**2. 真实 Linux 发行版沙盒（distro）**
「AI 沙盒 → 发行版」标签可下载安装 [Alpine Linux](https://alpinelinux.org/) minirootfs（约 4MB，按设备 ABI 自动选择 aarch64/armv7/x86_64 源）。运行时由内置的 **proot**（移植自 [Termux](https://github.com/termux/termux-packages)，GPLv2）挂载 rootfs，在真实的 Linux 用户态里执行 `/bin/sh`、`busybox`、`apk add` 等命令——这是与「仅路径隔离」的本质区别。

- **三种模式**：`auto`（发行版就绪时自动用真实 Linux，否则回退轻量，默认）、`lite`（强制轻量）、`distro`（强制真实 Linux）。终端与设置页均显示当前实际环境。
- **首次安装**：需联网下载 rootfs 并解压到应用私有目录，同时需要 Shizuku 授权以启动 proot。
- **执行权限修复**：Shizuku 以 shell 用户运行，默认无法进入应用私有目录（0700），曾导致 `Permission denied`。执行层现在会先直连尝试，遇到权限错误时自动用 `run-as <包名>` 以应用身份重试（debug 包支持），从而正常读取私有目录里的 proot/rootfs；release 包需 root 模式 Shizuku。
- **边界**：proot 是**用户态**的 chroot 模拟，不是内核级容器；仅绑定 `/dev`、`/proc`、`/sys`、`/sdcard`，危险命令仍被拦截。它不是安全沙箱，请勿用于隔离不可信代码。
- **来源**：proot 与 loader 来自 Termux（GPLv2，见 NOTICE），Alpine rootfs 来自 alpinelinux.org 官方 CDN。

## 代码高亮、运行与预览

AI 回复中的 Markdown 代码块（```` ```lang … ``` ````）会在聊天里自动渲染为科技风卡片：

- **语法高亮**：内置轻量多语言高亮器，支持 Python / JavaScript / TypeScript / Java / Kotlin / C / C++ / Go / Rust / Shell / SQL / HTML / CSS / JSON / YAML 等；关键字、字符串、注释、数字、函数名、类型分色，深色霓虹配色 + 斜线纹理头部。
- **一键运行**：Python / JavaScript / Shell 代码块点绿色的「运行」按钮后，源码经 base64 传入真实 Linux 沙盒，缺失的解释器通过 `apk add` 自动安装，限时 60 秒执行，stdout/stderr 合并输出在可折叠区展示；耗时与成功/失败状态一目了然。需要先在「AI 沙盒 → 发行版」安装 Alpine Linux。
- **HTML 预览**：HTML 代码块点「预览」按钮，内置 WebView 直接渲染（含 JS/DOM），无需跳转外部应用。
- **一键复制**：所有代码块均可复制到剪贴板。

实现上，这三个能力被封装为**公开可复用的聊天组件**（`ChatCodeComponents.kt`）：`RichMessageText` 可直接插进聊天消息列表，把任意含 ``` 的文本渲染成文本 + 代码块卡片；`CodeBlockCard` 可单独插入任意界面；`HtmlPreviewDialog` 为内置 WebView 预览弹窗。用户消息与 AI 回复均已接入，用户贴的代码同样能高亮与运行。不新增独立页面。

## 工具箱与真实设备执行（v1.5）

AI 能调用的**全部 62 个工具**现在都真实作用于手机，不再是占位。为便于发现与使用，这些能力被均匀分布到各处：

- **工具箱**：抽屉、首页快捷栏、底部建议芯片、设置页、桌面小组件均有入口。工具箱按风险分组展示全部工具，可搜索，点开后按参数运行——与 AI 调用走同一条「风险评估 → 授权确认 → 设备执行」链路。
- **状态读取**：`get_battery`（电量/充电/温度）、`get_network`（WiFi/数据/IP）、`get_device_info`（型号/品牌/系统/ABI）、`get_foreground_app`、`get_date_time`、`get_screen_timeout`。
- **界面操控**：`click_text`（按文字点击，比坐标更稳）、`open_notifications`、`open_quick_settings`、`open_recents`、`lock_screen`、`click`、`swipe`、`input_text`。
- **系统/生活工具**：`clipboard_write`、`speak`（语音播报）、`toast`、`open_url`、`dial`（打开拨号盘）、`share_text`、`open_settings`、`set_alarm`、`add_calendar_event`、`media_control`、`vibrate`、`set_brightness`、`set_volume`、`set_wifi`、`set_bluetooth`、`set_flashlight`、`set_dnd`、`set_mobile_data`、`set_screen_timeout`。
- **应用管理**：`force_stop_app`、`install_apk`、`uninstall_app`、`clear_app_cache`（高风险，需二次确认）。
- **文本工具协议**：即使所选免费模型不支持原生 function calling，也能在 system 提示里用 `<<TOOL>>{"name":...,"arguments":{...}}` 文本协议发起真实工具调用，Agent 会自动解析并执行；仅接受已注册工具名，防止幻觉。

中/高风险操作执行前会弹出确认框（与 AI 调用共用同一授权管理器），可在本次会话内选择不再询问。所有环境读取类工具依赖 Shizuku 或无障碍服务，未授权时工具会返回明确原因而非静默失败。

## v3.0 · 感知与自动化（大跨步）

v3.0 引入三项前沿能力，把 OuA.c 从「能执行工具」推进到「能看、能听、能编排」：

**1. 视觉 GUI Agent（看屏幕 → 理解 → 操作闭环）**
- 新增多模态支持：OpenAI Chat / Responses、Anthropic、Gemini 四种协议均已支持随消息发送图片。
- `see_screen` 工具可截取当前屏幕，压缩后回灌给模型；AI 据此理解界面，再用 `click`/`swipe`/`click_text` 操作，并再次截图验证，形成「看→懂→做→再看」闭环。
- 截图走 Shizuku，最长边压到 1280px、JPEG 质量 72，兼顾清晰度与 token 成本；设置页可一键关闭视觉能力（关闭后不向模型暴露该工具）。
- 需要所选模型支持图片输入；不支持的免费纯文本模型不会误调用（可在设置关闭）。

**2. 语音对话（说 → 转写 → 执行 → 朗读）**
- 输入框左侧麦克风按钮调用系统内置 SpeechRecognizer（中文优先，无需额外 SDK），识别结果直接作为指令发送。
- 设置页开启「语音播报回复」后，AI 回复会自动 TTS 朗读（自动去掉代码块与 Markdown 标记，取前 200 字，避免长文聒噪）。

**3. 自动化工作流**
- 新增「自动化」页：把多个工具步骤串成一条可复用流程（每步 = 工具名 + 参数 JSON），可命名、设触发词、启停、编辑、手动运行。
- 对话中说「运行 XX」即可通过 `list_automations` / `run_automation` 触发；每步仍走「风险评估 → 授权确认 → 设备执行」同一条链路，安全策略不被绕过。

入口均匀分布：抽屉、首页快捷磁贴（9 宫格）、设置页均有「自动化 / 工具箱 / 视觉 / 语音」入口；桌面小组件保留 5 宫格快捷入口。

## v3.1 · 工具收敛 + 逐字输出 + 思考过程

- **修复「打开 QQ」空转到最大轮数**：`launch_app` 现在直接接受中文名（QQ / 微信 / 抖音等），用 PackageManager 一步解析到包名，不再让 AI 反复 `list_packages` 查找；同时给 Agent 循环加了收敛控制——重复成功操作自动跳过、连续无进展时强制模型收尾、耗尽轮数时基于已有结果生成总结，而不是生硬地抛「任务中止」。
- **逐字流式输出**：助手回复改为打字机式逐字显示，句末标点自然停顿，长文本自适应提速；流式期间用轻量渲染避免高亮闪烁，自动滚动跟到底部。
- **思考过程可视化**：「深度思考」改名为「思考过程」并默认展开，每个步骤带中文阶段标签（轮次/思考/工具/结果/风险确认等），摘要显示步骤数、执行数与风险确认次数。

## v3.0.1 · 沙盒执行修复

- **修复 proot 无法启动**：原实现让 Shizuku 的 shell 用户去执行 app 私有目录里的 `proot`，触发 `Cannot run program "/data/user/0/..."`。现改为优先用 app 自身进程执行（Termux 的标准做法，app 对自己的 files 目录有执行权限），Shizuku + `run-as` 作为兜底；同时修复了远程进程异常被吞掉、导致兜底永不触发的问题。真实 Linux 沙盒不再依赖 Shizuku 也能工作。
- **终端智能识别 Python**：在「AI 沙盒 → 终端」直接输入 `print("HelloWord")` 等 Python 代码，会自动在 Alpine 中用 python3 运行（首次自动 `apk add python3`），无需手动敲解释器命令；普通 shell 命令照常执行。

## 隐私

API Key、对话记录、记忆与配置均存储在本机，不上传至第三方服务器。对话内容仅发送给你所选的模型服务商。联网搜索会向公开搜索引擎发送查询关键词。

## 免责声明

本工具仅供个人在自有设备上使用。高权限操作需合法授权；危险操作会二次确认，但请自行判断后果。免费额度来自各厂商官方公开政策，请遵守其服务条款。开发者不对使用本工具造成的任何损失负责。

## 开源致谢

- [Eta](https://github.com/Mangi-11/Eta) — GPL-3.0，设计灵感来源
- [Shizuku](https://github.com/RikkaApps/Shizuku) — Apache-2.0
- [Termux / proot](https://github.com/termux/termux-packages) — GPLv2，真实 Linux 沙盒运行时
- [Alpine Linux](https://alpinelinux.org/) — 发行版 rootfs（运行时从官方 CDN 下载）
- [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) — SIL OFL 1.1，内置等宽科技字体
- [Noto Sans SC](https://github.com/notofonts/noto-cjk) — SIL OFL 1.1，内置中文正文（裁剪至 GB2312 常用字集）
- OkHttp / Gson / Jsoup / Jetpack Compose / Kotlin

详见 [NOTICE](NOTICE)。

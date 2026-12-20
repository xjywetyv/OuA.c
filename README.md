# OuA.c

**本机智能助手 · On-device AI Assistant**

OuA.c 是一款运行在设备本地的 AI 智能助手。它把自然语言指令翻译成设备操作，支持自带 API Key（BYOK）、多模型服务商、无障碍与 Shizuku 双通道操控，所有对话、配置与记忆均保存在本机。

> 本项目的部分设计灵感与功能模块参考自开源项目 [Eta](https://github.com/Mangi-11/Eta)（GPL-3.0），详见 [NOTICE](NOTICE)。

## 核心能力

| 类别 | 能力 |
|------|------|
| **AI 引擎** | 多协议接入（OpenAI Chat / Responses、Anthropic Messages、Gemini），自动故障转移，429 限额退避恢复，免费额度厂商预设 |
| **设备操控** | 无障碍点击/滑动/输入/读屏/启动应用；Shizuku 执行 shell、安装/卸载应用、截图 |
| **系统状态** | 亮度、音量、勿扰、WiFi、蓝牙、手电筒、屏幕超时、应用列表、通知读取 |
| **扩展能力** | 联网搜索、长期记忆、定时任务、本地技能库 |
| **安全** | 三级风险分级 + 危险操作二次确认（C++ 本地风险引擎 `libouac-risk.so`） |
| **外观** | 8 强调色 + 5 配色风格 + 纯黑 AMOLED + Material 3 动态主题 |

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
2. 进入「设置 → 模型服务商」：默认已启用 OpenCode Zen 免密网关，也可添加自己的 API
3. 进入「设置 → 高权限通道」：按需开启无障碍服务、连接 Shizuku
4. 返回主界面，用自然语言下达指令

## 隐私

API Key、对话记录、记忆与配置均存储在本机，不上传至第三方服务器。对话内容仅发送给你所选的模型服务商。联网搜索会向公开搜索引擎发送查询关键词。

## 免责声明

本工具仅供个人在自有设备上使用。高权限操作需合法授权；危险操作会二次确认，但请自行判断后果。免费额度来自各厂商官方公开政策，请遵守其服务条款。开发者不对使用本工具造成的任何损失负责。

## 开源致谢

- [Eta](https://github.com/Mangi-11/Eta) — GPL-3.0，设计灵感来源
- [Shizuku](https://github.com/RikkaApps/Shizuku) — Apache-2.0
- OkHttp / Gson / Jsoup / Jetpack Compose / Kotlin

详见 [NOTICE](NOTICE)。

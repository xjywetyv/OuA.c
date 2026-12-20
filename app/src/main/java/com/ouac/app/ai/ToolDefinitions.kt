package com.ouac.app.ai

import com.ouac.app.device.RiskLevel

/**
 * 暴露给 AI 的工具清单。每个工具带风险等级，Agent 执行前据此决定是否二次确认。
 */
object ToolDefinitions {

    private fun schema(
        props: Map<String, Map<String, Any>>,
        required: List<String> = emptyList()
    ): Map<String, Any> = mapOf(
        "type" to "object",
        "properties" to props,
        "required" to required
    )

    private fun p(type: String, desc: String) = mapOf<String, Any>("type" to type, "description" to desc)

    data class Tool(
        val definition: ToolDefinition,
        val risk: RiskLevel
    )

    val ALL: List<Tool> = listOf(
        // ---------- 低风险 ----------
        Tool(
            ToolDefinition(
                "read_screen",
                "读取当前屏幕上的文字内容，用于理解界面。无需坐标。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "screenshot",
                "截取当前屏幕并保存到应用目录，返回保存路径。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "launch_app",
                "启动一个应用。直接传用户说的中文名即可（如 QQ、微信、支付宝、抖音），也可传包名；系统会自动解析。启动成功即完成任务，无需再调用其它工具验证。",
                schema(mapOf("package" to p("string", "应用名或包名，如 QQ、微信、com.android.settings")), listOf("package"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "press_back",
                "按下返回键。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "press_home",
                "回到主屏幕。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "set_volume",
                "设置媒体音量，level 为 0-100 的整数。",
                schema(mapOf("level" to p("integer", "0-100")), listOf("level"))
            ), RiskLevel.SAFE
        ),

        // ---------- 设备状态工具（移植自 Eta 的 DisplaySoundControls / SystemStateControls）----------
        Tool(
            ToolDefinition(
                "get_device_state",
                "读取设备状态：亮度、勿扰、省电模式等。target 可选 brightness/power。",
                schema(mapOf("target" to p("string", "brightness 或 power")), listOf("target"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "list_packages",
                "列出已安装应用包名，可按关键字过滤。",
                schema(mapOf("filter" to p("string", "过滤关键字，可为空")), listOf("filter"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "read_notifications",
                "读取通知栏最近的通知标题与内容。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "read_clipboard",
                "读取剪贴板内容。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "web_search",
                "联网搜索公开信息，返回标题与链接摘要。",
                schema(
                    mapOf(
                        "query" to p("string", "搜索关键词"),
                        "limit" to p("integer", "结果数量，默认 5")
                    ), listOf("query")
                )
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "memory_read",
                "读取长期记忆（跨会话保存的偏好与事实）。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "memory_write",
                "把一条重要事实写入长期记忆，供以后会话使用。",
                schema(
                    mapOf(
                        "fact" to p("string", "要记住的事实，例如'用户偏好深色主题'")
                    ), listOf("fact")
                )
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "list_skills",
                "列出可用的本地技能（Skills），技能是预置或用户安装的专家指令模板。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "use_skill",
                "按名称加载一个技能的详细执行指令。当用户想使用某个技能时，先调用 list_skills 找到名称，再用本工具加载指令。",
                schema(
                    mapOf(
                        "name" to p("string", "技能名称或 id，例如'联网调研'")
                    ), listOf("name")
                )
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "distro_status",
                "查询真实 Linux 发行版沙盒状态：是否已安装 Alpine Linux、架构、就绪情况。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "distro_install",
                "下载并安装 Alpine Linux 发行版到沙盒（约 4MB，需联网与 Shizuku）。安装后可获得真实 Linux 用户态与 apk 包管理。",
                schema(emptyMap())
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "distro_mode",
                "切换沙盒执行模式。auto=发行版就绪时自动用真实 Linux；lite=轻量沙盒；distro=强制真实 Linux。",
                schema(
                    mapOf("mode" to p("string", "auto / lite / distro")), listOf("mode")
                )
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "schedule_task",
                "创建一个定时任务，在指定时间自动执行一条指令。",
                schema(
                    mapOf(
                        "name" to p("string", "任务名称"),
                        "prompt" to p("string", "要执行的指令"),
                        "delay_minutes" to p("integer", "多少分钟后执行")
                    ), listOf("name", "prompt", "delay_minutes")
                )
            ), RiskLevel.MODERATE
        ),

        // ---------- 中风险（会改变界面状态，需确认） ----------
        Tool(
            ToolDefinition(
                "set_brightness",
                "设置屏幕亮度，value 为 0-255，0 表示自动亮度。",
                schema(mapOf("value" to p("integer", "0-255（0=自动）")), listOf("value"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "set_dnd",
                "开启或关闭勿扰模式。",
                schema(mapOf("enabled" to p("boolean", "true 开启 / false 关闭")), listOf("enabled"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "set_wifi",
                "开启或关闭 WiFi。",
                schema(mapOf("enabled" to p("boolean", "true/false")), listOf("enabled"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "set_bluetooth",
                "开启或关闭蓝牙。",
                schema(mapOf("enabled" to p("boolean", "true/false")), listOf("enabled"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "set_flashlight",
                "开启或关闭手电筒。",
                schema(mapOf("enabled" to p("boolean", "true/false")), listOf("enabled"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "click",
                "点击屏幕上指定坐标位置。",
                schema(
                    mapOf(
                        "x" to p("integer", "横坐标（像素）"),
                        "y" to p("integer", "纵坐标（像素）")
                    ), listOf("x", "y")
                )
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "swipe",
                "在屏幕上滑动，从 (x1,y1) 到 (x2,y2)，duration 单位毫秒。",
                schema(
                    mapOf(
                        "x1" to p("integer", "起点 X"),
                        "y1" to p("integer", "起点 Y"),
                        "x2" to p("integer", "终点 X"),
                        "y2" to p("integer", "终点 Y"),
                        "duration" to p("integer", "滑动时长，默认 300")
                    ), listOf("x1", "y1", "x2", "y2")
                )
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "input_text",
                "在当前焦点输入框中输入文字。",
                schema(mapOf("text" to p("string", "要输入的文本")), listOf("text"))
            ), RiskLevel.MODERATE
        ),

        // ---------- 沙盒工具（在隔离环境内执行，安全可控） ----------
        Tool(
            ToolDefinition(
                "sandbox_ls",
                "列出 AI 沙盒虚拟文件系统中某个目录的内容。path 为相对沙盒根的路径，可为空表示根目录。",
                schema(mapOf("path" to p("string", "相对路径，如 workspace 或 home")), listOf())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "sandbox_read",
                "读取 AI 沙盒内一个文本文件的内容。path 为相对沙盒根的路径。",
                schema(mapOf("path" to p("string", "相对路径")), listOf("path"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "sandbox_write",
                "在 AI 沙盒内写入一个文本文件（仅沙盒内，不影响真机文件系统）。",
                schema(
                    mapOf("path" to p("string", "相对路径"), "content" to p("string", "文件内容")),
                    listOf("path", "content")
                )
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "sandbox_audit",
                "查看 AI 沙盒的执行审计日志（最近 50 条），用于追溯 AI 执行过的命令。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),

        // ---------- v3.0 自动化工具 ----------
        Tool(
            ToolDefinition(
                "list_automations",
                "列出已保存的自动化流程（名称、触发词、步骤数）。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "run_automation",
                "按名称或 id 运行一个已保存的自动化流程，会顺序执行其中所有工具步骤（每步仍会按风险确认）。",
                schema(mapOf("name" to p("string", "自动化名称或 id")), listOf("name"))
            ), RiskLevel.MODERATE
        ),

        // ---------- v3.0 视觉工具 ----------
        Tool(
            ToolDefinition(
                "see_screen",
                "【视觉】截取当前屏幕并把画面交给你看。调用后你会收到一张真实截图，可据此理解界面并用 click/swipe/click_text 操作。需要 Shizuku 授权。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),

        // ---------- 真实设备工具：状态读取（低风险，AI 可自由调用） ----------
        Tool(
            ToolDefinition(
                "get_battery",
                "读取真实电池状态：电量百分比、充电状态、温度。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "get_network",
                "读取真实网络状态：WiFi 开关、移动数据开关、本机 IP。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "get_device_info",
                "读取设备信息：型号、品牌、Android 版本、ABI、序列号。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "get_foreground_app",
                "读取当前前台正在运行的应用包名。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "get_date_time",
                "读取设备当前的日期、时间、星期。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "get_screen_timeout",
                "读取当前屏幕自动锁屏超时时间（毫秒）。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),

        // ---------- 真实设备工具：界面/系统操作（中风险，会改变界面或状态） ----------
        Tool(
            ToolDefinition(
                "click_text",
                "按屏幕上的文字点击控件，比坐标点击更可靠。text 为目标控件的文字。",
                schema(mapOf("text" to p("string", "要点击的控件文字")), listOf("text"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "open_notifications",
                "展开系统通知栏。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "open_quick_settings",
                "展开系统快捷设置面板。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "open_recents",
                "打开最近任务（多任务切换）界面。",
                schema(emptyMap())
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "lock_screen",
                "锁屏（Android 9 及以上）。",
                schema(emptyMap())
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "clipboard_write",
                "把文本写入系统剪贴板。",
                schema(mapOf("text" to p("string", "要写入的文本")), listOf("text"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "speak",
                "用语音播报一段文字（TTS）。",
                schema(mapOf("text" to p("string", "要播报的文字")), listOf("text"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "toast",
                "在屏幕上弹出一条简短提示。",
                schema(mapOf("text" to p("string", "提示内容")), listOf("text"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "open_url",
                "用浏览器打开一个网址。",
                schema(mapOf("url" to p("string", "网址，如 https://example.com")), listOf("url"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "dial",
                "打开拨号盘并填入号码（不会自动拨出）。",
                schema(mapOf("number" to p("string", "电话号码")), listOf("number"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "share_text",
                "打开系统分享面板分享一段文本。",
                schema(mapOf("text" to p("string", "要分享的文本")), listOf("text"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "open_settings",
                "打开系统设置页面。section 可为 wifi/bluetooth/display/sound/battery/apps/accessibility 等。",
                schema(mapOf("section" to p("string", "设置分类，可为空表示主设置页")), listOf("section"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "set_alarm",
                "创建一个闹钟（打开系统闹钟应用预填）。",
                schema(
                    mapOf(
                        "hour" to p("integer", "小时 0-23"),
                        "minute" to p("integer", "分钟 0-59"),
                        "label" to p("string", "标签，可为空")
                    ), listOf("hour", "minute")
                )
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "add_calendar_event",
                "创建一个日历事件（打开日历应用预填）。",
                schema(
                    mapOf(
                        "title" to p("string", "事件标题"),
                        "start_ms" to p("integer", "开始时间的 Unix 毫秒戳，0 表示一小时后"),
                        "duration_minutes" to p("integer", "持续分钟数，默认 60")
                    ), listOf("title")
                )
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "media_control",
                "控制媒体播放：play/pause/next/prev。",
                schema(mapOf("action" to p("string", "play / pause / next / prev")), listOf("action"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "vibrate",
                "让设备震动指定时长。",
                schema(mapOf("ms" to p("integer", "震动毫秒数，50-5000")), listOf("ms"))
            ), RiskLevel.SAFE
        ),
        Tool(
            ToolDefinition(
                "set_screen_timeout",
                "设置屏幕自动锁屏超时（毫秒），0 表示永不锁屏。",
                schema(mapOf("ms" to p("integer", "毫秒，如 30000")), listOf("ms"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "set_mobile_data",
                "开启或关闭移动数据。",
                schema(mapOf("enabled" to p("boolean", "true/false")), listOf("enabled"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "force_stop_app",
                "强制停止指定包名的应用（需要 Shizuku）。",
                schema(mapOf("package" to p("string", "应用包名")), listOf("package"))
            ), RiskLevel.MODERATE
        ),

        // ---------- 高风险（必须二次确认） ----------
        Tool(
            ToolDefinition(
                "shell",
                "在隔离沙盒内执行一条 shell 命令（危险命令会被拦截，路径越界会被拒绝，全程审计）。需要 Shizuku 已授权。",
                schema(mapOf("command" to p("string", "shell 命令")), listOf("command"))
            ), RiskLevel.MODERATE
        ),
        Tool(
            ToolDefinition(
                "install_apk",
                "安装指定路径的 APK 文件（需要 Shizuku）。",
                schema(mapOf("path" to p("string", "APK 文件路径")), listOf("path"))
            ), RiskLevel.DANGEROUS
        ),
        Tool(
            ToolDefinition(
                "uninstall_app",
                "卸载指定包名的应用（需要 Shizuku）。",
                schema(mapOf("package" to p("string", "应用包名")), listOf("package"))
            ), RiskLevel.DANGEROUS
        ),
        Tool(
            ToolDefinition(
                "clear_app_cache",
                "清除指定应用的全部数据（pm clear，含登录态，需要 Shizuku）。此操作不可恢复。",
                schema(mapOf("package" to p("string", "应用包名")), listOf("package"))
            ), RiskLevel.DANGEROUS
        ),
        Tool(
            ToolDefinition(
                "make_call",
                "拨打指定电话号码。",
                schema(mapOf("number" to p("string", "电话号码")), listOf("number"))
            ), RiskLevel.DANGEROUS
        ),
        Tool(
            ToolDefinition(
                "send_sms",
                "发送短信。",
                schema(
                    mapOf(
                        "number" to p("string", "电话号码"),
                        "text" to p("string", "短信内容")
                    ), listOf("number", "text")
                )
            ), RiskLevel.DANGEROUS
        )
    )

    /** 仅把 definition 列表交给 AI */
    val definitions: List<ToolDefinition> get() = ALL.map { it.definition }

    fun riskOf(name: String): RiskLevel =
        ALL.firstOrNull { it.definition.name == name }?.risk ?: RiskLevel.DANGEROUS
}

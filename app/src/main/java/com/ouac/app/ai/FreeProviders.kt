package com.ouac.app.ai

/**
 * 免费额度服务商预设。
 *
 * 合规说明：这里列出的全部是各厂商【官方公开提供的免费额度 / 免费模型】，
 * 需要用户本人在官网注册账号、领取 Key 后自行填入。OuA.c 只负责把这些
 * 官方 Key 组织成统一的调用通道，并在某个额度耗尽时切换到下一个，
 * 不涉及任何破解、盗号、绕过计费、共享黑产 Key 等违规行为。
 */
object FreeProviders {

    val presets: List<ProviderConfig> = listOf(
        // 公开免密网关：OpenCode Zen。官方公共凭据 Bearer public，无需注册/绑卡/填 Key。
        ProviderConfig(
            id = "opencode_zen",
            displayName = "OpenCode Zen（免费·免密）",
            baseUrl = "https://opencode.ai/zen/v1",
            apiKey = "public",
            model = "big-pickle",
            note = "OpenCode 官方公开免密网关，Bearer public 即可访问免费模型，无需注册/绑卡/填 Key。" +
                    "不限量是指无传统 token 计费，但仍按 session 限速；触发 429 后本插件标记「已达限额」，下轮自动恢复。",
            isFree = true,
            keyless = true
        ),
        ProviderConfig(
            id = "zhipu",
            displayName = "智谱 GLM（免费模型）",
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            apiKey = "",
            model = "glm-4-flash",
            note = "智谱开放平台注册后提供免费模型 glm-4-flash，可在官网直接领取 Key。",
            isFree = true
        ),
        ProviderConfig(
            id = "siliconflow",
            displayName = "硅基流动 SiliconFlow（免费模型）",
            baseUrl = "https://api.siliconflow.cn/v1",
            apiKey = "",
            model = "Qwen/Qwen2.5-7B-Instruct",
            note = "硅基流动平台注册赠送额度，并有部分永久免费模型，官网可查。",
            isFree = true
        ),
        ProviderConfig(
            id = "groq",
            displayName = "Groq（免费层）",
            baseUrl = "https://api.groq.com/openai/v1",
            apiKey = "",
            model = "llama-3.3-70b-versatile",
            note = "Groq 控制台注册后提供免费速率额度，官方说明内免费调用。",
            isFree = true
        ),
        ProviderConfig(
            id = "openrouter",
            displayName = "OpenRouter（免费模型）",
            baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "",
            model = "deepseek/deepseek-r1:free",
            note = "OpenRouter 上有带 :free 后缀的免费模型，注册后即可使用。",
            isFree = true
        ),
        ProviderConfig(
            id = "gemini",
            displayName = "Google Gemini（免费层）",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            apiKey = "",
            model = "gemini-2.0-flash",
            note = "Google AI Studio 注册后提供免费层额度，遵从官方速率限制。",
            isFree = true
        ),
        ProviderConfig(
            id = "dashscope",
            displayName = "阿里云百炼（免费额度）",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            apiKey = "",
            model = "qwen-plus",
            note = "阿里云百炼新用户有免费额度，官网领取后填入。",
            isFree = true
        ),
        ProviderConfig(
            id = "deepseek",
            displayName = "DeepSeek（低价自建）",
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "",
            model = "deepseek-chat",
            note = "非免费但价格极低，按量付费，官网注册充值即可。",
            isFree = false
        ),
        ProviderConfig(
            id = "moonshot",
            displayName = "Moonshot Kimi（免费额度）",
            baseUrl = "https://api.moonshot.cn/v1",
            apiKey = "",
            model = "moonshot-v1-8k",
            note = "Moonshot 开放平台注册赠送免费额度。",
            isFree = true
        ),
        // ---- 以下为经核对的更多正规免费额度厂商 ----
        ProviderConfig(
            id = "volcengine_ark",
            displayName = "火山方舟 Doubao（免费额度）",
            baseUrl = "https://ark.cn-beijing.volces.com/api/v3",
            apiKey = "",
            model = "doubao-seed-2-2-turbo-261215",
            note = "火山引擎方舟：实名认证后每个基础模型赠 50 万 tokens 免费推理额度，OpenAI 兼容接口。",
            isFree = true
        ),
        ProviderConfig(
            id = "iflytek_spark",
            displayName = "讯飞星火 Spark Lite（永久免费）",
            baseUrl = "https://spark-api-open.xf-yun.com/v1",
            apiKey = "",
            model = "lite",
            note = "讯飞星火 Lite 模型永久免费（2 QPS）；个人认证另赠 20 万 tokens 通用额度。OpenAI 兼容。",
            isFree = true
        ),
        ProviderConfig(
            id = "cloudflare_ai",
            displayName = "Cloudflare Workers AI（免费层）",
            baseUrl = "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/v1",
            apiKey = "",
            model = "@cf/openai/gpt-oss-120b",
            note = "Cloudflare Workers AI：每日 10000 neurons 免费额度。需把 {account_id} 替换为你的账户 ID，Token 填 Cloudflare API Token。",
            isFree = true
        ),
        ProviderConfig(
            id = "cohere",
            displayName = "Cohere（免费层）",
            baseUrl = "https://api.cohere.com/compatibility/v1",
            apiKey = "",
            model = "command-a-03-2025",
            note = "Cohere 试用 Key：每月 1000 次调用、20 次/分钟。注册领取 trial key，走 OpenAI 兼容端点。",
            isFree = true
        ),
        ProviderConfig(
            id = "nvidia_nim",
            displayName = "NVIDIA NIM（免费试用）",
            baseUrl = "https://integrate.api.nvidia.com/v1",
            apiKey = "",
            model = "meta/llama-3.3-70b-instruct",
            note = "NVIDIA NIM：免费限速率的 trial endpoints，约 40 RPM，含 GLM、Mistral、Nemotron 等开放模型。需注册。",
            isFree = true
        ),
        ProviderConfig(
            id = "modelscope",
            displayName = "魔搭 ModelScope（免费额度）",
            baseUrl = "https://api-inference.modelscope.cn/v1",
            apiKey = "",
            model = "Qwen/Qwen3-8B",
            note = "阿里魔搭社区模型推理 API：实名认证后提供免费调用额度，OpenAI 兼容接口。",
            isFree = true
        ),
        ProviderConfig(
            id = "zai_glm",
            displayName = "Z.AI / GLM（免费模型）",
            baseUrl = "https://api.z.ai/api/paas/v4",
            apiKey = "",
            model = "glm-4.7-flash",
            note = "Z.AI 国际平台提供 GLM 免费 Flash 模型，约 1000 次/天。注册领取 Key。",
            isFree = true
        )
    )

    /**
     * 免费额度中支持工具调用（function calling）的模型，供 Agent 使用。
     * 这些模型在 Zen 网关中 cost.price = 0，且 capabilities.tools.supported = true。
     */
    val ZEN_TOOL_MODELS = listOf(
        "big-pickle", "mimo-v2.6-flash-free", "deepseek-v4.1-flash-free",
        "iceman-free", "nemotron-3.5-super-vl-free", "nemotron-3.5-lightning-free",
        "hy4-flash-free", "flint-v1.1-free"
    )

    /** 免费说明文案，供设置页展示 */
    const val DISCLAIMER =
        "OpenCode Zen 为官方公开免密网关（Bearer public），无需注册绑卡；无传统 token 计费，但按 session 限速，" +
        "触发 429 后自动退避、下轮恢复。其余为各厂商官网正规免费额度/免费模型，需自行注册领取 Key。" +
        "OuA.c 仅做统一调用与额度耗尽自动切换，请遵守各平台条款，勿用于绕过计费或违规用途。"

}

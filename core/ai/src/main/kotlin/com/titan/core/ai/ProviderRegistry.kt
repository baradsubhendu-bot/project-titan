package com.titan.core.ai

enum class CostTier {
    FREE_TIER,
    PAID,
    LOCAL_FREE,
    BYO_ENDPOINT,
}

enum class ApiDialect {
    GEMINI,
    OPENAI_COMPATIBLE,
    ANTHROPIC,
    LOCAL,
}

data class AiProviderSpec(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val costTier: CostTier,
    val costNote: String,
    val dialect: ApiDialect,
    val keyHelpUrl: String,
    val requiresApiKey: Boolean = true,
    val supportsVision: Boolean = false,
)

/**
 * Extensible registry of supported AI providers.
 * New providers can be added here without redesigning the rest of PROJECT TITAN.
 */
object ProviderRegistry {
    val providers: List<AiProviderSpec> = listOf(
        AiProviderSpec(
            id = "gemini",
            displayName = "Google Gemini",
            defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
            defaultModel = "gemini-2.0-flash",
            suggestedModels = listOf("gemini-2.0-flash", "gemini-2.5-flash", "gemini-1.5-pro"),
            costTier = CostTier.FREE_TIER,
            costNote = "Has a rate-limited free tier; paid tier billed by usage. Free tier may improve Google products.",
            dialect = ApiDialect.GEMINI,
            keyHelpUrl = "https://aistudio.google.com/apikey",
            supportsVision = true,
        ),
        AiProviderSpec(
            id = "openrouter",
            displayName = "OpenRouter",
            defaultBaseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
            suggestedModels = listOf("meta-llama/llama-3.3-70b-instruct:free", "google/gemini-2.0-flash-exp:free", "anthropic/claude-3.5-sonnet"),
            costTier = CostTier.FREE_TIER,
            costNote = "Selected ':free' models are free with limits; other models are paid per token.",
            dialect = ApiDialect.OPENAI_COMPATIBLE,
            keyHelpUrl = "https://openrouter.ai/settings/keys",
            supportsVision = true,
        ),
        AiProviderSpec(
            id = "groq",
            displayName = "Groq",
            defaultBaseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "llama-3.3-70b-versatile",
            suggestedModels = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "mixtral-8x7b-32768"),
            costTier = CostTier.FREE_TIER,
            costNote = "Offers a fast rate-limited free tier; higher quotas are paid.",
            dialect = ApiDialect.OPENAI_COMPATIBLE,
            keyHelpUrl = "https://console.groq.com/keys",
        ),
        AiProviderSpec(
            id = "nvidia",
            displayName = "NVIDIA NIM",
            defaultBaseUrl = "https://integrate.api.nvidia.com/v1",
            defaultModel = "nvidia/llama-3.1-nemotron-70b-instruct",
            suggestedModels = listOf("nvidia/llama-3.1-nemotron-70b-instruct", "meta/llama-3.1-8b-instruct"),
            costTier = CostTier.FREE_TIER,
            costNote = "NVIDIA Developer API includes rate-limited free credits.",
            dialect = ApiDialect.OPENAI_COMPATIBLE,
            keyHelpUrl = "https://build.nvidia.com",
        ),
        AiProviderSpec(
            id = "openai",
            displayName = "OpenAI (ChatGPT)",
            defaultBaseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            suggestedModels = listOf("gpt-4o-mini", "gpt-4o"),
            costTier = CostTier.PAID,
            costNote = "Paid API billed by OpenAI usage. Disabled until you explicitly approve the cost warning.",
            dialect = ApiDialect.OPENAI_COMPATIBLE,
            keyHelpUrl = "https://platform.openai.com/api-keys",
            supportsVision = true,
        ),
        AiProviderSpec(
            id = "anthropic",
            displayName = "Anthropic (Claude)",
            defaultBaseUrl = "https://api.anthropic.com/v1",
            defaultModel = "claude-3-5-sonnet-latest",
            suggestedModels = listOf("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest"),
            costTier = CostTier.PAID,
            costNote = "Paid API billed by Anthropic usage. Disabled until you explicitly approve the cost warning.",
            dialect = ApiDialect.ANTHROPIC,
            keyHelpUrl = "https://console.anthropic.com/settings/keys",
            supportsVision = true,
        ),
        AiProviderSpec(
            id = "ollama",
            displayName = "Ollama / Local PC Endpoint",
            defaultBaseUrl = "http://127.0.0.1:11434/v1",
            defaultModel = "qwen3.5:2b",
            suggestedModels = listOf("qwen3.5:2b", "gemma3:4b", "llama3.2:3b"),
            costTier = CostTier.BYO_ENDPOINT,
            costNote = "Connects to your own Ollama or compatible server (e.g., over Tailscale).",
            dialect = ApiDialect.OPENAI_COMPATIBLE,
            keyHelpUrl = "https://ollama.com/download",
            requiresApiKey = false,
        ),
        AiProviderSpec(
            id = "custom_openai",
            displayName = "Custom OpenAI-Compatible API",
            defaultBaseUrl = "",
            defaultModel = "",
            suggestedModels = emptyList(),
            costTier = CostTier.BYO_ENDPOINT,
            costNote = "Any server implementing /v1/chat/completions.",
            dialect = ApiDialect.OPENAI_COMPATIBLE,
            keyHelpUrl = "",
            requiresApiKey = false,
        ),
        AiProviderSpec(
            id = "local_device",
            displayName = "On-Device Offline AI",
            defaultBaseUrl = "local://device",
            defaultModel = "gemma-2b-q4",
            suggestedModels = listOf("gemma-2b-q4", "qwen-1.5b-q4"),
            costTier = CostTier.LOCAL_FREE,
            costNote = "Runs locally with no internet when a compatible model is downloaded (6 GB+ RAM recommended).",
            dialect = ApiDialect.LOCAL,
            keyHelpUrl = "",
            requiresApiKey = false,
        ),
    )

    fun byId(id: String): AiProviderSpec? = providers.firstOrNull { it.id == id }
}

data class LocalModelSpec(
    val id: String,
    val displayName: String,
    val sizeGb: Double,
    val minRamGb: Int,
    val minFreeStorageGb: Double,
    val supportsVision: Boolean,
    val description: String,
)

data class HardwareCompatibility(
    val compatible: Boolean,
    val warnings: List<String>,
)

/** Hardware, storage, and Wi-Fi guards for offline model downloads. */
object OfflineModelManager {
    val catalog: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "qwen-1.5b-q4",
            displayName = "Qwen 1.5B (Compact Q4)",
            sizeGb = 1.1,
            minRamGb = 4,
            minFreeStorageGb = 2.5,
            supportsVision = false,
            description = "Lightweight text assistant for mid-range phones.",
        ),
        LocalModelSpec(
            id = "gemma-4-e2b-q4",
            displayName = "Gemma 4 E2B (Q4)",
            sizeGb = 2.5,
            minRamGb = 6,
            minFreeStorageGb = 4.5,
            supportsVision = true,
            description = "Private offline chat + image understanding. Requires 6 GB+ RAM.",
        ),
        LocalModelSpec(
            id = "llama-3.2-3b-q4",
            displayName = "Llama 3.2 3B (Q4)",
            sizeGb = 2.0,
            minRamGb = 6,
            minFreeStorageGb = 4.0,
            supportsVision = false,
            description = "Balanced reasoning and summarization offline.",
        ),
    )

    fun checkCompatibility(
        spec: LocalModelSpec,
        totalRamGb: Double,
        freeStorageGb: Double,
        onWifi: Boolean,
    ): HardwareCompatibility {
        val warnings = mutableListOf<String>()
        if (totalRamGb < spec.minRamGb) {
            warnings.add("Needs ~${spec.minRamGb} GB RAM; this device has ${"%.1f".format(totalRamGb)} GB. It may run slowly or crash.")
        }
        if (freeStorageGb < spec.minFreeStorageGb) {
            warnings.add("Needs ${spec.minFreeStorageGb} GB free storage; only ${"%.1f".format(freeStorageGb)} GB is free.")
        }
        if (!onWifi) {
            warnings.add("Not on Wi-Fi. Large ${spec.sizeGb} GB download is paused to protect mobile data.")
        }
        val hardBlock = freeStorageGb < spec.sizeGb || totalRamGb < 3.0 || !onWifi
        return HardwareCompatibility(compatible = !hardBlock, warnings = warnings)
    }
}

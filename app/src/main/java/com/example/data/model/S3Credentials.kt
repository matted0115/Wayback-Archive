package com.example.data.model

data class S3Credentials(
    val accessKey: String = "",
    val secretKey: String = ""
) {
    val isConfigured: Boolean
        get() = accessKey.isNotBlank() && secretKey.isNotBlank()

    val hasValidFormat: Boolean
        get() = isValidKeyToken(accessKey) && isValidKeyToken(secretKey)

    val maskedAccessKey: String
        get() {
            val trimmed = accessKey.trim()
            return when {
                trimmed.isEmpty() -> ""
                trimmed.length <= 6 -> "••••••"
                else -> "${trimmed.take(3)}••••${trimmed.takeLast(3)}"
            }
        }

    fun toAuthorizationHeader(): String = "LOW ${accessKey.trim()}:${secretKey.trim()}"

    companion object {
        private val KEY_TOKEN_REGEX = Regex("^[A-Za-z0-9_\\-]{8,128}$")

        fun isValidKeyToken(value: String): Boolean {
            val trimmed = value.trim()
            return trimmed.isNotEmpty() && KEY_TOKEN_REGEX.matches(trimmed)
        }
    }
}

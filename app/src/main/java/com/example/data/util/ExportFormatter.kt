package com.example.data.util

import com.example.data.local.ArchiveItemEntity
import com.example.data.model.ArchiveStatus
import com.example.data.network.Spn2ApiClient

object ExportFormatter {

    fun toCsv(items: List<ArchiveItemEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("status,original_url,snapshot_url,screenshot_url,timestamp,error_message")
        items.forEach { item ->
            val resolvedScreenshot = Spn2ApiClient.resolveScreenshotUrl(
                rawScreenshot = item.screenshotUrl,
                timestamp = item.timestamp,
                originalUrl = item.originalUrl
            ).orEmpty()
            sb.append(csvEscape(item.status.name))
            sb.append(',')
            sb.append(csvEscape(item.originalUrl))
            sb.append(',')
            sb.append(csvEscape(item.snapshotUrl.orEmpty()))
            sb.append(',')
            sb.append(csvEscape(resolvedScreenshot))
            sb.append(',')
            sb.append(csvEscape(item.timestamp.orEmpty()))
            sb.append(',')
            sb.appendLine(csvEscape(item.errorMessage.orEmpty()))
        }
        return sb.toString()
    }

    fun toPlainText(items: List<ArchiveItemEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("# Wayback Batch Export")
        sb.appendLine("# Total: ${items.size} | Archived: ${items.count { it.status == ArchiveStatus.ARCHIVED }} | Failed: ${items.count { it.status == ArchiveStatus.FAILED }}")
        sb.appendLine()
        items.forEach { item ->
            when (item.status) {
                ArchiveStatus.ARCHIVED -> {
                    val resolvedScreenshot = Spn2ApiClient.resolveScreenshotUrl(
                        rawScreenshot = item.screenshotUrl,
                        timestamp = item.timestamp,
                        originalUrl = item.originalUrl
                    )
                    sb.appendLine("[ARCHIVED] ${item.originalUrl}")
                    sb.appendLine("  Snapshot:   ${item.snapshotUrl.orEmpty()}")
                    if (!resolvedScreenshot.isNullOrBlank()) {
                        sb.appendLine("  Screenshot: $resolvedScreenshot")
                    }
                }
                ArchiveStatus.FAILED -> {
                    sb.appendLine("[FAILED]   ${item.originalUrl}")
                    if (!item.errorMessage.isNullOrBlank()) {
                        sb.appendLine("  Reason:   ${item.errorMessage}")
                    }
                }
                else -> {
                    sb.appendLine("[${item.status.name}] ${item.originalUrl}")
                }
            }
        }
        return sb.toString()
    }

    private fun csvEscape(raw: String): String {
        val trimmed = raw.replace("\r", " ").replace("\n", " ")
        // Neutralize spreadsheet formula triggers on untrusted URLs/error strings
        val safe = if (trimmed.firstOrNull() in setOf('=', '+', '-', '@')) {
            "'$trimmed"
        } else {
            trimmed
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}

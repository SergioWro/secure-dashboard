package com.thread.core

/** SRD 3.1 and AC-01: a record needs at least one meaningful content item. */
object EventRules {
    fun hasMeaningfulContent(title: String?, description: String?, attachmentCount: Int = 0): Boolean =
        !title.isNullOrBlank() || !description.isNullOrBlank() || attachmentCount > 0

    /** Trims and collapses inner whitespace; returns null for blank names. */
    fun normalizeName(name: String): String? =
        name.trim().replace(Regex("""\s+"""), " ").takeIf { it.isNotEmpty() }

    /** Days a soft-deleted event stays recoverable before it is purged (SRD 10.3). */
    const val TRASH_RETENTION_DAYS = 30L
}

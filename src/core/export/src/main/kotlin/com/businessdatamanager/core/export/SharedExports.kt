package com.businessdatamanager.core.export

import com.businessdatamanager.core.data.ExportLogStore
import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.share.ShareMessage
import com.businessdatamanager.core.share.ShareTexts
import com.businessdatamanager.core.share.SharedFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns a finished export into a file for sharing and writes its one export-log entry with the first target
 * (`claude/features/export.md`, *Export log*); later targets point to the same entry.
 */
@Singleton
class SharedExports(private val texts: ShareTexts, private val log: suspend (ExportedFile, ShareTarget) -> String) {
    @Inject
    constructor(texts: ShareTexts, log: ExportLogStore) : this(
        texts,
        { file, target -> log.add(file.format, file.recordCount, target, file.isEncrypted) }
    )

    private var logged: Pair<ExportedFile, String>? = null

    /**
     * @param subject the user's email subject; `null` = the localized default
     * @param recipient the user's default email recipient
     */
    fun shared(exported: ExportedFile, subject: String?, recipient: String?): SharedFile {
        val options = exported.options
        val language = options.texts.locale
        return SharedFile(
            file = exported.file,
            mimeType = exported.mimeType,
            kind = SharedItemKind.EXPORT,
            isEncrypted = exported.isEncrypted,
            message = ShareMessage(
                subject = subject ?: texts.subject(
                    locale = language,
                    formatting = (options.region as? ExportRegion.Localized)?.locale,
                    date = options.createdAt.atZone(options.zone).toLocalDate()
                ),
                body = if (exported.isEncrypted) {
                    null
                } else {
                    texts.body(language, exported.recordCount, exported.format.name)
                },
                recipient = recipient
            ),
            exportId = { target -> entry(exported, target) }
        )
    }

    // The same instance: two exports can be equal, but each has its own entry.
    private suspend fun entry(exported: ExportedFile, target: ShareTarget): String =
        logged?.takeIf { it.first === exported }?.second
            ?: log(exported, target).also { logged = exported to it }
}

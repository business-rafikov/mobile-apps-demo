package com.businessdatamanager.core.model.text

/**
 * A user-facing text as an Android string resource ID from the owning module (`core/l10n` or the domain module).
 * `:core:model` is pure Kotlin, so it carries the ID only; the UI and the exporters resolve it in the right language
 * (claude/main/localization.md §4.4: domain labels are string resource IDs, never literal text).
 */
@JvmInline
value class TextRes(val resId: Int)

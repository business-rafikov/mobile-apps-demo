package com.businessdatamanager.core.model.text

import java.text.Normalizer

/** A name the user typed, trimmed and in Unicode NFC (`claude/main/localization.md` §1). */
fun normalizedName(text: String): String = Normalizer.normalize(text.trim(), Normalizer.Form.NFC)

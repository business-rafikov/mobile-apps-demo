package com.businessdatamanager.core.model.field

import com.businessdatamanager.core.model.field.messenger.MessengerService

/**
 * The closed set of field types. The behaviour of every type (stored value, input, validation, export cell) is
 * specified only in `claude/main/field-types.md`; adding a type is master work (`claude/main/branches.md`).
 *
 * @property messenger the messaging service of a `MSG_*` type, `null` for all other types
 */
enum class FieldType(val messenger: MessengerService? = null) {
    TEXT,
    MULTILINE,
    NUMBER,
    MONEY,
    PERCENT,
    DATE,
    DATETIME,
    CHOICE,
    MULTI_CHOICE,
    BOOLEAN,
    PHONE,
    PHONE_E164,
    EMAIL,
    PHOTO,
    AUDIO,
    QR,
    BARCODE,
    MSG_WHATSAPP(MessengerService.WHATSAPP),
    MSG_TELEGRAM(MessengerService.TELEGRAM),
    MSG_WECHAT(MessengerService.WECHAT),
    MSG_FACEBOOK(MessengerService.FACEBOOK),
    MSG_SNAPCHAT(MessengerService.SNAPCHAT),
    MSG_ZALO(MessengerService.ZALO),
    MSG_LINE(MessengerService.LINE),
    MSG_KAKAOTALK(MessengerService.KAKAOTALK),
    MSG_VIBER(MessengerService.VIBER),
    MSG_DISCORD(MessengerService.DISCORD),
    MSG_SLACK(MessengerService.SLACK),
    MSG_GENERAL(MessengerService.GENERAL)
    ;

    /** `false` for `PHOTO` and `AUDIO`: their files live in `common.db`, linked by `recordId`, not in `domain.db`. */
    val storesValue: Boolean get() = this != PHOTO && this != AUDIO
}

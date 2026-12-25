package com.businessdatamanager.feature.contacts

import androidx.annotation.StringRes
import com.businessdatamanager.core.data.GroupType
import com.businessdatamanager.core.l10n.R

/** The translated label of a group type (`claude/data/common-db.md`, `groups`); also the default groups' names. */
@get:StringRes
val GroupType.label: Int
    get() = when (this) {
        GroupType.SELLERS -> R.string.contacts_group_type_sellers
        GroupType.BUYERS -> R.string.contacts_group_type_buyers
        GroupType.CONTRACTORS -> R.string.contacts_group_type_contractors
        GroupType.WORKERS -> R.string.contacts_group_type_workers
        GroupType.MANAGERS -> R.string.contacts_group_type_managers
        GroupType.DEBTORS -> R.string.contacts_group_type_debtors
        GroupType.CREDITORS -> R.string.contacts_group_type_creditors
        GroupType.CUSTOMERS -> R.string.contacts_group_type_customers
        GroupType.CLIENTS -> R.string.contacts_group_type_clients
        GroupType.SERVICE_PROVIDERS -> R.string.contacts_group_type_service_providers
        GroupType.VENDORS -> R.string.contacts_group_type_vendors
        GroupType.OTHERS -> R.string.contacts_group_type_others
    }

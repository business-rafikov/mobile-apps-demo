package com.businessdatamanager.core.forms

import android.icu.text.Collator
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.data.Category
import com.businessdatamanager.core.data.Contact
import com.businessdatamanager.core.data.Location
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.data.asTree
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.ui.component.MultiChoiceField
import com.businessdatamanager.core.ui.component.SelectionAction
import com.businessdatamanager.core.ui.component.SelectionEntry
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.phone.phoneDefaultRegion
import com.businessdatamanager.core.ui.search.ContactSearch
import com.businessdatamanager.core.ui.search.TextSearch

/**
 * A control of a form that selects related records (`claude/features/capture.md`, *Selecting related records*).
 *
 * @property label the displayed name of the related section (e.g. Categories)
 * @property entries every record that can be chosen, sorted
 */
class RelatedChoice(
    val label: String,
    val entries: List<SelectionEntry>,
    @param:StringRes val noneText: Int,
    @param:StringRes val chooseText: Int
)

/** The chosen records by name, and the button that opens the searchable multiple-choice list. */
@Composable
fun RelatedField(
    choice: RelatedChoice,
    selected: Set<String>,
    enabled: Boolean,
    actions: List<SelectionAction> = emptyList(),
    onChange: (Set<String>) -> Unit
) = MultiChoiceField(
    label = choice.label,
    entries = choice.entries,
    selected = selected,
    noneText = stringResource(choice.noneText),
    chooseText = stringResource(choice.chooseText),
    enabled = enabled,
    actions = actions,
    onChange = onChange
)

/** Every category in tree order, sorted with the locale's collator; a sub-category shows its parent too. */
@Composable
fun categoryChoice(label: String, categories: List<Category>, fold: Boolean): RelatedChoice {
    val locale = formattingLocale()
    val resources = LocalResources.current
    return remember(label, categories, fold, locale, resources) {
        val search = TextSearch(locale, fold)
        val entries = categories.asTree(Collator.getInstance(locale)::compare).map { node ->
            val name = node.category.name
            val shown = node.parent?.let { resources.getString(R.string.categories_path, it.name, name) } ?: name
            SelectionEntry(node.category.id, shown) { search.matches(shown, it) }
        }
        RelatedChoice(label, entries, R.string.categories_item_none, R.string.categories_item_choose)
    }
}

/** Every contact sorted by name, searchable by name and phone number (`claude/features/capture.md`). */
@Composable
fun contactChoice(label: String, contacts: List<Contact>, fold: Boolean, phones: PhoneNumbers): RelatedChoice {
    val locale = formattingLocale()
    return remember(label, contacts, fold, locale, phones) {
        val search = ContactSearch(TextSearch(locale, fold), phones, phoneDefaultRegion(null, locale))
        val entries = contacts.sortedWith(compareBy(Collator.getInstance(locale)::compare) { it.name }).map { contact ->
            SelectionEntry(contact.id, contact.name) { search.matches(contact.name, contact.phone, it) }
        }
        RelatedChoice(label, entries, R.string.contacts_item_none, R.string.contacts_item_choose)
    }
}

/** Every task in the order of the Tasks list, searchable by its description; done tasks can be chosen too. */
@Composable
fun taskChoice(label: String, tasks: List<Task>, fold: Boolean): RelatedChoice {
    val locale = formattingLocale()
    return remember(label, tasks, fold, locale) {
        val search = TextSearch(locale, fold)
        val entries = tasks.map {
            SelectionEntry(it.id, it.description) { text -> search.matches(it.description, text) }
        }
        RelatedChoice(label, entries, R.string.form_value_not_set, R.string.tasks_item_choose)
    }
}

/** Every location sorted by name. */
@Composable
fun locationChoice(label: String, locations: List<Location>, fold: Boolean): RelatedChoice {
    val locale = formattingLocale()
    return remember(label, locations, fold, locale) {
        val search = TextSearch(locale, fold)
        val entries = locations.sortedWith(compareBy(Collator.getInstance(locale)::compare) { it.name })
            .map { SelectionEntry(it.id, it.name) { text -> search.matches(it.name, text) } }
        RelatedChoice(label, entries, R.string.form_value_not_set, R.string.locations_item_choose)
    }
}

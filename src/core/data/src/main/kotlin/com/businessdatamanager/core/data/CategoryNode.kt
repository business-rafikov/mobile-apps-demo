package com.businessdatamanager.core.data

/** A category in tree order, with its parent for a sub-category (`claude/data/common-db.md`, `categories`). */
data class CategoryNode(val category: Category, val parent: Category?) {
    val isTopLevel: Boolean get() = parent == null
}

/**
 * The categories in tree order: each top-level category followed by its sub-categories, both levels sorted by name
 * with [compare] (the locale collator, `claude/main/localization.md` §5). A sub-category whose parent is missing is
 * listed at the top level.
 */
fun List<Category>.asTree(compare: Comparator<String>): List<CategoryNode> {
    val byId = associateBy { it.id }
    val byName = compareBy(compare) { category: Category -> category.name }
    val children = filter { it.parentId != null && it.parentId in byId }.groupBy { it.parentId }
    return filter { it.parentId == null || it.parentId !in byId }.sortedWith(byName).flatMap { top ->
        listOf(CategoryNode(top, null)) +
            children[top.id].orEmpty().sortedWith(byName).map { CategoryNode(it, top) }
    }
}

package com.businessdatamanager.core.model.domain

/** The domain's own sections and settings. */
internal object ExtensionChecks {
    private val ID = Regex("[a-z][a-z0-9_]{0,63}")

    fun problems(config: DomainConfig): List<ConfigProblem> {
        val sections = config.sections.map { it.id }
        val settings = config.settings?.settings.orEmpty()
        val choices = settings.filterIsInstance<DomainSetting.Choice>()
        return (sections + settings.map { it.id }).filterNot(ID::matches)
            .map { ConfigProblem(ConfigProblemCode.INVALID_EXTENSION_ID, it) } +
            dupes(sections).map { ConfigProblem(ConfigProblemCode.DUPLICATE_SECTION_ID, it) } +
            dupes(settings.map { it.id }).map { ConfigProblem(ConfigProblemCode.DUPLICATE_SETTING_ID, it) } +
            choices.flatMap { setting ->
                dupes(setting.options.map { it.key })
                    .map { ConfigProblem(ConfigProblemCode.DUPLICATE_OPTION_KEY, "${setting.id}.$it") }
            } +
            choices.filter { setting -> setting.options.none { it.key == setting.default } }
                .map { ConfigProblem(ConfigProblemCode.SETTING_DEFAULT_NOT_AN_OPTION, it.id) }
    }

    private fun dupes(ids: List<String>) = ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
}

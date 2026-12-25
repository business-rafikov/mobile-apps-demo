package com.businessdatamanager.feature.tasks

import com.businessdatamanager.core.data.CommonLimits
import com.businessdatamanager.core.data.Task
import com.businessdatamanager.core.data.TaskInput
import com.businessdatamanager.core.data.TaskSeverity
import com.businessdatamanager.core.data.TaskType
import com.businessdatamanager.core.forms.RecordFormFields
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.field.ChoiceOptions
import com.businessdatamanager.core.model.field.FieldConstraints
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.ui.form.FieldInput
import java.math.BigDecimal

/** The task form as generated form fields (`claude/features/tasks.md`, *Task form*). */
internal object TaskFields {
    private val DESCRIPTION = FieldId("description")
    private val DETAILS = FieldId("details")
    private val SEVERITY = FieldId("severity")
    private val TYPE = FieldId("type")
    private val DEADLINE = FieldId("deadline")
    private val COST = FieldId("cost")
    val DONE = FieldId("done")

    /** The named lists of the form besides its fields. */
    const val ASSIGNEE = "assignee"
    const val CONTACTS = "contacts"
    const val ITEMS = "items"

    /** Done stands before the deadline in an export. */
    private const val DONE_POSITION = 4

    val deadline = FieldDefinition(DEADLINE, TextRes(R.string.tasks_deadline_label), FieldType.DATETIME)

    /** The fields the generated form shows; Done has a check box of its own. */
    val shown = listOf(
        FieldDefinition(
            id = DESCRIPTION,
            label = TextRes(R.string.tasks_description_label),
            type = FieldType.TEXT,
            required = true,
            constraints = FieldConstraints(maxLength = CommonLimits.TASK_DESCRIPTION)
        ),
        FieldDefinition(
            id = DETAILS,
            label = TextRes(R.string.tasks_details_label),
            type = FieldType.MULTILINE,
            constraints = FieldConstraints(maxLength = CommonLimits.LONG_TEXT)
        ),
        FieldDefinition(
            id = TYPE,
            label = TextRes(R.string.contacts_group_type_label),
            type = FieldType.CHOICE,
            required = true,
            options = ChoiceOptions.Declared(TaskType.entries.map { ChoiceOption(it.key, TextRes(it.label)) })
        ),
        FieldDefinition(
            id = SEVERITY,
            label = TextRes(R.string.tasks_severity_label),
            type = FieldType.CHOICE,
            required = true,
            options = ChoiceOptions.Declared(TaskSeverity.entries.map { ChoiceOption(it.key, TextRes(it.label)) })
        ),
        deadline,
        FieldDefinition(
            id = COST,
            label = TextRes(R.string.tasks_cost_label),
            type = FieldType.MONEY,
            constraints = FieldConstraints(min = BigDecimal.ZERO)
        )
    )

    val form = RecordFormFields(
        all = shown + FieldDefinition(DONE, TextRes(R.string.tasks_done_label), FieldType.BOOLEAN),
        initial = mapOf(
            TYPE to FieldInput.Choice(TaskType.TASK.key),
            SEVERITY to FieldInput.Choice(TaskSeverity.STANDARD.key)
        )
    )

    /** The fields in the order of an export. */
    val exported = shown.take(DONE_POSITION) + form.all.last() + shown.drop(DONE_POSITION)

    fun values(task: Task): RecordValues = buildMap {
        put(DESCRIPTION, FieldValue.Text.of(task.description))
        task.details?.let { put(DETAILS, FieldValue.Text.of(it)) }
        put(TYPE, FieldValue.Choice(task.type.key))
        put(SEVERITY, FieldValue.Choice(task.severity.key))
        task.deadlineAt?.let { put(DEADLINE, FieldValue.DateTime(it)) }
        task.cost?.let { put(COST, FieldValue.Decimal(it)) }
        put(DONE, FieldValue.Bool(task.isDone))
    }

    fun input(values: RecordValues, assigneeId: String?) = TaskInput(
        description = (values[DESCRIPTION] as FieldValue.Text).value.trim(),
        details = (values[DETAILS] as? FieldValue.Text)?.value,
        type = TaskType.fromKey((values[TYPE] as FieldValue.Choice).key),
        severity = TaskSeverity.fromKey((values[SEVERITY] as FieldValue.Choice).key),
        assigneeId = assigneeId,
        deadlineAt = (values[DEADLINE] as? FieldValue.DateTime)?.value,
        cost = (values[COST] as? FieldValue.Decimal)?.value,
        isDone = (values[DONE] as? FieldValue.Bool)?.value ?: false
    )
}

internal val TaskType.label: Int
    get() = when (this) {
        TaskType.TASK -> R.string.tasks_type_task
        TaskType.ISSUE -> R.string.tasks_type_issue
    }

internal val TaskSeverity.label: Int
    get() = when (this) {
        TaskSeverity.STANDARD -> R.string.tasks_severity_standard
        TaskSeverity.IMPORTANT -> R.string.tasks_severity_important
        TaskSeverity.CRITICAL -> R.string.tasks_severity_critical
    }

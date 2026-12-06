package com.december172.daytiles.domain.model

data class DayContent(
    val journal: JournalPreview? = null,
    val tasks: List<TaskPreview> = emptyList(),
    val stickers: List<StickerPreview> = emptyList(),
)

data class JournalPreview(
    val id: String,
    val text: String,
)

data class TaskPreview(
    val id: String,
    val title: String,
    val isCompleted: Boolean,
    val importance: Int = 0,
    val urgency: Int = 0,
    val prioritySet: Boolean = false,
)

data class StickerPreview(
    val id: String,
    val kind: String,
    val source: String,
    val displayName: String,
)

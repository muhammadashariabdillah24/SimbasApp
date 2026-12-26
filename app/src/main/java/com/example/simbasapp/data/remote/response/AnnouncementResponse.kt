package com.example.simbasapp.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AnnouncementItem(
    @SerialName("id") val id: String,
    @SerialName("title") val title: String,
    @SerialName("content") val content: String,
    @SerialName("category") val category: String = "UMUM",
    @SerialName("is_pinned") val isPinned: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_by") val createdBy: String = "",
    @SerialName("author_name") val authorName: String = "",
    @SerialName("author_role") val authorRole: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

fun announcementCategoryLabel(category: String): String {
    return when (category.uppercase()) {
        "PENTING" -> "Penting"
        "HR_KEBIJAKAN" -> "Kebijakan HR"
        "ACARA" -> "Acara"
        else -> "Umum"
    }
}

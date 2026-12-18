package com.example.simbasapp.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfileDto(
    @SerialName("id") val id: String,
    @SerialName("employee_code") val employeeCode: String? = null,
    @SerialName("name") val name: String,
    @SerialName("email") val email: String,
    @SerialName("department") val department: String,
    @SerialName("role") val role: String,
    @SerialName("avatar_url") val avatarUrl: String? = null
)

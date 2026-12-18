package com.example.simbasapp.data.model

data class UserModel(
    val userId: String,
    val name: String,
    val email: String,
    val department: String,
    val role: String, // "EMPLOYEE", "MANAGER", atau "HR"
    val token: String,
    val avatarUrl: String? = null,
    val isLogin: Boolean = false
) {
    val canApproveLeave: Boolean
        get() = role.equals("MANAGER", ignoreCase = true) || role.equals("HR", ignoreCase = true)

    companion object {
        fun loggedOut(): UserModel = UserModel(
            userId = "",
            name = "",
            email = "",
            department = "",
            role = "EMPLOYEE",
            token = "",
            avatarUrl = null,
            isLogin = false
        )
    }
}

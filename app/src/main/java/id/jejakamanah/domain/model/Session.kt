package id.jejakamanah.domain.model

import kotlinx.serialization.Serializable

enum class Role { SUPER_ADMIN, FIELD_TEAM, TREASURER }

/** Data user dari /auth/me yang dipakai aplikasi. Disimpan agar bisa dibuka tanpa sinyal. */
@Serializable
data class Me(
    val id: String,
    val fullName: String,
    val nickname: String? = null,
    val phone: String,
    val role: Role,
    val activeMode: Role? = null,
    val mustChangePassword: Boolean,
    val modeRequired: Boolean,
    val totpEnabled: Boolean,
    val permissions: List<String>,
) {
    /** Role yang menentukan menu: SA memakai mode perannya di HP (BR-32). */
    val effectiveRole: Role? get() = if (role == Role.SUPER_ADMIN) activeMode else role
    val displayName: String get() = nickname?.takeIf { it.isNotBlank() } ?: fullName
    fun can(p: String) = p in permissions
}

fun roleLabel(r: Role?) = when (r) {
    Role.SUPER_ADMIN -> "Super admin"
    Role.FIELD_TEAM -> "Tim lapangan"
    Role.TREASURER -> "Bendahara"
    null -> "-"
}

fun initials(name: String) = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

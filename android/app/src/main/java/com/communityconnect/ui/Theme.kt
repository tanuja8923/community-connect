package com.communityconnect.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

private val Student = lightColorScheme(
    primary = Color(0xFF1565C0), primaryContainer = Color(0xFFD6E4FF),
    background = Color(0xFFF7F9FF), surface = Color.White
)
private val Faculty = lightColorScheme(
    primary = Color(0xFF00796B), primaryContainer = Color(0xFFC8F0E5),
    background = Color(0xFFF4FBF8), surface = Color.White
)
private val Admin = lightColorScheme(
    primary = Color(0xFF37306B), primaryContainer = Color(0xFFFFE3A8),
    background = Color(0xFFF8F7FC), surface = Color.White
)

private val base = Typography()
private val AppType = base.copy(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold)
)

@Composable
fun AppTheme(role: String, content: @Composable () -> Unit) {
    val colors = when (role) {
        "FACULTY" -> Faculty
        "ADMIN" -> Admin
        else -> Student
    }
    MaterialTheme(colorScheme = colors, typography = AppType, content = content)
}

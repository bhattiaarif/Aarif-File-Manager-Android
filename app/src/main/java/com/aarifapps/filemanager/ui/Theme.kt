package com.aarifapps.filemanager.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ocean = Color(0xFF0277BD)

private val Light = lightColorScheme(
    primary = Ocean,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4EAF7),
    onPrimaryContainer = Color(0xFF01395B),
    secondary = Color(0xFF50606F),
    background = Color(0xFFF7F9FB),
    surface = Color.White,
    surfaceVariant = Color(0xFFEDF1F5),
    surfaceContainer = Color(0xFFF1F4F7),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7CC8F2),
    onPrimary = Color(0xFF00344F),
    primaryContainer = Color(0xFF004C70),
    onPrimaryContainer = Color(0xFFCDE6F6),
    background = Color(0xFF111417),
    surface = Color(0xFF15191C),
)

@Composable
fun AarifTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

val OceanDark = Color(0xFF01579B)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun aarifBarColors(selection: Boolean = false) = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
    containerColor = if (selection) OceanDark else Ocean,
    titleContentColor = Color.White,
    navigationIconContentColor = Color.White,
    actionIconContentColor = Color.White,
)

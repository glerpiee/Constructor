package com.bot.telegram.constructor.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.bot.telegram.constructor.resources.Res
import com.bot.telegram.constructor.resources.google_sans_bold
import com.bot.telegram.constructor.resources.google_sans_italic
import com.bot.telegram.constructor.resources.google_sans_medium
import com.bot.telegram.constructor.resources.google_sans_regular
import org.jetbrains.compose.resources.Font

/** Brand font family: Google Sans is used everywhere across the app. */
@Composable
fun botFontFamily(): FontFamily = FontFamily(
    Font(Res.font.google_sans_regular, FontWeight.Normal, FontStyle.Normal),
    Font(Res.font.google_sans_medium, FontWeight.Medium, FontStyle.Normal),
    Font(Res.font.google_sans_bold, FontWeight.SemiBold, FontStyle.Normal),
    Font(Res.font.google_sans_bold, FontWeight.Bold, FontStyle.Normal),
    Font(Res.font.google_sans_italic, FontWeight.Normal, FontStyle.Italic),
)

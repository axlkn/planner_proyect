package com.example.planner.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.example.planner.R

/**
 * Tipografía de la app.
 *
 * - Títulos, etiquetas y botones: **Nunito** (Google Fonts, paquete "Nunito"),
 *   una sans humanista redondeada y amigable. Se carga con fuentes descargables
 *   de Compose a través del proveedor de Google Fonts del dispositivo.
 * - Cuerpo de texto: sans-serif estándar del sistema (`FontFamily.SansSerif`),
 *   legible y sin rasgos geométricos ni condensados.
 *
 * Se sobreescriben los estilos estándar de Material 3 (no se inventan nombres
 * nuevos) para que todos los componentes los hereden automáticamente.
 */
private val FuenteTitulos = GoogleFont("Nunito")

private val ProveedorGoogleFonts = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

private val FamiliaTitulos = FontFamily(
    Font(googleFont = FuenteTitulos, fontProvider = ProveedorGoogleFonts, weight = FontWeight.Normal),
    Font(googleFont = FuenteTitulos, fontProvider = ProveedorGoogleFonts, weight = FontWeight.Medium),
    Font(googleFont = FuenteTitulos, fontProvider = ProveedorGoogleFonts, weight = FontWeight.SemiBold),
    Font(googleFont = FuenteTitulos, fontProvider = ProveedorGoogleFonts, weight = FontWeight.Bold)
)

private val FamiliaCuerpo = FontFamily.SansSerif

val Typography = Typography(
    // --------------------------------------------------------------- Display
    displayLarge = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.Bold,
        fontSize = 52.sp,
        lineHeight = 60.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 52.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),

    // --------------------------------------------------------------- Headline
    headlineLarge = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),

    // ------------------------------------------------------------------ Title
    titleLarge = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),

    // ------------------------------------------------------------------- Body
    bodyLarge = TextStyle(
        fontFamily = FamiliaCuerpo,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FamiliaCuerpo,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.15.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FamiliaCuerpo,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp
    ),

    // ------------------------------------------------------------------ Label
    labelLarge = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FamiliaTitulos,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    )
)

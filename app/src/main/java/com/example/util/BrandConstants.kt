package com.example.util

import androidx.compose.ui.graphics.Color

object BrandConstants {
    const val APP_NAME = "Paperly"
    const val TAGLINE = "Every document, made simple."
    const val MADE_IN_KARNATAKA = "Made in Karnataka"
    const val KANNADA_TEXT = "ಕರ್ನಾಟಕದಲ್ಲಿ ತಯಾರಿಸಲಾಗಿದೆ"
    const val BY_KANNADIGA = "with ❤️ by a Kannadiga"
    const val MADE_IN_INDIA_TITLE = "Made in India 🇮🇳"
    const val SLOGAN = "Proud to be Indian"
    const val MADE_IN_INDIA_SUBTITLE = "Built with pride in Bangalore, Karnataka."

    // Karnataka Flag Colors
    val KarnatakaYellow = Color(0xFFFDE047)
    val KarnatakaRed = Color(0xFFDC2626)

    // India Tricolour Flag Colors
    val IndiaSaffron = Color(0xFFFF9933)
    val IndiaWhite = Color(0xFFFFFFFF)
    val IndiaGreen = Color(0xFF138808)
    val AshokaNavy = Color(0xFF000080)

    // Splash Orbiting File Badge Colors
    val BadgeXlsGreen = Color(0xFF1E7E48)
    val BadgePdfOrange = Color(0xFFC4501B)
    val BadgePptRed = Color(0xFFD93829)
    val BadgeDocBlue = Color(0xFF2563EB)

    // Central Watermark Branding (Defined once, reused across Scanner, Page Composer & Previews)
    const val WATERMARK_TEXT = "Made in Paperly"
    const val WATERMARK_ORANGE_HEX = "#C4501B"
    const val WATERMARK_INK_HEX = "#1F1A17"
    val WATERMARK_SVG_LOGO = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
          <rect x="2" y="2" width="60" height="60" rx="16" fill="#C4501B"/>
          <path d="M18 14 H40 L48 22 V50 H18 Z" fill="#FFFFFF"/>
          <path d="M40 14 L48 22 H40 Z" fill="#F2CFC0"/>
          <rect x="23" y="29" width="18" height="3" rx="1.5" fill="#C4501B"/>
          <rect x="23" y="36" width="14" height="3" rx="1.5" fill="#C4501B"/>
          <rect x="23" y="43" width="11" height="3" rx="1.5" fill="#C4501B"/>
          <path d="M49 11 L50.8 15.2 L55 17 L50.8 18.8 L49 23 L47.2 18.8 L43 17 L47.2 15.2 Z" fill="#FFFFFF"/>
        </svg>
    """.trim()
}

package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Brand Palette (LUMEN Brand & Interface Design Reference)
val LumenMatteOrange = Color(0xFFC8733F)
val LumenMatteOrangeDarkened = Color(0xFFA8592A) // Accessible small-text accent if needed on cream
val LumenCream = Color(0xFFF6EDE3)
val LumenCharcoal = Color(0xFF171615)
val LumenPaper = Color(0xFFFFFFFF)

// Neutral light surface scale (LumenCream stays as ink on dark surfaces and in the logo)
val CreamLowest = Color(0xFFFFFFFF)
val CreamLow = Color(0xFFF4F4F5)
val CreamSurface = Color(0xFFEEEEF0)
val CreamHigh = Color(0xFFE7E7EA)
val CreamHighest = Color(0xFFDFDFE3)

// Deep Charcoal Dark Surface Scale (derived strictly from #171615)
val CharcoalLowest = Color(0xFF121110)
val CharcoalLow = Color(0xFF1E1C1A)
val CharcoalSurface = Color(0xFF252320)
val CharcoalHigh = Color(0xFF2E2B28)
val CharcoalHighest = Color(0xFF393531)

// Secondary Text Ink (high WCAG contrast on Cream and Charcoal)
val CharcoalMutedInk = Color(0xFF55555B)
val CreamMutedInk = Color(0xFFC7BCB0)

// Subtle Warm-Toned Hairline Borders & Dividers
val CreamOutline = Color(0xFFC4C4C9)
val CreamOutlineSubtle = Color(0xFFE2E2E6)
val CharcoalOutline = Color(0xFF423E39)
val CharcoalOutlineSubtle = Color(0xFF2C2926)

// Flat Matte Accent Containers (no gradients, neon, or gloss)
val OrangeContainerLight = Color(0xFFECD8C5)
val OrangeContainerDark = Color(0xFF332318)

// Restrained Error Tokens harmonizing with warm editorial surfaces
val ErrorTerracottaLight = Color(0xFFA93828)
val ErrorContainerLight = Color(0xFFF2DCD7)
val ErrorTerracottaDark = Color(0xFFE37464)
val ErrorContainerDark = Color(0xFF381E1A)

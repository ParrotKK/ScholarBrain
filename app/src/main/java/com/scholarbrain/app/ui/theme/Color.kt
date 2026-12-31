package com.scholarbrain.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * OKLCH Perceptually-Uniform Luxury Palette — "French Periwinkle & Velvet Slate"
 * Unified Hue Spine (H = 264°–298°), disciplined low-to-mid chroma, WCAG AA/AAA verified.
 */
object ScholarColors {
    // Tinted Porcelain Neutrals (OKLCH H = 264°, C = 0.006–0.014)
    val Background = Color(0xFFF2F4F9)       // Cool porcelain mist canvas
    val Surface = Color(0xFFFFFFFF)          // Pure gallery white cards
    val InputWell = Color(0xFFEAEDF4)        // Recessed borderless field fill
    val SurfaceSoft = Color(0xFFE0E5EF)      // Subtle muted pill track
    val Border = Color(0xFFD7DBE5)           // Hairline divider (tables/code only)
    val BorderLip = Color(0xFFC8CEDC)

    // Velvet Midnight Dark Anchors (OKLCH H = 264°, C = 0.018–0.030 — tinted, never harsh raw #000)
    val Obsidian = Color(0xFF131720)         // Primary CTA pills & active chips (17.9:1 AAA)
    val ObsidianCard = Color(0xFF1A202E)     // Featured dark bento card & flipped flashcard (16.3:1 AAA)
    val ObsidianSoft = Color(0xFF2B3342)     // Inner circular highlight on dark cards
    val DeepTeal = ObsidianCard              // Harmonized dark anchor alias
    val DeepTealSoft = ObsidianSoft

    // Primary Brand Spine — Dusty French Periwinkle (OKLCH H = 264° -> 274°)
    val Periwinkle = Color(0xFF9CB6EA)       // Silky French periwinkle hero start
    val PeriwinkleLight = Color(0xFFC2CBF1)  // Airy periwinkle-lilac hero highlight
    val PeriwinkleSoft = Color(0xFFDDE6FA)   // Soft tonal card / pulse bar
    val PeriwinkleTint = Color(0xFFE9EFFB)   // Delicate icon tile tint
    val PeriwinkleDeep = Color(0xFF355499)   // High-contrast readable brand ink (7.3:1 AAA)

    // Analogous Secondary — Smoky French Lilac (OKLCH H = 298°, +34° harmonious)
    val Lilac = Color(0xFFDAD2F1)            // Smoky wisteria bento card (12.1:1 AAA with Ink)
    val LilacSoft = Color(0xFFEAE4F8)        // Airy flashcard front tint
    val LilacTint = Color(0xFFF1EEFA)        // Delicate icon tile fill
    val LilacDeep = Color(0xFF584681)        // Crisp readable lilac ink (7.0:1 AAA)
    val Orchid = Lilac
    val OrchidVivid = Lilac
    val OrchidTint = LilacTint
    val OrchidDeep = LilacDeep
    val Lavender = Lilac
    val LavenderTint = LilacTint
    val LavenderDeep = LilacDeep
    val LavenderLip = Color(0xFFC7BCE8)

    // Subtle Warm Cashmere Apricot (OKLCH H = 65°, controlled chroma for schedule/accent only)
    val Apricot = Color(0xFFF0CBA8)
    val ApricotTint = Color(0xFFF9EEE2)
    val ApricotDeep = Color(0xFF7E4B23)      // 6.3:1 AA+
    val Tangerine = Apricot
    val TangerineTint = ApricotTint
    val TangerineDeep = ApricotDeep
    val Honey = Apricot
    val HoneyLip = ApricotDeep
    val HoneyTint = ApricotTint
    val HoneyDeep = ApricotDeep

    // Muted Botanical Sage (OKLCH H = 160°, semantic success & Mochi sprout only)
    val Sage = Color(0xFF8EC0A2)
    val SageTint = Color(0xFFE5F3EB)
    val SageDeep = Color(0xFF295F45)         // 6.5:1 AA+
    val Mint = Sage
    val MintTint = SageTint
    val MintDeep = SageDeep
    val Green = SageDeep
    val GreenLip = SageDeep
    val GreenTint = SageTint
    val GreenDeep = SageDeep

    // Sky & Butter harmonized into tonal neutrals/periwinkle (zero neon yellow/cyan!)
    val Butter = PeriwinkleTint
    val ButterDeep = PeriwinkleDeep
    val IceSky = PeriwinkleSoft
    val Sky = Periwinkle
    val SkyDeep = PeriwinkleDeep
    val SkyTint = PeriwinkleTint
    val SkyLip = PeriwinkleDeep

    // Muted Terracotta Rose (semantic error only)
    val Coral = Color(0xFFC45B5B)
    val CoralLip = Color(0xFFA04242)
    val CoralTint = Color(0xFFFDEAE9)
    val CoralDeep = Color(0xFF8D3638)        // 6.7:1 AA+

    // Dark Code Block Surface
    val InkCard = Color(0xFF151923)
    val InkCardBorder = Color(0xFF282F40)

    // Tinted Typography Ink Hierarchy (OKLCH H = 264°)
    val Ink = Color(0xFF151922)              // 17.6:1 AAA on white
    val InkSecondary = Color(0xFF5B626F)     // 6.1:1 AA+ on white
    val InkMuted = Color(0xFF878C97)         // Subtle captions & placeholders
    val OnColor = Color(0xFFFFFFFF)

    // Whisper-soft cool ambient shadow
    val Shadow = Color(0x14152038)
}

object ScholarRadius {
    val Sm = 12.dp
    val Md = 18.dp
    val Lg = 24.dp
    val Xl = 28.dp
    val Pill = 9999.dp
}

package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color

internal class LeafVeinsColors(
    val paper: Color,
    val edge: Color,
    val glow: Color,
    val text: Color,
    val soft: Color,
    val accent: Color,
    val rule: Color,
    val leafLight: Color,
    val leafDeep: Color,
    val leafGold: Color,
    val tint: Color,
    val vein: Color,
    val skeleton: Color,
    val skeletonGold: Color,
    val label: Color,
    val highlight: Color,
    val pill: Color,
    val onPill: Color,
) {
    internal companion object {
        val Light =
            LeafVeinsColors(
                paper = Color(0xFFFAF7EC),
                edge = Color(0xFFE3E4D0),
                glow = Color(0xFFFFFDF0),
                text = Color(0xFF262B1E),
                // Darker than the prototype's #6B6F5C, to read on the leaf's background.
                soft = Color(0xFF60644F),
                accent = Color(0xFF4B6F1D),
                rule = Color(0xFFCDCEB8),
                leafLight = Color(0xFFB4D368),
                leafDeep = Color(0xFF649A38),
                leafGold = Color(0xFFDCC65A),
                tint = Color(0xFF1F3A0C),
                vein = Color(0xFFE9F4B4),
                skeleton = Color(0xFF6F7E4E),
                skeletonGold = Color(0xFFA87213),
                label = Color(0xFF20281A),
                highlight = Color(0xFF3F6D10),
                pill = Color(0xFF4B6F1D),
                onPill = Color(0xFFFFFFFF),
            )
        val Dark =
            LeafVeinsColors(
                paper = Color(0xFF171A13),
                edge = Color(0xFF0F130D),
                glow = Color(0xFF2B351F),
                text = Color(0xFFE4E2D1),
                soft = Color(0xFF9B9E88),
                accent = Color(0xFFB4D272),
                rule = Color(0xFF3A4030),
                leafLight = Color(0xFF6A9638),
                leafDeep = Color(0xFF2C5723),
                leafGold = Color(0xFFA98F34),
                tint = Color(0xFFE3EFC0),
                vein = Color(0xFFCFE596),
                skeleton = Color(0xFFA9BD8C),
                skeletonGold = Color(0xFFEAB95A),
                label = Color(0xFFF3F1E2),
                highlight = Color(0xFFD9F39A),
                pill = Color(0xFFB4D272),
                onPill = Color(0xFF1A230B),
            )
    }
}

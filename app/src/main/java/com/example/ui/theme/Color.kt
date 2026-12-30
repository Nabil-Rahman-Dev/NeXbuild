package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

class NexPalette(val id: String, val label: String, val isLight: Boolean, private val colors: Map<String, Color>) {
    operator fun get(name: String): Color = colors.getValue(name)
    val background get() = this["NexObsidian"]
    val accent get() = this["NexCobalt"]
    val accent2 get() = this["NexViolet"]

    companion object {
        val all = listOf(
        NexPalette("aurora", "Aurora (fresh)", false, mapOf("NexObsidian" to Color(0xFF070B14), "NexSurfaceBase" to Color(0xFF0B1220), "NexSurfaceCard" to Color(0xFF111A2B), "NexSurfaceElevated" to Color(0xFF172338), "NexSurfaceHighest" to Color(0xFF1E2D46), "NexBorder" to Color(0xFF223452), "NexBorderBright" to Color(0xFF33507A), "NexCobalt" to Color(0xFF22D3A6), "NexCobaltBright" to Color(0xFF6EF0CB), "NexCobaltDim" to Color(0xFF0C3A30), "NexViolet" to Color(0xFF7C8CFF), "NexVioletBright" to Color(0xFFA9B4FF), "NexVioletDim" to Color(0xFF222A55), "NexCyan" to Color(0xFF38BDF8), "NexEmerald" to Color(0xFF2DD4A0), "NexEmeraldDim" to Color(0xFF0E342A), "NexAmber" to Color(0xFFFFB547), "NexAmberDim" to Color(0xFF3B280D), "NexRose" to Color(0xFFFF6B81), "NexRoseDim" to Color(0xFF3D1520), "NexTextPrimary" to Color(0xFFF1F5FD), "NexTextSecondary" to Color(0xFF9AA8C7), "NexTextMuted" to Color(0xFF667494), "SyntaxKeyword" to Color(0xFFC084FC), "SyntaxType" to Color(0xFF60A5FA), "SyntaxString" to Color(0xFF6EE7B7), "SyntaxNumber" to Color(0xFFFBBF24), "SyntaxComment" to Color(0xFF64748B), "SyntaxAnnotation" to Color(0xFFF472B6), "SyntaxXmlTag" to Color(0xFF38BDF8), "SyntaxXmlAttr" to Color(0xFF93C5FD), "SyntaxFunction" to Color(0xFFE2E8F0))),
        NexPalette("midnight", "Midnight Blue", false, mapOf("NexObsidian" to Color(0xFF07090F), "NexSurfaceBase" to Color(0xFF0C1018), "NexSurfaceCard" to Color(0xFF121723), "NexSurfaceElevated" to Color(0xFF181F30), "NexSurfaceHighest" to Color(0xFF202940), "NexBorder" to Color(0xFF242E45), "NexBorderBright" to Color(0xFF344365), "NexCobalt" to Color(0xFF4F8BFF), "NexCobaltBright" to Color(0xFF7CA8FF), "NexCobaltDim" to Color(0xFF1A2D54), "NexViolet" to Color(0xFF9B72FF), "NexVioletBright" to Color(0xFFBC9FFF), "NexVioletDim" to Color(0xFF2C1F52), "NexCyan" to Color(0xFF38BDF8), "NexEmerald" to Color(0xFF2DD4A0), "NexEmeraldDim" to Color(0xFF0E342A), "NexAmber" to Color(0xFFFFB547), "NexAmberDim" to Color(0xFF3B280D), "NexRose" to Color(0xFFFF6B81), "NexRoseDim" to Color(0xFF3D1520), "NexTextPrimary" to Color(0xFFF1F5FD), "NexTextSecondary" to Color(0xFF9AA8C7), "NexTextMuted" to Color(0xFF667494), "SyntaxKeyword" to Color(0xFFC084FC), "SyntaxType" to Color(0xFF60A5FA), "SyntaxString" to Color(0xFF6EE7B7), "SyntaxNumber" to Color(0xFFFBBF24), "SyntaxComment" to Color(0xFF64748B), "SyntaxAnnotation" to Color(0xFFF472B6), "SyntaxXmlTag" to Color(0xFF38BDF8), "SyntaxXmlAttr" to Color(0xFF93C5FD), "SyntaxFunction" to Color(0xFFE2E8F0))),
        NexPalette("sunset", "Sunset", false, mapOf("NexObsidian" to Color(0xFF140A12), "NexSurfaceBase" to Color(0xFF1B0F19), "NexSurfaceCard" to Color(0xFF251422), "NexSurfaceElevated" to Color(0xFF30192B), "NexSurfaceHighest" to Color(0xFF3C2036), "NexBorder" to Color(0xFF47263F), "NexBorderBright" to Color(0xFF66385A), "NexCobalt" to Color(0xFFFF7A59), "NexCobaltBright" to Color(0xFFFFA58C), "NexCobaltDim" to Color(0xFF4A1E17), "NexViolet" to Color(0xFFE45CC3), "NexVioletBright" to Color(0xFFF59BDC), "NexVioletDim" to Color(0xFF47163B), "NexCyan" to Color(0xFF38BDF8), "NexEmerald" to Color(0xFF2DD4A0), "NexEmeraldDim" to Color(0xFF0E342A), "NexAmber" to Color(0xFFFFB547), "NexAmberDim" to Color(0xFF3B280D), "NexRose" to Color(0xFFFF6B81), "NexRoseDim" to Color(0xFF3D1520), "NexTextPrimary" to Color(0xFFF1F5FD), "NexTextSecondary" to Color(0xFF9AA8C7), "NexTextMuted" to Color(0xFF667494), "SyntaxKeyword" to Color(0xFFC084FC), "SyntaxType" to Color(0xFF60A5FA), "SyntaxString" to Color(0xFF6EE7B7), "SyntaxNumber" to Color(0xFFFBBF24), "SyntaxComment" to Color(0xFF64748B), "SyntaxAnnotation" to Color(0xFFF472B6), "SyntaxXmlTag" to Color(0xFF38BDF8), "SyntaxXmlAttr" to Color(0xFF93C5FD), "SyntaxFunction" to Color(0xFFE2E8F0))),
        NexPalette("amoled", "AMOLED Black", false, mapOf("NexObsidian" to Color(0xFF000000), "NexSurfaceBase" to Color(0xFF050505), "NexSurfaceCard" to Color(0xFF0D0D0F), "NexSurfaceElevated" to Color(0xFF151518), "NexSurfaceHighest" to Color(0xFF1D1D22), "NexBorder" to Color(0xFF26262C), "NexBorderBright" to Color(0xFF3A3A44), "NexCobalt" to Color(0xFF38BDF8), "NexCobaltBright" to Color(0xFF7DD3FC), "NexCobaltDim" to Color(0xFF0C2E40), "NexViolet" to Color(0xFFA78BFA), "NexVioletBright" to Color(0xFFC4B5FD), "NexVioletDim" to Color(0xFF261F45), "NexCyan" to Color(0xFF38BDF8), "NexEmerald" to Color(0xFF2DD4A0), "NexEmeraldDim" to Color(0xFF0E342A), "NexAmber" to Color(0xFFFFB547), "NexAmberDim" to Color(0xFF3B280D), "NexRose" to Color(0xFFFF6B81), "NexRoseDim" to Color(0xFF3D1520), "NexTextPrimary" to Color(0xFFF1F5FD), "NexTextSecondary" to Color(0xFF9AA8C7), "NexTextMuted" to Color(0xFF667494), "SyntaxKeyword" to Color(0xFFC084FC), "SyntaxType" to Color(0xFF60A5FA), "SyntaxString" to Color(0xFF6EE7B7), "SyntaxNumber" to Color(0xFFFBBF24), "SyntaxComment" to Color(0xFF64748B), "SyntaxAnnotation" to Color(0xFFF472B6), "SyntaxXmlTag" to Color(0xFF38BDF8), "SyntaxXmlAttr" to Color(0xFF93C5FD), "SyntaxFunction" to Color(0xFFE2E8F0))),
        NexPalette("light", "Daylight (light)", true, mapOf("NexObsidian" to Color(0xFFF6F7FB), "NexSurfaceBase" to Color(0xFFFFFFFF), "NexSurfaceCard" to Color(0xFFFFFFFF), "NexSurfaceElevated" to Color(0xFFEEF1F8), "NexSurfaceHighest" to Color(0xFFE3E8F4), "NexBorder" to Color(0xFFD8DEEC), "NexBorderBright" to Color(0xFFB9C3DC), "NexCobalt" to Color(0xFF2F63E6), "NexCobaltBright" to Color(0xFF1D4FCF), "NexCobaltDim" to Color(0xFFDCE6FF), "NexViolet" to Color(0xFF7447E0), "NexVioletBright" to Color(0xFF5B30C4), "NexVioletDim" to Color(0xFFEBE2FF), "NexCyan" to Color(0xFF0284C7), "NexEmerald" to Color(0xFF0F8F6A), "NexEmeraldDim" to Color(0xFFD5F3E8), "NexAmber" to Color(0xFFB26A00), "NexAmberDim" to Color(0xFFFFEFD2), "NexRose" to Color(0xFFD12F4F), "NexRoseDim" to Color(0xFFFFE0E6), "NexTextPrimary" to Color(0xFF121826), "NexTextSecondary" to Color(0xFF475272), "NexTextMuted" to Color(0xFF6B7694), "SyntaxKeyword" to Color(0xFF7C3AED), "SyntaxType" to Color(0xFF1D4ED8), "SyntaxString" to Color(0xFF047857), "SyntaxNumber" to Color(0xFFB45309), "SyntaxComment" to Color(0xFF64748B), "SyntaxAnnotation" to Color(0xFFBE185D), "SyntaxXmlTag" to Color(0xFF0369A1), "SyntaxXmlAttr" to Color(0xFF1E40AF), "SyntaxFunction" to Color(0xFF1F2937)))
        )

        /** Snapshot state, so every composable that reads a color recomposes on theme change. */
        var current by mutableStateOf(all.first())
            private set

        fun apply(id: String) {
            current = all.firstOrNull { it.id == id } ?: all.first()
        }
    }
}

val NexObsidian: Color get() = NexPalette.current["NexObsidian"]
val NexSurfaceBase: Color get() = NexPalette.current["NexSurfaceBase"]
val NexSurfaceCard: Color get() = NexPalette.current["NexSurfaceCard"]
val NexSurfaceElevated: Color get() = NexPalette.current["NexSurfaceElevated"]
val NexSurfaceHighest: Color get() = NexPalette.current["NexSurfaceHighest"]
val NexBorder: Color get() = NexPalette.current["NexBorder"]
val NexBorderBright: Color get() = NexPalette.current["NexBorderBright"]
val NexCobalt: Color get() = NexPalette.current["NexCobalt"]
val NexCobaltBright: Color get() = NexPalette.current["NexCobaltBright"]
val NexCobaltDim: Color get() = NexPalette.current["NexCobaltDim"]
val NexViolet: Color get() = NexPalette.current["NexViolet"]
val NexVioletBright: Color get() = NexPalette.current["NexVioletBright"]
val NexVioletDim: Color get() = NexPalette.current["NexVioletDim"]
val NexCyan: Color get() = NexPalette.current["NexCyan"]
val NexEmerald: Color get() = NexPalette.current["NexEmerald"]
val NexEmeraldDim: Color get() = NexPalette.current["NexEmeraldDim"]
val NexAmber: Color get() = NexPalette.current["NexAmber"]
val NexAmberDim: Color get() = NexPalette.current["NexAmberDim"]
val NexRose: Color get() = NexPalette.current["NexRose"]
val NexRoseDim: Color get() = NexPalette.current["NexRoseDim"]
val NexTextPrimary: Color get() = NexPalette.current["NexTextPrimary"]
val NexTextSecondary: Color get() = NexPalette.current["NexTextSecondary"]
val NexTextMuted: Color get() = NexPalette.current["NexTextMuted"]
val SyntaxKeyword: Color get() = NexPalette.current["SyntaxKeyword"]
val SyntaxType: Color get() = NexPalette.current["SyntaxType"]
val SyntaxString: Color get() = NexPalette.current["SyntaxString"]
val SyntaxNumber: Color get() = NexPalette.current["SyntaxNumber"]
val SyntaxComment: Color get() = NexPalette.current["SyntaxComment"]
val SyntaxAnnotation: Color get() = NexPalette.current["SyntaxAnnotation"]
val SyntaxXmlTag: Color get() = NexPalette.current["SyntaxXmlTag"]
val SyntaxXmlAttr: Color get() = NexPalette.current["SyntaxXmlAttr"]
val SyntaxFunction: Color get() = NexPalette.current["SyntaxFunction"]

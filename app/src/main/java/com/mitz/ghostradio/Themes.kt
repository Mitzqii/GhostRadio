package com.mitz.ghostradio

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface

enum class MeterStyle { BARS, BAR, SEGMENTS, TEXT, PIXELS }
enum class BgStyle { PLAIN, SCANLINES, CHECKER, SKY, STRIPES, DESKTOP }
enum class AvatarShape { HEX, CIRCLE, SQUARE }

/**
 * Um tema é só uma "roupa": cores, fonte, formato dos balões e jeito de rotular as falas.
 * Todos os 9 temas usam o mesmo esqueleto de tela.
 */
data class GTheme(
    val id: String,
    val name: String,
    val bg: Int,
    val bgStyle: BgStyle = BgStyle.PLAIN,
    val bg2: Int = bg,
    // cabeçalho e barra de digitação
    val panel: Int,
    val panelText: Int,
    val panelSub: Int,
    val panelLine: Int = Color.TRANSPARENT,
    val panelBevel: Boolean = false,
    val panelRadius: Int = 0,
    val panelMargin: Int = 0,
    // área das mensagens (Win98 tem uma caixa branca afundada)
    val chatFill: Int = Color.TRANSPARENT,
    val chatInset: Boolean = false,
    val text: Int,
    val sub: Int,
    val accent: Int,
    // balões
    val inFill: Int,
    val inText: Int,
    val inStroke: Int = Color.TRANSPARENT,
    val inStrokeW: Int = 0,
    val inBar: Int = 0,
    val inBarColor: Int = accent,
    val outFill: Int,
    val outText: Int,
    val outStroke: Int = Color.TRANSPARENT,
    val outStrokeW: Int = 0,
    val outBar: Int = 0,
    val outBarColor: Int = accent,
    val radius: Int = 12,
    val cut: Int = 0,
    val shadow: Int = 0,
    val shadowColor: Int = 0x40000000,
    val fullWidthIn: Boolean = false,
    val bubblePad: Int = 12,
    // texto
    val font: Int = 0,
    val fontBold: Boolean = false,
    val textSize: Float = 16f,
    val labelSize: Float = 11f,
    val upper: Boolean = false,
    val labelIn: ((String, String) -> String)? = null,
    val labelOut: ((String, String) -> String)? = null,
    val labelInColor: Int = sub,
    val labelOutColor: Int = sub,
    val prefixIn: ((String) -> String)? = null,
    val prefixOut: ((String) -> String)? = null,
    val prefixInColor: Int = accent,
    val prefixOutColor: Int = accent,
    val showTime: Boolean = true,
    val timeInColor: Int = sub,
    val timeOutColor: Int = sub,
    val typing: (String) -> String = { "$it está digitando" },
    val sysColor: Int = sub,
    // entrada
    val inputFill: Int,
    val inputText: Int,
    val inputHint: Int,
    val inputStroke: Int = Color.TRANSPARENT,
    val inputStrokeW: Int = 1,
    val inputInset: Boolean = false,
    val inputRadius: Int = 0,
    val hint: String = "mensagem...",
    val sendLabel: String = "ENVIAR",
    val sendFill: Int,
    val sendText: Int,
    val sendBevel: Boolean = false,
    val sendRadius: Int = 0,
    val sendStroke: Int = Color.TRANSPARENT,
    // sinal da cota
    val meter: MeterStyle,
    val meterOn: Int,
    val meterOff: Int,
    val avatarShape: AvatarShape = AvatarShape.CIRCLE,
    val title: String = "GHOST RADIO",
) {
    fun typeface(ctx: Context): Typeface {
        val base = if (font != 0) ctx.resources.getFont(font) else Typeface.SANS_SERIF
        return if (fontBold) Typeface.create(base, Typeface.BOLD) else base
    }
    fun fmt(s: String) = if (upper) s.uppercase() else s
}

object Themes {
    const val CYBER = "cyber"
    const val WIN98 = "win98"
    const val UNDERTALE = "undertale"
    const val NIER = "nier"
    const val AERO = "aero"
    const val GBC = "gbc"
    const val CRAFT = "craft"
    const val FALLOUT = "fallout"
    const val ALIEN = "alien"

    private fun c(hex: Long) = hex.toInt()

    val all: List<GTheme> by lazy {
        listOf(
            GTheme(
                id = CYBER, name = "Cyberpunk",
                bg = c(0xFF07080D), bgStyle = BgStyle.STRIPES, bg2 = c(0xFF0F1420),
                panel = c(0xFF0C0F17), panelText = Color.WHITE, panelSub = c(0xFF3DFFA8), panelLine = c(0xFFFF2A6D),
                text = c(0xFFD7E3F0), sub = c(0xFF8FA3B8), accent = c(0xFF00F0FF),
                inFill = c(0xFF151A26), inText = c(0xFFD7E3F0), inBar = 3, inBarColor = c(0xFFFF2A6D),
                outFill = c(0xFF00F0FF), outText = c(0xFF07080D),
                radius = 0, cut = 12, font = R.font.rajdhani, textSize = 17f, fontBold = true,
                timeOutColor = c(0xFF04414A),
                typing = { "${it.uppercase()} ESTÁ TRANSMITINDO" }, sysColor = c(0xFF8FA3B8),
                inputFill = c(0xFF07080D), inputText = c(0xFFD7E3F0), inputHint = c(0xFF5C6B80),
                inputStroke = c(0xFF2A3344), hint = "transmitir mensagem...",
                sendLabel = "➜", sendFill = c(0xFFFF2A6D), sendText = c(0xFF07080D),
                meter = MeterStyle.BARS, meterOn = c(0xFF00F0FF), meterOff = c(0xFF2A3344),
                avatarShape = AvatarShape.HEX, title = "GHOST//RADIO",
            ),
            GTheme(
                id = WIN98, name = "Windows 98",
                bg = c(0xFF008080), bgStyle = BgStyle.DESKTOP,
                panel = c(0xFFC0C0C0), panelText = Color.BLACK, panelSub = c(0xFF006400), panelBevel = true,
                chatFill = Color.WHITE, chatInset = true,
                text = Color.BLACK, sub = c(0xFF555555), accent = c(0xFF000080),
                inFill = Color.TRANSPARENT, inText = Color.BLACK, outFill = Color.TRANSPARENT, outText = Color.BLACK,
                radius = 0, fullWidthIn = true, bubblePad = 4, textSize = 15f, labelSize = 14f,
                labelIn = { n, _ -> "$n diz:" }, labelOut = { n, _ -> "$n diz:" },
                labelInColor = c(0xFF800080), labelOutColor = c(0xFF000080),
                showTime = false, typing = { "$it está digitando uma mensagem" },
                inputFill = Color.WHITE, inputText = Color.BLACK, inputHint = c(0xFF808080), inputInset = true,
                hint = "Digite sua mensagem...",
                sendLabel = "Enviar", sendFill = c(0xFFC0C0C0), sendText = Color.BLACK, sendBevel = true,
                meter = MeterStyle.SEGMENTS, meterOn = c(0xFF000080), meterOff = Color.WHITE,
                avatarShape = AvatarShape.SQUARE, title = "Ghost Radio",
            ),
            GTheme(
                id = UNDERTALE, name = "Undertale",
                bg = Color.BLACK,
                panel = Color.BLACK, panelText = Color.WHITE, panelSub = c(0xFFC0C0C0),
                text = Color.WHITE, sub = c(0xFFC0C0C0), accent = c(0xFFFFFF00),
                inFill = Color.BLACK, inText = Color.WHITE, inStroke = Color.WHITE, inStrokeW = 4,
                outFill = Color.BLACK, outText = c(0xFFFFFF00), outStroke = c(0xFFFFFF00), outStrokeW = 4,
                radius = 0, fullWidthIn = true, font = R.font.vt323, textSize = 22f, labelSize = 16f,
                prefixIn = { "* " }, prefixInColor = Color.WHITE, showTime = false,
                typing = { "* $it está pensando" },
                inputFill = Color.BLACK, inputText = Color.WHITE, inputHint = c(0xFF808080),
                inputStroke = Color.WHITE, inputStrokeW = 4, hint = "* digite aqui...",
                sendLabel = "♥ ENVIAR", sendFill = Color.BLACK, sendText = c(0xFFFF8C1A), sendStroke = c(0xFFFF8C1A),
                meter = MeterStyle.BAR, meterOn = c(0xFFFFFF00), meterOff = c(0xFFFF0000),
                avatarShape = AvatarShape.SQUARE, title = "GHOST RADIO",
            ),
            GTheme(
                id = NIER, name = "NieR:Automata",
                bg = c(0xFFCDC8B0), bgStyle = BgStyle.STRIPES, bg2 = c(0x104A4639),
                panel = c(0xFFCDC8B0), panelText = c(0xFF4A4639), panelSub = c(0xFF4A4639), panelLine = c(0xFF4A4639),
                text = c(0xFF4A4639), sub = c(0xFF6E6A5A), accent = c(0xFF4A4639),
                inFill = c(0xFFDAD5BF), inText = c(0xFF4A4639), outFill = c(0xFF4A4639), outText = c(0xFFDAD5BF),
                radius = 0, shadow = 4, shadowColor = c(0x404A4639), textSize = 15f, labelSize = 11f,
                labelIn = { n, _ -> n.uppercase() }, labelOut = { n, _ -> n.uppercase() },
                labelOutColor = c(0xFFBDB8A2), showTime = false,
                typing = { ": : ${it.uppercase()} PROCESSANDO RESPOSTA" },
                inputFill = c(0xFFDAD5BF), inputText = c(0xFF4A4639), inputHint = c(0xFF8A866F),
                inputStroke = c(0xFF4A4639), hint = "Inserir mensagem",
                sendLabel = "▪ ENVIAR", sendFill = c(0xFF4A4639), sendText = c(0xFFDAD5BF),
                meter = MeterStyle.BAR, meterOn = c(0xFF4A4639), meterOff = c(0x334A4639),
                avatarShape = AvatarShape.SQUARE, title = "GHOST RADIO",
            ),
            GTheme(
                id = AERO, name = "Frutiger Aero",
                bg = c(0xFF5FB8EC), bgStyle = BgStyle.SKY,
                panel = c(0xD9FFFFFF), panelText = c(0xFF0D3550), panelSub = c(0xFF2C7A1F),
                panelRadius = 22, panelMargin = 12,
                text = c(0xFF0D3550), sub = c(0xFF3B5D75), accent = c(0xFF1673B5),
                inFill = c(0xC0FFFFFF), inText = c(0xFF0D3550), inStroke = Color.WHITE, inStrokeW = 1,
                outFill = c(0xFF1F78BD), outText = Color.WHITE, outStroke = c(0xFFC9F0FF), outStrokeW = 1,
                radius = 18, textSize = 15f, timeOutColor = c(0xFFD6EEFF),
                typing = { "$it está digitando" },
                inputFill = Color.TRANSPARENT, inputText = c(0xFF0D3550), inputHint = c(0xFF5E7E94),
                inputRadius = 24, hint = "Escreva uma mensagem...",
                sendLabel = "➜", sendFill = c(0xFF4FB32A), sendText = Color.WHITE, sendRadius = 24,
                meter = MeterStyle.BAR, meterOn = c(0xFF5BC232), meterOff = c(0x260D3550),
                avatarShape = AvatarShape.CIRCLE, title = "Ghost Radio",
            ),
            GTheme(
                id = GBC, name = "Game Boy Color",
                bg = c(0xFFF8F8F0),
                panel = Color.WHITE, panelText = c(0xFF181818), panelSub = c(0xFF505050), panelLine = c(0xFF181818),
                panelRadius = 6, panelMargin = 10,
                text = c(0xFF181818), sub = c(0xFF505050), accent = c(0xFF2050A0),
                inFill = Color.WHITE, inText = c(0xFF181818), inStroke = c(0xFF181818), inStrokeW = 3,
                outFill = c(0xFFE0ECFF), outText = c(0xFF181818), outStroke = c(0xFF2050A0), outStrokeW = 3,
                radius = 6, fullWidthIn = true, font = R.font.pressstart, textSize = 10f, labelSize = 8f,
                upper = false, prefixIn = { "${it.uppercase()}: " }, prefixInColor = c(0xFF181818),
                showTime = false, typing = { "${it.uppercase()} está pensando" },
                inputFill = Color.WHITE, inputText = c(0xFF181818), inputHint = c(0xFF808080),
                inputStroke = c(0xFF181818), inputStrokeW = 3, inputRadius = 6, hint = "MENSAGEM...",
                sendLabel = "▶ENVIAR", sendFill = Color.WHITE, sendText = c(0xFF181818),
                sendStroke = c(0xFF181818), sendRadius = 6,
                meter = MeterStyle.BAR, meterOn = c(0xFF48B048), meterOff = c(0xFFF8F8F0),
                avatarShape = AvatarShape.SQUARE, title = "GHOST RADIO",
            ),
            GTheme(
                id = CRAFT, name = "Minecraft",
                bg = c(0xFF3A2A1C), bgStyle = BgStyle.CHECKER, bg2 = c(0xFF4A3524),
                panel = c(0xFFC6C6C6), panelText = c(0xFF3F3F3F), panelSub = c(0xFF2A6A12), panelBevel = true,
                panelMargin = 12,
                text = Color.WHITE, sub = c(0xFFE0E0E0), accent = c(0xFFFFAA00),
                inFill = c(0x8C000000), inText = Color.WHITE, outFill = c(0x8C000000), outText = Color.WHITE,
                radius = 0, fullWidthIn = true, bubblePad = 8, font = R.font.pixelify, textSize = 16f,
                prefixIn = { "<$it> " }, prefixOut = { "<$it> " },
                prefixInColor = c(0xFFFFAA00), prefixOutColor = c(0xFF55FFFF),
                showTime = false, typing = { "$it está digitando" }, sysColor = c(0xFFFFFF55),
                inputFill = Color.BLACK, inputText = Color.WHITE, inputHint = c(0xFF909090),
                inputStroke = c(0xFFA0A0A0), inputStrokeW = 2, hint = "Digite no chat...",
                sendLabel = "Enviar", sendFill = c(0xFF7A7A7A), sendText = Color.WHITE, sendBevel = true,
                meter = MeterStyle.PIXELS, meterOn = c(0xFF55FF55), meterOff = c(0xFF3F3F3F),
                avatarShape = AvatarShape.SQUARE, title = "Ghost Radio",
            ),
            GTheme(
                id = FALLOUT, name = "Fallout",
                bg = c(0xFF06140B), bgStyle = BgStyle.SCANLINES, bg2 = c(0x59000000),
                panel = c(0xFF06140B), panelText = c(0xFF3DFF8C), panelSub = c(0xFF3DFF8C), panelLine = c(0xFF3DFF8C),
                text = c(0xFF3DFF8C), sub = c(0xFF2BB866), accent = c(0xFF3DFF8C),
                inFill = Color.TRANSPARENT, inText = c(0xFF3DFF8C), outFill = Color.TRANSPARENT, outText = c(0xFF3DFF8C),
                radius = 0, fullWidthIn = true, bubblePad = 2, font = R.font.vt323, textSize = 21f, labelSize = 19f,
                labelIn = { n, _ -> "> ${n.uppercase()}:" }, labelOut = { _, _ -> "> VOCÊ:" },
                labelInColor = c(0xFF2BB866), labelOutColor = c(0xFF2BB866),
                showTime = false, typing = { "> ${it.uppercase()} DIGITANDO" },
                inputFill = Color.TRANSPARENT, inputText = c(0xFF3DFF8C), inputHint = c(0xFF1E8048),
                inputStroke = c(0xFF3DFF8C), inputStrokeW = 2, hint = "> DIGITE A MENSAGEM_",
                sendLabel = "[ ENVIAR ]", sendFill = c(0xFF3DFF8C), sendText = c(0xFF06140B),
                meter = MeterStyle.TEXT, meterOn = c(0xFF3DFF8C), meterOff = c(0xFF1E8048),
                avatarShape = AvatarShape.SQUARE, title = "GHOST-RADIO TERMLINK",
            ),
            GTheme(
                id = ALIEN, name = "Alien: Isolation",
                bg = c(0xFF040807), bgStyle = BgStyle.SCANLINES, bg2 = c(0x0AA8F0D0),
                panel = c(0xFF040807), panelText = c(0xFFA8F0D0), panelSub = c(0xFFFF9A2E), panelLine = c(0xFFA8F0D0),
                text = c(0xFFA8F0D0), sub = c(0xFF6FA890), accent = c(0xFFA8F0D0),
                inFill = Color.TRANSPARENT, inText = c(0xFFA8F0D0), inBar = 4,
                outFill = c(0xFF12241D), outText = c(0xFFA8F0D0), outBar = 4,
                radius = 0, font = R.font.sharetech, textSize = 15f, labelSize = 10f, upper = true,
                labelIn = { _, t -> "TRANSMISSÃO RECEBIDA · $t" }, labelOut = { _, t -> "TRANSMISSÃO ENVIADA · $t" },
                showTime = false, typing = { "RECEBENDO DADOS" },
                inputFill = c(0xFF0A1511), inputText = c(0xFFA8F0D0), inputHint = c(0xFF4C7A66),
                inputStroke = c(0xFFA8F0D0), hint = "_",
                sendLabel = "TRANSMITIR", sendFill = c(0xFFA8F0D0), sendText = c(0xFF040807),
                meter = MeterStyle.TEXT, meterOn = c(0xFFA8F0D0), meterOff = c(0xFF2C4A3E),
                avatarShape = AvatarShape.SQUARE, title = "GHOST RADIO",
            ),
        )
    }

    fun get(id: String): GTheme = all.firstOrNull { it.id == id } ?: all.first()
}

package com.xt5recipe.app.domain.model

import kotlinx.serialization.Serializable

/**
 * All 20 native Film Simulations available on the Fujifilm X-T5 (X-Trans V, Firmware 4.00+).
 */
@Serializable
enum class FilmSimulation(
    val ptpCode: Int,
    val shortCode: String,
    val displayName: String,
    val isMonochrome: Boolean,
    val descriptionTr: String,
    val accentHex: Long,
    val swatchHexes: List<Long>
) {
    PROVIA(
        ptpCode = 0x0001,
        shortCode = "STD",
        displayName = "PROVIA / Standard",
        isMonochrome = false,
        descriptionTr = "Dengeli, doğal ve sadık renk üretimi; her sahneye uyumlu standart profil.",
        accentHex = 0xFF3E8E7E,
        swatchHexes = listOf(0xFF1F3B4D, 0xFF3E8E7E, 0xFFC5A880, 0xFFEAE3D2)
    ),
    VELVIA(
        ptpCode = 0x0002,
        shortCode = "V",
        displayName = "Velvia / Vivid",
        isMonochrome = false,
        descriptionTr = "Yüksek doygunluk ve güçlü kontrast; canlı manzara ve doğa çekimleri için.",
        accentHex = 0xFF00B36B,
        swatchHexes = listOf(0xFF0F4C5C, 0xFF00B36B, 0xFFE36414, 0xFFFB8B24)
    ),
    ASTIA(
        ptpCode = 0x0003,
        shortCode = "S",
        displayName = "ASTIA / Soft",
        isMonochrome = false,
        descriptionTr = "Yumuşak ton geçişleri ve pürüzsüz cilt tonları; portre ve moda için ideal.",
        accentHex = 0xFFD98A6C,
        swatchHexes = listOf(0xFF3B5266, 0xFF88A9C3, 0xFFD98A6C, 0xFFF4DFD0)
    ),
    CLASSIC_CHROME(
        ptpCode = 0x0004,
        shortCode = "CC",
        displayName = "Classic Chrome",
        isMonochrome = false,
        descriptionTr = "Düşük doygunluk, derin gölgeler ve belgesel dergi estetiği.",
        accentHex = 0xFF5A7D8C,
        swatchHexes = listOf(0xFF1E2930, 0xFF5A7D8C, 0xFFA68B6B, 0xFFD9D2C5)
    ),
    REALA_ACE(
        ptpCode = 0x0014,
        shortCode = "RA",
        displayName = "REALA ACE",
        isMonochrome = false,
        descriptionTr = "X-T5'e özel modern renk sadakati ve kontrollü sert tonlama dengesi.",
        accentHex = 0xFF4F9D92,
        swatchHexes = listOf(0xFF1D2D35, 0xFF4F9D92, 0xFFC49A6C, 0xFFEFECE6)
    ),
    PRO_NEG_HI(
        ptpCode = 0x0005,
        shortCode = "NH",
        displayName = "PRO Neg. Hi",
        isMonochrome = false,
        descriptionTr = "Daha belirgin kontrast ve temiz cilt tonlarıyla dramatik portre görünümü.",
        accentHex = 0xFFB87D64,
        swatchHexes = listOf(0xFF23252A, 0xFF6B7B8C, 0xFFB87D64, 0xFFE4D6C8)
    ),
    PRO_NEG_STD(
        ptpCode = 0x0006,
        shortCode = "NS",
        displayName = "PRO Neg. Std",
        isMonochrome = false,
        descriptionTr = "Yumuşak kontrast, pastel tonlar ve stüdyo ışığında doğal cilt geçişleri.",
        accentHex = 0xFFA89F91,
        swatchHexes = listOf(0xFF33373D, 0xFF7D8991, 0xFFA89F91, 0xFFE8E2D9)
    ),
    CLASSIC_NEG(
        ptpCode = 0x0011,
        shortCode = "NC",
        displayName = "Classic Neg.",
        isMonochrome = false,
        descriptionTr = "Superia negatif ruhu; kehribar vurgular, soğuk gölgeler ve yüksek kontrast.",
        accentHex = 0xFFC76D3B,
        swatchHexes = listOf(0xFF1A3038, 0xFF3D6B66, 0xFFC76D3B, 0xFFE6C79C)
    ),
    NOSTALGIC_NEG(
        ptpCode = 0x0013,
        shortCode = "NN",
        displayName = "Nostalgic Neg.",
        isMonochrome = false,
        descriptionTr = "1970'ler Amerikan renkli baskı hissi; sıcak kehribar yüksek ışıklar ve zengin gölgeler.",
        accentHex = 0xFFE59A38,
        swatchHexes = listOf(0xFF2B211A, 0xFF7A4B2A, 0xFFE59A38, 0xFFF2D7A7)
    ),
    ETERNA(
        ptpCode = 0x0010,
        shortCode = "E",
        displayName = "ETERNA / Cinema",
        isMonochrome = false,
        descriptionTr = "Sinema filmi görünümü; düşük doygunluk ve yumuşak gölge detayları.",
        accentHex = 0xFF49707A,
        swatchHexes = listOf(0xFF172226, 0xFF49707A, 0xFF8C8577, 0xFFC9C7BF)
    ),
    ETERNA_BLEACH_BYPASS(
        ptpCode = 0x0012,
        shortCode = "EB",
        displayName = "ETERNA Bleach Bypass",
        isMonochrome = false,
        descriptionTr = "Yüksek kontrast, çok düşük doygunluk ve metalik karanlık sinema atmosferi.",
        accentHex = 0xFF7C8489,
        swatchHexes = listOf(0xFF101316, 0xFF434A50, 0xFF7C8489, 0xFFC7C6BE)
    ),
    ACROS(
        ptpCode = 0x000C,
        shortCode = "A",
        displayName = "ACROS",
        isMonochrome = true,
        descriptionTr = "İnce grenli, zengin ton geçişli ve keskin siyah-beyaz film simülasyonu.",
        accentHex = 0xFF9EA6AD,
        swatchHexes = listOf(0xFF0C0D0F, 0xFF3B3F45, 0xFF8D949B, 0xFFE4E7EA)
    ),
    ACROS_YE(
        ptpCode = 0x000D,
        shortCode = "A+Ye",
        displayName = "ACROS + Ye Filter",
        isMonochrome = true,
        descriptionTr = "Sarı filtreli ACROS; gökyüzü ve bulut ayrımını hafifçe güçlendirir.",
        accentHex = 0xFFB8B296,
        swatchHexes = listOf(0xFF0E0F10, 0xFF46453E, 0xFF9E9B8C, 0xFFEAE8DC)
    ),
    ACROS_R(
        ptpCode = 0x000E,
        shortCode = "A+R",
        displayName = "ACROS + R Filter",
        isMonochrome = true,
        descriptionTr = "Kırmızı filtreli ACROS; dramatik koyu gökyüzü ve sert sokak kontrastı.",
        accentHex = 0xFFB08A8A,
        swatchHexes = listOf(0xFF0A0A0B, 0xFF302B2C, 0xFF8A8082, 0xFFE8E4E4)
    ),
    ACROS_G(
        ptpCode = 0x000F,
        shortCode = "A+G",
        displayName = "ACROS + G Filter",
        isMonochrome = true,
        descriptionTr = "Yeşil filtreli ACROS; doğa yaprakları ve cilt tonları için dengeli siyah-beyaz.",
        accentHex = 0xFF8BA89A,
        swatchHexes = listOf(0xFF0D100E, 0xFF39453F, 0xFF85948C, 0xFFE2E8E5)
    ),
    MONOCHROME(
        ptpCode = 0x0007,
        shortCode = "B",
        displayName = "Monochrome",
        isMonochrome = true,
        descriptionTr = "Temiz ve klasik siyah-beyaz tonalite.",
        accentHex = 0xFF8E9399,
        swatchHexes = listOf(0xFF111214, 0xFF44474D, 0xFF93979E, 0xFFE0E2E5)
    ),
    MONOCHROME_YE(
        ptpCode = 0x0008,
        shortCode = "B+Ye",
        displayName = "Monochrome + Ye",
        isMonochrome = true,
        descriptionTr = "Sarı filtreli klasik siyah-beyaz.",
        accentHex = 0xFFA6A18E,
        swatchHexes = listOf(0xFF121210, 0xFF4B4942, 0xFF9C998E, 0xFFE5E3DA)
    ),
    MONOCHROME_R(
        ptpCode = 0x0009,
        shortCode = "B+R",
        displayName = "Monochrome + R",
        isMonochrome = true,
        descriptionTr = "Kırmızı filtreli yüksek kontrastlı siyah-beyaz.",
        accentHex = 0xFFA38585,
        swatchHexes = listOf(0xFF0D0C0C, 0xFF3B3535, 0xFF8E8484, 0xFFE4E0E0)
    ),
    MONOCHROME_G(
        ptpCode = 0x000A,
        shortCode = "B+G",
        displayName = "Monochrome + G",
        isMonochrome = true,
        descriptionTr = "Yeşil filtreli yumuşak portre ve doğa siyah-beyazı.",
        accentHex = 0xFF839C8E,
        swatchHexes = listOf(0xFF0F1210, 0xFF3E4A43, 0xFF88968E, 0xFFE0E5E2)
    ),
    SEPIA(
        ptpCode = 0x000B,
        shortCode = "SEPIA",
        displayName = "Sepia",
        isMonochrome = true,
        descriptionTr = "Antik kahverengi tonlamalı nostaljik siyah-beyaz.",
        accentHex = 0xFFB08458,
        swatchHexes = listOf(0xFF1F1610, 0xFF5C422E, 0xFFA6815D, 0xFFE6D4BE)
    );

    companion object {
        fun fromPtpCode(code: Int): FilmSimulation =
            entries.firstOrNull { it.ptpCode == code } ?: PROVIA
    }
}

@Serializable
enum class GrainRoughness(val ptpCode: Int, val labelTr: String) {
    OFF(0x0001, "Kapalı"),
    WEAK(0x0002, "Zayıf"),
    STRONG(0x0003, "Güçlü");

    companion object {
        fun fromPtpCode(code: Int): GrainRoughness = entries.firstOrNull { it.ptpCode == code } ?: OFF
    }
}

@Serializable
enum class GrainSize(val ptpCode: Int, val labelTr: String) {
    SMALL(0x0001, "Küçük"),
    LARGE(0x0002, "Büyük");

    companion object {
        fun fromPtpCode(code: Int): GrainSize = entries.firstOrNull { it.ptpCode == code } ?: SMALL
    }
}

@Serializable
enum class EffectStrength(val ptpCode: Int, val labelTr: String) {
    OFF(0x0001, "Kapalı"),
    WEAK(0x0002, "Zayıf"),
    STRONG(0x0003, "Güçlü");

    companion object {
        fun fromPtpCode(code: Int): EffectStrength = entries.firstOrNull { it.ptpCode == code } ?: OFF
    }
}

@Serializable
enum class WhiteBalanceMode(val ptpCode: Int, val labelTr: String, val shortLabel: String) {
    AUTO(0x0002, "Otomatik", "AWB"),
    AUTO_AMBIENCE(0x8020, "Oto (Ortam Önceliği)", "AWB-A"),
    AUTO_WHITE(0x8021, "Oto (Beyaz Önceliği)", "AWB-W"),
    DAYLIGHT(0x0004, "Gün Işığı", "Daylight"),
    SHADE(0x8006, "Gölge", "Shade"),
    FLUORESCENT_1(0x8001, "Floresan 1 (Gün Işığı)", "FL1"),
    FLUORESCENT_2(0x8002, "Floresan 2 (Sıcak Beyaz)", "FL2"),
    FLUORESCENT_3(0x8003, "Floresan 3 (Soğuk Beyaz)", "FL3"),
    INCANDESCENT(0x0006, "Akkor Lamba", "Incand."),
    UNDERWATER(0x800A, "Su Altı", "UW"),
    KELVIN(0x8007, "Renk Sıcaklığı (K)", "Kelvin"),
    CUSTOM_1(0x800B, "Özel 1", "C-WB1"),
    CUSTOM_2(0x800C, "Özel 2", "C-WB2"),
    CUSTOM_3(0x800D, "Özel 3", "C-WB3");

    companion object {
        fun fromPtpCode(code: Int): WhiteBalanceMode = entries.firstOrNull { it.ptpCode == code } ?: AUTO
    }
}

@Serializable
enum class DynamicRange(val ptpCode: Int, val label: String) {
    AUTO(0xFFFF, "DR-Auto"),
    DR100(100, "DR100"),
    DR200(200, "DR200"),
    DR400(400, "DR400");

    companion object {
        fun fromPtpCode(code: Int): DynamicRange = entries.firstOrNull { it.ptpCode == code } ?: AUTO
    }
}

@Serializable
enum class DRangePriority(val ptpCode: Int, val labelTr: String) {
    OFF(0x0001, "Kapalı"),
    AUTO(0x0002, "Oto"),
    WEAK(0x0003, "Zayıf"),
    STRONG(0x0004, "Güçlü");

    companion object {
        fun fromPtpCode(code: Int): DRangePriority = entries.firstOrNull { it.ptpCode == code } ?: OFF
    }
}

@Serializable
enum class RecipeCategory(val labelTr: String) {
    ALL("Tümü"),
    STREET("Sokak"),
    PORTRAIT("Portre"),
    LANDSCAPE("Manzara"),
    NOSTALGIC("Nostaljik"),
    CINEMATIC("Sinematik"),
    NIGHT("Gece"),
    MONOCHROME("Siyah-Beyaz"),
    DAILY("Günlük")
}

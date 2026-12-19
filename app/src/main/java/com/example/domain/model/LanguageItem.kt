package com.example.domain.model

data class LanguageItem(
    val code: String,
    val displayName: String,
    val nativeName: String,
    val approxSizeMb: Int = 30,
    val isPriority: Boolean = false
)

object SupportedLanguages {
    const val AUTO_DETECT_CODE = "auto"
    const val BANGLA_CODE = "bn"
    const val ENGLISH_CODE = "en"

    val AUTO_DETECT = LanguageItem(
        code = AUTO_DETECT_CODE,
        displayName = "Auto-detect",
        nativeName = "Detect language",
        approxSizeMb = 0,
        isPriority = false
    )

    val BANGLA = LanguageItem(BANGLA_CODE, "Bangla", "বাংলা", approxSizeMb = 30, isPriority = true)
    val ENGLISH = LanguageItem(ENGLISH_CODE, "English", "English", approxSizeMb = 30, isPriority = true)

    /**
     * All 59 languages supported by Google ML Kit On-Device Translation.
     * Bangla and English are pinned first as priority languages.
     */
    val all: List<LanguageItem> = listOf(
        BANGLA,
        ENGLISH,
        LanguageItem("af", "Afrikaans", "Afrikaans", 30),
        LanguageItem("sq", "Albanian", "Shqip", 30),
        LanguageItem("ar", "Arabic", "العربية", 32),
        LanguageItem("be", "Belarusian", "Беларуская", 30),
        LanguageItem("bg", "Bulgarian", "Български", 30),
        LanguageItem("ca", "Catalan", "Català", 30),
        LanguageItem("zh", "Chinese", "中文", 35),
        LanguageItem("hr", "Croatian", "Hrvatski", 30),
        LanguageItem("cs", "Czech", "Čeština", 30),
        LanguageItem("da", "Danish", "Dansk", 30),
        LanguageItem("nl", "Dutch", "Nederlands", 30),
        LanguageItem("eo", "Esperanto", "Esperanto", 28),
        LanguageItem("et", "Estonian", "Eesti", 30),
        LanguageItem("fi", "Finnish", "Suomi", 30),
        LanguageItem("fr", "French", "Français", 31),
        LanguageItem("gl", "Galician", "Galego", 30),
        LanguageItem("ka", "Georgian", "ქართული", 30),
        LanguageItem("de", "German", "Deutsch", 31),
        LanguageItem("el", "Greek", "Ελληνικά", 31),
        LanguageItem("gu", "Gujarati", "ગુજરાતી", 31),
        LanguageItem("ht", "Haitian Creole", "Kreyòl ayisyen", 29),
        LanguageItem("he", "Hebrew", "עברית", 30),
        LanguageItem("hi", "Hindi", "हिन्दी", 32),
        LanguageItem("hu", "Hungarian", "Magyar", 30),
        LanguageItem("is", "Icelandic", "Íslenska", 30),
        LanguageItem("id", "Indonesian", "Bahasa Indonesia", 30),
        LanguageItem("ga", "Irish", "Gaeilge", 30),
        LanguageItem("it", "Italian", "Italiano", 31),
        LanguageItem("ja", "Japanese", "日本語", 34),
        LanguageItem("kn", "Kannada", "ಕನ್ನಡ", 31),
        LanguageItem("ko", "Korean", "한국어", 33),
        LanguageItem("lv", "Latvian", "Latviešu", 30),
        LanguageItem("lt", "Lithuanian", "Lietuvių", 30),
        LanguageItem("mk", "Macedonian", "Македонски", 30),
        LanguageItem("ms", "Malay", "Bahasa Melayu", 30),
        LanguageItem("mt", "Maltese", "Malti", 30),
        LanguageItem("mr", "Marathi", "मराठी", 31),
        LanguageItem("no", "Norwegian", "Norsk", 30),
        LanguageItem("fa", "Persian", "فارسی", 31),
        LanguageItem("pl", "Polish", "Polski", 30),
        LanguageItem("pt", "Portuguese", "Português", 31),
        LanguageItem("ro", "Romanian", "Română", 30),
        LanguageItem("ru", "Russian", "Русский", 32),
        LanguageItem("sk", "Slovak", "Slovenčina", 30),
        LanguageItem("sl", "Slovenian", "Slovenščina", 30),
        LanguageItem("es", "Spanish", "Español", 31),
        LanguageItem("sw", "Swahili", "Kiswahili", 29),
        LanguageItem("sv", "Swedish", "Svenska", 30),
        LanguageItem("tl", "Tagalog", "Tagalog", 29),
        LanguageItem("ta", "Tamil", "தமிழ்", 31),
        LanguageItem("te", "Telugu", "తెలుగు", 31),
        LanguageItem("th", "Thai", "ไทย", 31),
        LanguageItem("tr", "Turkish", "Türkçe", 30),
        LanguageItem("uk", "Ukrainian", "Українська", 31),
        LanguageItem("ur", "Urdu", "اردو", 31),
        LanguageItem("vi", "Vietnamese", "Tiếng Việt", 30),
        LanguageItem("cy", "Welsh", "Cymraeg", 30)
    )

    private val byCode: Map<String, LanguageItem> = all.associateBy { it.code }

    fun fromCode(code: String): LanguageItem? {
        if (code == AUTO_DETECT_CODE) return AUTO_DETECT
        return byCode[code.lowercase()]
    }

    fun displayNameFor(code: String): String =
        fromCode(code)?.displayName ?: code.uppercase()

    fun isSupported(code: String): Boolean = byCode.containsKey(code.lowercase())

    fun priorityPair(): List<LanguageItem> = listOf(BANGLA, ENGLISH)
}

package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.asm.engine.SyntaxTheme
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.Endianness
import com.example.asm.model.NumberBase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "asm_studio_settings")

enum class DisciplineProfile(
    val id: String,
    val labelEs: String,
    val labelEn: String,
    val summaryEs: String,
    val summaryEn: String,
    val recommendedArch: CpuArchitecture,
    val numberBase: NumberBase,
    val showInlineHex: Boolean,
    val stepDelayMs: Int
) {
    SYSTEMS_EMBEDDED(
        id = "systems_embedded",
        labelEs = "Sistemas y Embebidos",
        labelEn = "Systems & Embedded",
        summaryEs = "Enfocado en ARM64/RISC-V, memoria byte-a-byte y syscalls.",
        summaryEn = "Focused on ARM64/RISC-V, byte-level memory, and syscalls.",
        recommendedArch = CpuArchitecture.ARM64,
        numberBase = NumberBase.HEX,
        showInlineHex = true,
        stepDelayMs = 180
    ),
    REVERSE_ENGINEERING(
        id = "reverse_eng",
        labelEs = "Ingeniería Inversa",
        labelEn = "Reverse Engineering",
        summaryEs = "Desensamblado con opcodes hex en línea, registros en Hex y pila.",
        summaryEn = "Disassembly with inline hex opcodes, hex registers, and stack focus.",
        recommendedArch = CpuArchitecture.X86_64,
        numberBase = NumberBase.HEX,
        showInlineHex = true,
        stepDelayMs = 260
    ),
    RETRO_COMPUTING(
        id = "retro_8bit",
        labelEs = "Retro 8-Bit / Consolas",
        labelEn = "Retro 8-Bit / Consoles",
        summaryEs = "Perfil MOS 6502 con framebuffer $0200 y página cero.",
        summaryEn = "MOS 6502 profile with $0200 framebuffer and zero-page memory.",
        recommendedArch = CpuArchitecture.MOS6502,
        numberBase = NumberBase.HEX,
        showInlineHex = true,
        stepDelayMs = 120
    ),
    ACADEMIC_CS(
        id = "academic",
        labelEs = "Arquitectura Académica",
        labelEn = "Academic Architecture",
        summaryEs = "Valores decimales claros, ejecución pausada y pistas pedagógicas.",
        summaryEn = "Decimal display, paced stepping, and educational guidance.",
        recommendedArch = CpuArchitecture.RISCV64,
        numberBase = NumberBase.DECIMAL,
        showInlineHex = false,
        stepDelayMs = 350
    );

    companion object {
        fun fromId(id: String): DisciplineProfile = entries.firstOrNull { it.id == id } ?: SYSTEMS_EMBEDDED
    }
}

enum class AppLanguage(val code: String, val label: String) {
    ES("es", "Español"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String): AppLanguage = entries.firstOrNull { it.code == code } ?: ES
    }
}

data class IdeSettings(
    val darkTheme: Boolean = true,
    val fontSizeSp: Int = 14,
    val zoomScale: Float = 1.0f,
    val pinchToZoomEnabled: Boolean = true,
    val tabWidth: Int = 4,
    val showLineNumbers: Boolean = true,
    val showInlineHex: Boolean = false,
    val autoIndent: Boolean = true,
    val autocompleteEnabled: Boolean = true,
    val showShortcutBar: Boolean = true,
    val syntaxTheme: SyntaxTheme = SyntaxTheme.PREMIUM_CYBER,
    val defaultArchitecture: CpuArchitecture = CpuArchitecture.X86_64,
    val numberBase: NumberBase = NumberBase.HEX,
    val endianness: Endianness = Endianness.LITTLE,
    val stepDelayMs: Int = 180,
    val maxCyclesGuard: Int = 5000,
    val disciplineProfile: DisciplineProfile = DisciplineProfile.SYSTEMS_EMBEDDED,
    val language: AppLanguage = AppLanguage.ES,
    val syncFolderUri: String? = null,
    val syncFolderName: String? = null,
    val autoSyncOnSave: Boolean = false,
    val showPerformanceHud: Boolean = false,
    val completedSkillsCsv: String = "",
    val totalXp: Int = 0
) {
    val completedSkillIds: Set<String>
        get() = completedSkillsCsv.split(",").filter { it.isNotBlank() }.toSet()
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val FONT_SIZE = intPreferencesKey("font_size")
        val ZOOM_SCALE = floatPreferencesKey("zoom_scale")
        val PINCH_TO_ZOOM_ENABLED = booleanPreferencesKey("pinch_to_zoom_enabled")
        val TAB_WIDTH = intPreferencesKey("tab_width")
        val LINE_NUMBERS = booleanPreferencesKey("line_numbers")
        val INLINE_HEX = booleanPreferencesKey("inline_hex")
        val AUTO_INDENT = booleanPreferencesKey("auto_indent")
        val AUTOCOMPLETE_ENABLED = booleanPreferencesKey("autocomplete_enabled")
        val SHORTCUT_BAR = booleanPreferencesKey("shortcut_bar")
        val SYNTAX_THEME = stringPreferencesKey("syntax_theme")
        val DEFAULT_ARCH = stringPreferencesKey("default_arch")
        val NUMBER_BASE = stringPreferencesKey("number_base")
        val ENDIANNESS = stringPreferencesKey("endianness")
        val STEP_DELAY = intPreferencesKey("step_delay")
        val MAX_CYCLES = intPreferencesKey("max_cycles")
        val DISCIPLINE = stringPreferencesKey("discipline")
        val LANGUAGE = stringPreferencesKey("language")
        val SYNC_URI = stringPreferencesKey("sync_uri")
        val SYNC_NAME = stringPreferencesKey("sync_name")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val SHOW_PERFORMANCE_HUD = booleanPreferencesKey("show_performance_hud")
        val COMPLETED_SKILLS = stringPreferencesKey("completed_skills")
        val TOTAL_XP = intPreferencesKey("total_xp")
    }

    val settingsFlow: Flow<IdeSettings> = context.dataStore.data.map { prefs ->
        IdeSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            fontSizeSp = prefs[Keys.FONT_SIZE] ?: 14,
            zoomScale = (prefs[Keys.ZOOM_SCALE] ?: 1.0f).coerceIn(0.65f, 2.20f),
            pinchToZoomEnabled = prefs[Keys.PINCH_TO_ZOOM_ENABLED] ?: true,
            tabWidth = prefs[Keys.TAB_WIDTH] ?: 4,
            showLineNumbers = prefs[Keys.LINE_NUMBERS] ?: true,
            showInlineHex = prefs[Keys.INLINE_HEX] ?: false,
            autoIndent = prefs[Keys.AUTO_INDENT] ?: true,
            autocompleteEnabled = prefs[Keys.AUTOCOMPLETE_ENABLED] ?: true,
            showShortcutBar = prefs[Keys.SHORTCUT_BAR] ?: true,
            syntaxTheme = SyntaxTheme.fromId(prefs[Keys.SYNTAX_THEME] ?: SyntaxTheme.PREMIUM_CYBER.id),
            defaultArchitecture = CpuArchitecture.fromId(prefs[Keys.DEFAULT_ARCH] ?: CpuArchitecture.X86_64.id),
            numberBase = runCatching { NumberBase.valueOf(prefs[Keys.NUMBER_BASE] ?: NumberBase.HEX.name) }.getOrDefault(NumberBase.HEX),
            endianness = runCatching { Endianness.valueOf(prefs[Keys.ENDIANNESS] ?: Endianness.LITTLE.name) }.getOrDefault(Endianness.LITTLE),
            stepDelayMs = prefs[Keys.STEP_DELAY] ?: 180,
            maxCyclesGuard = prefs[Keys.MAX_CYCLES] ?: 5000,
            disciplineProfile = DisciplineProfile.fromId(prefs[Keys.DISCIPLINE] ?: DisciplineProfile.SYSTEMS_EMBEDDED.id),
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE] ?: AppLanguage.ES.code),
            syncFolderUri = prefs[Keys.SYNC_URI],
            syncFolderName = prefs[Keys.SYNC_NAME],
            autoSyncOnSave = prefs[Keys.AUTO_SYNC] ?: false,
            showPerformanceHud = prefs[Keys.SHOW_PERFORMANCE_HUD] ?: false,
            completedSkillsCsv = prefs[Keys.COMPLETED_SKILLS] ?: "",
            totalXp = prefs[Keys.TOTAL_XP] ?: 0
        )
    }

    suspend fun updateSettings(transform: (IdeSettings) -> IdeSettings) {
        context.dataStore.edit { prefs ->
            val current = IdeSettings(
                darkTheme = prefs[Keys.DARK_THEME] ?: true,
                fontSizeSp = prefs[Keys.FONT_SIZE] ?: 14,
                zoomScale = (prefs[Keys.ZOOM_SCALE] ?: 1.0f).coerceIn(0.65f, 2.20f),
                pinchToZoomEnabled = prefs[Keys.PINCH_TO_ZOOM_ENABLED] ?: true,
                tabWidth = prefs[Keys.TAB_WIDTH] ?: 4,
                showLineNumbers = prefs[Keys.LINE_NUMBERS] ?: true,
                showInlineHex = prefs[Keys.INLINE_HEX] ?: false,
                autoIndent = prefs[Keys.AUTO_INDENT] ?: true,
                autocompleteEnabled = prefs[Keys.AUTOCOMPLETE_ENABLED] ?: true,
                showShortcutBar = prefs[Keys.SHORTCUT_BAR] ?: true,
                syntaxTheme = SyntaxTheme.fromId(prefs[Keys.SYNTAX_THEME] ?: SyntaxTheme.PREMIUM_CYBER.id),
                defaultArchitecture = CpuArchitecture.fromId(prefs[Keys.DEFAULT_ARCH] ?: CpuArchitecture.X86_64.id),
                numberBase = runCatching { NumberBase.valueOf(prefs[Keys.NUMBER_BASE] ?: NumberBase.HEX.name) }.getOrDefault(NumberBase.HEX),
                endianness = runCatching { Endianness.valueOf(prefs[Keys.ENDIANNESS] ?: Endianness.LITTLE.name) }.getOrDefault(Endianness.LITTLE),
                stepDelayMs = prefs[Keys.STEP_DELAY] ?: 180,
                maxCyclesGuard = prefs[Keys.MAX_CYCLES] ?: 5000,
                disciplineProfile = DisciplineProfile.fromId(prefs[Keys.DISCIPLINE] ?: DisciplineProfile.SYSTEMS_EMBEDDED.id),
                language = AppLanguage.fromCode(prefs[Keys.LANGUAGE] ?: AppLanguage.ES.code),
                syncFolderUri = prefs[Keys.SYNC_URI],
                syncFolderName = prefs[Keys.SYNC_NAME],
                autoSyncOnSave = prefs[Keys.AUTO_SYNC] ?: false,
                showPerformanceHud = prefs[Keys.SHOW_PERFORMANCE_HUD] ?: false,
                completedSkillsCsv = prefs[Keys.COMPLETED_SKILLS] ?: "",
                totalXp = prefs[Keys.TOTAL_XP] ?: 0
            )
            val next = transform(current)
            prefs[Keys.DARK_THEME] = next.darkTheme
            prefs[Keys.FONT_SIZE] = next.fontSizeSp
            prefs[Keys.ZOOM_SCALE] = next.zoomScale.coerceIn(0.65f, 2.20f)
            prefs[Keys.PINCH_TO_ZOOM_ENABLED] = next.pinchToZoomEnabled
            prefs[Keys.TAB_WIDTH] = next.tabWidth
            prefs[Keys.LINE_NUMBERS] = next.showLineNumbers
            prefs[Keys.INLINE_HEX] = next.showInlineHex
            prefs[Keys.AUTO_INDENT] = next.autoIndent
            prefs[Keys.AUTOCOMPLETE_ENABLED] = next.autocompleteEnabled
            prefs[Keys.SHORTCUT_BAR] = next.showShortcutBar
            prefs[Keys.SYNTAX_THEME] = next.syntaxTheme.id
            prefs[Keys.DEFAULT_ARCH] = next.defaultArchitecture.id
            prefs[Keys.NUMBER_BASE] = next.numberBase.name
            prefs[Keys.ENDIANNESS] = next.endianness.name
            prefs[Keys.STEP_DELAY] = next.stepDelayMs
            prefs[Keys.MAX_CYCLES] = next.maxCyclesGuard
            prefs[Keys.DISCIPLINE] = next.disciplineProfile.id
            prefs[Keys.LANGUAGE] = next.language.code
            if (next.syncFolderUri != null) prefs[Keys.SYNC_URI] = next.syncFolderUri else prefs.remove(Keys.SYNC_URI)
            if (next.syncFolderName != null) prefs[Keys.SYNC_NAME] = next.syncFolderName else prefs.remove(Keys.SYNC_NAME)
            prefs[Keys.AUTO_SYNC] = next.autoSyncOnSave
            prefs[Keys.SHOW_PERFORMANCE_HUD] = next.showPerformanceHud
            prefs[Keys.COMPLETED_SKILLS] = next.completedSkillsCsv
            prefs[Keys.TOTAL_XP] = next.totalXp
        }
    }

    suspend fun applyDisciplineProfile(profile: DisciplineProfile) {
        updateSettings {
            it.copy(
                disciplineProfile = profile,
                defaultArchitecture = profile.recommendedArch,
                numberBase = profile.numberBase,
                showInlineHex = profile.showInlineHex,
                stepDelayMs = profile.stepDelayMs
            )
        }
    }

    suspend fun recordSkillCompletion(skillId: String, xp: Int) {
        updateSettings { current ->
            if (skillId in current.completedSkillIds) current
            else {
                val updatedSet = current.completedSkillIds + skillId
                current.copy(
                    completedSkillsCsv = updatedSet.joinToString(","),
                    totalXp = current.totalXp + xp
                )
            }
        }
    }
}

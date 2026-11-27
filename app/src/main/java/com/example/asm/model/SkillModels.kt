package com.example.asm.model

data class SkillChallenge(
    val id: String,
    val architecture: CpuArchitecture,
    val titleEs: String,
    val titleEn: String,
    val difficulty: SkillDifficulty,
    val xpReward: Int,
    val objectiveEs: String,
    val objectiveEn: String,
    val hintEs: String,
    val hintEn: String,
    val starterCode: String,
    val expectedRegisterCheck: Pair<String, Long>? = null,
    val expectedOutputContains: String? = null,
    val expectedMemoryCheck: Pair<Long, Byte>? = null
)

enum class SkillDifficulty(val labelEs: String, val labelEn: String) {
    BASIC("Inicial", "Starter"),
    INTERMEDIATE("Intermedio", "Intermediate"),
    ADVANCED("Avanzado", "Advanced")
}

data class ShortcutSpec(
    val keys: String,
    val titleEs: String,
    val titleEn: String,
    val descriptionEs: String,
    val descriptionEn: String,
    val category: String
)

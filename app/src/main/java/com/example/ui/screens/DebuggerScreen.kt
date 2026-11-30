package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.asm.engine.MultiArchAssembler
import com.example.asm.engine.MultiArchVm
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.NumberBase
import com.example.asm.model.RamTelemetryPoint
import com.example.asm.model.VmState
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.IdeSettings
import com.example.ui.components.ArchBadgePill
import com.example.ui.components.BiosVideoDisplayCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.RamUsageChartCard
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroRose
import com.example.ui.theme.HeroViolet
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebuggerScreen(
    compiledProgram: CompiledProgram?,
    vmState: VmState?,
    ramHistory: List<RamTelemetryPoint>,
    isRunning: Boolean,
    settings: IdeSettings,
    onCompile: () -> Unit,
    onRunOrPause: () -> Unit,
    onStep: () -> Unit,
    onReset: () -> Unit,
    onChangeStepDelay: (Int) -> Unit,
    onChangeNumberBase: (NumberBase) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEs = settings.language == AppLanguage.ES
    if (vmState == null || compiledProgram == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Memory, contentDescription = null, tint = HeroCyan, modifier = Modifier.size(48.dp))
                Text(if (isEs) "Compila un programa para iniciar el Debugger." else "Assemble a program to start debugging.")
                Button(onClick = onCompile) {
                    Text(if (isEs) "Compilar Ahora" else "Assemble Now")
                }
            }
        }
        return
    }

    val arch = vmState.architecture
    var memoryViewStart by remember(arch, vmState.dataBase) {
        mutableLongStateOf(if (arch == CpuArchitecture.MOS6502) 0x0200L else vmState.dataBase)
    }
    var customAddressText by remember { mutableStateOf("") }
    var selectedByteAddress by remember { mutableStateOf<Long?>(null) }

    val recentWriteAddrs = remember(vmState.lastMemoryWrites) {
        buildSet {
            vmState.lastMemoryWrites.forEach { ev ->
                for (i in 0 until ev.size) add(ev.address + i)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Execution Control Deck
            item {
                HeroGlassCard(borderColor = HeroCyan.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isEs) "Debugger en Tiempo Real" else "Real-Time CPU Debugger",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "PC: 0x${vmState.pc.toString(16).uppercase()} · ${if (isEs) "Ciclos" else "Cycles"}: ${vmState.cycleCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = HeroCyan
                            )
                        }
                        ArchBadgePill(arch)
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRunOrPause,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("debug_run_button")
                        ) {
                            Icon(if (isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRunning) (if (isEs) "Pausa" else "Pause") else "Run")
                        }
                        Button(
                            onClick = onStep,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("debug_step_button")
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isEs) "Paso" else "Step")
                        }
                        IconButton(
                            onClick = onReset,
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .testTag("debug_reset_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = "Reset CPU")
                        }
                        IconButton(
                            onClick = onCompile,
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .testTag("debug_compile_button")
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = "Recompile")
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isEs) "Velocidad (${settings.stepDelayMs} ms/paso)" else "Step Speed (${settings.stepDelayMs} ms)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val statusLabel = when {
                            vmState.lastError != null -> "ERROR"
                            vmState.halted -> "HALT (${vmState.exitCode ?: 0})"
                            isRunning -> "RUNNING"
                            else -> "READY"
                        }
                        val statusColor = when {
                            vmState.lastError != null -> HeroRose
                            vmState.halted -> HeroAmber
                            isRunning -> HeroEmerald
                            else -> HeroCyan
                        }
                        Surface(
                            color = statusColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Slider(
                        value = settings.stepDelayMs.toFloat(),
                        onValueChange = { onChangeStepDelay(it.roundToInt()) },
                        valueRange = 0f..500f,
                        modifier = Modifier.testTag("debug_speed_slider")
                    )
                }
            }

            // Real-Time RAM Usage Area Chart
            item {
                RamUsageChartCard(
                    ramHistory = ramHistory,
                    totalRamBytes = MultiArchVm.RAM_SIZE,
                    isSpanish = isEs
                )
            }

            // CPU Flags + Registers Grid
            item {
                HeroGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isEs) "Registros y Banderas" else "Registers & Flags",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NumberBase.entries.forEach { base ->
                                val active = settings.numberBase == base
                                FilterChip(
                                    selected = active,
                                    onClick = { onChangeNumberBase(base) },
                                    label = { Text(base.name.take(3)) },
                                    modifier = Modifier.testTag("base_chip_${base.name}")
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    // Flags strip
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlagChip("Z", vmState.flags.zero)
                        FlagChip("N", vmState.flags.negative)
                        FlagChip("C", vmState.flags.carry)
                        FlagChip("V", vmState.flags.overflow)
                    }

                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        vmState.registers.forEach { (reg, value) ->
                            val changed = reg in vmState.changedRegisters
                            val formatted = formatRegisterValue(value, settings.numberBase, arch == CpuArchitecture.MOS6502)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (changed) HeroEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (changed) HeroEmerald else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .widthIn(min = 104.dp)
                                    .weight(1f, fill = false)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                        text = reg,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (changed) HeroEmerald else HeroCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = formatted,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Special 6502 Framebuffer Matrix ($0200-$023F)
            if (arch == CpuArchitecture.MOS6502) {
                item {
                    HeroGlassCard(borderColor = HeroAmber.copy(alpha = 0.55f)) {
                        Text(
                            text = "MOS 6502 Framebuffer (\$0200–\$023F)",
                            style = MaterialTheme.typography.titleMedium,
                            color = HeroAmber
                        )
                        Spacer(Modifier.height(8.dp))
                        val baseIdx = (0x0200L - vmState.memoryBase).toInt()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (row in 0 until 4) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for (col in 0 until 16) {
                                        val idx = baseIdx + row * 16 + col
                                        val byteVal = if (idx in vmState.memory.indices) vmState.memory[idx].toInt() and 0xFF else 0
                                        val pxColor = pixelPaletteColor(byteVal)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(pxColor)
                                                .border(0.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Real-Time Hex + ASCII Memory Inspector
            item {
                HeroGlassCard {
                    Text(
                        text = if (isEs) "Inspector de Memoria RAM (Hex + ASCII)" else "Real-Time RAM Inspector (Hex + ASCII)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val segments = if (arch == CpuArchitecture.MOS6502) {
                            listOf(
                                "Pixel \$0200" to 0x0200L,
                                ".data \$0400" to 0x0400L,
                                ".text \$0600" to 0x0600L,
                                "Stack \$0100" to 0x0100L,
                                "ZeroPage \$00" to 0x0000L
                            )
                        } else {
                            listOf(
                                ".data" to vmState.dataBase,
                                ".text" to vmState.codeBase,
                                "Stack (SP)" to (vmState.sp - 32L).coerceAtLeast(vmState.memoryBase)
                            )
                        }
                        items(segments) { (label, addr) ->
                            FilterChip(
                                selected = memoryViewStart == addr,
                                onClick = { memoryViewStart = addr },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customAddressText,
                            onValueChange = { customAddressText = it },
                            placeholder = { Text("0x00402000 / \$0200") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("memory_jump_input")
                        )
                        Button(
                            onClick = {
                                val parsed = MultiArchAssembler.parseNumber(customAddressText)
                                if (parsed != null) {
                                    memoryViewStart = parsed.coerceIn(vmState.memoryBase, vmState.memoryBase + vmState.memory.size - 64)
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("memory_jump_button")
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = "Jump", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isEs) "Ir" else "Go")
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Byte Inspector Detail Banner
                    selectedByteAddress?.let { selAddr ->
                        val idx = (selAddr - vmState.memoryBase).toInt()
                        if (idx in vmState.memory.indices) {
                            val uByte = vmState.memory[idx].toInt() and 0xFF
                            val ch = if (uByte in 32..126) uByte.toChar().toString() else "."
                            Surface(
                                color = HeroCyan.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, HeroCyan.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                Text(
                                    text = "0x${selAddr.toString(16).uppercase()} -> HEX: 0x${"%02X".format(uByte)} | DEC: $uByte | BIN: ${uByte.toString(2).padStart(8, '0')} | ASCII: '$ch'",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HeroCyan,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    // 12 rows x 8 bytes = 96 bytes live memory window
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        for (rowIdx in 0 until 12) {
                            val rowAddr = memoryViewStart + rowIdx * 8L
                            val memOffset = (rowAddr - vmState.memoryBase).toInt()
                            if (memOffset !in vmState.memory.indices) continue

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "%06X".format(rowAddr),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HeroViolet,
                                    modifier = Modifier.widthIn(min = 56.dp)
                                )
                                for (col in 0 until 8) {
                                    val byteAddr = rowAddr + col
                                    val idx = memOffset + col
                                    val bVal = if (idx in vmState.memory.indices) vmState.memory[idx].toInt() and 0xFF else 0
                                    val isWritten = byteAddr in recentWriteAddrs
                                    val isSelected = selectedByteAddress == byteAddr
                                    Text(
                                        text = "%02X".format(bVal),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isWritten || isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            isSelected -> Color(0xFF090D16)
                                            isWritten -> HeroEmerald
                                            bVal == 0 -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                when {
                                                    isSelected -> HeroCyan
                                                    isWritten -> HeroEmerald.copy(alpha = 0.18f)
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .clickable { selectedByteAddress = byteAddr }
                                            .padding(horizontal = 3.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                val ascii = (0 until 8).joinToString("") { col ->
                                    val idx = memOffset + col
                                    val u = if (idx in vmState.memory.indices) vmState.memory[idx].toInt() and 0xFF else 0
                                    if (u in 32..126) u.toChar().toString() else "."
                                }
                                Text(
                                    text = ascii,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HeroAmber.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            if (vmState.biosVideo.modeConfigured || !vmState.biosVideo.realModeActive) {
                item {
                    BiosVideoDisplayCard(
                        biosVideo = vmState.biosVideo,
                        isSpanish = isEs
                    )
                }
            }

            // Live Console + Disassembly
            item {
                HeroGlassCard {
                    Text(
                        text = if (isEs) "Desensamblado y Pila de Llamadas" else "Disassembly & Call Stack",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Call Stack: ${vmState.callStack.joinToString(" -> ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HeroViolet
                    )
                    if (vmState.consoleOutput.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HeroEmerald.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "stdout > ${vmState.consoleOutput}",
                                style = MaterialTheme.typography.labelMedium,
                                color = HeroEmerald,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val instrList = remember(compiledProgram) {
                        compiledProgram.instructions.values.sortedBy { it.address }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        instrList.forEach { instr ->
                            val isActive = instr.address == vmState.pc && !vmState.halted
                            val hexBytes = instr.rawBytes.joinToString(" ") { "%02X".format(it) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isActive) HeroCyan.copy(alpha = 0.16f) else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "0x%X".format(instr.address),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) HeroCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = hexBytes,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HeroViolet,
                                    modifier = Modifier.width(86.dp)
                                )
                                Text(
                                    text = "${instr.mnemonic} ${instr.operands.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isActive) HeroCyan else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlagChip(name: String, active: Boolean) {
    Surface(
        color = if (active) HeroEmerald.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (active) HeroEmerald else MaterialTheme.colorScheme.outline)
    ) {
        Text(
            text = "$name:${if (active) 1 else 0}",
            style = MaterialTheme.typography.labelMedium,
            color = if (active) HeroEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

private fun formatRegisterValue(value: Long, base: NumberBase, is8Bit: Boolean): String {
    val masked = if (is8Bit) value and 0xFFL else value
    return when (base) {
        NumberBase.HEX -> if (is8Bit) "0x%02X".format(masked) else "0x%X".format(masked)
        NumberBase.DECIMAL -> masked.toString()
        NumberBase.BINARY -> "0b" + masked.toString(2).padStart(if (is8Bit) 8 else 16, '0')
    }
}

private fun pixelPaletteColor(code: Int): Color {
    val shade = ((code % 16) * 14 + 24).coerceIn(24, 240)
    return Color(shade, shade, (shade + 10).coerceAtMost(255))
}

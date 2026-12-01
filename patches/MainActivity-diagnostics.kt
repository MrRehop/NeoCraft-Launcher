package org.neocraft.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.widget.ScrollView
import org.neocraft.neomod.android.AndroidGameDiscovery
import org.neocraft.neomod.android.GameDiscoveryResult
import org.neocraft.neomod.core.GameBuildMatch
import org.neocraft.neomod.core.ReviewedGameBuilds
import org.neocraft.neomod.core.NcpPackageReader
import org.neocraft.neomod.core.NcpPackageStore
import org.neocraft.neomod.core.NcpProfileStore
import org.neocraft.neomod.core.NcpProfileRevalidator
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var checkButton: Button
    private lateinit var launchButton: Button
    private lateinit var copyButton: Button
    private lateinit var ncpButton: Button
    private lateinit var installNcpButton: Button
    private lateinit var manageNcpButton: Button
    private lateinit var profilesButton: Button
    private lateinit var createProfileButton: Button
    private var diagnosticReport: String? = null
    private val inspectionExecutor = Executors.newSingleThreadExecutor()
    private var inspectionToken = 0

    private companion object {
        const val REQUEST_NCP_PACKAGE = 4101
        const val REQUEST_INSTALL_NCP_PACKAGE = 4102
        const val MAX_NCP_ARCHIVE_BYTES = 128L * 1024 * 1024
        const val MAX_DEX_BYTES = 64 * 1024 * 1024
        const val MAX_DEX_FILES = 8
        const val MAX_DEX_STRINGS = 1_000_000
        const val MAX_DEX_TYPES = 250_000
        const val MAX_DEX_CLASSES = 150_000
        const val MAX_DEX_METHODS = 200_000
        const val CURRENT_NEOMOD_API_VERSION = "1.0.0"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (24 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(padding, padding, padding, padding)
        }
        val title = TextView(this).apply {
            text = "NeoCraft Launcher"
            textSize = 28f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Minecraft ещё не проверена"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, padding, 0, padding)
        }
        checkButton = Button(this).apply {
            text = "Проверить Minecraft"
            setOnClickListener { inspectGame() }
        }
        launchButton = Button(this).apply {
            text = "Запустить Minecraft"
            isEnabled = false
            setOnClickListener { launchMinecraft() }
        }
        copyButton = Button(this).apply {
            text = "Скопировать диагностику"
            isEnabled = false
            setOnClickListener { copyDiagnostics() }
        }
        ncpButton = Button(this).apply {
            text = "Проверить NCP-пакет"
            setOnClickListener { chooseNcpPackage(REQUEST_NCP_PACKAGE) }
        }
        installNcpButton = Button(this).apply {
            text = "Установить NCP (только данные)"
            setOnClickListener { chooseNcpPackage(REQUEST_INSTALL_NCP_PACKAGE) }
        }
        manageNcpButton = Button(this).apply {
            text = "Управление NCP-пакетами"
            setOnClickListener { showInstalledNcpPackages() }
        }
        profilesButton = Button(this).apply {
            text = "Профили NeoMod (просмотр)"
            setOnClickListener { showNeoModProfiles() }
        }
        createProfileButton = Button(this).apply {
            text = "Создать профиль NeoMod"
            setOnClickListener { beginCreateNeoModProfile() }
        }
        val mods = Button(this).apply {
            text = "NeoMod — скоро"
            isEnabled = false
        }
        layout.addView(title)
        layout.addView(status)
        layout.addView(checkButton)
        layout.addView(launchButton)
        layout.addView(copyButton)
        layout.addView(ncpButton)
        layout.addView(installNcpButton)
        layout.addView(manageNcpButton)
        layout.addView(profilesButton)
        layout.addView(createProfileButton)
        layout.addView(mods)
        val scroll = ScrollView(this).apply { addView(layout) }
        setContentView(scroll)
    }

    private fun inspectGame() {
        diagnosticReport = null
        copyButton.isEnabled = false
        launchButton.isEnabled = false
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Проверка Minecraft и анализ APK…"
        val request = ++inspectionToken

        inspectionExecutor.execute {
            val result = try {
                AndroidGameDiscovery(this).inspect("com.mojang.minecraftpe")
            } catch (error: Exception) {
                GameDiscoveryResult.Unknown(
                    "Unexpected diagnostic error: ${error.message ?: error.javaClass.simpleName}"
                )
            }

            val (report, display) = when (result) {
                is GameDiscoveryResult.Found -> {
                    val game = result.fingerprint
                    val signers = game.signingCertificateSha256.orEmpty().sorted()
                    val match = ReviewedGameBuilds.registry.match(game)
                    val compatibility = when (match) {
                        is GameBuildMatch.Supported -> "ПОДТВЕРЖДЕНА: ${match.build.buildId}"
                        is GameBuildMatch.Unknown -> "НЕ ПОДТВЕРЖДЕНА: ${match.reason}"
                    }
                    val reportText = buildString {
                        appendLine("NeoCraft diagnostic report")
                        appendLine("Package: ${game.packageName}")
                        appendLine("Version name: ${game.versionName ?: "unknown"}")
                        appendLine("Version code: ${game.versionCode}")
                        appendLine("Current signer SHA-256:")
                        if (signers.isEmpty()) appendLine("unavailable")
                        else signers.forEach(::appendLine)
                        appendLine("Artifact digests:")
                        if (game.artifactDigests.isEmpty()) appendLine("unavailable (Android did not expose readable APK paths)")
                        else game.artifactDigests.toSortedMap().forEach { (name, digest) -> appendLine("$name SHA-256: $digest") }
                        appendLine("NeoMod compatibility: $compatibility")
                        appendLine("APK structure:")
                        inspectApkStructure(game.packageName).forEach(::appendLine)
                    }
                    val displayText = "Minecraft найдена\nВерсия: ${game.versionName ?: "неизвестна"}" +
                        "\nversionCode: ${game.versionCode}" +
                        "\nSHA-256 сертификата: ${signers.joinToString().ifEmpty { "нет данных" }}" +
                        "\n\nСовместимость NeoCraft: " +
                        when (match) {
                            is GameBuildMatch.Supported -> "подтверждена (${match.build.buildId})"
                            is GameBuildMatch.Unknown -> "не подтверждена\nПричина: ${match.reason}"
                        } +
                        "\n\nSHA-256 APK и структура архива доступны в скопированном отчёте."
                    reportText to displayText
                }
                is GameDiscoveryResult.NotInstalled -> {
                    "NeoCraft diagnostic report\nPackage: ${result.packageName}\nStatus: not installed" to
                        "Minecraft не найдена: ${result.packageName}"
                }
                is GameDiscoveryResult.Unknown -> {
                    "NeoCraft diagnostic report\nStatus: unknown\nReason: ${result.reason}" to
                        "Не удалось проверить Minecraft:\n${result.reason}"
                }
            }

            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                diagnosticReport = report
                status.text = display
                copyButton.isEnabled = true
                launchButton.isEnabled = result is GameDiscoveryResult.Found
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
            }
        }
    }

    override fun onDestroy() {
        inspectionToken++
        inspectionExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun inspectApkStructure(packageName: String): List<String> {
        val appInfo = try {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                packageManager.getApplicationInfo(packageName, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
        } catch (error: Exception) {
            return listOf("APK structure: unavailable (${error.javaClass.simpleName})")
        }

        val apkPaths = buildList {
            appInfo.sourceDir?.let(::add)
            appInfo.splitSourceDirs?.forEach(::add)
        }.distinct()
        val output = mutableListOf<String>()
        for (path in apkPaths) {
            output += "APK: ${java.io.File(path).name}"
            try {
                java.util.zip.ZipFile(path).use { zip ->
                    val dex = mutableListOf<String>()
                    val native = mutableListOf<String>()
                    val assetRoots = sortedSetOf<String>()
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement().name
                        if (name.matches(Regex("classes(\\d*)\\.dex"))) dex += name
                        if (name.startsWith("lib/") && name.endsWith(".so")) native += name
                        if (name.startsWith("assets/")) {
                            val root = name.removePrefix("assets/").substringBefore("/")
                            if (root.isNotBlank()) assetRoots += root
                        }
                    }
                    output += "DEX entries: ${dex.sorted().joinToString().ifEmpty { "none listed" }}"
                    output += "Native libraries: ${native.sorted().joinToString().ifEmpty { "none listed" }}"
                    output += "Asset top-level entries: ${assetRoots.joinToString().ifEmpty { "none listed" }}"
                    val dexNames = dex.sorted()
                    dexNames.take(MAX_DEX_FILES).forEach { dexName ->
                        output += inspectDexClasses(zip, dexName)
                    }
                    if (dexNames.size > MAX_DEX_FILES) {
                        output += "DEX scan limited to the first $MAX_DEX_FILES files; ${dexNames.size - MAX_DEX_FILES} additional DEX files were skipped"
                    }
                    output += inspectAndroidComponents(packageName)
                }
            } catch (error: Exception) {
                output += "ZIP inspection failed: ${error.javaClass.simpleName}: ${error.message ?: "no details"}"
            }
        }
        return output
    }

    private fun inspectDexClasses(zip: java.util.zip.ZipFile, dexName: String): String {
        return try {
            val dexEntry = zip.getEntry(dexName) ?: error("DEX entry is missing")
            require(dexEntry.size < 0L || dexEntry.size <= MAX_DEX_BYTES.toLong()) {
                "DEX entry exceeds the ${MAX_DEX_BYTES}-byte inspection limit"
            }
            val bytes = zip.getInputStream(dexEntry).use { input ->
                val output = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(chunk)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_DEX_BYTES) { "DEX entry exceeds the inspection limit" }
                    output.write(chunk, 0, count)
                }
                output.toByteArray()
            }
            val buffer = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            fun readInt(offset: Int): Int {
                require(offset >= 0 && offset <= bytes.size - 4) { "DEX offset out of bounds" }
                return buffer.getInt(offset)
            }
            fun readUleb(offset: Int): Pair<Int, Int> {
                var value = 0
                var shift = 0
                var cursor = offset
                while (shift < 35) {
                    require(cursor in bytes.indices) { "ULEB128 out of bounds" }
                    val b = bytes[cursor++].toInt() and 0xff
                    value = value or ((b and 0x7f) shl shift)
                    if ((b and 0x80) == 0) return value to cursor
                    shift += 7
                }
                error("Invalid ULEB128")
            }
            require(bytes.size >= 112 && String(bytes, 0, 4, Charsets.US_ASCII) == "dex\n") { "Invalid DEX header" }
            val stringCount = readInt(56)
            val stringOffset = readInt(60)
            val typeCount = readInt(64)
            val typeOffset = readInt(68)
            val classCount = readInt(96)
            val classOffset = readInt(100)
            require(stringCount in 0..MAX_DEX_STRINGS && typeCount in 0..MAX_DEX_TYPES && classCount in 0..MAX_DEX_CLASSES) {
                "DEX table sizes exceed safe inspection limits"
            }
            val cache = HashMap<Int, String>()
            fun stringAt(index: Int): String = cache.getOrPut(index) {
                require(index in 0 until stringCount) { "Invalid string index" }
                val dataOffset = readInt(stringOffset + index * 4)
                val (_, start) = readUleb(dataOffset)
                var end = start
                while (end < bytes.size && bytes[end].toInt() != 0) end++
                require(end < bytes.size) { "Unterminated DEX string" }
                String(bytes, start, end - start, Charsets.UTF_8)
            }
            val classNames = sortedSetOf<String>()
            for (i in 0 until classCount) {
                val classIndex = readInt(classOffset + i * 32)
                require(classIndex in 0 until typeCount) { "Invalid class type index" }
                val descriptorIndex = readInt(typeOffset + classIndex * 4)
                val descriptor = stringAt(descriptorIndex)
                if (descriptor.startsWith("L") && descriptor.endsWith(";")) {
                    classNames += descriptor.substring(1, descriptor.length - 1).replace("/", ".")
                }
            }
            var nativeMethodCount = 0
            val nativeMethodSample = mutableListOf<String>()
            val relevantNativeMethodSample = mutableListOf<String>()
            val patchClassMethodSample = mutableListOf<String>()
            try {
                val methodCount = readInt(88)
                val methodOffset = readInt(92)
                require(methodCount in 0..MAX_DEX_METHODS) { "DEX method table exceeds safe inspection limits" }
                val owners = HashMap<Int, String>()
                for (i in 0 until classCount) {
                    val classIndex = readInt(classOffset + i * 32)
                    val descriptor = stringAt(readInt(typeOffset + classIndex * 4))
                    if (descriptor.startsWith("L") && descriptor.endsWith(";")) {
                        owners[classIndex] = descriptor.substring(1, descriptor.length - 1).replace("/", ".")
                    }
                }
                fun scanMethods(start: Int, size: Int) {
                    var cursor = start
                    var methodIndex = 0
                    repeat(size) {
                        val (diff, p1) = readUleb(cursor)
                        val (flags, p2) = readUleb(p1)
                        val (codeOffset, p3) = readUleb(p2)
                        cursor = p3
                        methodIndex += diff
                        require(methodIndex in 0 until methodCount) { "Invalid DEX method index" }
                        val item = methodOffset + methodIndex * 8
                        require(item >= 0 && item <= bytes.size - 8) { "DEX method item out of bounds" }
                        val ownerIndex = buffer.getShort(item).toInt() and 0xffff
                        val nameIndex = readInt(item + 4)
                        val owner = owners[ownerIndex] ?: "type#$ownerIndex"
                        val method = owner + "." + stringAt(nameIndex)
                        if ((flags and 0x100) != 0) {
                            nativeMethodCount++
                            if (nativeMethodSample.size < 100) nativeMethodSample += method
                            if ((owner.startsWith("com.mojang.") || owner.startsWith("net.minecraft.") || owner.startsWith("com.modscraft.")) && relevantNativeMethodSample.size < 200) {
                                relevantNativeMethodSample += method
                            }
                        }
                        if ((owner == "com.modscraft.mcpepatch.Patches" || owner == "com.modscraft.mcpepatch.KillerApplication") && patchClassMethodSample.size < 200) {
                            val codeInfo = if (codeOffset == 0) {
                                "no code body"
                            } else {
                                try {
                                    val registers = buffer.getShort(codeOffset).toInt() and 0xffff
                                    val ins = buffer.getShort(codeOffset + 2).toInt() and 0xffff
                                    val outs = buffer.getShort(codeOffset + 4).toInt() and 0xffff
                                    val tries = buffer.getShort(codeOffset + 6).toInt() and 0xffff
                                    val instructionUnits = readInt(codeOffset + 12)
                                    require(instructionUnits in 0..65536) { "Invalid DEX instruction count" }
                                    require(codeOffset >= 0 && codeOffset <= bytes.size - 16 &&
                                        instructionUnits <= (bytes.size - codeOffset - 16) / 2) { "DEX code item out of bounds" }
                                    val dumpUnits = minOf(instructionUnits, 128)
                                    val rawInstructions = (0 until dumpUnits).joinToString(" ") { index ->
                                        (buffer.getShort(codeOffset + 16 + index * 2).toInt() and 0xffff)
                                            .toString(16).padStart(4, '0')
                                    }
                                    val dumpSuffix = if (instructionUnits > dumpUnits) " … (truncated)" else ""
                                    "codeOff=$codeOffset registers=$registers ins=$ins outs=$outs tries=$tries instructionUnits=$instructionUnits rawCodeUnits[$dumpUnits]=$rawInstructions$dumpSuffix"
                                } catch (error: Exception) {
                                    "code metadata unavailable: " + error.javaClass.simpleName
                                }
                            }
                            patchClassMethodSample += method + " [access=0x" + flags.toString(16) + ", $codeInfo]"
                        }
                    }
                }
                for (i in 0 until classCount) {
                    val dataOffset = readInt(classOffset + i * 32 + 24)
                    if (dataOffset == 0) continue
                    var cursor = dataOffset
                    val (staticFields, p1) = readUleb(cursor); cursor = p1
                    val (instanceFields, p2) = readUleb(cursor); cursor = p2
                    val (directMethods, p3) = readUleb(cursor); cursor = p3
                    val (virtualMethods, p4) = readUleb(cursor); cursor = p4
                    repeat(staticFields + instanceFields) {
                        val (_, pA) = readUleb(cursor)
                        val (_, pB) = readUleb(pA)
                        cursor = pB
                    }
                    scanMethods(cursor, directMethods)
                    repeat(directMethods) {
                        val (_, pA) = readUleb(cursor)
                        val (_, pB) = readUleb(pA)
                        val (_, pC) = readUleb(pB)
                        cursor = pC
                    }
                    scanMethods(cursor, virtualMethods)
                }
            } catch (error: Exception) {
                nativeMethodSample.clear()
                relevantNativeMethodSample.clear()
                patchClassMethodSample.clear()
                nativeMethodSample += "Native method scan failed: " + error.javaClass.simpleName + ": " + (error.message ?: "no details")
                nativeMethodCount = -1
            }
            val packageCounts = classNames.mapNotNull { it.substringBeforeLast(".", "").takeIf { p -> p.isNotBlank() } }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(15)
            val mojangSample = classNames.filter { it.startsWith("com.mojang.") || it.startsWith("net.minecraft.") }.take(40)
            dexName + " defined classes: " + classNames.size +
                "\n" + dexName + " package prefixes: " + packageCounts.joinToString { it.key + " (" + it.value + ")" }.ifEmpty { "none" } +
                "\n" + dexName + " Mojang/Minecraft sample: " + mojangSample.joinToString().ifEmpty { "none in selected namespaces" } +
                "\n" + dexName + " native methods: " + if (nativeMethodCount < 0) nativeMethodSample.joinToString() else nativeMethodCount.toString() +
                "\n" + dexName + " native method sample (first 100): " + nativeMethodSample.joinToString().ifEmpty { "none found" } +
                "\n" + dexName + " Mojang/Minecraft/modscraft native methods: " + relevantNativeMethodSample.joinToString().ifEmpty { "none found in scanned owners" } +
                "\n" + dexName + " modscraft/amogus class sample: " + classNames.filter { it.startsWith("com.modscraft.") || it.startsWith("amogus.") }.take(100).joinToString().ifEmpty { "none found" } +
                "\n" + dexName + " patch class methods: " + patchClassMethodSample.joinToString().ifEmpty { "none found in target classes" }
        } catch (error: Exception) {
            dexName + " class scan failed: " + error.javaClass.simpleName + ": " + (error.message ?: "no details")
        }
    }

    private fun inspectAndroidComponents(packageName: String): String {
        return try {
            @Suppress("DEPRECATION")
            val info = packageManager.getPackageInfo(packageName, android.content.pm.PackageManager.GET_ACTIVITIES or android.content.pm.PackageManager.GET_SERVICES or android.content.pm.PackageManager.GET_RECEIVERS or android.content.pm.PackageManager.GET_PROVIDERS or android.content.pm.PackageManager.GET_PERMISSIONS)
            val lines = mutableListOf<String>()
            val applicationClass = info.applicationInfo?.className?.takeIf { it.isNotBlank() }
                ?: "(default android.app.Application)"
            lines += "Application class: " + applicationClass
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                lines += "App component factory: " +
                    (info.applicationInfo?.appComponentFactory?.takeIf { it.isNotBlank() } ?: "(default)")
            }
            lines += "Android activities: " + (info.activities?.map { it.name }?.sorted()?.joinToString()?.ifEmpty { "none declared" } ?: "none declared")
            lines += "Android services: " + (info.services?.map { it.name }?.sorted()?.joinToString()?.ifEmpty { "none declared" } ?: "none declared")
            lines += "Android receivers: " + (info.receivers?.map { it.name }?.sorted()?.joinToString()?.ifEmpty { "none declared" } ?: "none declared")
            lines += "Android providers: " + (info.providers?.map { it.name }?.sorted()?.joinToString()?.ifEmpty { "none declared" } ?: "none declared")
            lines += "Requested permissions: " + (info.requestedPermissions?.sorted()?.joinToString()?.ifEmpty { "none listed" } ?: "none listed")
            lines.joinToString("\n")
        } catch (error: Exception) {
            "Android component scan failed: " + error.javaClass.simpleName + ": " + (error.message ?: "no details")
        }
    }

    private fun chooseNcpPackage(requestCode: Int) {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
            )
        }
        setNcpActionEnabled(requestCode, false)
        try {
            startActivityForResult(picker, requestCode)
        } catch (error: android.content.ActivityNotFoundException) {
            setNcpActionEnabled(requestCode, true)
            Toast.makeText(this, "Не удалось открыть выбор файлов: ${error.message ?: "нет подробностей"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun setNcpActionEnabled(requestCode: Int, enabled: Boolean) {
        if (requestCode == REQUEST_INSTALL_NCP_PACKAGE) installNcpButton.isEnabled = enabled
        else ncpButton.isEnabled = enabled
    }

    @Deprecated("Legacy activity-result API is retained for the minSdk-compatible launcher Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_NCP_PACKAGE && requestCode != REQUEST_INSTALL_NCP_PACKAGE) return
        if (resultCode != RESULT_OK) {
            setNcpActionEnabled(requestCode, true)
            return
        }
        val uri = data?.data
        if (uri == null) {
            setNcpActionEnabled(requestCode, true)
            Toast.makeText(this, "Файл не выбран", Toast.LENGTH_SHORT).show()
            return
        }
        if (requestCode == REQUEST_INSTALL_NCP_PACKAGE) installNcpPackage(uri)
        else validateNcpPackage(uri)
    }

    private fun validateNcpPackage(uri: Uri) {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Проверка NCP-пакета…"

        inspectionExecutor.execute {
            var stagedFile: java.io.File? = null
            val display = try {
                val staged = copyNcpToCache(uri)
                stagedFile = staged
                val report = NcpPackageReader.validate(staged)
                buildString {
                    appendLine("NCP-пакет проверен")
                    appendLine("Название: ${report.manifest.name}")
                    appendLine("ID: ${report.manifest.id}")
                    appendLine("Версия: ${report.manifest.version}")
                    appendLine("Проверено файлов: ${report.verifiedFiles.size}")
                    appendLine("Размер архива: ${report.archiveBytes} байт")
                    appendLine("Режим: только проверка; установка и активация не выполнялись")
                }
            } catch (error: Exception) {
                "NCP-пакет отклонён\nПричина: ${error.message ?: error.javaClass.simpleName}"
            } finally {
                stagedFile?.delete()
            }

            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                status.text = display
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
            }
        }
    }

    private fun installNcpPackage(uri: Uri) {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Установка NCP в приватное хранилище (только данные)…"

        inspectionExecutor.execute {
            var stagedFile: java.io.File? = null
            val display = try {
                val staged = copyNcpToCache(uri)
                stagedFile = staged
                val installed = NcpPackageStore(java.io.File(filesDir, "neomod/ncp-store")).install(staged)
                buildString {
                    appendLine("NCP-пакет сохранён")
                    appendLine("Название: ${installed.name}")
                    appendLine("ID: ${installed.id}")
                    appendLine("Версия: ${installed.version}")
                    appendLine("Проверено файлов: ${installed.files.size}")
                    appendLine("Хранилище: приватные данные NeoCraft")
                    appendLine("Активация в Minecraft не выполнялась")
                }
            } catch (error: Exception) {
                "NCP-пакет не установлен\nПричина: ${error.message ?: error.javaClass.simpleName}"
            } finally {
                stagedFile?.delete()
            }

            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                status.text = display
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
            }
        }
    }

    private fun showInstalledNcpPackages() {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Проверка установленного NCP-хранилища…"
        inspectionExecutor.execute {
            val result = runCatching {
                NcpPackageStore(java.io.File(filesDir, "neomod/ncp-store")).listInstalled()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
                result.onSuccess { packages ->
                    if (packages.isEmpty()) {
                        status.text = "В приватном хранилище NeoCraft нет NCP-пакетов"
                    } else {
                        val labels = packages.map { "${it.name} (${it.id}) v${it.version}" }.toTypedArray()
                        AlertDialog.Builder(this)
                            .setTitle("NCP-пакеты (данные, не активированы)")
                            .setItems(labels) { _, index -> confirmNcpUninstall(packages[index]) }
                            .setNegativeButton("Закрыть", null)
                            .show()
                        status.text = "Найдено NCP-пакетов: ${packages.size}. Они хранятся как данные и не загружены в Minecraft."
                    }
                }.onFailure { error ->
                    status.text = "Ошибка проверки NCP-хранилища: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }
    }

    /**
     * Read-only profile browser. This intentionally uses inspect(), not load():
     * listing a saved snapshot is not proof that its packages still resolve or
     * that its Minecraft build is the one currently installed.
     */
    private fun showNeoModProfiles() {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Чтение сохранённых профилей NeoMod…"

        inspectionExecutor.execute {
            val result = runCatching {
                NcpProfileStore(java.io.File(filesDir, "neomod")).listProfiles()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
                result.onSuccess { profiles ->
                    if (profiles.isEmpty()) {
                        status.text = "Сохранённых профилей NeoMod пока нет"
                    } else {
                        val labels = profiles.map {
                            "${it.displayName} (${it.profileId}) — Minecraft versionCode ${it.gameBuild.versionCode}; пакетов: ${it.resolvedPackageCount}"
                        }.toTypedArray()
                        AlertDialog.Builder(this)
                            .setTitle("Профили NeoMod — только просмотр")
                            .setItems(labels) { _, index -> inspectNeoModProfile(profiles[index].profileId) }
                            .setNegativeButton("Закрыть", null)
                            .show()
                        status.text = "Найдено профилей: ${profiles.size}. Активация модификаций не выполнялась."
                    }
                }.onFailure { error ->
                    status.text = "Не удалось прочитать профили NeoMod: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }
    }

    /**
     * Creates a profile from already-installed, integrity-checked NCP packages.
     * The operation stores selection metadata only; it never activates packages.
     */
    private fun beginCreateNeoModProfile() {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Проверка Minecraft и установленного NCP-хранилища…"

        inspectionExecutor.execute {
            val result = runCatching {
                val game = when (val discovery = AndroidGameDiscovery(this).inspect("com.mojang.minecraftpe")) {
                    is GameDiscoveryResult.Found -> discovery.fingerprint
                    is GameDiscoveryResult.NotInstalled ->
                        throw IllegalStateException("Minecraft ${discovery.packageName} не установлена")
                    is GameDiscoveryResult.Unknown ->
                        throw IllegalStateException("Не удалось проверить Minecraft: ${discovery.reason}")
                }
                if (game.artifactDigests["base.apk"].isNullOrBlank()) {
                    throw IllegalStateException("Android не предоставил SHA-256 установленного base.apk")
                }
                val installed = NcpPackageStore(java.io.File(filesDir, "neomod/ncp-store")).listInstalled()
                if (installed.isEmpty()) {
                    throw IllegalStateException("Сначала установите хотя бы один проверенный NCP-пакет")
                }
                installed
            }

            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
                result.onSuccess { packages ->
                    showNcpProfilePackageSelection(packages)
                }.onFailure { error ->
                    status.text = "Невозможно создать профиль: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }
    }

    private fun showNcpProfilePackageSelection(packages: List<NcpPackageStore.InstalledPackage>) {
        val labels = packages.map { "${it.name} (${it.id}) v${it.version}" }.toTypedArray()
        val checked = BooleanArray(packages.size)

        AlertDialog.Builder(this)
            .setTitle("Пакеты для нового профиля")
            .setMessage("Выберите одну установленную версию каждого пакета. Обязательные зависимости будут разрешены автоматически. Профиль сохраняет метаданные и ничего не активирует.")
            .setMultiChoiceItems(labels, checked) { dialog, which, isChecked ->
                if (isChecked) {
                    val list = (dialog as? AlertDialog)?.listView
                    for (index in packages.indices) {
                        if (index != which && packages[index].id == packages[which].id) {
                            checked[index] = false
                            list?.setItemChecked(index, false)
                        }
                    }
                }
                checked[which] = isChecked
            }
            .setPositiveButton("Далее") { _, _ ->
                val selected = packages.filterIndexed { index, _ -> checked[index] }
                if (selected.isEmpty()) {
                    Toast.makeText(this, "Выберите хотя бы один NCP-пакет", Toast.LENGTH_LONG).show()
                } else {
                    promptNeoModProfileName(selected)
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun promptNeoModProfileName(selectedPackages: List<NcpPackageStore.InstalledPackage>) {
        val nameInput = android.widget.EditText(this).apply {
            hint = "Например, Survival"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Название профиля")
            .setMessage("Будет сохранён выбранный набор пакетов и автоматически разрешённые обязательные зависимости.")
            .setView(nameInput)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Создать") { _, _ ->
                createNeoModProfile(nameInput.text.toString(), selectedPackages)
            }
            .show()
    }

    private fun createNeoModProfile(
        requestedName: String,
        selectedPackages: List<NcpPackageStore.InstalledPackage>,
    ) {
        val displayName = requestedName.trim()
        if (displayName.isEmpty() || displayName.length > 80) {
            Toast.makeText(this, "Название должно содержать от 1 до 80 символов", Toast.LENGTH_LONG).show()
            return
        }
        val packageIds = selectedPackages.map { it.id }
        if (packageIds.distinct().size != packageIds.size) {
            Toast.makeText(this, "Для каждого ID можно выбрать только одну версию", Toast.LENGTH_LONG).show()
            return
        }

        val requests = selectedPackages.map { installed ->
            org.neocraft.neomod.core.NcpDependency(installed.id, installed.version)
        }
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Разрешение зависимостей и сохранение профиля…"

        inspectionExecutor.execute {
            val result = runCatching {
                val game = when (val discovery = AndroidGameDiscovery(this).inspect("com.mojang.minecraftpe")) {
                    is GameDiscoveryResult.Found -> discovery.fingerprint
                    is GameDiscoveryResult.NotInstalled ->
                        throw IllegalStateException("Minecraft ${discovery.packageName} не установлена")
                    is GameDiscoveryResult.Unknown ->
                        throw IllegalStateException("Не удалось проверить Minecraft: ${discovery.reason}")
                }
                val baseDigest = game.artifactDigests["base.apk"]
                    ?: throw IllegalStateException("Не удалось получить SHA-256 установленного base.apk")
                val currentBuild = org.neocraft.neomod.core.NcpGameBuildIdentity(
                    game.packageName,
                    game.versionCode,
                    baseDigest,
                )
                val profileStore = NcpProfileStore(java.io.File(filesDir, "neomod"))
                val existingIds = profileStore.listProfiles().map { it.profileId }.toSet()
                val profileId = org.neocraft.neomod.core.NcpProfileIdGenerator.createUnique(displayName, existingIds)
                val draft = org.neocraft.neomod.core.NcpProfileDraft(
                    profileId = profileId,
                    displayName = displayName,
                    gameBuild = currentBuild,
                    neoModApiVersion = CURRENT_NEOMOD_API_VERSION,
                    requestedPackages = requests,
                )
                val packageStore = NcpPackageStore(java.io.File(filesDir, "neomod/ncp-store"))
                val composition = org.neocraft.neomod.core.NcpProfileComposer.compose(draft, packageStore)
                profileStore.create(composition.snapshot, composition.plan)
            }

            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
                result.onSuccess { snapshot ->
                    status.text = "Профиль ${snapshot.displayName} сохранён. Активация не выполнялась."
                    Toast.makeText(
                        this,
                        "Профиль ${snapshot.profileId} создан. Minecraft не изменялась.",
                        Toast.LENGTH_LONG,
                    ).show()
                    showNeoModProfiles()
                }.onFailure { error ->
                    status.text = "Не удалось создать профиль: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }
    }

    private fun inspectNeoModProfile(profileId: String) {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Проверка метаданных профиля ${profileId}…"

        inspectionExecutor.execute {
            val result = runCatching {
                NcpProfileStore(java.io.File(filesDir, "neomod")).inspect(profileId)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
                result.onSuccess { snapshot ->
                    val details = buildString {
                        appendLine("ID: ${snapshot.profileId}")
                        appendLine("Minecraft: ${snapshot.gameBuild.packageName}")
                        appendLine("versionCode: ${snapshot.gameBuild.versionCode}")
                        appendLine("APK SHA-256: ${snapshot.gameBuild.apkSha256}")
                        appendLine("NeoMod API: ${snapshot.neoModApiVersion}")
                        appendLine()
                        appendLine("Запрошенные пакеты:")
                        snapshot.requestedPackages.forEach {
                            appendLine("• ${it.id} ${it.versionRange}")
                        }
                        appendLine()
                        appendLine("Сохранённый порядок пакетов:")
                        snapshot.resolvedPackages.forEach {
                            appendLine("${it.order + 1}. ${it.id} v${it.version}")
                        }
                        appendLine()
                        appendLine("Статус: только метаданные.")
                        appendLine("Текущий Minecraft build и наличие пакетов повторно не проверялись.")
                        appendLine("Модификации не активированы и в Minecraft не загружались.")
                    }
                    val body = TextView(this).apply {
                        text = details
                        textSize = 14f
                        setPadding(24, 8, 24, 8)
                    }
                    val verifyButton = Button(this).apply {
                        text = "Повторно проверить профиль"
                    }
                    val content = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(body)
                        addView(verifyButton)
                    }
                    val scroll = ScrollView(this).apply {
                        addView(content)
                    }
                    val dialog = AlertDialog.Builder(this)
                        .setTitle(snapshot.displayName)
                        .setView(scroll)
                        .setNeutralButton("Удалить профиль") { _, _ ->
                            confirmDeleteNeoModProfile(snapshot.profileId, snapshot.displayName)
                        }
                        .setPositiveButton("К списку") { _, _ -> showNeoModProfiles() }
                        .setNegativeButton("Закрыть", null)
                        .create()
                    verifyButton.setOnClickListener {
                        dialog.dismiss()
                        revalidateNeoModProfile(snapshot.profileId)
                    }
                    dialog.show()
                    status.text = "Профиль ${snapshot.displayName} прочитан. Совместимость и активация не подтверждены."
                }.onFailure { error ->
                    status.text = "Не удалось открыть профиль ${profileId}: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }
    }

    /**
     * Revalidates a saved profile against the current installed Minecraft identity
     * and a freshly hash-checked NCP package-store plan. This is a point-in-time
     * preflight only; it never activates or loads package content.
     */
    private fun revalidateNeoModProfile(profileId: String) {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Повторная проверка профиля $profileId…"

        inspectionExecutor.execute {
            val result = runCatching {
                val game = when (val discovery = AndroidGameDiscovery(this).inspect("com.mojang.minecraftpe")) {
                    is GameDiscoveryResult.Found -> discovery.fingerprint
                    is GameDiscoveryResult.NotInstalled ->
                        throw IllegalStateException("Minecraft ${discovery.packageName} не установлена")
                    is GameDiscoveryResult.Unknown ->
                        throw IllegalStateException("Не удалось проверить Minecraft: ${discovery.reason}")
                }
                val baseDigest = game.artifactDigests["base.apk"]
                    ?: throw IllegalStateException("Не удалось получить SHA-256 установленного base.apk")
                val currentBuild = org.neocraft.neomod.core.NcpGameBuildIdentity(
                    game.packageName,
                    game.versionCode,
                    baseDigest,
                )
                NcpProfileRevalidator.revalidate(
                    profileId = profileId,
                    profileStore = NcpProfileStore(java.io.File(filesDir, "neomod")),
                    packageStore = NcpPackageStore(java.io.File(filesDir, "neomod/ncp-store")),
                    currentBuild = currentBuild,
                )
            }

            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true

                result.onSuccess { validation ->
                    val packages = validation.plan.selectedPackages
                    val details = buildString {
                        appendLine("Профиль: ${validation.snapshot.displayName} (${validation.snapshot.profileId})")
                        appendLine("Minecraft: ${validation.snapshot.gameBuild.packageName}")
                        appendLine("versionCode: ${validation.snapshot.gameBuild.versionCode}")
                        appendLine("base.apk SHA-256: ${validation.snapshot.gameBuild.apkSha256}")
                        appendLine("Проверено NCP-пакетов: ${packages.size}")
                        packages.forEachIndexed { index, installed ->
                            appendLine("${index + 1}. ${installed.id} v${installed.version}")
                        }
                        appendLine()
                        appendLine("Зависимости и контрольные суммы установленных payload-файлов проверены.")
                        appendLine("Проверка действует на момент выполнения.")
                        appendLine("Совместимость runtime NeoMod не подтверждена; модификации не активированы.")
                    }
                    status.text = "Профиль ${validation.snapshot.displayName} прошёл повторную проверку. Активация не выполнялась."
                    AlertDialog.Builder(this)
                        .setTitle("Проверка профиля завершена")
                        .setMessage(details)
                        .setPositiveButton("Открыть профиль") { _, _ ->
                            inspectNeoModProfile(profileId)
                        }
                        .setNegativeButton("Закрыть", null)
                        .show()
                }.onFailure { error ->
                    val reason = error.message ?: error.javaClass.simpleName
                    status.text = "Профиль $profileId не прошёл повторную проверку: $reason"
                    AlertDialog.Builder(this)
                        .setTitle("Проверка профиля не пройдена")
                        .setMessage(reason)
                        .setPositiveButton("Закрыть", null)
                        .show()
                }
            }
        }
    }

    private fun confirmDeleteNeoModProfile(profileId: String, displayName: String) {
        AlertDialog.Builder(this)
            .setTitle("Удалить профиль NeoMod?")
            .setMessage(
                "$displayName ($profileId) будет удалён из списка профилей NeoCraft. " +
                    "Установленные NCP-пакеты и файлы Minecraft не изменяются."
            )
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить") { _, _ -> deleteNeoModProfile(profileId) }
            .show()
    }

    private fun deleteNeoModProfile(profileId: String) {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Удаление метаданных профиля NeoMod…"

        inspectionExecutor.execute {
            val result = runCatching {
                NcpProfileStore(java.io.File(filesDir, "neomod")).delete(profileId)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
                result.onSuccess {
                    Toast.makeText(
                        this,
                        "Профиль $profileId удалён. NCP-пакеты и Minecraft не изменены.",
                        Toast.LENGTH_LONG,
                    ).show()
                    showNeoModProfiles()
                }.onFailure { error ->
                    status.text = "Не удалось удалить профиль $profileId: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }
    }

    private fun confirmNcpUninstall(installed: NcpPackageStore.InstalledPackage) {
        AlertDialog.Builder(this)
            .setTitle("Удалить NCP-пакет?")
            .setMessage("${installed.name} (${installed.id}) v${installed.version}\nБудут удалены только данные этой версии из NeoCraft.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить") { _, _ -> uninstallNcpPackage(installed) }
            .show()
    }

    private fun uninstallNcpPackage(installed: NcpPackageStore.InstalledPackage) {
        val request = ++inspectionToken
        checkButton.isEnabled = false
        ncpButton.isEnabled = false
        installNcpButton.isEnabled = false
        manageNcpButton.isEnabled = false
        profilesButton.isEnabled = false
        createProfileButton.isEnabled = false
        status.text = "Удаление NCP-пакета из приватного хранилища…"
        inspectionExecutor.execute {
            val result = runCatching {
                NcpPackageStore(java.io.File(filesDir, "neomod/ncp-store")).uninstall(installed.id, installed.version)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || request != inspectionToken) return@runOnUiThread
                checkButton.isEnabled = true
                ncpButton.isEnabled = true
                installNcpButton.isEnabled = true
                manageNcpButton.isEnabled = true
                profilesButton.isEnabled = true
                createProfileButton.isEnabled = true
                result.onSuccess {
                    status.text = "Удалён ${installed.id} v${installed.version}. Minecraft не изменялась."
                }.onFailure { error ->
                    status.text = "Не удалось удалить NCP: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }
    }

    /** Copies a user-selected document into private cache with the same 128 MiB cap as NCP v1. */
    private fun copyNcpToCache(uri: Uri): java.io.File {
        val staged = java.io.File.createTempFile("neocraft-ncp-", ".ncp", cacheDir)
        try {
            val source = contentResolver.openInputStream(uri)
                ?: throw java.io.IOException("Android не предоставил поток для выбранного файла")
            source.use { input ->
                staged.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        total += count
                        if (total > MAX_NCP_ARCHIVE_BYTES) {
                            throw java.io.IOException("NCP-архив превышает лимит 128 MiB")
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (staged.length() == 0L) {
                throw java.io.IOException("Выбранный файл пуст")
            }
            return staged
        } catch (error: Throwable) {
            staged.delete()
            throw error
        }
    }

    private fun launchMinecraft() {
        val launchIntent = packageManager.getLaunchIntentForPackage("com.mojang.minecraftpe")
        if (launchIntent == null) {
            Toast.makeText(this, "Не удалось найти точку запуска Minecraft", Toast.LENGTH_LONG).show()
            return
        }
        try {
            startActivity(launchIntent)
        } catch (error: android.content.ActivityNotFoundException) {
            Toast.makeText(this, "Не удалось открыть Minecraft: " + (error.message ?: "Activity не найдена"), Toast.LENGTH_LONG).show()
        } catch (error: SecurityException) {
            Toast.makeText(this, "Android запретил запуск Minecraft: " + (error.message ?: "нет доступа"), Toast.LENGTH_LONG).show()
        }
    }

    private fun copyDiagnostics() {
        val report = diagnosticReport ?: return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("NeoCraft diagnostics", report))
        Toast.makeText(this, "Диагностика скопирована", Toast.LENGTH_SHORT).show()
    }
}

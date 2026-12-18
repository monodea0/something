package com.example.maiakotlin.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer

class MaiaEngine {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val mutex = Mutex()

    private var session: OrtSession? = null
    private var loadedModelPath: String? = null
    private var inputNames: Set<String> = emptySet()
    private var boardInputName: String = "tokens"
    private var boardInputShape: LongArray = longArrayOf(1L, 64L, 12L)
    private var expectsHistoryTensor: Boolean = false
    private var moveLogitsSize: Int = 4352

    var activeModelInfo: ImportedModelInfo? = null
        private set

    val isLoaded: Boolean
        get() = session != null

    suspend fun importFromStream(
        inputStream: InputStream,
        sourceDisplayName: String,
        destinationFile: File,
        preferredKind: MaiaModelKind? = null
    ): ImportedModelInfo = withContext(Dispatchers.IO) {
        destinationFile.parentFile?.mkdirs()
        val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.part")

        try {
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = inputStream.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                }
            }
            require(tempFile.length() > 0L) { "Imported ONNX file is empty." }

            if (destinationFile.exists()) destinationFile.delete()
            check(tempFile.renameTo(destinationFile)) {
                "Failed to move imported model to ${destinationFile.absolutePath}"
            }
        } finally {
            runCatching { inputStream.close() }
            if (tempFile.exists()) tempFile.delete()
        }

        loadModel(destinationFile, sourceDisplayName, preferredKind)
    }

    suspend fun loadModel(
        modelFile: File,
        displayName: String = modelFile.name,
        preferredKind: MaiaModelKind? = null
    ): ImportedModelInfo = withContext(Dispatchers.IO) {
        require(modelFile.exists() && modelFile.length() > 0L) {
            "Model file not found or empty: ${modelFile.absolutePath}"
        }
        mutex.withLock {
            if (loadedModelPath == modelFile.absolutePath && session != null && activeModelInfo != null) {
                return@withLock activeModelInfo!!
            }
            session?.close()
            session = null

            val options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
            }
            val newSession = env.createSession(modelFile.absolutePath, options)
            session = newSession
            loadedModelPath = modelFile.absolutePath
            inputNames = newSession.inputNames

            val resolvedBoardInput = resolveBoardInputName(inputNames)
            boardInputName = resolvedBoardInput

            val tensorInfo = newSession.inputInfo[resolvedBoardInput]?.info as? TensorInfo
            val rawShape = tensorInfo?.shape
            boardInputShape = normalizeShape(rawShape)
            expectsHistoryTensor = (rawShape?.lastOrNull() == 97L) || ("/input/planes" in inputNames)

            val detectedOutputSize = detectOutputLogitsSize(newSession)
            moveLogitsSize = detectedOutputSize

            val detectedKind = preferredKind
                ?: MaiaModelKind.detectFrom(
                    fileName = displayName,
                    inputNames = inputNames,
                    hasHistory97 = expectsHistoryTensor,
                    outputMoveLogitsSize = detectedOutputSize
                )

            val assignedElo = MaiaModelKind.extractAssignedElo(displayName)
            val (minElo, maxElo) = when {
                assignedElo != null && detectedKind == MaiaModelKind.MAIA_1 -> assignedElo to assignedElo
                detectedKind == MaiaModelKind.MAIA_1 -> 1100 to 1900
                else -> detectedKind.defaultMinElo to detectedKind.defaultMaxElo
            }

            val warning = buildValidationWarning(
                displayName = displayName,
                kind = detectedKind,
                resolvedBoardInput = resolvedBoardInput,
                shape = boardInputShape,
                logitsSize = detectedOutputSize,
                fixedElo = assignedElo
            )

            val info = ImportedModelInfo(
                fileName = displayName,
                filePath = modelFile.absolutePath,
                sizeBytes = modelFile.length(),
                kind = detectedKind,
                inputNames = inputNames.sorted(),
                expectsHistory97 = expectsHistoryTensor,
                moveLogitsSize = detectedOutputSize,
                fixedElo = if (detectedKind == MaiaModelKind.MAIA_1) assignedElo else null,
                minElo = minElo,
                maxElo = maxElo,
                warning = warning
            )
            activeModelInfo = info
            info
        }
    }

    private fun detectOutputLogitsSize(ortSession: OrtSession): Int {
        val outputInfo = ortSession.outputInfo
        for (name in listOf("logits_move", "/output/policy")) {
            val info = outputInfo[name]?.info as? TensorInfo
            val shape = info?.shape
            if (shape != null && shape.isNotEmpty()) {
                val product = shape.fold(1L) { acc, d -> acc * (if (d > 0L) d else 1L) }.toInt()
                if (product > 0) return product
            }
        }
        val firstInfo = outputInfo.values.firstOrNull()?.info as? TensorInfo
        val firstShape = firstInfo?.shape
        if (firstShape != null && firstShape.isNotEmpty()) {
            val product = firstShape.fold(1L) { acc, d -> acc * (if (d > 0L) d else 1L) }.toInt()
            if (product > 0) return product
        }
        return 4352
    }

    private fun resolveBoardInputName(names: Set<String>): String = when {
        "/input/planes" in names -> "/input/planes"
        "tokens" in names -> "tokens"
        else -> names.firstOrNull { "elo" !in it.lowercase() } ?: names.first()
    }

    private fun normalizeShape(raw: LongArray?): LongArray {
        if (raw == null || raw.isEmpty()) return longArrayOf(1L, 64L, 12L)
        return raw.map { dim -> if (dim <= 0L) 1L else dim }.toLongArray()
    }

    private fun buildValidationWarning(
        displayName: String,
        kind: MaiaModelKind,
        resolvedBoardInput: String,
        shape: LongArray,
        logitsSize: Int,
        fixedElo: Int?
    ): String {
        val parts = mutableListOf<String>()
        parts += "${kind.displayName} • $logitsSize logits"
        parts += "Input '$resolvedBoardInput' [${shape.joinToString("x")}]"
        if (kind == MaiaModelKind.MAIA_1) {
            parts += if (fixedElo != null) "Locked to Elo $fixedElo" else "Range 1100–1900"
        }
        if (!displayName.lowercase().endsWith(".onnx")) {
            parts += "File doesn't end with .onnx"
        }
        return parts.joinToString(" • ")
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock {
            session?.close()
            session = null
            loadedModelPath = null
            inputNames = emptySet()
            moveLogitsSize = 4352
            activeModelInfo = null
        }
    }

    suspend fun predict(
        positions: List<String>,
        selfElo: Int,
        opponentElo: Int = selfElo,
        useMoveHistory: Boolean = false
    ): MaiaInferenceResult = withContext(Dispatchers.Default) {
        mutex.withLock {
            val activeSession = session
                ?: error("MaiaEngine: no model loaded. Call loadModel(file) first.")

            val info = activeModelInfo
            val clampedSelf = (info?.clampElo(selfElo) ?: selfElo.coerceIn(600, 2600)).toFloat()
            val clampedOppo = (info?.clampElo(opponentElo) ?: opponentElo.coerceIn(600, 2600)).toFloat()

            val baseTokens = if (boardInputShape.lastOrNull() == 97L) {
                MaiaEncoding.historicalTokens(positions, useMoveHistory)
            } else {
                MaiaEncoding.tokenizeFen(positions.last())
            }

            val expectedElements = boardInputShape.fold(1L) { acc, d -> acc * d }.toInt().coerceAtLeast(1)
            val fittedTokens = FloatArray(expectedElements)
            val copyCount = minOf(baseTokens.size, expectedElements)
            if (copyCount > 0) {
                System.arraycopy(baseTokens, 0, fittedTokens, 0, copyCount)
            }

            val inputs = mutableMapOf<String, OnnxTensor>()
            try {
                inputs[boardInputName] = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(fittedTokens),
                    boardInputShape
                )
                if ("elo_self" in inputNames) {
                    inputs["elo_self"] = OnnxTensor.createTensor(
                        env,
                        FloatBuffer.wrap(floatArrayOf(clampedSelf)),
                        longArrayOf(1L)
                    )
                }
                if ("elo_oppo" in inputNames) {
                    inputs["elo_oppo"] = OnnxTensor.createTensor(
                        env,
                        FloatBuffer.wrap(floatArrayOf(clampedOppo)),
                        longArrayOf(1L)
                    )
                }

                activeSession.run(inputs).use { result ->
                    val moveLogits = extractFirstFloatArray(result, "logits_move", 0)
                    val outcome = runCatching {
                        val valueLogits = extractOptionalFloatArray(result, "logits_value")
                        if (valueLogits != null) MaiaOutcome.fromLogits(valueLogits) else null
                    }.getOrNull()

                    MaiaInferenceResult(
                        moveLogits = moveLogits,
                        outcome = outcome
                    )
                }
            } finally {
                inputs.values.forEach { it.close() }
            }
        }
    }

    suspend fun downloadModel(
        url: String,
        destinationFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        destinationFile.parentFile?.mkdirs()
        val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.part")

        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        try {
            connection.connect()
            check(connection.responseCode in 200..299) {
                "Download failed with HTTP ${connection.responseCode}"
            }
            val totalBytes = connection.contentLengthLong
            var downloaded = 0L

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, totalBytes)
                    }
                }
            }
            if (destinationFile.exists()) destinationFile.delete()
            check(tempFile.renameTo(destinationFile)) {
                "Failed to move downloaded model into ${destinationFile.absolutePath}"
            }
        } finally {
            connection.disconnect()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun extractFirstFloatArray(
        result: OrtSession.Result,
        preferredName: String,
        fallbackIndex: Int
    ): FloatArray {
        val value = result.get(preferredName).orElse(null)?.value
            ?: result[fallbackIndex].value
        return flattenToFloatArray(value)
    }

    private fun extractOptionalFloatArray(
        result: OrtSession.Result,
        name: String
    ): FloatArray? {
        val raw = result.get(name).orElse(null)?.value ?: return null
        return flattenToFloatArray(raw)
    }

    private fun flattenToFloatArray(value: Any?): FloatArray = when (value) {
        is FloatArray -> value
        is Array<*> -> {
            val first = value.firstOrNull()
            if (first is FloatArray) first else FloatArray(0)
        }
        else -> error("Unexpected ONNX output tensor type: ${value?.javaClass}")
    }
}
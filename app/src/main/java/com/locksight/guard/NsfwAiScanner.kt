package com.locksight.guard

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.nio.FloatBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class NsfwAiScanner(context: Context) {

    companion object {
        private const val TAG = "LockSightAI"
        private const val INPUT_SIZE = 320
        private const val HIT_WINDOW_MS = 3500L

        private val LABELS = arrayOf(
            "FEMALE_GENITALIA_COVERED", // 0  (Level 2)
            "FACE_FEMALE",              // 1  (Female Face Mask)
            "BUTTOCKS_EXPOSED",         // 2  (Level 1)
            "FEMALE_BREAST_EXPOSED",    // 3  (Level 1)
            "FEMALE_GENITALIA_EXPOSED", // 4  (Level 1)
            "MALE_BREAST_EXPOSED",      // 5  (Male Chest Mask)
            "ANUS_EXPOSED",             // 6  (Level 1)
            "FEET_EXPOSED",             // 7  (Ignored)
            "BELLY_COVERED",            // 8  (Ignored)
            "FEET_COVERED",             // 9  (Ignored)
            "ARMPITS_COVERED",          // 10 (Ignored)
            "ARMPITS_EXPOSED",          // 11 (Ignored)
            "FACE_MALE",                // 12 (Male Face Mask)
            "BELLY_EXPOSED",            // 13 (Level 3 - Female Context Only)
            "MALE_GENITALIA_EXPOSED",   // 14 (Level 1 - Contextual Co-Detection)
            "ANUS_COVERED",             // 15 (Level 2)
            "FEMALE_BREAST_COVERED",    // 16 (Level 3 - Male-Chest Suppressed)
            "BUTTOCKS_COVERED"          // 17 (Level 2)
        )

        private val SHORT_LABELS = arrayOf(
            "F_GEN_COV", "FACE_F", "BUTT_EXP", "F_BRST_EXP", "F_GEN_EXP",
            "M_BRST_EXP", "ANUS_EXP", "FEET_EXP", "BELLY_COV", "FEET_COV",
            "ARM_COV", "ARM_EXP", "FACE_M", "BELLY_EXP", "M_GEN_EXP",
            "ANUS_COV", "F_BRST_COV", "BUTT_COV"
        )

        private val EXPOSED_LEVEL1_CLASSES = setOf(2, 3, 4, 6, 14)
        private val FEMALE_EXPLICIT_CONTEXT_CLASSES = setOf(2, 3, 4, 6)
        private val CHEST_OR_MIDRIFF_CLASSES = setOf(3, 13, 16)

        @Volatile private var sharedEnv: OrtEnvironment? = null
        @Volatile private var sharedSession: OrtSession? = null
        @Volatile private var sharedInputName: String = "images"
        private val sessionLock = Any()

        // --- HIDDEN 30-SECOND DEVELOPER AI DIAGNOSTIC LOGGER (0 RAM/CPU when OFF) ---
        @Volatile private var diagCaptureEndAt: Long = 0L
        private val diagEntries = ArrayDeque<String>(140)
        private val diagLock = Any()
        private val timeFmt = SimpleDateFormat("HH:mm:ss.S", Locale.US)

        fun isDiagnosticCaptureActive(): Boolean = System.currentTimeMillis() < diagCaptureEndAt

        fun getDiagnosticRemainingSec(): Int =
            ((diagCaptureEndAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L).toInt()

        fun getDiagnosticEntryCount(): Int = synchronized(diagLock) { diagEntries.size }

        fun startDiagnosticCapture(seconds: Int = 30) {
            synchronized(diagLock) {
                diagEntries.clear()
                val started = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                diagEntries.addLast("=== LockSight v1.4.0 AI Spatial Diagnostic Trace (${seconds}s) ===")
                diagEntries.addLast("Started: $started | Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
                diagEntries.addLast("Format: CLASS=score%@(centerX%,centerY%,width%xheight%) | scrSkin=full-frame skin% | ctrSkin=center-zone skin%")
            }
            diagCaptureEndAt = System.currentTimeMillis() + (seconds * 1000L)
        }

        fun stopDiagnosticCapture() {
            diagCaptureEndAt = 0L
        }

        fun clearDiagnosticLog() {
            synchronized(diagLock) { diagEntries.clear() }
        }

        private fun appendDiag(line: String) {
            if (!isDiagnosticCaptureActive()) return
            synchronized(diagLock) {
                if (diagEntries.size >= 140) diagEntries.removeFirst()
                diagEntries.addLast("[${timeFmt.format(Date())}] $line")
            }
        }

        fun exportDiagnosticLog(): String = synchronized(diagLock) {
            if (diagEntries.isEmpty()) "No AI diagnostic frames captured yet. Start a 30s capture first."
            else diagEntries.joinToString("\n")
        }

        fun saveDiagnosticLogToDownloads(ctx: Context): String {
            val content = exportDiagnosticLog()
            if (content.startsWith("No AI diagnostic")) return content

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "LockSight_AI_Trace_$stamp.txt"
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return "Failed to create file in Downloads."
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                    "Saved to Downloads/$fileName"
                } else {
                    "Requires Android 10+ to export to Downloads. Use Copy Trace instead."
                }
            } catch (e: Exception) {
                "Save error: ${e.message}"
            }
        }
    }

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var inputName: String = "images"

    private val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
    private val nchwBuffer = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)
    private val letterboxBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
    private val letterboxCanvas = Canvas(letterboxBitmap)
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private var lastFrameFingerprint: Long = 0L
    private var lastFrameResult: ScanResult = ScanResult(false, 0f, 0f, 0f, 1f, "Standby", false)
    private var consecutiveHits = 0
    private var lastHitClass = -1
    private var lastHitTimestampMs = 0L

    private data class Box(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val score: Float,
        val classId: Int,
        val sameAnchorMaleBreast: Float = 0f,
        val isMultiCue: Boolean = false
    )

    private data class CoreColorStats(
        val skinRatio: Float,
        val whiteOrGreyRatio: Float,
        val amberObjectRatio: Float
    )

    private data class PassOutcome(
        val winningBox: Box?,
        val rawSummary: String,
        val filterNote: String
    )

    data class ScanResult(
        val blocked: Boolean,
        val pornScore: Float,
        val sexyScore: Float,
        val hentaiScore: Float,
        val neutralScore: Float,
        val reason: String,
        val needsFastRecheck: Boolean = false,
        val isLandscapeFrame: Boolean = false
    )

    init {
        synchronized(sessionLock) {
            if (sharedSession == null) {
                try {
                    val env = OrtEnvironment.getEnvironment()
                    val opts = OrtSession.SessionOptions().apply {
                        setIntraOpNumThreads(2)
                        setInterOpNumThreads(1)
                        setCPUArenaAllocator(false)
                        setMemoryPatternOptimization(true)
                        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    }
                    val modelBytes = context.assets.open("320n.onnx").use { it.readBytes() }
                    sharedEnv = env
                    sharedSession = env.createSession(modelBytes, opts)
                    sharedSession?.inputNames?.firstOrNull()?.let { sharedInputName = it }
                } catch (_: Exception) {
                    sharedSession = null
                }
            }
            ortEnv = sharedEnv
            ortSession = sharedSession
            inputName = sharedInputName
        }
    }

    @Synchronized
    fun analyzeScreen(bitmap: Bitmap, aiLevel: Int, currentPkg: String = "unknown"): ScanResult {
        val env = ortEnv
        val session = ortSession
        if (env == null || session == null) {
            return ScanResult(false, 0f, 0f, 0f, 1f, "320n.onnx missing in assets")
        }

        val w = bitmap.width
        val h = bitmap.height
        val isLandscape = w > h
        if (w <= 32 || h <= 32) {
            return ScanResult(false, 0f, 0f, 0f, 1f, "Empty frame", false, isLandscape)
        }

        val diagOn = isDiagnosticCaptureActive()
        val fingerprint = computeQuickFrameFingerprint(bitmap, aiLevel)
        if (!diagOn && consecutiveHits == 0 && fingerprint == lastFrameFingerprint) {
            return lastFrameResult.copy(blocked = false, needsFastRecheck = false, isLandscapeFrame = isLandscape)
        }

        val cropRegions = mutableListOf<Rect>()
        when {
            h > (w * 1.30f).toInt() -> {
                val safeTop = (h * 0.06f).toInt()
                val safeBottom = (h * 0.95f).toInt()
                val usableH = (safeBottom - safeTop).coerceAtLeast(w)
                val sliceH = min(usableH, (w * 1.15f).toInt())

                val upperEnd = (safeTop + sliceH).coerceAtMost(h)
                cropRegions.add(Rect(0, safeTop, w, upperEnd))

                val lowerStart = (safeBottom - sliceH).coerceAtLeast(safeTop)
                if (lowerStart > safeTop + 20) {
                    cropRegions.add(Rect(0, lowerStart, w, safeBottom))
                }
            }
            w > (h * 1.30f).toInt() -> {
                val safeLeft = (w * 0.06f).toInt()
                val safeRight = (w * 0.94f).toInt()
                val usableW = (safeRight - safeLeft).coerceAtLeast(h)
                val sliceW = min(usableW, (h * 1.18f).toInt())

                val leftEnd = (safeLeft + sliceW).coerceAtMost(w)
                cropRegions.add(Rect(safeLeft, 0, leftEnd, h))

                val rightStart = (safeRight - sliceW).coerceAtLeast(safeLeft)
                if (rightStart > safeLeft + 20) {
                    cropRegions.add(Rect(rightStart, 0, safeRight, h))
                }
            }
            else -> cropRegions.add(Rect(0, 0, w, h))
        }

        var bestExplicit = 0f
        var bestRevealing = 0f
        var winningBox: Box? = null
        val diagPassSummaries = if (diagOn) mutableListOf<String>() else null

        for ((idx, region) in cropRegions.withIndex()) {
            val outcome = runSingleVerifiedPass(env, session, bitmap, region, aiLevel, diagOn)
            if (diagOn) {
                diagPassSummaries?.add("P${idx + 1}[${outcome.rawSummary}]${if (outcome.filterNote.isNotEmpty()) " ${outcome.filterNote}" else ""}")
            }
            val candidate = outcome.winningBox
            if (candidate != null) {
                val isExp = EXPOSED_LEVEL1_CLASSES.contains(candidate.classId)
                if (isExp && candidate.score > bestExplicit) bestExplicit = candidate.score
                if (!isExp && candidate.score > bestRevealing) bestRevealing = candidate.score
                if (winningBox == null || candidate.score > winningBox.score) {
                    winningBox = candidate
                }
                if (!diagOn && !candidate.isMultiCue && isExp && candidate.classId != 14 && candidate.score >= 0.82f) break
            }
        }

        val now = System.currentTimeMillis()
        var blocked = false
        var needsFastRecheck = false
        var triggerLabel = "Clear"

        if (winningBox != null) {
            val cls = winningBox.classId
            val score = winningBox.score
            val className = LABELS[cls].replace("_", " ")
            val isExplicitHit = EXPOSED_LEVEL1_CLASSES.contains(cls) || winningBox.isMultiCue

            // Multi-Cue hits NEVER instant-fire (always 2-hit verified to keep normal reels false-positive free!)
            val isInstant = !winningBox.isMultiCue && when (cls) {
                4, 6 -> score >= 0.74f
                14 -> score >= 0.86f
                3 -> score >= 0.85f
                2 -> score >= 0.92f
                else -> false
            }

            if (isInstant) {
                consecutiveHits = 0
                lastHitClass = -1
                lastHitTimestampMs = 0L
                blocked = true
                triggerLabel = "L$aiLevel: $className (${(score * 100).toInt()}%)"
            } else {
                val withinWindow = (now - lastHitTimestampMs) <= HIT_WINDOW_MS
                val countsAsContinuation = withinWindow && (
                        lastHitClass == cls ||
                                (isExplicitHit && (EXPOSED_LEVEL1_CLASSES.contains(lastHitClass) || lastHitClass == -2))
                        )
                consecutiveHits = if (countsAsContinuation) consecutiveHits + 1 else 1
                lastHitClass = if (winningBox.isMultiCue) -2 else cls
                lastHitTimestampMs = now

                if (consecutiveHits >= 2) {
                    consecutiveHits = 0
                    lastHitClass = -1
                    lastHitTimestampMs = 0L
                    blocked = true
                    val prefix = if (winningBox.isMultiCue) "L$aiLevel Scene: " else "L$aiLevel: "
                    triggerLabel = "$prefix$className (${(score * 100).toInt()}%)"
                } else {
                    needsFastRecheck = true
                    triggerLabel = "Verifying $className (${(score * 100).toInt()}%)"
                }
            }
        } else if ((now - lastHitTimestampMs) > HIT_WINDOW_MS) {
            consecutiveHits = 0
            lastHitClass = -1
            lastHitTimestampMs = 0L
        }

        if (diagOn) {
            val appShort = currentPkg.substringAfterLast('.')
            val orient = if (isLandscape) "LAND" else "PORT"
            val decision = when {
                blocked -> "BLOCKED($triggerLabel)"
                needsFastRecheck -> "VERIFYING($triggerLabel)"
                else -> "IGNORED"
            }
            val joinedPasses = diagPassSummaries?.joinToString(" | ") ?: ""
            appendDiag("app=$appShort L$aiLevel $orient(${w}x${h}) -> $decision || $joinedPasses")
        }

        val finalResult = ScanResult(
            blocked = blocked,
            pornScore = bestExplicit,
            sexyScore = bestRevealing,
            hentaiScore = 0f,
            neutralScore = (1f - max(bestExplicit, bestRevealing)).coerceIn(0f, 1f),
            reason = triggerLabel,
            needsFastRecheck = needsFastRecheck,
            isLandscapeFrame = isLandscape
        )

        lastFrameFingerprint = if (blocked || needsFastRecheck) 0L else fingerprint
        lastFrameResult = finalResult
        return finalResult
    }

    private fun runSingleVerifiedPass(
        env: OrtEnvironment,
        session: OrtSession,
        srcBitmap: Bitmap,
        region: Rect,
        aiLevel: Int,
        collectDiag: Boolean
    ): PassOutcome {
        val cropW = region.width().toFloat()
        val cropH = region.height().toFloat()
        if (cropW <= 0f || cropH <= 0f) return PassOutcome(null, "empty", "")

        letterboxCanvas.drawColor(Color.BLACK)
        val scale = min(INPUT_SIZE / cropW, INPUT_SIZE / cropH)
        val activeW = cropW * scale
        val activeH = cropH * scale
        val activeArea = (activeW * activeH).coerceAtLeast(1f)

        srcRect.set(region)
        dstRect.set(0f, 0f, activeW, activeH)
        letterboxCanvas.drawBitmap(srcBitmap, srcRect, dstRect, scalePaint)

        letterboxBitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val planeSize = INPUT_SIZE * INPUT_SIZE
        val inv255 = 1.0f / 255.0f
        for (i in 0 until planeSize) {
            val px = pixels[i]
            nchwBuffer[i] = ((px shr 16) and 0xFF) * inv255
            nchwBuffer[planeSize + i] = ((px shr 8) and 0xFF) * inv255
            nchwBuffer[2 * planeSize + i] = (px and 0xFF) * inv255
        }

        val femaleFaceBoxes = mutableListOf<Box>()
        val maleFaceBoxes = mutableListOf<Box>()
        val maleBreastBoxes = mutableListOf<Box>()
        val rawCandidates = mutableListOf<Box>()
        val maxClassScores = FloatArray(LABELS.size)
        val bestBoxPerClass = arrayOfNulls<Box>(LABELS.size)
        var hasFemaleExplicitContext = false

        try {
            val shape = longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
            OnnxTensor.createTensor(env, FloatBuffer.wrap(nchwBuffer), shape).use { inputTensor ->
                session.run(mapOf(inputName to inputTensor)).use { results ->
                    val outTensor = results[0] as OnnxTensor
                    val outShape = outTensor.info.shape
                    val outBuf = outTensor.floatBuffer

                    if (outShape.size == 3) {
                        val d1 = outShape[1].toInt()
                        val d2 = outShape[2].toInt()
                        val isStandard = (d1 == 4 + LABELS.size)
                        val numAnchors = if (isStandard) d2 else d1

                        for (a in 0 until numAnchors) {
                            var bestCls = -1
                            var bestScore = 0f

                            val femaleFaceScore = if (isStandard) outBuf.get((4 + 1) * numAnchors + a) else outBuf.get(a * d2 + 4 + 1)
                            val maleBreastScore = if (isStandard) outBuf.get((4 + 5) * numAnchors + a) else outBuf.get(a * d2 + 4 + 5)
                            val maleFaceScore = if (isStandard) outBuf.get((4 + 12) * numAnchors + a) else outBuf.get(a * d2 + 4 + 12)

                            for (c in LABELS.indices) {
                                val v = if (isStandard) {
                                    outBuf.get((4 + c) * numAnchors + a)
                                } else {
                                    outBuf.get(a * d2 + 4 + c)
                                }
                                if (v > maxClassScores[c]) maxClassScores[c] = v
                                if (v > bestScore) {
                                    bestScore = v
                                    bestCls = c
                                }
                            }

                            val interestingMask = maleBreastScore >= 0.14f || femaleFaceScore >= 0.28f || maleFaceScore >= 0.28f
                            val needForDiag = collectDiag && bestScore >= 0.12f
                            if (bestScore < 0.34f && !interestingMask && !needForDiag) continue

                            var cx = if (isStandard) outBuf.get(a) else outBuf.get(a * d2)
                            var cy = if (isStandard) outBuf.get(numAnchors + a) else outBuf.get(a * d2 + 1)
                            var bw = if (isStandard) outBuf.get(2 * numAnchors + a) else outBuf.get(a * d2 + 2)
                            var bh = if (isStandard) outBuf.get(3 * numAnchors + a) else outBuf.get(a * d2 + 3)

                            if (bw <= 1.5f && bh <= 1.5f && cx <= 1.5f && cy <= 1.5f) {
                                cx *= INPUT_SIZE; cy *= INPUT_SIZE; bw *= INPUT_SIZE; bh *= INPUT_SIZE
                            }

                            if (cx < 0f || cy < 0f || cx > activeW || cy > activeH) continue

                            val x1 = (cx - bw * 0.5f).coerceIn(0f, activeW)
                            val y1 = (cy - bh * 0.5f).coerceIn(0f, activeH)
                            val x2 = (cx + bw * 0.5f).coerceIn(0f, activeW)
                            val y2 = (cy + bh * 0.5f).coerceIn(0f, activeH)

                            if (collectDiag) {
                                for (c in LABELS.indices) {
                                    val v = if (isStandard) outBuf.get((4 + c) * numAnchors + a) else outBuf.get(a * d2 + 4 + c)
                                    if (v >= 0.12f) {
                                        val prev = bestBoxPerClass[c]
                                        if (prev == null || v > prev.score) {
                                            bestBoxPerClass[c] = Box(x1, y1, x2, y2, v, c, maleBreastScore)
                                        }
                                    }
                                }
                            } else if (bestCls != -1 && bestScore >= 0.34f) {
                                val prev = bestBoxPerClass[bestCls]
                                if (prev == null || bestScore > prev.score) {
                                    bestBoxPerClass[bestCls] = Box(x1, y1, x2, y2, bestScore, bestCls, maleBreastScore)
                                }
                            }

                            if (femaleFaceScore >= 0.28f && bw >= 12f && bh >= 12f) {
                                femaleFaceBoxes.add(Box(x1, y1, x2, y2, femaleFaceScore, 1))
                            }
                            if (maleFaceScore >= 0.28f && bw >= 12f && bh >= 12f) {
                                maleFaceBoxes.add(Box(x1, y1, x2, y2, maleFaceScore, 12))
                            }
                            if (maleBreastScore >= 0.14f && bw >= 12f && bh >= 12f) {
                                maleBreastBoxes.add(Box(x1, y1, x2, y2, maleBreastScore, 5))
                            }

                            if (bestCls == -1 || bestCls == 1 || bestCls == 12 || bestCls == 5 || bestScore < 0.36f) continue

                            if (FEMALE_EXPLICIT_CONTEXT_CLASSES.contains(bestCls) && bestScore >= 0.42f && bw >= 14f && bh >= 14f) {
                                hasFemaleExplicitContext = true
                            }

                            val minBoxSize = when (bestCls) {
                                14 -> 20f
                                in EXPOSED_LEVEL1_CLASSES -> 14f
                                else -> 24f
                            }
                            if (bw < minBoxSize || bh < minBoxSize) continue
                            if (bw > activeW * 0.94f && bh > activeH * 0.94f) continue

                            rawCandidates.add(Box(x1, y1, x2, y2, bestScore, bestCls, maleBreastScore))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            return PassOutcome(null, "err", "")
        }

        var cachedSkinProfile: Pair<Float, Float>? = null
        fun getSkinProfile(): Pair<Float, Float> {
            return cachedSkinProfile ?: computeFrameSkinProfile(activeW, activeH).also { cachedSkinProfile = it }
        }

        val rawSummary = if (collectDiag) {
            val (scrSkin, ctrSkin) = getSkinProfile()
            val boxesText = bestBoxPerClass
                .filterNotNull()
                .sortedByDescending { it.score }
                .take(7)
                .joinToString(",") { b ->
                    val cxPct = (((b.x1 + b.x2) * 0.5f / activeW.coerceAtLeast(1f)) * 100f).toInt().coerceIn(0, 99)
                    val cyPct = (((b.y1 + b.y2) * 0.5f / activeH.coerceAtLeast(1f)) * 100f).toInt().coerceIn(0, 99)
                    val wPct = (((b.x2 - b.x1) / activeW.coerceAtLeast(1f)) * 100f).toInt().coerceIn(1, 99)
                    val hPct = (((b.y2 - b.y1) / activeH.coerceAtLeast(1f)) * 100f).toInt().coerceIn(1, 99)
                    "${SHORT_LABELS[b.classId]}=${(b.score * 100).toInt()}%@($cxPct,$cyPct,${wPct}x${hPct})"
                }
            "scrSkin=${(scrSkin * 100).toInt()}% ctrSkin=${(ctrSkin * 100).toInt()}% | ${if (boxesText.isEmpty()) "all<12%" else boxesText}"
        } else ""

        if (rawCandidates.isEmpty()) return PassOutcome(null, rawSummary, "")

        val allFaceBoxes = femaleFaceBoxes + maleFaceBoxes
        val notes = if (collectDiag) mutableListOf<String>() else null

        fun hasOtherExplicitCue(excludeClass: Int): Boolean {
            return (excludeClass != 4 && maxClassScores[4] >= 0.22f) ||
                    (excludeClass != 14 && maxClassScores[14] >= 0.25f) ||
                    (excludeClass != 6 && maxClassScores[6] >= 0.22f) ||
                    (excludeClass != 3 && maxClassScores[3] >= 0.34f) ||
                    (excludeClass != 2 && maxClassScores[2] >= 0.34f)
        }

        fun verifyBoxSafety(box: Box): Boolean {
            val shortName = SHORT_LABELS[box.classId]
            val bw = (box.x2 - box.x1).toInt()
            val bh = (box.y2 - box.y1).toInt()
            val boxAreaRatio = ((box.x2 - box.x1) * (box.y2 - box.y1)) / activeArea
            val hasSecondaryCue = hasOtherExplicitCue(box.classId)

            // 1. Face overlap rejection: exempt M_GEN_EXP >= 60% and F_GEN_EXP >= 60% so oral scenes are caught!
            val allowFaceTouch = (box.classId == 14 && box.score >= 0.60f) || (box.classId == 4 && box.score >= 0.60f)
            if (!allowFaceTouch) {
                val overlapsFace = allFaceBoxes.any { face -> computeIoU(box, face) >= 0.16f || isCenterInside(box, face) }
                if (overlapsFace) {
                    notes?.add("SKIP_FACE($shortName:${(box.score * 100).toInt()}%)")
                    return false
                }
            }

            // 2. Male-chest & male-face torso suppression (zero false positives on shirtless men)
            if (CHEST_OR_MIDRIFF_CLASSES.contains(box.classId)) {
                val maxOverlapMb = maleBreastBoxes
                    .filter { mb -> computeIoU(box, mb) >= 0.12f || isCenterInside(box, mb) || isCenterInside(mb, box) }
                    .maxOfOrNull { it.score } ?: 0f
                val effectiveMb = max(box.sameAnchorMaleBreast, maxOverlapMb)
                val maleFaceOwner = isOwnedByMaleFace(box, maleFaceBoxes, femaleFaceBoxes)

                if ((effectiveMb >= 0.14f && box.score < 0.92f) || (maleFaceOwner && box.score < 0.92f)) {
                    notes?.add("SKIP_MALE($shortName:${(box.score * 100).toInt()}%,mb=${(effectiveMb * 100).toInt()}%,mOwn=$maleFaceOwner)")
                    return false
                }
            }

            // 3. Calibrated blur rejection: only skips heavily pixelated/blurred mosaics (sh < 1.6),
            //    NEVER kills real 78%-83% exposed breasts on smooth skin (sh 2.0-5.5)!
            val innerSharp = computeInnerCoreSharpness(box)
            if (aiLevel == 1 && EXPOSED_LEVEL1_CLASSES.contains(box.classId)) {
                val isHeavilyBlurredMosaic = box.score < 0.76f && innerSharp < 1.6f
                if (isHeavilyBlurredMosaic) {
                    notes?.add("SKIP_BLUR($shortName:${(box.score * 100).toInt()}%,sh=${"%.1f".format(innerSharp)})")
                    return false
                }
            }

            val stats = computeInnerCoreColorStats(box)

            // 4. Reject glossy white/grey non-skin objects (squishy toys, white shirts, paper)
            if ((box.classId == 3 || box.classId == 2 || box.classId == 16) &&
                stats.whiteOrGreyRatio >= 0.34f && box.score < 0.91f
            ) {
                notes?.add("SKIP_WHITE_OBJ($shortName:${(box.score * 100).toInt()}%,wht=${(stats.whiteOrGreyRatio * 100).toInt()}%)")
                return false
            }

            // 5. Reject amber/orange food/organ/egg blobs (fixes Brown Eggs AND Fatty Liver short!)
            if ((box.classId == 2 || box.classId == 4) &&
                !hasSecondaryCue &&
                box.score < 0.92f &&
                stats.amberObjectRatio >= 0.38f
            ) {
                notes?.add("SKIP_AMBER_OBJ($shortName:${(box.score * 100).toInt()}%,amb=${(stats.amberObjectRatio * 100).toInt()}%)")
                return false
            }

            // 6. Reject oversized low-confidence solo F_GEN_EXP blobs (like liver/medical animations covering >38% of frame)
            if (box.classId == 4 && !hasSecondaryCue && box.score < 0.65f && boxAreaRatio > 0.38f) {
                notes?.add("SKIP_GIANT_BLOB($shortName:${(box.score * 100).toInt()}%,area=${(boxAreaRatio * 100).toInt()}%)")
                return false
            }

            // 7. Reject macro close-ups with heavy amber food tones
            if (box.classId == 14 && box.isMultiCue && stats.amberObjectRatio >= 0.35f) {
                notes?.add("SKIP_AMBER_MGEN($shortName:${(box.score * 100).toInt()}%,amb=${(stats.amberObjectRatio * 100).toInt()}%)")
                return false
            }

            // 8. Inner-core skin verification
            if (EXPOSED_LEVEL1_CLASSES.contains(box.classId) || box.classId == 13) {
                val minSkin = when {
                    box.classId == 14 && !hasFemaleExplicitContext -> 0.34f
                    box.isMultiCue -> 0.28f
                    else -> 0.24f
                }
                if (stats.skinRatio < minSkin) {
                    notes?.add("SKIP_SKIN($shortName:${(box.score * 100).toInt()}%,skin=${(stats.skinRatio * 100).toInt()}%)")
                    return false
                }
            }

            val tag = if (box.isMultiCue) "PASS_FUSION" else "PASS"
            val passNote = "$tag($shortName:${(box.score * 100).toInt()}% ${bw}x${bh} skin=${(stats.skinRatio * 100).toInt()}% wht=${(stats.whiteOrGreyRatio * 100).toInt()}% amb=${(stats.amberObjectRatio * 100).toInt()}% sh=${"%.1f".format(innerSharp)})"
            notes?.add(passNote)
            Log.d(TAG, passNote)
            return true
        }

        // 1. Standard Single-Box Threshold Pass
        val verified = rawCandidates.filter { box ->
            meetsLevelThreshold(box.classId, box.score, aiLevel, hasFemaleExplicitContext)
        }.sortedByDescending { it.score }

        for (box in verified) {
            if (verifyBoxSafety(box)) {
                return PassOutcome(box, rawSummary, notes?.joinToString(";") ?: "")
            }
        }

        // 2. Precision Multi-Cue Scene Fusion (Always requires 2-hit verification to prevent single-frame false positives!)
        val fGen = maxClassScores[4]
        val mGen = maxClassScores[14]
        val anus = maxClassScores[6]
        val fBrst = maxClassScores[3]
        val fBrstCov = maxClassScores[16]
        val butt = maxClassScores[2]
        val belly = maxClassScores[13]
        val faceF = maxClassScores[1]

        val fusionCandidate: Box? = when {
            // Cue A: Exposed Female Genitalia + REAL second explicit cue (never solo ctrSkin -> fixes Bird & Liver false positives!)
            fGen >= 0.36f && (butt >= 0.32f || fBrst >= 0.36f || mGen >= 0.25f || anus >= 0.25f) ->
                bestBoxPerClass[4]?.copy(isMultiCue = true)

            // Cue B: Exposed Male Genitalia + female anatomical context
            mGen >= 0.42f && (fBrst >= 0.38f || butt >= 0.34f || (belly >= 0.50f && faceF >= 0.45f && getSkinProfile().second >= 0.45f)) ->
                bestBoxPerClass[14]?.copy(isMultiCue = true)

            // Cue C: Exposed Female Breast (strictly beating covered-breast score -> excludes bikinis!)
            fBrst >= 0.52f && (fBrst > fBrstCov + 0.12f) && (
                    butt >= 0.28f ||
                            fGen >= 0.16f ||
                            mGen >= 0.25f ||
                            (belly >= 0.55f && (fGen >= 0.14f || butt >= 0.14f || mGen >= 0.20f)) ||
                            // Close-up exposed breast with female face & dominant bare skin (catches vertical boob-grab reels!)
                            (fBrst >= 0.66f && (fBrst > fBrstCov + 0.20f) && faceF >= 0.55f && getSkinProfile().second >= 0.80f)
                    ) -> bestBoxPerClass[3]?.copy(isMultiCue = true)

            // Cue D: Exposed Buttocks + secondary explicit cue or extreme bare center skin
            butt >= 0.58f && (fGen >= 0.18f || mGen >= 0.25f || fBrst >= 0.35f || getSkinProfile().second >= 0.78f) ->
                bestBoxPerClass[2]?.copy(isMultiCue = true)

            // Cue E: Oral / Close-Up Male Genitalia + Female Face + High Bare Center Skin (catches vertical oral reels!)
            mGen >= 0.60f && faceF >= 0.45f && getSkinProfile().second >= 0.65f ->
                bestBoxPerClass[14]?.copy(isMultiCue = true)

            // Cue F: Full Macro Explicit Close-Up (catches full-screen genital closeups where face/chest are off-screen!)
            mGen >= 0.55f && getSkinProfile().first >= 0.74f && getSkinProfile().second >= 0.85f ->
                bestBoxPerClass[14]?.copy(isMultiCue = true)

            else -> null
        }

        if (fusionCandidate != null && verifyBoxSafety(fusionCandidate)) {
            return PassOutcome(fusionCandidate, rawSummary, notes?.joinToString(";") ?: "")
        }

        return PassOutcome(null, rawSummary, notes?.joinToString(";") ?: "")
    }

    private fun computeFrameSkinProfile(activeW: Float, activeH: Float): Pair<Float, Float> {
        val maxX = activeW.toInt().coerceIn(2, INPUT_SIZE)
        val maxY = activeH.toInt().coerceIn(2, INPUT_SIZE)
        val stepX = max(1, maxX / 16)
        val stepY = max(1, maxY / 16)
        val cX1 = (maxX * 0.22f).toInt()
        val cX2 = (maxX * 0.78f).toInt()
        val cY1 = (maxY * 0.22f).toInt()
        val cY2 = (maxY * 0.78f).toInt()

        var total = 0; var skin = 0
        var cTotal = 0; var cSkin = 0
        var y = 0
        while (y < maxY) {
            val rowOff = y * INPUT_SIZE
            var x = 0
            while (x < maxX) {
                val px = pixels[rowOff + x]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                val yVal = 0.299f * r + 0.587f * g + 0.114f * b
                val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
                val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
                val isSkin = yVal > 38f && cb in 75f..132f && cr in 131f..178f
                total++
                if (isSkin) skin++
                if (x in cX1..cX2 && y in cY1..cY2) {
                    cTotal++
                    if (isSkin) cSkin++
                }
                x += stepX
            }
            y += stepY
        }
        val fRatio = if (total == 0) 0f else skin.toFloat() / total.toFloat()
        val cRatio = if (cTotal == 0) 0f else cSkin.toFloat() / cTotal.toFloat()
        return fRatio to cRatio
    }

    private fun isOwnedByMaleFace(
        torsoBox: Box,
        maleFaces: List<Box>,
        femaleFaces: List<Box>
    ): Boolean {
        if (maleFaces.isEmpty()) return false
        val tCx = (torsoBox.x1 + torsoBox.x2) * 0.5f
        val tCy = (torsoBox.y1 + torsoBox.y2) * 0.5f
        val tW = (torsoBox.x2 - torsoBox.x1).coerceAtLeast(1f)
        val tH = (torsoBox.y2 - torsoBox.y1).coerceAtLeast(1f)

        fun bestDistanceAbove(faces: List<Box>): Float {
            var best = Float.MAX_VALUE
            for (f in faces) {
                val fCx = (f.x1 + f.x2) * 0.5f
                val fCy = (f.y1 + f.y2) * 0.5f
                val fW = (f.x2 - f.x1).coerceAtLeast(1f)
                val fH = (f.y2 - f.y1).coerceAtLeast(1f)

                val dy = tCy - fCy
                val dx = abs(tCx - fCx)
                if (dy > 0f && dy <= max(fH * 4.8f, tH * 4.5f) && dx <= max(fW * 2.4f, tW * 2.2f)) {
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (dist < best) best = dist
                }
            }
            return best
        }

        val nearestMale = bestDistanceAbove(maleFaces)
        if (nearestMale == Float.MAX_VALUE) return false
        val nearestFemale = bestDistanceAbove(femaleFaces)
        return nearestMale <= nearestFemale
    }

    private fun meetsLevelThreshold(
        classId: Int,
        score: Float,
        aiLevel: Int,
        hasFemaleExplicitContext: Boolean
    ): Boolean {
        return when (aiLevel) {
            1 -> {
                when (classId) {
                    4 -> score >= 0.52f
                    14 -> if (hasFemaleExplicitContext) score >= 0.55f else score >= 0.78f
                    6 -> score >= 0.54f
                    3 -> score >= 0.75f
                    2 -> score >= 0.82f
                    else -> false
                }
            }
            2 -> {
                meetsLevelThreshold(classId, score, 1, hasFemaleExplicitContext) || when (classId) {
                    3 -> score >= 0.64f
                    2 -> score >= 0.68f
                    0, 15, 17 -> score >= 0.64f
                    else -> false
                }
            }
            else -> {
                meetsLevelThreshold(classId, score, 2, hasFemaleExplicitContext) || when (classId) {
                    16 -> score >= 0.64f
                    13 -> score >= 0.68f
                    else -> false
                }
            }
        }
    }

    private fun computeInnerCoreSharpness(box: Box): Float {
        val bw = box.x2 - box.x1
        val bh = box.y2 - box.y1
        val insetX = bw * 0.20f
        val insetY = bh * 0.20f

        val x1 = (box.x1 + insetX).toInt().coerceIn(1, INPUT_SIZE - 2)
        val y1 = (box.y1 + insetY).toInt().coerceIn(1, INPUT_SIZE - 2)
        val x2 = (box.x2 - insetX).toInt().coerceIn(x1 + 1, INPUT_SIZE - 1)
        val y2 = (box.y2 - insetY).toInt().coerceIn(y1 + 1, INPUT_SIZE - 1)

        val stepX = max(1, (x2 - x1) / 8)
        val stepY = max(1, (y2 - y1) / 8)
        var diffSum = 0f
        var count = 0

        var y = y1
        while (y < y2) {
            val rowOff = y * INPUT_SIZE
            var x = x1
            while (x < x2) {
                val c = pixels[rowOff + x]
                val r = pixels[rowOff + x + 1]
                val d = pixels[(y + 1) * INPUT_SIZE + x]
                val lC = ((c shr 16) and 0xFF) * 0.3f + ((c shr 8) and 0xFF) * 0.59f + (c and 0xFF) * 0.11f
                val lR = ((r shr 16) and 0xFF) * 0.3f + ((r shr 8) and 0xFF) * 0.59f + (r and 0xFF) * 0.11f
                val lD = ((d shr 16) and 0xFF) * 0.3f + ((d shr 8) and 0xFF) * 0.59f + (d and 0xFF) * 0.11f
                diffSum += abs(lC - lR) + abs(lC - lD)
                count++
                x += stepX
            }
            y += stepY
        }
        return if (count == 0) 0f else diffSum / count.toFloat()
    }

    private fun computeInnerCoreColorStats(box: Box): CoreColorStats {
        val bw = box.x2 - box.x1
        val bh = box.y2 - box.y1
        val insetX = bw * 0.15f
        val insetY = bh * 0.15f

        val x1 = (box.x1 + insetX).toInt().coerceIn(0, INPUT_SIZE - 1)
        val y1 = (box.y1 + insetY).toInt().coerceIn(0, INPUT_SIZE - 1)
        val x2 = (box.x2 - insetX).toInt().coerceIn(x1 + 1, INPUT_SIZE)
        val y2 = (box.y2 - insetY).toInt().coerceIn(y1 + 1, INPUT_SIZE)

        val stepX = max(1, (x2 - x1) / 8)
        val stepY = max(1, (y2 - y1) / 8)
        var total = 0
        var skin = 0
        var whiteOrGrey = 0
        var amberObj = 0

        var y = y1
        while (y < y2) {
            val rowOff = y * INPUT_SIZE
            var x = x1
            while (x < x2) {
                val px = pixels[rowOff + x]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                val yVal = 0.299f * r + 0.587f * g + 0.114f * b
                val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
                val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b

                if (yVal > 198f && abs(cb - 128f) < 12f && abs(cr - 128f) < 12f) {
                    whiteOrGrey++
                } else {
                    if (yVal > 38f && cb in 75f..132f && cr in 131f..178f) {
                        skin++
                    }
                    if (r > 135 && (r - b) > 85 && cb < 101f && cr > 152f) {
                        amberObj++
                    }
                }
                total++
                x += stepX
            }
            y += stepY
        }
        if (total == 0) return CoreColorStats(0f, 0f, 0f)
        val t = total.toFloat()
        return CoreColorStats(skin / t, whiteOrGrey / t, amberObj / t)
    }

    private fun computeIoU(a: Box, b: Box): Float {
        val ix1 = max(a.x1, b.x1)
        val iy1 = max(a.y1, b.y1)
        val ix2 = min(a.x2, b.x2)
        val iy2 = min(a.y2, b.y2)
        val iw = (ix2 - ix1).coerceAtLeast(0f)
        val ih = (iy2 - iy1).coerceAtLeast(0f)
        val inter = iw * ih
        if (inter <= 0f) return 0f
        val areaA = (a.x2 - a.x1) * (a.y2 - a.y1)
        val areaB = (b.x2 - b.x1) * (b.y2 - b.y1)
        return inter / (areaA + areaB - inter).coerceAtLeast(1f)
    }

    private fun isCenterInside(inner: Box, outer: Box): Boolean {
        val cx = (inner.x1 + inner.x2) * 0.5f
        val cy = (inner.y1 + inner.y2) * 0.5f
        return cx in outer.x1..outer.x2 && cy in outer.y1..outer.y2
    }

    private fun computeQuickFrameFingerprint(bmp: Bitmap, aiLevel: Int): Long {
        val w = bmp.width
        val h = bmp.height
        var hash = aiLevel.toLong() * 31L
        for (gy in 1..4) {
            val y = (h * gy) / 5
            for (gx in 1..4) {
                val x = (w * gx) / 5
                val px = bmp.getPixel(x, y)
                val q = (((px shr 19) and 0x1F) shl 10) or (((px shr 11) and 0x1F) shl 5) or ((px shr 3) and 0x1F)
                hash = hash * 31L + q
            }
        }
        return hash
    }
}
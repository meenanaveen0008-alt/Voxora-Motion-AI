package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.model.CaptionSegment
import com.example.model.ExportCapabilities
import com.example.model.StoryboardScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.sin

class OnDeviceVideoEngine(private val context: Context) {

    fun probeExportCapabilities(): ExportCapabilities {
        val supportedResolutions = mutableSetOf("720p")
        val supportedFps = mutableSetOf(24, 30)
        var maxW = 1280
        var maxH = 720
        var encoderLabel = "H.264/AVC"

        runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val encoder = codecList.codecInfos.firstOrNull { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
            }
            if (encoder != null) {
                encoderLabel = encoder.name
                val caps = encoder.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
                if (caps != null) {
                    maxW = caps.supportedWidths.upper
                    maxH = caps.supportedHeights.upper
                    if (caps.isSizeSupported(1920, 1080) || caps.isSizeSupported(1080, 1920)) {
                        supportedResolutions.add("1080p")
                    }
                    if (caps.isSizeSupported(3840, 2160) || caps.isSizeSupported(2160, 3840)) {
                        supportedResolutions.add("4K")
                    }
                    if (caps.areSizeAndRateSupported(1280, 720, 60.0) || caps.areSizeAndRateSupported(1920, 1080, 60.0)) {
                        supportedFps.add(60)
                    }
                }
            } else {
                supportedResolutions.add("1080p")
            }
        }.onFailure {
            supportedResolutions.add("1080p")
        }

        return ExportCapabilities(
            supportedResolutions = supportedResolutions,
            supportedFps = supportedFps,
            supportedAudioBitrates = setOf(128, 192, 320),
            maxSupportedWidth = maxW,
            maxSupportedHeight = maxH,
            encoderName = encoderLabel
        )
    }

    fun resolveDimensions(aspectRatio: String, resolution: String): Pair<Int, Int> {
        val shortEdge = when (resolution) {
            "4K" -> 2160
            "1080p" -> 1080
            else -> 720
        }
        val longEdge = when (resolution) {
            "4K" -> 3840
            "1080p" -> 1920
            else -> 1280
        }
        return when (aspectRatio) {
            "16:9" -> longEdge to shortEdge
            "1:1" -> shortEdge to shortEdge
            else -> shortEdge to longEdge
        }
    }

    fun loadBitmapFromUri(uri: Uri, maxDimension: Int = 1280): Bitmap? {
        return try {
            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, optsBounds)
            }
            var sample = 1
            while (optsBounds.outWidth / sample > maxDimension || optsBounds.outHeight / sample > maxDimension) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun copyDocumentToAppStorage(uri: Uri, subdir: String, fallbackName: String): Pair<File, String> =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, subdir).apply { mkdirs() }
            val resolvedName = resolveDisplayName(uri) ?: fallbackName
            val cleanName = resolvedName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(dir, "${System.currentTimeMillis()}_$cleanName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to open selected file.")
            destFile to resolvedName
        }

    fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    suspend fun renderStoryboardMp4(
        projectTitle: String,
        scenes: List<StoryboardScene>,
        fallbackPhotos: List<Bitmap>,
        aspectRatio: String,
        colorGrade: String,
        playbackSpeed: Double,
        showSubtitles: Boolean,
        motionStyle: String,
        resolution: String = "1080p",
        fps: Int = 30,
        audioBitrateKbps: Int = 192,
        captions: List<CaptionSegment> = emptyList(),
        customFontPath: String = "",
        onProgress: (Int, String) -> Unit
    ): File = withContext(Dispatchers.Default) {
        val activeScenes = scenes.filter { it.selected }.ifEmpty {
            listOf(
                StoryboardScene(
                    id = "default_1",
                    index = 1,
                    title = projectTitle,
                    narration = projectTitle,
                    visualPrompt = projectTitle,
                    cameraMotion = motionStyle,
                    durationSeconds = 5
                )
            )
        }

        val (width, height) = resolveDimensions(aspectRatio, resolution)
        val safeFps = fps.coerceIn(24, 60)
        val targetBitrate = when (resolution) {
            "4K" -> 18_000_000
            "1080p" -> 6_000_000
            else -> 3_200_000
        }

        val frameDurationUs = 1_000_000L / safeFps
        val outDir = File(context.cacheDir, "voxora_renders").apply { mkdirs() }
        val outFile = File(outDir, "voxora_${resolution}_${safeFps}fps_${System.currentTimeMillis()}.mp4")

        val sceneBitmaps = activeScenes.mapIndexed { idx, scene ->
            scene.generatedBitmap
                ?: scene.photoUri?.let { loadBitmapFromUri(it, maxOf(width, height).coerceAtMost(1920)) }
                ?: fallbackPhotos.getOrNull(idx % fallbackPhotos.size.coerceAtLeast(1))
        }

        val customTypeface = customFontPath.takeIf { it.isNotBlank() }?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) Typeface.createFromFile(f) else null
            }.getOrNull()
        }

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, safeFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false

        val bufferInfo = MediaCodec.BufferInfo()
        val totalFrames = activeScenes.sumOf { scene ->
            ((scene.durationSeconds / playbackSpeed.coerceIn(0.5, 2.0)) * safeFps).toInt().coerceAtLeast(safeFps)
        }
        var renderedFrames = 0

        val colorFilter = buildColorGradeFilter(colorGrade)
        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.colorFilter = colorFilter
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (width * 0.044f).coerceIn(26f, 68f)
            typeface = customTypeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
        }
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 16, 10, 32)
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 157, 78, 221)
            textSize = (width * 0.024f).coerceIn(18f, 36f)
            typeface = customTypeface ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) codec.signalEndOfInputStream()
            while (true) {
                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!endOfStream) break
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxerStarted) error("Format changed twice")
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outputIndex >= 0) {
                    val encodedData = codec.getOutputBuffer(outputIndex) ?: continue
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size != 0 && muxerStarted) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }

        var cancelled = false
        try {
            var ptsUs = 0L
            activeScenes.forEachIndexed { sceneIdx, scene ->
                val sceneFrames = ((scene.durationSeconds / playbackSpeed.coerceIn(0.5, 2.0)) * safeFps)
                    .toInt()
                    .coerceAtLeast(safeFps)
                val bmp = sceneBitmaps.getOrNull(sceneIdx)
                val motion = scene.cameraMotion.ifBlank { motionStyle }

                for (f in 0 until sceneFrames) {
                    currentCoroutineContext().ensureActive()
                    val t = f.toFloat() / (sceneFrames - 1).coerceAtLeast(1)
                    val currentVideoMs = ptsUs / 1000L
                    val timedSubtitle = if (captions.isNotEmpty()) {
                        captions.firstOrNull { currentVideoMs in it.startMs..it.endMs }?.translatedText
                    } else {
                        scene.narration
                    }

                    val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        inputSurface.lockHardwareCanvas()
                    } else {
                        inputSurface.lockCanvas(null)
                    }

                    try {
                        drawSceneFrame(
                            canvas = canvas,
                            width = width,
                            height = height,
                            bitmap = bmp,
                            scene = scene,
                            sceneIdx = sceneIdx,
                            progress = t,
                            motion = motion,
                            imagePaint = imagePaint,
                            subtitlePaint = subtitlePaint,
                            pillPaint = pillPaint,
                            badgePaint = badgePaint,
                            showSubtitles = showSubtitles,
                            subtitleText = timedSubtitle.orEmpty(),
                            specBadge = "NVN CREATOR · $resolution ${safeFps}FPS ${audioBitrateKbps}K"
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    drainEncoder(false)
                    ptsUs += frameDurationUs
                    renderedFrames++
                    if (renderedFrames % 8 == 0 || renderedFrames == totalFrames) {
                        val pct = ((renderedFrames.toFloat() / totalFrames) * 95f).toInt().coerceIn(5, 98)
                        onProgress(
                            pct,
                            "Encoding $resolution ${safeFps}fps · Scene ${sceneIdx + 1}/${activeScenes.size}"
                        )
                    }
                }
            }
            drainEncoder(true)
            onProgress(100, "MP4 export complete ($resolution · ${safeFps}fps)")
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        } finally {
            try { codec.stop() } catch (_: Exception) {}
            try { codec.release() } catch (_: Exception) {}
            try { inputSurface.release() } catch (_: Exception) {}
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Exception) {}
            if (cancelled) {
                runCatching { outFile.delete() }
            }
        }

        outFile
    }

    /**
     * Splits a long video's audio track into sequential <=20s MP4 audio chunks for Gemini multimodal
     * translation with pause/resume checkpointing.
     */
    suspend fun splitVideoIntoAudioChunks(
        sourceUri: Uri,
        chunkDurationMs: Long = 20_000L
    ): Pair<Long, List<File>> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        val outDir = File(context.cacheDir, "voxora_chunks").apply {
            mkdirs()
            listFiles()?.forEach { it.delete() }
        }

        try {
            extractor.setDataSource(context, sourceUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = f
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                error("Selected video has no audio track for speech translation.")
            }

            val totalUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val totalMs = (totalUs / 1000L).coerceAtLeast(chunkDurationMs)
            extractor.selectTrack(audioTrackIndex)

            val maxBuf = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)
            } else 512 * 1024
            val buffer = ByteBuffer.allocate(maxBuf)
            val info = MediaCodec.BufferInfo()
            val chunkUs = chunkDurationMs.coerceAtLeast(5_000L) * 1000L

            val chunkFiles = mutableListOf<File>()
            var chunkIndex = 0
            var currentChunkStartUs = 0L
            var muxer: MediaMuxer? = null
            var dstTrack = -1

            fun openNextMuxer() {
                val f = File(outDir, "chunk_${chunkIndex.toString().padStart(4, '0')}.mp4")
                chunkFiles.add(f)
                muxer = MediaMuxer(f.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                dstTrack = muxer!!.addTrack(audioFormat)
                muxer!!.start()
            }

            openNextMuxer()

            while (true) {
                currentCoroutineContext().ensureActive()
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break

                val sampleUs = extractor.sampleTime
                if (sampleUs - currentChunkStartUs >= chunkUs) {
                    muxer?.stop()
                    muxer?.release()
                    chunkIndex++
                    currentChunkStartUs = sampleUs
                    openNextMuxer()
                }
                info.presentationTimeUs = (sampleUs - currentChunkStartUs).coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer?.writeSampleData(dstTrack, buffer, info)
                extractor.advance()
            }

            try {
                muxer?.stop()
                muxer?.release()
            } catch (_: Exception) {}

            totalMs to chunkFiles
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun drawSceneFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        bitmap: Bitmap?,
        scene: StoryboardScene,
        sceneIdx: Int,
        progress: Float,
        motion: String,
        imagePaint: Paint,
        subtitlePaint: TextPaint,
        pillPaint: Paint,
        badgePaint: Paint,
        showSubtitles: Boolean,
        subtitleText: String,
        specBadge: String
    ) {
        val bgGradient = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.rgb(8, 5, 16), Color.rgb(34, 12, 64), Color.rgb(12, 8, 22)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgGradient)

        if (bitmap != null) {
            val baseScale = maxOf(
                width.toFloat() / bitmap.width.toFloat(),
                height.toFloat() / bitmap.height.toFloat()
            )
            val matrix = Matrix()
            val (scaleMult, dx, dy) = when {
                motion.contains("Pan", ignoreCase = true) -> {
                    val s = 1.12f
                    val shift = (progress - 0.5f) * width * 0.08f
                    Triple(s, shift, 0f)
                }
                motion.contains("Dolly", ignoreCase = true) || motion.contains("Push", ignoreCase = true) -> {
                    val s = 1.0f + progress * 0.18f
                    Triple(s, 0f, (0.5f - progress) * height * 0.03f)
                }
                motion.contains("Pulse", ignoreCase = true) || motion.contains("Glitch", ignoreCase = true) -> {
                    val pulse = sin(progress * Math.PI * 6).toFloat()
                    val s = 1.06f + pulse * 0.03f
                    Triple(s, pulse * 6f, 0f)
                }
                else -> {
                    val s = 1.02f + progress * 0.12f
                    Triple(s, 0f, 0f)
                }
            }
            val finalScale = baseScale * scaleMult
            val tx = (width - bitmap.width * finalScale) / 2f + dx
            val ty = (height - bitmap.height * finalScale) / 2f + dy
            matrix.postScale(finalScale, finalScale)
            matrix.postTranslate(tx, ty)
            canvas.drawBitmap(bitmap, matrix, imagePaint)
        } else {
            val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(95, 157, 78, 221)
            }
            val cx = width * (0.3f + 0.4f * progress)
            val cy = height * (0.35f + 0.1f * sin(progress * Math.PI).toFloat())
            canvas.drawCircle(cx, cy, width * 0.34f, orbPaint)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(245, 243, 255)
                textSize = width * 0.055f
                typeface = subtitlePaint.typeface
            }
            val titleLabel = scene.title.ifBlank { "Scene ${sceneIdx + 1}" }
            val layout = StaticLayout.Builder.obtain(
                titleLabel,
                0,
                titleLabel.length,
                titlePaint,
                (width * 0.82f).toInt()
            ).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            canvas.save()
            canvas.translate(width * 0.09f, height * 0.38f)
            layout.draw(canvas)
            canvas.restore()
        }

        val vignette = Paint().apply {
            shader = LinearGradient(
                0f, height * 0.6f, 0f, height.toFloat(),
                Color.TRANSPARENT,
                Color.argb(190, 6, 4, 12),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, height * 0.5f, width.toFloat(), height.toFloat(), vignette)
        canvas.drawText(specBadge, width * 0.05f, height * 0.065f, badgePaint)

        if (showSubtitles && subtitleText.isNotBlank()) {
            val text = subtitleText.take(140)
            val maxTextW = (width * 0.82f).toInt()
            val textLayout = StaticLayout.Builder.obtain(text, 0, text.length, subtitlePaint, maxTextW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            val boxTop = height * 0.82f - textLayout.height / 2f
            val rect = RectF(
                width * 0.06f,
                boxTop - 18f,
                width * 0.94f,
                boxTop + textLayout.height + 18f
            )
            canvas.drawRoundRect(rect, 22f, 22f, pillPaint)
            canvas.save()
            canvas.translate(width * 0.09f, boxTop)
            textLayout.draw(canvas)
            canvas.restore()
        }
    }

    private fun buildColorGradeFilter(colorGrade: String): ColorMatrixColorFilter? {
        val cm = ColorMatrix()
        when (colorGrade) {
            "Purple Noir" -> {
                cm.setSaturation(1.15f)
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.05f, 0f, 0.08f, 0f, -8f,
                            0f, 0.92f, 0.04f, 0f, -10f,
                            0.12f, 0f, 1.22f, 0f, 12f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            "Cinematic Gold" -> {
                cm.setSaturation(1.18f)
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.18f, 0.05f, 0f, 0f, 6f,
                            0.02f, 1.05f, 0f, 0f, 2f,
                            0f, 0f, 0.84f, 0f, -8f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            "Neon Cyber" -> {
                cm.setSaturation(1.35f)
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.12f, 0f, 0.14f, 0f, 0f,
                            0f, 1.08f, 0.10f, 0f, 0f,
                            0.18f, 0.04f, 1.28f, 0f, 14f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            "High Contrast" -> {
                cm.set(
                    floatArrayOf(
                        1.25f, 0f, 0f, 0f, -25f,
                        0f, 1.25f, 0f, 0f, -25f,
                        0f, 0f, 1.25f, 0f, -25f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            else -> return null
        }
        return ColorMatrixColorFilter(cm)
    }

    suspend fun getVideoDurationAndFrames(uri: Uri): Pair<Long, List<Bitmap>> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 15_000L
            val frames = mutableListOf<Bitmap>()
            val count = 5
            for (i in 0 until count) {
                val timeUs = (durMs * 1000L * i) / count.coerceAtLeast(1)
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    frames.add(Bitmap.createScaledBitmap(frame, 200, 200, true))
                }
            }
            durMs to frames
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    suspend fun trimVideoToShort(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Int, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "voxora_renders").apply { mkdirs() }
        val outFile = File(outDir, "short_clip_${System.currentTimeMillis()}.mp4")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            onProgress(15, "Reading source video tracks...")
            extractor.setDataSource(context, sourceUri, null)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackIndexMap = mutableMapOf<Int, Int>()
            var maxBufferSize = 1024 * 1024
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstIndex = muxer.addTrack(format)
                    trackIndexMap[i] = dstIndex
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                }
            }

            if (trackIndexMap.isEmpty()) error("No video or audio tracks found in selected file.")
            muxer.start()

            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            val spanUs = (endUs - startUs).coerceAtLeast(1_000_000L)

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            onProgress(35, "Trimming clip to Short...")

            while (true) {
                currentCoroutineContext().ensureActive()
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) break

                val sampleTime = extractor.sampleTime
                if (sampleTime > endUs) break

                if (sampleTime >= startUs) {
                    val trackIdx = extractor.sampleTrackIndex
                    val dstTrack = trackIndexMap[trackIdx]
                    if (dstTrack != null) {
                        bufferInfo.presentationTimeUs = sampleTime - startUs
                        bufferInfo.flags = extractor.sampleFlags
                        muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                    }
                    val pct = (35 + (((sampleTime - startUs).toFloat() / spanUs) * 60f)).toInt().coerceIn(35, 96)
                    onProgress(pct, "Muxing Short clip...")
                }
                extractor.advance()
            }
            onProgress(100, "Short clip ready!")
        } finally {
            try { extractor.release() } catch (_: Exception) {}
            try {
                muxer?.stop()
                muxer?.release()
            } catch (_: Exception) {}
        }

        outFile
    }

    suspend fun exportVideoToMediaStore(sourceFile: File, displayName: String): Uri = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "${displayName.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/VoxoraMotionAI")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Unable to create MediaStore video entry.")
        resolver.openOutputStream(uri)?.use { out ->
            sourceFile.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: error("Failed to write video to gallery.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri
    }

    suspend fun exportBitmapToMediaStore(bitmap: Bitmap, displayName: String): Uri = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${displayName.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/VoxoraMotionAI")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Unable to create MediaStore image entry.")
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: error("Failed to save image.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri
    }

    fun saveSrtFile(captions: List<CaptionSegment>, baseTitle: String): File {
        val dir = File(context.cacheDir, "voxora_subtitles").apply { mkdirs() }
        val clean = baseTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "captions" }
        val file = File(dir, "${clean}_${System.currentTimeMillis()}.srt")
        file.writeText(formatCaptionsAsSrt(captions))
        return file
    }

    fun createShareIntent(file: File, mimeType: String, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    companion object {
        fun formatCaptionsAsSrt(captions: List<CaptionSegment>): String = buildString {
            captions.forEachIndexed { idx, seg ->
                appendLine(idx + 1)
                appendLine("${formatSrtTime(seg.startMs)} --> ${formatSrtTime(seg.endMs)}")
                appendLine(seg.translatedText.ifBlank { seg.originalText })
                appendLine()
            }
        }

        private fun formatSrtTime(ms: Long): String {
            val safe = ms.coerceAtLeast(0L)
            val hrs = safe / 3_600_000L
            val mins = (safe % 3_600_000L) / 60_000L
            val secs = (safe % 60_000L) / 1_000L
            val millis = safe % 1_000L
            return String.format(Locale.US, "%02d:%02d:%02d,%03d", hrs, mins, secs, millis)
        }
    }
}

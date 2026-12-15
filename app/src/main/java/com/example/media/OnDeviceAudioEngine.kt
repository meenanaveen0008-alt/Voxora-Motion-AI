package com.example.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

enum class VoiceEffectPreset(val label: String, val description: String) {
    DEEP_TRAILER("Deep Trailer", "0.74x cinematic baritone pitch"),
    CHIPMUNK("Chipmunk Pop", "1.45x high energetic pitch"),
    CYBER_ROBOT("Cyber Robot", "42Hz ring-modulated android synth"),
    STUDIO_RADIO("Studio Radio", "Warm compression + presence boost"),
    ECHO_HALL("Echo Hall", "160ms concert reverb delay")
}

enum class SfxPreset(val label: String, val durationSec: Float) {
    CINEMATIC_RISER("Cinematic Bass Riser", 3.0f),
    PURPLE_PULSE("Purple Cyber Pulse", 4.0f),
    WHOOSH_TRANSITION("Whoosh Transition", 1.2f),
    SUB_DROP("Deep Sub Impact", 2.0f)
}

data class BeatAnalysisResult(
    val estimatedBpm: Int,
    val beatTimesSec: List<Float>,
    val energyBins: List<Float>,
    val sourceLabel: String
)

class OnDeviceAudioEngine(private val context: Context) {

    private val sampleRate = 16000
    private var audioRecord: AudioRecord? = null
    @Volatile
    private var recordingActive = false

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    @SuppressLint("MissingPermission")
    fun startMicRecording(onBufferReady: (ShortArray) -> Unit, onError: (String) -> Unit) {
        if (recordingActive) return
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        try {
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                onError("Microphone initialization failed.")
                recorder.release()
                return
            }
            audioRecord = recorder
            recordingActive = true
            _isRecording.value = true
            recorder.startRecording()

            Thread {
                val out = ByteArrayOutputStream()
                val buf = ByteArray(minBuf)
                while (recordingActive) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        out.write(buf, 0, read)
                    }
                }
                val bytes = out.toByteArray()
                val shorts = ShortArray(bytes.size / 2)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                onBufferReady(shorts)
            }.start()
        } catch (e: Exception) {
            recordingActive = false
            _isRecording.value = false
            onError(e.localizedMessage ?: "Unable to access microphone.")
        }
    }

    fun stopMicRecording() {
        recordingActive = false
        _isRecording.value = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
    }

    fun applyVoiceEffect(input: ShortArray, preset: VoiceEffectPreset): ShortArray {
        if (input.isEmpty()) return input
        return when (preset) {
            VoiceEffectPreset.DEEP_TRAILER -> resamplePitch(input, 0.74f)
            VoiceEffectPreset.CHIPMUNK -> resamplePitch(input, 1.45f)
            VoiceEffectPreset.CYBER_ROBOT -> {
                ShortArray(input.size) { i ->
                    val mod = sin(2.0 * PI * 42.0 * i / sampleRate)
                    val mixed = input[i] * (0.45 + 0.55 * mod)
                    mixed.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
            VoiceEffectPreset.STUDIO_RADIO -> {
                ShortArray(input.size) { i ->
                    val norm = input[i] / 32768.0
                    val boosted = kotlin.math.tanh(norm * 2.3) * 0.9
                    (boosted * 32767.0).toInt().toShort()
                }
            }
            VoiceEffectPreset.ECHO_HALL -> {
                val delaySamples = (sampleRate * 0.16f).toInt()
                val out = input.copyOf()
                for (i in delaySamples until out.size) {
                    val echo = (out[i] + out[i - delaySamples] * 0.55f).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    out[i] = echo.toShort()
                }
                out
            }
        }
    }

    private fun resamplePitch(input: ShortArray, factor: Float): ShortArray {
        val newLen = (input.size / factor).toInt().coerceAtLeast(1)
        return ShortArray(newLen) { i ->
            val srcPos = i * factor
            val idx0 = srcPos.toInt().coerceIn(0, input.size - 1)
            val idx1 = (idx0 + 1).coerceIn(0, input.size - 1)
            val frac = srcPos - idx0
            val v = input[idx0] * (1f - frac) + input[idx1] * frac
            v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    suspend fun playPcm(samples: ShortArray) = withContext(Dispatchers.IO) {
        if (samples.isEmpty()) return@withContext
        val byteLen = samples.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(maxOf(byteLen, minBuf))
            .build()

        val bytes = ByteArray(byteLen)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples)
        track.write(bytes, 0, bytes.size)
        track.play()
        val durationMs = (samples.size * 1000L / sampleRate) + 150L
        Thread.sleep(durationMs.coerceAtMost(15_000L))
        try {
            track.stop()
            track.release()
        } catch (_: Exception) {
        }
    }

    suspend fun synthesizeSfx(preset: SfxPreset): ShortArray = withContext(Dispatchers.Default) {
        val count = (sampleRate * preset.durationSec).toInt()
        ShortArray(count) { i ->
            val t = i.toFloat() / sampleRate
            val env = when (preset) {
                SfxPreset.CINEMATIC_RISER -> (t / preset.durationSec)
                SfxPreset.WHOOSH_TRANSITION -> sin(PI * t / preset.durationSec).toFloat()
                SfxPreset.SUB_DROP -> (1f - t / preset.durationSec).coerceAtLeast(0f)
                SfxPreset.PURPLE_PULSE -> {
                    val beatPhase = (t * 2f) % 1f
                    (1f - beatPhase).coerceAtLeast(0.15f)
                }
            }
            val freq = when (preset) {
                SfxPreset.CINEMATIC_RISER -> 55.0 + 380.0 * (t / preset.durationSec)
                SfxPreset.PURPLE_PULSE -> if ((t * 2).toInt() % 2 == 0) 110.0 else 146.8
                SfxPreset.WHOOSH_TRANSITION -> 180.0 + 420.0 * sin(PI * t / preset.durationSec)
                SfxPreset.SUB_DROP -> 130.0 - 90.0 * (t / preset.durationSec)
            }
            val wave = sin(2.0 * PI * freq * t) + 0.35 * sin(4.0 * PI * freq * t)
            (wave * env * 22000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    suspend fun saveWavFile(samples: ShortArray, prefix: String): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "voxora_audio").apply { mkdirs() }
        val wavFile = File(outDir, "${prefix}_${System.currentTimeMillis()}.wav")
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteArray(dataSize)
        ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples)

        FileOutputStream(wavFile).use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
        }
        wavFile
    }

    suspend fun analyzeAudioBeats(uri: Uri?): BeatAnalysisResult = withContext(Dispatchers.IO) {
        if (uri == null) {
            val sfx = synthesizeSfx(SfxPreset.PURPLE_PULSE)
            return@withContext analyzePcmForBeats(sfx, sampleRate, "Built-in Purple Pulse 120 BPM")
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioTrack = i
                    format = f
                    break
                }
            }
            if (audioTrack < 0 || format == null) {
                error("No audio track found in selected file.")
            }
            extractor.selectTrack(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val sr = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val ch = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val samples = mutableListOf<Short>()
            var inputDone = false
            val maxSamples = sr * ch * 15 // Analyze up to first 15 seconds cleanly

            while (samples.size < maxSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val read = extractor.readSampleData(buf, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)!!
                    val shortCount = info.size / 2
                    val temp = ShortArray(shortCount)
                    outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(temp)
                    for (i in temp.indices step ch.coerceAtLeast(1)) {
                        samples.add(temp[i])
                        if (samples.size >= maxSamples) break
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }

            analyzePcmForBeats(samples.toShortArray(), sr, "User Audio Track")
        } finally {
            try { codec?.stop(); codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun analyzePcmForBeats(pcm: ShortArray, sr: Int, label: String): BeatAnalysisResult {
        if (pcm.isEmpty()) return BeatAnalysisResult(120, listOf(0.5f, 1.0f, 1.5f), listOf(0.2f), label)
        val windowSamples = (sr / 20).coerceAtLeast(256) // 50ms windows
        val bins = mutableListOf<Float>()
        var maxRms = 1f
        for (start in pcm.indices step windowSamples) {
            val end = (start + windowSamples).coerceAtMost(pcm.size)
            var sumSq = 0.0
            for (i in start until end) {
                val v = pcm[i].toDouble()
                sumSq += v * v
            }
            val rms = sqrt(sumSq / (end - start)).toFloat()
            maxRms = maxOf(maxRms, rms)
            bins.add(rms)
        }
        val normBins = bins.map { (it / maxRms).coerceIn(0f, 1f) }
        val avg = normBins.average().toFloat()
        val threshold = (avg * 1.35f).coerceIn(0.25f, 0.85f)

        val beats = mutableListOf<Float>()
        var lastBeatIdx = -5
        for (i in 1 until normBins.size - 1) {
            if (normBins[i] >= threshold &&
                normBins[i] >= normBins[i - 1] &&
                normBins[i] >= normBins[i + 1] &&
                i - lastBeatIdx >= 4
            ) {
                beats.add((i * 0.05f))
                lastBeatIdx = i
            }
        }
        val bpm = if (beats.size >= 2) {
            val span = (beats.last() - beats.first()).coerceAtLeast(0.5f)
            (((beats.size - 1) / span) * 60f).toInt().coerceIn(70, 175)
        } else 120

        return BeatAnalysisResult(
            estimatedBpm = bpm,
            beatTimesSec = beats.take(24),
            energyBins = normBins.take(64),
            sourceLabel = label
        )
    }
}

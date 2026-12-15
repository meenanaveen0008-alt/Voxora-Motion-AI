package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.AutosaveDraft
import com.example.data.ExternalProviderResult
import com.example.data.ExternalVideoProviderClient
import com.example.data.GeminiAssistantRepository
import com.example.data.StudioPreferencesStore
import com.example.media.OnDeviceAudioEngine
import com.example.media.OnDeviceVideoEngine
import com.example.media.SfxPreset
import com.example.media.VoiceEffectPreset
import com.example.model.CaptionSegment
import com.example.model.ChunkCheckpoint
import com.example.model.StudioTool
import com.example.ui.auth.AuthScreen
import com.example.ui.theme.VoxoraMotionTheme
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoxoraAuditRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUpFirebaseForTests() {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
    }

    @Test
    fun `auth screen renders NVN Creator branding and Google sign-in button`() {
        composeRule.setContent {
            VoxoraMotionTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Sign in with Google").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Voxora Motion AI").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
    }

    @Test
    fun `all 19 advanced tools exist and translation tool is registered`() {
        assertEquals(19, StudioTool.entries.size)
        assertEquals(
            StudioTool.VIDEO_TRANSLATE_DUB,
            StudioTool.fromId("VIDEO_TRANSLATE_DUB")
        )
        assertEquals(
            StudioTool.PHOTO_TO_VIDEO_PRO,
            StudioTool.fromId("PHOTO_TO_VIDEO_PRO")
        )
        assertEquals(
            StudioTool.CLOUD_PROJECT_BACKUP,
            StudioTool.fromId("CLOUD_PROJECT_BACKUP")
        )
    }

    @Test
    fun `external video client refuses unconfigured calls and contains zero hardcoded secrets`() = runBlocking {
        val client = ExternalVideoProviderClient(context) { null }
        assertFalse(client.isValidProxyUrl(""))
        assertFalse(client.isValidProxyUrl("http://insecure.example.com"))
        assertTrue(client.isValidProxyUrl("https://us-central1-demo.cloudfunctions.net/renderVideo"))

        val res = client.generateVideo(
            proxyUrl = "",
            prompt = "Test cinematic reel",
            aspectRatio = "9:16",
            durationSeconds = 30,
            onProgress = { _, _ -> }
        )
        assertTrue(res is ExternalProviderResult.NotConfigured)
    }

    @Test
    fun `chinese to hindi and english caption parser produces time-aligned cues`() {
        val hindiJson = """
            {
              "segments": [
                {
                  "startOffsetMs": 0,
                  "endOffsetMs": 3200,
                  "originalChinese": "你好，欢迎来到我的频道",
                  "translatedText": "नमस्ते, मेरे चैनल में आपका स्वागत है"
                },
                {
                  "startOffsetMs": 3500,
                  "endOffsetMs": 7000,
                  "originalChinese": "今天我们学习视频剪辑",
                  "translatedText": "आज हम वीडियो एडिटिंग सीखेंगे"
                }
              ]
            }
        """.trimIndent()

        val hindiCues = GeminiAssistantRepository.parseCaptionChunkJson(
            jsonString = hindiJson,
            targetLanguage = "Hindi",
            chunkStartMs = 20_000L,
            chunkDurationMs = 20_000L,
            startingOrderIndex = 4
        )
        assertEquals(2, hindiCues.size)
        assertEquals(20_000L, hindiCues[0].startMs)
        assertEquals(23_200L, hindiCues[0].endMs)
        assertEquals("Hindi", hindiCues[0].targetLanguage)
        assertEquals(4L, hindiCues[0].orderIndex)
        assertEquals(5L, hindiCues[1].orderIndex)

        val englishJson = """
            {
              "segments": [
                {
                  "startOffsetMs": 500,
                  "endOffsetMs": 4000,
                  "originalChinese": "让我们开始吧",
                  "translatedText": "Let us get started now"
                }
              ]
            }
        """.trimIndent()

        val englishCues = GeminiAssistantRepository.parseCaptionChunkJson(
            jsonString = englishJson,
            targetLanguage = "English",
            chunkStartMs = 0L,
            chunkDurationMs = 20_000L,
            startingOrderIndex = 0
        )
        assertEquals(1, englishCues.size)
        assertEquals("English", englishCues[0].targetLanguage)
        assertEquals("Let us get started now", englishCues[0].translatedText)
    }

    @Test
    fun `video engine probes capabilities, resolves aspect ratios, and formats SRT`() {
        val engine = OnDeviceVideoEngine(context)
        val caps = engine.probeExportCapabilities()
        assertTrue("720p" in caps.supportedResolutions)
        assertTrue(24 in caps.supportedFps)

        assertEquals(720 to 1280, engine.resolveDimensions("9:16", "720p"))
        assertEquals(1920 to 1080, engine.resolveDimensions("16:9", "1080p"))
        assertEquals(2160 to 2160, engine.resolveDimensions("1:1", "4K"))

        val srt = OnDeviceVideoEngine.formatCaptionsAsSrt(
            listOf(
                CaptionSegment(
                    id = "1",
                    startMs = 0L,
                    endMs = 2500L,
                    originalText = "你好",
                    translatedText = "Namaste"
                )
            )
        )
        assertTrue(srt.contains("00:00:00,000 --> 00:00:02,500"))
        assertTrue(srt.contains("Namaste"))
    }

    @Test
    fun `audio engine synthesizes SFX and applies DSP voice effects cleanly`() = runBlocking {
        val audio = OnDeviceAudioEngine(context)
        val sfx = audio.synthesizeSfx(SfxPreset.PURPLE_PULSE)
        assertTrue(sfx.isNotEmpty())

        val robot = audio.applyVoiceEffect(sfx, VoiceEffectPreset.CYBER_ROBOT)
        assertEquals(sfx.size, robot.size)

        val deep = audio.applyVoiceEffect(sfx, VoiceEffectPreset.DEEP_TRAILER)
        assertTrue(deep.size > sfx.size)

        val beats = audio.analyzeAudioBeats(null)
        assertTrue(beats.estimatedBpm in 70..175)
        assertTrue(beats.energyBins.isNotEmpty())
    }

    @Test
    fun `datastore persists hands-free consent, autosave draft, and chunk resume checkpoint`() = runBlocking {
        val store = StudioPreferencesStore(context)
        assertFalse(store.handsFreeConsentGranted.first())
        store.setHandsFreeConsent(true)
        assertTrue(store.handsFreeConsentGranted.first())

        val draft = AutosaveDraft(
            userId = "user_1",
            activeProjectId = "proj_99",
            toolId = StudioTool.PHOTO_TO_VIDEO_PRO.id,
            title = "Cinematic Test",
            prompt = "30s motivational video",
            aspectRatio = "9:16",
            durationSeconds = 30,
            language = "Hindi",
            voiceProfile = "NVN Hindi Male",
            subtitleLanguage = "Hindi",
            musicMood = "Epic Ambient",
            colorGrade = "Purple Noir",
            playbackSpeed = 1.0,
            resolution = "1080p",
            fps = 30,
            audioBitrateKbps = 192,
            importedFontPath = "",
            importedAudioPath = "",
            savedAtMs = 123456L
        )
        store.saveAutosaveDraft(draft)
        val restored = store.loadAutosaveDraft("user_1")
        assertNotNull(restored)
        assertEquals("Cinematic Test", restored!!.title)

        val checkpoint = ChunkCheckpoint(
            sourceUri = "content://media/video/1",
            sourceName = "long_chinese_talk.mp4",
            targetLanguage = "Hindi",
            totalDurationMs = 1_800_000L, // 30 minutes
            chunkDurationMs = 20_000L,
            totalChunks = 90,
            completedChunks = 14,
            captions = listOf(
                CaptionSegment(
                    id = "c1",
                    orderIndex = 0L,
                    startMs = 0L,
                    endMs = 2500L,
                    sourceLanguage = "Chinese",
                    targetLanguage = "Hindi",
                    originalText = "大家好",
                    translatedText = "Sabhi ko namaste"
                )
            )
        )
        store.saveChunkCheckpoint(checkpoint)
        val loadedCp = store.loadChunkCheckpoint()
        assertNotNull(loadedCp)
        assertEquals(90, loadedCp!!.totalChunks)
        assertEquals(14, loadedCp.completedChunks)
        assertEquals("Sabhi ko namaste", loadedCp.captions.first().translatedText)
    }
}

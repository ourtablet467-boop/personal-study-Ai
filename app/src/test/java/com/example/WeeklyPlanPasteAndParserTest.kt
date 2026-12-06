package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.example.model.AppLanguage
import com.example.model.DayOfWeekKey
import com.example.model.StudySubject
import com.example.model.StudyTopic
import com.example.planner.WeeklyPlanDraftParser
import com.example.planner.WeeklyPlanDraftStore
import com.example.planner.WeeklyPlanParserConfig
import com.example.ui.screens.AddTopicDialog
import com.example.ui.screens.WritePasteWeeklyPlanDialog
import com.example.ui.theme.SproutTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeeklyPlanPasteAndParserTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `parser handles multi-line English Bangla and detects duplicates and uncertainty`() {
        val existingSubs = listOf(StudySubject(id = "sub_phy", name = "Physics"))
        val existingTopics = listOf(
            StudyTopic(
                id = "t_1",
                subjectId = "sub_phy",
                topicTitle = "Vector Dot Product",
                dayOfWeek = DayOfWeekKey.SAT.name
            )
        )
        val raw = """
            Physics:
            - Vector Dot Product 45m (Sat)
            - Projectile Motion Practice 1.5h (Sun)
            - ???
            জীববিজ্ঞান ১ম পত্র:
            • কোষ বিভাজন ৩০ মিনিট (রবিবার)
        """.trimIndent()

        val parsed = WeeklyPlanDraftParser.parse(
            rawText = raw,
            existingSubjects = existingSubs,
            existingTopics = existingTopics,
            defaultDay = DayOfWeekKey.MON
        )

        assertEquals(2, parsed.subjects.size)
        assertEquals(4, parsed.topics.size)
        assertTrue(parsed.topics[0].isDuplicate)
        assertFalse(parsed.topics[0].included)
        assertEquals(90, parsed.topics[1].estimatedMinutes)
        assertEquals(DayOfWeekKey.SUN, parsed.topics[1].dayOfWeek)
        assertTrue(parsed.topics[2].isUncertain)
        assertEquals(30, parsed.topics[3].estimatedMinutes)
        assertEquals(DayOfWeekKey.SUN, parsed.topics[3].dayOfWeek)
    }

    @Test
    fun `oversized paste over 20k chars never silently truncates and splits losslessly`() {
        val sampleLines = (1..550).map { i ->
            "- Physics Vector Chapter Topic Number $i Practice Problem Set 30m (Mon)"
        }
        val hugeRaw = "Physics:\n" + sampleLines.joinToString("\r\n")
        val normalized = WeeklyPlanDraftParser.normalizePastedText(hugeRaw)

        assertTrue(normalized.length > WeeklyPlanParserConfig.MAX_DRAFT_CHARS)
        assertTrue(WeeklyPlanDraftParser.exceedsRecommendedDraftLimit(hugeRaw))
        assertTrue(normalized.contains("Topic Number 550"))

        val chunks = WeeklyPlanDraftParser.splitDraftIntoSafeChunks(hugeRaw, maxChunkChars = WeeklyPlanParserConfig.MAX_DRAFT_CHARS)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.length <= WeeklyPlanParserConfig.MAX_DRAFT_CHARS })

        // Verify zero topics lost across chunks
        val totalParsedTopics = chunks.sumOf { chunk ->
            WeeklyPlanDraftParser.parse(chunk, emptyList(), emptyList(), DayOfWeekKey.MON).topics.size
        }
        assertEquals(550, totalParsedTopics)
    }

    @Test
    fun `draft store persists full text and split queue in order`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = WeeklyPlanDraftStore(context)
        val uid = "paste_user_1"

        val longText = "Physics:\n" + (1..850).joinToString("\n") { "- Long Topic Entry #$it Practice Problem Set 25m" }
        assertTrue(longText.length > WeeklyPlanParserConfig.MAX_DRAFT_CHARS)
        store.saveDraft(uid, longText, DayOfWeekKey.SAT.name)

        val restored = store.loadDraft(uid)
        assertEquals(longText.length, restored.text.length)
        assertEquals(DayOfWeekKey.SAT.name, restored.dayWire)

        val parts = WeeklyPlanDraftParser.splitDraftIntoSafeChunks(longText)
        store.saveQueuedParts(uid, parts.drop(1))
        assertEquals(parts.size - 1, store.loadQueuedParts(uid).size)

        val popped = store.popNextQueuedPart(uid)
        assertEquals(parts[1], popped)
        assertEquals(parts.size - 2, store.loadQueuedParts(uid).size)

        store.clearDraft(uid)
        store.clearQueue(uid)
        assertEquals("", store.loadDraft(uid).text)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h920dp")
    fun `write paste dialog shows oversized split banner without losing text`() {
        composeTestRule.mainClock.autoAdvance = false
        val longBody = (1..520).joinToString("\n") { "- Physics Vector Motion Problem Set #$it 25m" }
        assertTrue(longBody.length > WeeklyPlanParserConfig.MAX_DRAFT_CHARS)

        composeTestRule.setContent {
            SproutTheme {
                WritePasteWeeklyPlanDialog(
                    userId = "ui_paste_user",
                    subjects = emptyList(),
                    existingTopics = emptyList(),
                    defaultDay = DayOfWeekKey.SAT,
                    language = AppLanguage.EN,
                    onDismiss = {},
                    onSaveBatch = { _, _ -> }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150L)
        composeTestRule.onNodeWithTag("quick_keep_plan_input").performTextReplacement(longBody)
        composeTestRule.mainClock.advanceTimeBy(450L)

        composeTestRule.onNodeWithTag("oversized_plan_warning_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("split_oversized_plan_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(200L)

        composeTestRule.onNodeWithTag("queued_plan_parts_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("load_next_queued_plan_button").assertIsDisplayed()
    }

    @Test
    fun `parser preserves 250 char topics and 200 char chapters without 120 char clipping`() {
        val longChapter = "Chapter 7: " + "Thermodynamics and Carnot Cycle Analysis ".repeat(4) + "Extended"
        val longTopic = "Solve all conceptual derivations and numerical board questions on entropy change across adiabatic, isothermal, and isobaric transitions " +
            "including past HSC 2019-2025 selective problems and error-check notebook summary notes"
        assertTrue(longChapter.length in 150..300)
        assertTrue(longTopic.length in 200..500)

        val raw = """
            Physics:
            $longChapter:
            - $longTopic 60m (Mon)
        """.trimIndent()

        val parsed = WeeklyPlanDraftParser.parse(
            rawText = raw,
            existingSubjects = listOf(StudySubject(id = "phy", name = "Physics")),
            existingTopics = emptyList(),
            defaultDay = DayOfWeekKey.SAT
        )

        assertEquals(1, parsed.topics.size)
        assertEquals(longTopic, parsed.topics.first().topicTitle)
        assertEquals(longChapter, parsed.topics.first().chapterTitle)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h920dp")
    fun `add topic dialog supports multiline 250 char topic and shows validation over 500 chars`() {
        composeTestRule.mainClock.autoAdvance = false
        var savedChapter = ""
        var savedTopic = ""
        val longChapter = "Chapter 4: ".plus("Wave Optics & Interference ".repeat(7)).trim()
        val longTopic = "Derive Young double slit fringe width formula,\ncomplete 25 numerical problems from standard board papers, and review intensity ratio edge cases carefully."
        assertTrue(longChapter.length in 160..300)
        assertTrue(longTopic.length in 150..500)

        composeTestRule.setContent {
            SproutTheme {
                AddTopicDialog(
                    subjects = listOf(StudySubject(id = "phy", name = "Physics")),
                    defaultDay = DayOfWeekKey.MON,
                    onDismiss = {},
                    onConfirm = { _, chapter, topic, _, _ ->
                        savedChapter = chapter
                        savedTopic = topic
                    }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(150L)

        // Over 500 chars shows validation error and disables confirm
        val tooLong = "x".repeat(505)
        composeTestRule.onNodeWithTag("topic_title_input").performTextReplacement(tooLong)
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onNodeWithTag("topic_validation_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_add_topic_button").assertIsNotEnabled()

        // Valid 150+ char multiline chapter and topic succeeds without clipping
        composeTestRule.onNodeWithTag("add_topic_chapter_input").performTextReplacement(longChapter)
        composeTestRule.onNodeWithTag("topic_title_input").performTextReplacement(longTopic)
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.onNodeWithTag("confirm_add_topic_button").assertIsEnabled().performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)

        assertEquals(longChapter, savedChapter)
        assertEquals(longTopic, savedTopic)
    }
}

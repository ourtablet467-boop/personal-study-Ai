package com.example.planner

import com.example.model.DayOfWeekKey
import com.example.model.StudySubject
import com.example.model.StudyTopic
import java.util.UUID

object WeeklyPlanParserConfig {
    const val MAX_DRAFT_CHARS = 20_000
}

data class ParsedSubjectDraft(
    val key: String = UUID.randomUUID().toString(),
    val name: String,
    val colorIndex: Int,
    val alreadyExists: Boolean,
    val existingSubjectId: String? = null,
    val included: Boolean = true
)

data class ParsedTopicDraft(
    val id: String = UUID.randomUUID().toString(),
    val subjectName: String,
    val existingSubjectId: String? = null,
    val chapterTitle: String = "",
    val topicTitle: String,
    val dayOfWeek: DayOfWeekKey,
    val estimatedMinutes: Int = 30,
    val isUncertain: Boolean = false,
    val uncertaintyReason: String = "",
    val isDuplicate: Boolean = false,
    val included: Boolean = true
)

data class ParsedPlanBatch(
    val subjects: List<ParsedSubjectDraft>,
    val topics: List<ParsedTopicDraft>
) {
    val activeNewSubjectCount: Int get() = subjects.count { it.included && !it.alreadyExists }
    val activeTopicCount: Int get() = topics.count { it.included && it.topicTitle.isNotBlank() }
    val uncertainCount: Int get() = topics.count { it.isUncertain }
    val duplicateCount: Int get() = topics.count { it.isDuplicate }
}

data class ParsedSubjectSpec(
    val name: String,
    val colorIndex: Int,
    val weeklyTargetHours: Double,
    val plannedDays: List<DayOfWeekKey>
)

data class ParsedTopicSpec(
    val subjectName: String,
    val existingSubjectId: String?,
    val chapterTitle: String,
    val topicTitle: String,
    val dayOfWeek: DayOfWeekKey,
    val estimatedMinutes: Int
)

object WeeklyPlanDraftParser {

    private val bulletRegex = Regex("""^\s*(?:[-*•▪◦‣–—]+|\[[ xX✓✗]?\]|[☐☑✓]|(?:\d+|[০-৯]+)[.)]|[a-zA-Z][)])\s+""")
    private val markdownHeadingRegex = Regex("""^\s*#{1,4}\s+(.+?)\s*$""")
    private val boldOnlyRegex = Regex("""^\s*\*\*(.+?)\*\*\s*:?\s*$""")
    private val subjectPrefixRegex = Regex("""^(?:subject|sub|বিষয়|বিষয়)\s*[:\-–]\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val chapterPrefixRegex = Regex("""^(?:chapter|chap|ch|unit|module|অধ্যায়|অধ্যায়)\s*[:.\-–]?\s*(.+)$""", RegexOption.IGNORE_CASE)

    private val durationHourRegex = Regex("""(?:^|\s|\()(\d+(?:\.\d+)?)\s*(?:hr|hrs|hour|hours|h|ঘণ্টা|ঘন্টা)(?:\s|\)|$|,|;)""", RegexOption.IGNORE_CASE)
    private val durationMinuteRegex = Regex("""(?:^|\s|\()(\d+)\s*(?:min|mins|minute|minutes|m|মি\.?|মিনিট)(?:\s|\)|$|,|;)""", RegexOption.IGNORE_CASE)
    private val banglaDigits = mapOf(
        '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
        '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9'
    )

    private val dayTokenMap: List<Pair<Regex, DayOfWeekKey>> = listOf(
        Regex("""\b(?:mon|monday)\b|সোমবার|সোম""", RegexOption.IGNORE_CASE) to DayOfWeekKey.MON,
        Regex("""\b(?:tue|tues|tuesday)\b|মঙ্গলবার|মঙ্গল""", RegexOption.IGNORE_CASE) to DayOfWeekKey.TUE,
        Regex("""\b(?:wed|wednesday)\b|বুধবার|বুধ""", RegexOption.IGNORE_CASE) to DayOfWeekKey.WED,
        Regex("""\b(?:thu|thur|thurs|thursday)\b|বৃহস্পতিবার|বৃহঃ|বৃহস্পতি""", RegexOption.IGNORE_CASE) to DayOfWeekKey.THU,
        Regex("""\b(?:fri|friday)\b|শুক্রবার|শুক্র""", RegexOption.IGNORE_CASE) to DayOfWeekKey.FRI,
        Regex("""\b(?:sat|saturday)\b|শনিবার|শনি""", RegexOption.IGNORE_CASE) to DayOfWeekKey.SAT,
        Regex("""\b(?:sun|sunday)\b|রবিবার|রবি""", RegexOption.IGNORE_CASE) to DayOfWeekKey.SUN
    )

    fun normalizePastedText(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\u00A0", " ")
    }

    fun exceedsRecommendedDraftLimit(
        rawText: String,
        maxChars: Int = WeeklyPlanParserConfig.MAX_DRAFT_CHARS
    ): Boolean = normalizePastedText(rawText).length > maxChars

    /**
     * Losslessly splits an oversized pasted plan into multiple drafts each <= [maxChunkChars],
     * breaking cleanly on line boundaries (and word/char boundaries only if a single line exceeds
     * [maxChunkChars]) so zero topics or lines are silently dropped.
     */
    fun splitDraftIntoSafeChunks(
        rawText: String,
        maxChunkChars: Int = WeeklyPlanParserConfig.MAX_DRAFT_CHARS
    ): List<String> {
        val safeLimit = maxChunkChars.coerceAtLeast(100)
        val normalized = normalizePastedText(rawText)
        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= safeLimit) return listOf(normalized)

        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        fun flushCurrent() {
            if (current.isNotEmpty()) {
                chunks += current.toString()
                current.clear()
            }
        }

        val lines = normalized.split('\n')
        for (line in lines) {
            if (line.length > safeLimit) {
                flushCurrent()
                var offset = 0
                while (offset < line.length) {
                    val end = (offset + safeLimit).coerceAtMost(line.length)
                    var splitAt = end
                    if (end < line.length) {
                        val lastSpace = line.lastIndexOf(' ', startIndex = end - 1)
                        if (lastSpace > offset + safeLimit / 2) {
                            splitAt = lastSpace + 1
                        }
                    }
                    chunks += line.substring(offset, splitAt)
                    offset = splitAt
                }
                continue
            }

            val sepLen = if (current.isEmpty()) 0 else 1
            if (current.length + sepLen + line.length > safeLimit) {
                flushCurrent()
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        flushCurrent()
        return chunks
    }

    fun parse(
        rawText: String,
        existingSubjects: List<StudySubject>,
        existingTopics: List<StudyTopic>,
        defaultDay: DayOfWeekKey,
        defaultSubject: StudySubject? = null
    ): ParsedPlanBatch {
        val normalizedInput = normalizePastedText(rawText)
        val rawLines = normalizedInput.lines()

        val existingSubjectMap = existingSubjects.associateBy { normalizeKey(it.name) }
        val existingTopicKeys = existingTopics.map { topic ->
            val subName = existingSubjects.firstOrNull { it.id == topic.subjectId }?.name.orEmpty()
            topicDuplicateKey(subName, topic.topicTitle, DayOfWeekKey.fromWire(topic.dayOfWeek))
        }.toMutableSet()

        val initialFallbackSubject = defaultSubject?.name
            ?: existingSubjects.firstOrNull()?.name
            ?: "General Study"

        var currentSubjectName = initialFallbackSubject
        var currentChapter = ""
        var currentSectionDay: DayOfWeekKey? = null

        val parsedTopics = mutableListOf<ParsedTopicDraft>()
        val discoveredSubjects = linkedMapOf<String, ParsedSubjectDraft>()
        val seenBatchTopicKeys = mutableSetOf<String>()

        fun ensureSubjectTracked(name: String): String {
            val clean = name.trim().take(80).ifBlank { initialFallbackSubject }
            val norm = normalizeKey(clean)
            if (norm !in discoveredSubjects) {
                val existing = existingSubjectMap[norm]
                discoveredSubjects[norm] = ParsedSubjectDraft(
                    name = existing?.name ?: clean,
                    colorIndex = existing?.colorIndex?.toInt() ?: (discoveredSubjects.size % 6),
                    alreadyExists = existing != null,
                    existingSubjectId = existing?.id,
                    included = true
                )
            }
            return discoveredSubjects[norm]?.name ?: clean
        }

        val nonEmptyLines = rawLines.map { it.trim() }.filter { it.isNotEmpty() }

        nonEmptyLines.forEachIndexed { idx, rawLine ->
            // Check standalone day header like "Saturday:" or "Monday -"
            val strippedHeaderCandidate = rawLine.removeSuffix(":").removeSuffix("-").trim()
            val headerDayOnly = detectDay(strippedHeaderCandidate)
            if (headerDayOnly != null && isPureDayHeader(strippedHeaderCandidate)) {
                currentSectionDay = headerDayOnly
                return@forEachIndexed
            }

            // Check explicit "Subject: Physics"
            val subPrefixMatch = subjectPrefixRegex.find(rawLine)
            if (subPrefixMatch != null) {
                val subName = subPrefixMatch.groupValues[1].trim().take(80)
                if (subName.isNotBlank()) {
                    currentSubjectName = ensureSubjectTracked(subName)
                    currentChapter = ""
                    return@forEachIndexed
                }
            }

            // Check Markdown heading "# Physics" or "**Physics**"
            val mdMatch = markdownHeadingRegex.find(rawLine) ?: boldOnlyRegex.find(rawLine)
            if (mdMatch != null) {
                val heading = mdMatch.groupValues[1].trim()
                val headingDay = detectDay(heading)
                if (headingDay != null && isPureDayHeader(heading)) {
                    currentSectionDay = headingDay
                } else if (chapterPrefixRegex.matches(heading)) {
                    currentChapter = heading.take(300)
                } else if (heading.isNotBlank()) {
                    currentSubjectName = ensureSubjectTracked(heading)
                    currentChapter = ""
                }
                return@forEachIndexed
            }

            // Check heading ending with ":" like "Physics 1st Paper:" or "Chapter 3: ..." (chapter headers allowed up to 300 chars)
            val isBullet = bulletRegex.containsMatchIn(rawLine)
            val colonHeaderCandidate = if (!isBullet && rawLine.endsWith(":")) rawLine.dropLast(1).trim() else ""
            val isChapterColonHeader = colonHeaderCandidate.isNotBlank() &&
                chapterPrefixRegex.matches(colonHeaderCandidate) &&
                colonHeaderCandidate.length <= 300
            if (!isBullet && rawLine.endsWith(":") && (rawLine.length <= 80 || isChapterColonHeader)) {
                val header = colonHeaderCandidate
                if (header.isNotBlank()) {
                    if (chapterPrefixRegex.matches(header)) {
                        currentChapter = header.take(300)
                    } else {
                        currentSubjectName = ensureSubjectTracked(header)
                        currentChapter = ""
                    }
                    return@forEachIndexed
                }
            }

            // Otherwise parse as topic/task line (or inline "Subject - Topic")
            val withoutBullet = rawLine.replaceFirst(bulletRegex, "").trim()
            if (withoutBullet.isBlank()) return@forEachIndexed

            val lineDay = detectDay(withoutBullet) ?: currentSectionDay ?: defaultDay
            val lineMinutes = extractMinutes(withoutBullet) ?: 30
            var workingText = stripDurationAndDayTokens(withoutBullet, removeDay = detectDay(withoutBullet) != null)

            var lineSubject = currentSubjectName
            var lineChapter = currentChapter

            // Inline "Physics: Vector Dot Product" or "Physics - Vector Dot Product" (only if LHS looks like a subject)
            val colonSplitIdx = workingText.indexOf(':')
            if (colonSplitIdx in 2..36 && colonSplitIdx < workingText.length - 2) {
                val lhs = workingText.substring(0, colonSplitIdx).trim()
                val rhs = workingText.substring(colonSplitIdx + 1).trim()
                if (chapterPrefixRegex.matches(lhs)) {
                    lineChapter = lhs.take(300)
                    workingText = rhs
                } else if (!lhs.contains("http", ignoreCase = true)) {
                    lineSubject = ensureSubjectTracked(lhs)
                    workingText = rhs
                }
            } else {
                val dashSplit = Regex("""^([^-–|]{2,32})\s+[–—-]\s+(.+)$""").find(workingText)
                if (dashSplit != null) {
                    val lhs = dashSplit.groupValues[1].trim()
                    val rhs = dashSplit.groupValues[2].trim()
                    if (existingSubjectMap.containsKey(normalizeKey(lhs)) || lhs.split(" ").size <= 2) {
                        lineSubject = ensureSubjectTracked(lhs)
                        workingText = rhs
                    }
                }
            }

            val finalSubjectName = ensureSubjectTracked(lineSubject)
            val cleanTopic = workingText.trim().take(500)
            if (cleanTopic.isBlank()) return@forEachIndexed

            val uncertainty = detectUncertainty(cleanTopic)
            val dupKey = topicDuplicateKey(finalSubjectName, cleanTopic, lineDay)
            val isDuplicate = dupKey in existingTopicKeys || dupKey in seenBatchTopicKeys
            seenBatchTopicKeys.add(dupKey)

            val matchedExisting = existingSubjectMap[normalizeKey(finalSubjectName)]
            parsedTopics += ParsedTopicDraft(
                id = "draft_${idx}_${cleanTopic.hashCode()}",
                subjectName = finalSubjectName,
                existingSubjectId = matchedExisting?.id,
                chapterTitle = lineChapter,
                topicTitle = cleanTopic,
                dayOfWeek = lineDay,
                estimatedMinutes = lineMinutes,
                isUncertain = uncertainty != null,
                uncertaintyReason = uncertainty.orEmpty(),
                isDuplicate = isDuplicate,
                included = !isDuplicate
            )
        }

        // Only emit subjects that actually have at least one topic, unless user pasted only headers
        val usedSubjectNorms = parsedTopics.map { normalizeKey(it.subjectName) }.toSet()
        val finalSubjects = discoveredSubjects.values.filter {
            usedSubjectNorms.isEmpty() || normalizeKey(it.name) in usedSubjectNorms
        }

        return ParsedPlanBatch(
            subjects = finalSubjects,
            topics = parsedTopics
        )
    }

    private fun extractMinutes(rawLine: String): Int? {
        val ascii = convertBanglaDigits(rawLine)
        val hourMatch = durationHourRegex.find(ascii)
        if (hourMatch != null) {
            val hours = hourMatch.groupValues[1].toDoubleOrNull()
            if (hours != null && hours > 0.0) {
                return (hours * 60.0).toInt().coerceIn(5, 480)
            }
        }
        val minMatch = durationMinuteRegex.find(ascii)
        if (minMatch != null) {
            val mins = minMatch.groupValues[1].toIntOrNull()
            if (mins != null && mins > 0) {
                return mins.coerceIn(5, 480)
            }
        }
        return null
    }

    private fun detectDay(text: String): DayOfWeekKey? {
        for ((regex, day) in dayTokenMap) {
            if (regex.containsMatchIn(text)) return day
        }
        return null
    }

    private fun isPureDayHeader(text: String): Boolean {
        val words = text.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        return words.size <= 2 && words.all { token ->
            dayTokenMap.any { it.first.containsMatchIn(token) } ||
                token.equals("day", ignoreCase = true) ||
                token.equals("plan", ignoreCase = true)
        }
    }

    private fun stripDurationAndDayTokens(text: String, removeDay: Boolean): String {
        var cleaned = convertBanglaDigitsPreservingNonDigits(text)
        if (removeDay) {
            for ((regex, _) in dayTokenMap) {
                val grouped = "(?:${regex.pattern})"
                cleaned = cleaned.replace(Regex("""\(\s*$grouped\s*\)""", RegexOption.IGNORE_CASE), " ")
                cleaned = cleaned.replace(Regex("""(?:^|[-–|,]\s*)$grouped\s*$""", RegexOption.IGNORE_CASE), " ")
                cleaned = cleaned.replace(Regex("""^$grouped\s*[:\-–|]\s*""", RegexOption.IGNORE_CASE), "")
            }
        }
        // Remove parenthesized or trailing duration hints after day suffixes are stripped
        cleaned = cleaned
            .replace(Regex("""\(\s*\d+(?:\.\d+)?\s*(?:hr|hrs|hour|hours|h|min|mins|minute|minutes|m|মি\.?|মিনিট|ঘণ্টা|ঘন্টা)\s*\)""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""(?:[-–|,]\s*)?\b\d+(?:\.\d+)?\s*(?:hr|hrs|hour|hours|h|min|mins|minute|minutes|m|মি\.?|মিনিট|ঘণ্টা|ঘন্টা)\s*$""", RegexOption.IGNORE_CASE), " ")
        return cleaned.replace(Regex("""\s+"""), " ").trim().trim('-', '|', ',')
    }

    private fun detectUncertainty(topicTitle: String): String? {
        val trimmed = topicTitle.trim()
        if (trimmed.length <= 2) return "Too short — please clarify"
        if (trimmed.contains("???") || trimmed.contains("...") || trimmed.equals("TBD", ignoreCase = true)) {
            return "Unclear placeholder text"
        }
        val hasLetter = trimmed.any { it.isLetter() }
        if (!hasLetter) return "Contains no subject words"
        return null
    }

    private fun convertBanglaDigits(input: String): String =
        input.map { banglaDigits[it] ?: it }.joinToString("")

    private fun convertBanglaDigitsPreservingNonDigits(input: String): String {
        // Only normalize digits inside duration patterns so Bengali prose isn't altered
        return input.replace(Regex("""([০-৯]+(?:\.[০-৯]+)?)\s*(মি\.?|মিনিট|ঘণ্টা|ঘন্টা)""")) { m ->
            "${convertBanglaDigits(m.groupValues[1])} ${m.groupValues[2]}"
        }
    }

    private fun normalizeKey(raw: String): String =
        raw.trim().lowercase().replace(Regex("""\s+"""), " ")

    private fun topicDuplicateKey(subjectName: String, topicTitle: String, day: DayOfWeekKey): String =
        "${normalizeKey(subjectName)}|${normalizeKey(topicTitle)}|${day.name}"
}

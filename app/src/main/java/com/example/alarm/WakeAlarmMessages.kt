package com.example.alarm

import com.example.model.AppLanguage

object WakeAlarmMessages {

    private val curatedEn: Map<WakeMessageStyle, List<WakeAlarmMessageItem>> = mapOf(
        WakeMessageStyle.CALM to listOf(
            WakeAlarmMessageItem("en_calm_1", WakeMessageStyle.CALM, AppLanguage.EN, "Good morning. Turn on your room light, take a breath, and ease into your desk."),
            WakeAlarmMessageItem("en_calm_2", WakeMessageStyle.CALM, AppLanguage.EN, "A quiet start builds steady focus. Switch on the light and settle in for today's study."),
            WakeAlarmMessageItem("en_calm_3", WakeMessageStyle.CALM, AppLanguage.EN, "Sunlight or desk lamp first — ten calm minutes of preparation sets your whole day right.")
        ),
        WakeMessageStyle.MOTIVATING to listOf(
            WakeAlarmMessageItem("en_mot_1", WakeMessageStyle.MOTIVATING, AppLanguage.EN, "Rise up, scholar! Turn on the room light and earn your first focused hour while others sleep."),
            WakeAlarmMessageItem("en_mot_2", WakeMessageStyle.MOTIVATING, AppLanguage.EN, "Your future self is cheering right now. Switch on the light, splash water, and own your morning!"),
            WakeAlarmMessageItem("en_mot_3", WakeMessageStyle.MOTIVATING, AppLanguage.EN, "Big goals start with small mornings. Ten bright minutes at your desk unlocks momentum.")
        ),
        WakeMessageStyle.DIRECT to listOf(
            WakeAlarmMessageItem("en_dir_1", WakeMessageStyle.DIRECT, AppLanguage.EN, "Alarm triggered. Turn on the room light now and stay out of bed for 10 minutes."),
            WakeAlarmMessageItem("en_dir_2", WakeMessageStyle.DIRECT, AppLanguage.EN, "Do not negotiate with snooze. Light on, feet on the floor, desk ready."),
            WakeAlarmMessageItem("en_dir_3", WakeMessageStyle.DIRECT, AppLanguage.EN, "Morning check-in: turn on your light to confirm you are awake and preparing to study.")
        ),
        WakeMessageStyle.PLAYFUL to listOf(
            WakeAlarmMessageItem("en_play_1", WakeMessageStyle.PLAYFUL, AppLanguage.EN, "Hoo-hoo! NOVA here — lamp on! Even owls respect an early study start."),
            WakeAlarmMessageItem("en_play_2", WakeMessageStyle.PLAYFUL, AppLanguage.EN, "Your books miss you already! Flip that light switch before your pillow wins."),
            WakeAlarmMessageItem("en_play_3", WakeMessageStyle.PLAYFUL, AppLanguage.EN, "Morning quest unlocked: keep the room bright for 10 minutes and claim your dawn streak!")
        ),
        WakeMessageStyle.FIRM to listOf(
            WakeMessageStyle.FIRM.let {
                WakeAlarmMessageItem("en_firm_1", it, AppLanguage.EN, "You set this wake goal for a reason. Turn the light on and keep your promise to yourself.")
            },
            WakeAlarmMessageItem("en_firm_2", WakeMessageStyle.FIRM, AppLanguage.EN, "If the light goes off early, the routine restarts. Stand up, turn the lamp on, and reset your focus."),
            WakeAlarmMessageItem("en_firm_3", WakeMessageStyle.FIRM, AppLanguage.EN, "Discipline is decided in the first two minutes. Turn on the light and begin your prep routine.")
        )
    )

    private val curatedBn: Map<WakeMessageStyle, List<WakeAlarmMessageItem>> = mapOf(
        WakeMessageStyle.CALM to listOf(
            WakeAlarmMessageItem("bn_calm_1", WakeMessageStyle.CALM, AppLanguage.BN, "সুপ্রভাত! ঘরের আলো জ্বালান, একটু শ্বাস নিন এবং শান্ত মনে পড়ার টেবিলে বসার প্রস্তুতি নিন।"),
            WakeAlarmMessageItem("bn_calm_2", WakeMessageStyle.CALM, AppLanguage.BN, "শান্ত সকাল মানেই সুন্দর মনোযোগ। বাতি জ্বালিয়ে ১০ মিনিট প্রস্তুতি নিন।")
        ),
        WakeMessageStyle.MOTIVATING to listOf(
            WakeAlarmMessageItem("bn_mot_1", WakeMessageStyle.MOTIVATING, AppLanguage.BN, "উঠে পড়ুন! ঘরের আলো জ্বালান এবং দিনের প্রথম সেশন দিয়ে আপনার লক্ষ্যকে এগিয়ে নিন!"),
            WakeAlarmMessageItem("bn_mot_2", WakeMessageStyle.MOTIVATING, AppLanguage.BN, "সফলতা সকালের নিয়মানুবর্তিতা থেকেই শুরু হয়। আলো জ্বালিয়ে পড়ার জন্য তৈরি হোন!")
        ),
        WakeMessageStyle.DIRECT to listOf(
            WakeAlarmMessageItem("bn_dir_1", WakeMessageStyle.DIRECT, AppLanguage.BN, "অ্যালার্ম বেজেছে। এখনই ঘরের আলো জ্বালান এবং ১০ মিনিট আলোর নিচে থেকে পড়ার প্রস্তুতি নিন।"),
            WakeAlarmMessageItem("bn_dir_2", WakeMessageStyle.DIRECT, AppLanguage.BN, "স্নুজ নয় — লাইট অন করুন, মুখ ধুয়ে পড়ার টেবিলে বসুন।")
        ),
        WakeMessageStyle.PLAYFUL to listOf(
            WakeAlarmMessageItem("bn_play_1", WakeMessageStyle.PLAYFUL, AppLanguage.BN, "হ্যালো! আমি NOVA বলছি — ঝটপট লাইট অন করুন, বইখাতা আপনার জন্য অপেক্ষা করছে!"),
            WakeAlarmMessageItem("bn_play_2", WakeMessageStyle.PLAYFUL, AppLanguage.BN, "বালিশকে হারিয়ে দিন! ১০ মিনিট ঘরে আলো রাখলেই সকালের মিশন জিতে যাবেন।")
        ),
        WakeMessageStyle.FIRM to listOf(
            WakeAlarmMessageItem("bn_firm_1", WakeMessageStyle.FIRM, AppLanguage.BN, "আপনি নিজেই এই সময়টি ঠিক করেছেন। নিজের কথা রাখতে আলো জ্বালান এবং উঠে পড়ুন।"),
            WakeAlarmMessageItem("bn_firm_2", WakeMessageStyle.FIRM, AppLanguage.BN, "মাঝপথে লাইট বন্ধ করলে রুটিন আবার শুরু হবে। দৃঢ়ভাবে দিনের শুরুটা জিতুন।")
        )
    )

    fun libraryFor(style: WakeMessageStyle, language: AppLanguage): List<WakeAlarmMessageItem> {
        val map = if (language == AppLanguage.BN) curatedBn else curatedEn
        return map[style].orEmpty()
    }

    /**
     * Pure offline lookup: returns custom message if non-blank, otherwise rotates through
     * favorite/cached AI messages and curated offline messages. Zero network calls!
     */
    fun resolveAlarmMessageOffline(config: WakeAlarmConfig): WakeAlarmMessageItem {
        val custom = config.customMessage.trim()
        if (custom.isNotEmpty()) {
            return WakeAlarmMessageItem(
                id = "custom",
                style = config.style,
                language = config.language,
                text = custom,
                isFavorite = true
            )
        }

        val curated = libraryFor(config.style, config.language)
        val cachedAi = config.cachedAiMessages.mapIndexed { idx, txt ->
            WakeAlarmMessageItem(
                id = "ai_cached_$idx",
                style = config.style,
                language = config.language,
                text = txt,
                isAiGenerated = true
            )
        }
        val pool = (curated + cachedAi).ifEmpty {
            libraryFor(WakeMessageStyle.MOTIVATING, AppLanguage.EN)
        }
        val favorites = pool.filter { it.id in config.favoriteMessageIds }
        val activePool = if (favorites.isNotEmpty()) favorites else pool
        val safeIdx = (config.rotationIndex.coerceAtLeast(0)) % activePool.size
        return activePool[safeIdx]
    }
}

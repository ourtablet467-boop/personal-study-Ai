package com.example.ui.i18n

import com.example.model.AppLanguage

data class NovaLocalizedStrings(
    val navHome: String,
    val navTodo: String,
    val navCalendar: String,
    val navStatistics: String,
    val navPlanner: String,
    val navFocus: String,
    val navBattle: String,
    val navLeaderboard: String,
    val navProfile: String,
    val startFocus: String,
    val streakUnit: String,
    val todayTargetLabel: String,
    val plannerTitle: String,
    val takePhoto: String,
    val uploadGallery: String,
    val writePlan: String,
    val focusHubTitle: String,
    val battleTitle: String,
    val leaderboardTitle: String,
    val profileTitle: String,
    val knowMeTab: String,
    val recordsTab: String,
    val settingsTab: String,
    val onboardingWelcomeTitle: String,
    val continueBtn: String,
    val skipBtn: String,
    val finishSetupBtn: String
)

object NovaStrings {
    private val en = NovaLocalizedStrings(
        navHome = "Home",
        navTodo = "To-do",
        navCalendar = "Calendar",
        navStatistics = "Stats",
        navPlanner = "Planner",
        navFocus = "Focus",
        navBattle = "Battle",
        navLeaderboard = "Ranks",
        navProfile = "Profile",
        startFocus = "Start Focus",
        streakUnit = "day streak",
        todayTargetLabel = "Today's Goal",
        plannerTitle = "Weekly Planner",
        takePhoto = "TAKE PHOTO",
        uploadGallery = "UPLOAD FROM GALLERY",
        writePlan = "WRITE PLAN",
        focusHubTitle = "Focus Studio",
        battleTitle = "Study Battles",
        leaderboardTitle = "League Ranks",
        profileTitle = "Scholar Profile",
        knowMeTab = "Know Me",
        recordsTab = "Exams",
        settingsTab = "Settings",
        onboardingWelcomeTitle = "Meet NOVA",
        continueBtn = "Continue",
        skipBtn = "Skip",
        finishSetupBtn = "Launch NOVA"
    )

    private val bn = NovaLocalizedStrings(
        navHome = "হোম",
        navTodo = "টু-ডু",
        navCalendar = "ক্যালেন্ডার",
        navStatistics = "পরিসংখ্যান",
        navPlanner = "প্ল্যানার",
        navFocus = "ফোকাস",
        navBattle = "ব্যাটেল",
        navLeaderboard = "র‍্যাংক",
        navProfile = "প্রোফাইল",
        startFocus = "ফোকাস শুরু করো",
        streakUnit = "দিনের স্ট্রিক",
        todayTargetLabel = "আজকের লক্ষ্য",
        plannerTitle = "সাপ্তাহিক প্ল্যানার",
        takePhoto = "ছবি তুলুন",
        uploadGallery = "গ্যালারি থেকে আপলোড",
        writePlan = "প্ল্যান লিখুন",
        focusHubTitle = "ফোকাস স্টুডিও",
        battleTitle = "স্টাডি ব্যাটেল",
        leaderboardTitle = "লিগ র‍্যাংক",
        profileTitle = "প্রোফাইল ও মেমোরি",
        knowMeTab = "Know Me",
        recordsTab = "পরীক্ষার ফল",
        settingsTab = "সেটিংস",
        onboardingWelcomeTitle = "NOVA-এর সাথে পরিচিত হও",
        continueBtn = "পরবর্তী",
        skipBtn = "এড়িয়ে যান",
        finishSetupBtn = "শুরু করো"
    )

    fun get(language: AppLanguage): NovaLocalizedStrings =
        if (language == AppLanguage.BN) bn else en

    fun get(code: String?): NovaLocalizedStrings = get(AppLanguage.fromWire(code))
}

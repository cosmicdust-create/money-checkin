package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar

// ============ FIRESTORE MODELS ============

@Keep
@IgnoreExtraProperties
data class UserSettingsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val autoBudgeting: Boolean = false,
    val monthlyIncome: Double? = null,
    val currentMonth: String = "",
    val onboardingComplete: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CategoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val nameEn: String = "",
    val orderIndex: Long = 0L,
    val limitAmount: Double? = null,
    val limitAuto: Boolean = false,
    val percentage: Double = 0.0,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun displayName(lang: String): String =
        if (lang == "en" && nameEn.isNotBlank()) nameEn else name
}

@Keep
@IgnoreExtraProperties
data class SubcategoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val categoryId: String = "",
    val name: String = "",
    val nameEn: String = "",
    val orderIndex: Long = 0L,
    val limitAmount: Double? = null,
    val limitAuto: Boolean = false,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun displayName(lang: String): String =
        if (lang == "en" && nameEn.isNotBlank()) nameEn else name
}

@Keep
@IgnoreExtraProperties
data class TransactionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val amount: Double = 0.0,
    val name: String = "",
    val categoryId: String = "",
    val subcategoryId: String = "",
    val date: String = "",
    val time: String = "",
    val month: String = "",
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MonthlyRecordDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val month: String = "",
    val income: Double? = null,
    val rolloverChoice: String? = null,
    val rolloverAmount: Double = 0.0,
    val autoBudgeting: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// ============ UI & DOMAIN ENUMS / STATE ============

enum class AppTab { MAIN, DASHBOARD, HISTORY, SETTINGS }
enum class EntryMethod(val key: String) { FLOATING("floating"), PLUS("plus") }
enum class SwipeGestureMode(val key: String) { PAGE("page"), MONTH("month") }
enum class UiThemeMode(val key: String) { LIGHT("light"), DARK("dark"), SYSTEM("system") }
enum class OnboardingSetupChoice { SAMPLE, SUGGESTED, EMPTY }
enum class DashboardRange(val monthsBack: Int) {
    TWO_MONTHS(1), LAST_3(3), LAST_6(6), LAST_12(12)
}
enum class DashboardMetric { TOTAL, CATEGORY, SUBCATEGORY, INCOME_VS_SPEND }
enum class ChartType { BAR, LINE }

enum class ReminderFrequency(val key: String) {
    DAILY("daily"),
    SPECIFIC_DAYS("specific_days"),
    EVERY_N_DAYS("every_n_days");

    companion object {
        fun fromKey(raw: String?): ReminderFrequency =
            entries.firstOrNull { it.key == raw } ?: DAILY
    }
}

data class ReminderConfig(
    val enabled: Boolean = false,
    val frequency: ReminderFrequency = ReminderFrequency.DAILY,
    val intervalDays: Int = 2,
    val daysOfWeek: Set<Int> = setOf(
        Calendar.MONDAY,
        Calendar.TUESDAY,
        Calendar.WEDNESDAY,
        Calendar.THURSDAY,
        Calendar.FRIDAY,
        Calendar.SATURDAY,
        Calendar.SUNDAY
    ),
    val hour: Int = 20,
    val minute: Int = 0,
    val secondTimeEnabled: Boolean = false,
    val secondHour: Int = 12,
    val secondMinute: Int = 30,
    val skipIfLoggedToday: Boolean = false,
    val customMessage: String = ""
)

data class UpdateInfo(
    val latestVersionName: String,
    val latestVersionCode: Int?,
    val releaseNotes: String,
    val downloadUrl: String,
    val isUpdateAvailable: Boolean
)

data class AppPreferences(
    val language: String = "vi",
    val themeMode: UiThemeMode = UiThemeMode.LIGHT,
    val entryMethod: EntryMethod = EntryMethod.FLOATING,
    val swipeGesture: SwipeGestureMode = SwipeGestureMode.PAGE,
    val lastCategoryId: String = "",
    val lastSubcategoryId: String = "",
    val lastLoggedDate: String = "",
    val reminder: ReminderConfig = ReminderConfig(),
    val autoCheckUpdates: Boolean = true,
    val updateFeedUrl: String = DEFAULT_UPDATE_FEED,
    val lastUpdateCheckedMs: Long = 0L
) {
    companion object {
        const val DEFAULT_UPDATE_FEED = "cosmicdust-create/money-checkin"
    }
}

data class CategoryWithSubs(
    val category: CategoryDoc,
    val subcategories: List<SubcategoryDoc>,
    val spentThisMonth: Double,
    val spentBySubId: Map<String, Double>
)

data class RecentSubChip(
    val categoryId: String,
    val subcategoryId: String,
    val categoryName: String,
    val subcategoryName: String
)

data class SuggestedCategorySeed(
    val name: String,
    val nameEn: String,
    val percentage: Double,
    val subs: List<Pair<String, String>>
)

object SuggestedCategories {
    val defaults = listOf(
        SuggestedCategorySeed(
            name = "Ăn uống", nameEn = "Food", percentage = 30.0,
            subs = listOf("Đi chợ" to "Groceries", "Nhà hàng" to "Dining", "Cà phê" to "Coffee")
        ),
        SuggestedCategorySeed(
            name = "Di chuyển", nameEn = "Transportation", percentage = 10.0,
            subs = listOf("Xe buýt" to "Bus", "Grab" to "Ride-hailing", "Xăng xe" to "Fuel")
        ),
        SuggestedCategorySeed(
            name = "Nhà ở", nameEn = "Housing", percentage = 25.0,
            subs = listOf("Tiền thuê" to "Rent", "Điện nước" to "Utilities", "Internet" to "Internet")
        ),
        SuggestedCategorySeed(
            name = "Giáo dục", nameEn = "Education", percentage = 15.0,
            subs = listOf("Sách vở" to "Books", "Học phí" to "Tuition", "Khóa học" to "Courses")
        ),
        SuggestedCategorySeed(
            name = "Tiện ích", nameEn = "Utilities", percentage = 5.0,
            subs = listOf("Điện thoại" to "Phone", "Netflix" to "Streaming", "Âm nhạc" to "Music")
        ),
        SuggestedCategorySeed(
            name = "Cá nhân", nameEn = "Personal", percentage = 10.0,
            subs = listOf("Quần áo" to "Clothing", "Sức khỏe" to "Health", "Làm đẹp" to "Personal Care")
        ),
        SuggestedCategorySeed(
            name = "Giải trí", nameEn = "Entertainment", percentage = 5.0,
            subs = listOf("Phim" to "Movies", "Game" to "Games", "Du lịch" to "Travel")
        )
    )
}

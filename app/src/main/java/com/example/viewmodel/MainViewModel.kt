package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApkDownloadResult
import com.example.data.BudgetRepository
import com.example.data.InstallLaunchResult
import com.example.data.PreferencesRepository
import com.example.data.UpdateChecker
import com.example.data.UpdateFeedErrorCode
import com.example.data.UpdateFeedException
import java.io.File
import com.example.model.AppPreferences
import com.example.model.AppTab
import com.example.model.CategoryDoc
import com.example.model.CategoryWithSubs
import com.example.model.EntryMethod
import com.example.model.MonthlyRecordDoc
import com.example.model.OnboardingSetupChoice
import com.example.model.RecentSubChip
import com.example.model.ReminderConfig
import com.example.model.SubcategoryDoc
import com.example.model.SwipeGestureMode
import com.example.model.TransactionDoc
import com.example.model.UiThemeMode
import com.example.model.UpdateInfo
import com.example.model.UserSettingsDoc
import com.example.notifications.ReminderNotificationHelper
import com.example.notifications.SpendingReminderScheduler
import com.example.util.FormatUtils
import com.example.util.Strings
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BudgetSnapshot(
    val userSettings: UserSettingsDoc?,
    val categories: List<CategoryDoc>,
    val subcategories: List<SubcategoryDoc>,
    val transactions: List<TransactionDoc>,
    val monthlyRecords: List<MonthlyRecordDoc>,
    val prefs: AppPreferences
) {
    val activeCategories: List<CategoryDoc>
        get() = categories.filter { !it.archived }.sortedBy { it.orderIndex }

    val archivedCategories: List<CategoryDoc>
        get() = categories.filter { it.archived }.sortedBy { it.orderIndex }

    fun activeSubcategoriesFor(categoryId: String): List<SubcategoryDoc> =
        subcategories.filter { it.categoryId == categoryId && !it.archived }.sortedBy { it.orderIndex }

    fun allSubcategoriesFor(categoryId: String): List<SubcategoryDoc> =
        subcategories.filter { it.categoryId == categoryId }.sortedBy { it.orderIndex }

    fun effectiveMonth(): String =
        userSettings?.currentMonth?.takeIf { it.isNotBlank() } ?: FormatUtils.getCurrentMonthKey()

    fun categoriesWithSpentForMonth(monthKey: String, includeArchivedWithSpent: Boolean): List<CategoryWithSubs> {
        val monthTxs = transactions.filter { it.month == monthKey }
        val spentByCat = mutableMapOf<String, Double>()
        val spentBySub = mutableMapOf<String, Double>()
        monthTxs.forEach { tx ->
            spentByCat[tx.categoryId] = (spentByCat[tx.categoryId] ?: 0.0) + tx.amount
            spentBySub[tx.subcategoryId] = (spentBySub[tx.subcategoryId] ?: 0.0) + tx.amount
        }

        val catsToShow = categories.sortedBy { it.orderIndex }.filter { cat ->
            !cat.archived || (includeArchivedWithSpent && (spentByCat[cat.id] ?: 0.0) > 0.0)
        }
        return catsToShow.map { cat ->
            val subsToShow = subcategories
                .filter { it.categoryId == cat.id }
                .sortedBy { it.orderIndex }
                .filter { sub -> !sub.archived || (includeArchivedWithSpent && (spentBySub[sub.id] ?: 0.0) > 0.0) }
            CategoryWithSubs(
                category = cat,
                subcategories = subsToShow,
                spentThisMonth = spentByCat[cat.id] ?: 0.0,
                spentBySubId = spentBySub
            )
        }
    }

    fun recentSubChips(lang: String): List<RecentSubChip> {
        val activeCatsMap = activeCategories.associateBy { it.id }
        val activeSubsMap = subcategories.filter { !it.archived }.associateBy { it.id }
        val seen = mutableSetOf<String>()
        val result = mutableListOf<RecentSubChip>()
        val sortedTxs = transactions.sortedWith(
            compareByDescending<TransactionDoc> { it.date }
                .thenByDescending { it.time }
                .thenByDescending { it.createdAtEpochMs }
        )
        for (tx in sortedTxs) {
            if (tx.subcategoryId in seen) continue
            val cat = activeCatsMap[tx.categoryId] ?: continue
            val sub = activeSubsMap[tx.subcategoryId] ?: continue
            seen.add(tx.subcategoryId)
            result.add(
                RecentSubChip(
                    categoryId = cat.id,
                    subcategoryId = sub.id,
                    categoryName = cat.displayName(lang),
                    subcategoryName = sub.displayName(lang)
                )
            )
            if (result.size >= 3) break
        }
        return result
    }
}

sealed interface BudgetUiState {
    data object Loading : BudgetUiState
    data class Success(val snapshot: BudgetSnapshot) : BudgetUiState
    data class Error(val message: String) : BudgetUiState
}

data class SnackbarEvent(
    val message: String,
    val undoTransaction: TransactionDoc? = null
)

sealed interface ActiveSheet {
    data class AddSpending(
        val prefilledCatId: String? = null,
        val prefilledSubId: String? = null,
        val editingTx: TransactionDoc? = null
    ) : ActiveSheet
    data class SetCategoryLimit(val category: CategoryDoc) : ActiveSheet
    data class SetSubcategoryLimit(val category: CategoryDoc, val subcategory: SubcategoryDoc) : ActiveSheet
    data object Income : ActiveSheet
    data object AutoBudget : ActiveSheet
    data object CategoryManager : ActiveSheet
    data class MonthTransition(val prevMonth: String, val newMonth: String) : ActiveSheet
    data object ReminderSettings : ActiveSheet
}

class MainViewModel(
    private val repository: BudgetRepository,
    private val prefsRepository: PreferencesRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private data class FirestoreBundle(
        val userSettings: UserSettingsDoc?,
        val categories: List<CategoryDoc>,
        val subcategories: List<SubcategoryDoc>,
        val transactions: List<TransactionDoc>,
        val monthlyRecords: List<MonthlyRecordDoc>
    )

    val uiState: StateFlow<BudgetUiState> = combine(
        combine(
            repository.observeUserSettings(currentUserId),
            repository.observeCategories(currentUserId),
            repository.observeSubcategories(currentUserId),
            repository.observeTransactions(currentUserId),
            repository.observeMonthlyRecords(currentUserId)
        ) { settings, cats, subs, txs, records ->
            FirestoreBundle(settings, cats, subs, txs, records)
        },
        prefsRepository.preferencesFlow
    ) { bundle, prefs ->
        val sortedTxs = bundle.transactions.sortedWith(
            compareByDescending<TransactionDoc> { it.date }
                .thenByDescending { it.time }
                .thenByDescending { it.createdAtEpochMs }
        )
        BudgetUiState.Success(
            BudgetSnapshot(
                userSettings = bundle.userSettings,
                categories = bundle.categories.sortedBy { it.orderIndex },
                subcategories = bundle.subcategories.sortedBy { it.orderIndex },
                transactions = sortedTxs,
                monthlyRecords = bundle.monthlyRecords.sortedByDescending { it.month },
                prefs = prefs
            )
        ) as BudgetUiState
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        emit(BudgetUiState.Error(root.message ?: "Failed to load budget data"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BudgetUiState.Loading
    )

    private val _selectedTab = MutableStateFlow(AppTab.MAIN)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _viewingMonth = MutableStateFlow<String?>(null)
    val viewingMonth: StateFlow<String?> = _viewingMonth.asStateFlow()

    private val _activeSheet = MutableStateFlow<ActiveSheet?>(null)
    val activeSheet: StateFlow<ActiveSheet?> = _activeSheet.asStateFlow()

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarEvent> = _snackbarEvents.asSharedFlow()

    private val _pendingOpenSpendFromNotification = MutableStateFlow(false)
    val pendingOpenSpendFromNotification: StateFlow<Boolean> = _pendingOpenSpendFromNotification.asStateFlow()

    private val _availableUpdate = MutableStateFlow<UpdateInfo?>(null)
    val availableUpdate: StateFlow<UpdateInfo?> = _availableUpdate.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate: StateFlow<Boolean> = _isDownloadingUpdate.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow<Float?>(null)
    val updateDownloadProgress: StateFlow<Float?> = _updateDownloadProgress.asStateFlow()

    private val _pendingApkFile = MutableStateFlow<File?>(null)
    val pendingApkFile: StateFlow<File?> = _pendingApkFile.asStateFlow()

    private val _updateCheckStatus = MutableStateFlow<String?>(null)
    val updateCheckStatus: StateFlow<String?> = _updateCheckStatus.asStateFlow()

    private var didAutoFetchUpdates = false
    private var monthPromptDismissedForKey: String? = null

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun setViewingMonth(monthKey: String?) {
        _viewingMonth.value = monthKey
    }

    fun openSheet(sheet: ActiveSheet) {
        _activeSheet.value = sheet
    }

    fun closeSheet() {
        _activeSheet.value = null
    }

    fun requestOpenAddSpendingFromNotification() {
        _pendingOpenSpendFromNotification.value = true
    }

    fun consumeNotificationAddSpendingTrigger(snapshot: BudgetSnapshot) {
        if (!_pendingOpenSpendFromNotification.value) return
        if (snapshot.userSettings?.onboardingComplete == true) {
            _pendingOpenSpendFromNotification.value = false
            _selectedTab.value = AppTab.MAIN
            _activeSheet.value = ActiveSheet.AddSpending(
                prefilledCatId = snapshot.prefs.lastCategoryId.takeIf { it.isNotBlank() },
                prefilledSubId = snapshot.prefs.lastSubcategoryId.takeIf { it.isNotBlank() }
            )
        }
    }

    fun checkNaturalMonthTransition(snapshot: BudgetSnapshot) {
        val settings = snapshot.userSettings ?: return
        if (!settings.onboardingComplete) return
        val realMonth = FormatUtils.getCurrentMonthKey()
        val storedMonth = settings.currentMonth
        if (storedMonth.isNotBlank() && storedMonth < realMonth && monthPromptDismissedForKey != realMonth) {
            monthPromptDismissedForKey = realMonth
            if (_activeSheet.value == null) {
                _activeSheet.value = ActiveSheet.MonthTransition(storedMonth, realMonth)
            }
        }
    }

    // ============ PREFERENCES ============

    fun setLanguage(lang: String) {
        viewModelScope.launch { prefsRepository.setLanguage(lang) }
    }

    fun setThemeMode(mode: UiThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun setEntryMethod(method: EntryMethod) {
        viewModelScope.launch { prefsRepository.setEntryMethod(method) }
    }

    fun setSwipeGesture(mode: SwipeGestureMode) {
        viewModelScope.launch { prefsRepository.setSwipeGesture(mode) }
    }

    fun saveReminderConfig(config: ReminderConfig, lang: String) {
        viewModelScope.launch {
            prefsRepository.saveReminderConfig(config)
            SpendingReminderScheduler.schedule(appContext, config)
            _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "reminder.saved")))
        }
    }

    fun sendTestReminderNotification(config: ReminderConfig, lang: String) {
        val sent = ReminderNotificationHelper.showReminderNotification(
            context = appContext,
            lang = lang,
            customMessage = config.customMessage
        )
        val msg = if (sent) {
            Strings.get(lang, "reminder.testPingSent")
        } else {
            Strings.get(lang, "reminder.permissionNeeded")
        }
        _snackbarEvents.tryEmit(SnackbarEvent(msg))
    }

    // ============ ONBOARDING ============

    fun completeOnboarding(choice: OnboardingSetupChoice, autoBudgeting: Boolean) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.completeOnboarding(choice, autoBudgeting)
            _isMutating.value = false
            res.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error completing setup"))
            }
        }
    }

    // ============ TRANSACTIONS ============

    fun saveSpending(
        editingTx: TransactionDoc?,
        amount: Double,
        name: String,
        categoryId: String,
        subcategoryId: String,
        date: String,
        time: String,
        lang: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = if (editingTx == null) {
                repository.addTransaction(amount, name, categoryId, subcategoryId, date, time).map { Unit }
            } else {
                repository.updateTransaction(editingTx.id, amount, name, categoryId, subcategoryId, date, time)
            }
            _isMutating.value = false
            res.onSuccess {
                prefsRepository.setLastUsedCategory(categoryId, subcategoryId, FormatUtils.getLocalDateString())
                val msgKey = if (editingTx == null) "snack.spendingAdded" else "snack.spendingUpdated"
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, msgKey)))
                onDone()
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error saving spending"))
            }
        }
    }

    fun createSubcategoryAndSaveSpending(
        categoryId: String,
        subName: String,
        orderIndex: Long,
        amount: Double,
        txName: String,
        date: String,
        time: String,
        lang: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.createSubcategoryAndAddTransaction(
                categoryId, subName, orderIndex, amount, txName, date, time
            )
            _isMutating.value = false
            res.onSuccess { (newSubId, _) ->
                prefsRepository.setLastUsedCategory(categoryId, newSubId, FormatUtils.getLocalDateString())
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.spendingAdded")))
                onDone()
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error creating sub-category"))
            }
        }
    }

    fun deleteSpending(tx: TransactionDoc, lang: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.deleteTransaction(tx.id)
            _isMutating.value = false
            res.onSuccess {
                _snackbarEvents.tryEmit(
                    SnackbarEvent(
                        message = Strings.get(lang, "snack.spendingDeleted"),
                        undoTransaction = tx
                    )
                )
                onDone()
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error deleting spending"))
            }
        }
    }

    fun undoDeleteSpending(tx: TransactionDoc, lang: String) {
        viewModelScope.launch {
            val res = repository.restoreTransaction(tx)
            res.onSuccess {
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.spendingAdded")))
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Undo failed"))
            }
        }
    }

    // ============ CATEGORIES & HIERARCHY ============

    fun addCategory(name: String, nextOrderIndex: Long, lang: String) {
        viewModelScope.launch {
            val res = repository.addCategory(name, nextOrderIndex)
            res.onSuccess {
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.categoryAdded")))
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    fun renameCategory(catId: String, newName: String, lang: String) {
        viewModelScope.launch {
            repository.renameCategory(catId, newName)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.settingsSaved"))) }
                .onFailure { e -> _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error")) }
        }
    }

    fun addSubcategory(catId: String, name: String, nextOrderIndex: Long, lang: String) {
        viewModelScope.launch {
            repository.addSubcategory(catId, name, nextOrderIndex)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.subcategoryAdded"))) }
                .onFailure { e -> _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error")) }
        }
    }

    fun renameSubcategory(subId: String, newName: String, lang: String) {
        viewModelScope.launch {
            repository.renameSubcategory(subId, newName)
                .onSuccess { _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.settingsSaved"))) }
                .onFailure { e -> _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error")) }
        }
    }

    fun moveCategoryStep(categories: List<CategoryDoc>, index: Int, delta: Int, lang: String) {
        val targetIndex = index + delta
        if (index !in categories.indices || targetIndex !in categories.indices) return
        val mutable = categories.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(targetIndex, item)
        viewModelScope.launch {
            repository.updateCategoryOrders(mutable.map { it.id })
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        SnackbarEvent(
                            Strings.get(lang, "snack.reordered").replace("{a}", item.displayName(lang))
                        )
                    )
                }
        }
    }

    fun moveSubcategoryStep(subs: List<SubcategoryDoc>, index: Int, delta: Int, lang: String) {
        val targetIndex = index + delta
        if (index !in subs.indices || targetIndex !in subs.indices) return
        viewModelScope.launch {
            repository.swapSubcategoryOrders(subs[index], subs[targetIndex])
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        SnackbarEvent(
                            Strings.get(lang, "snack.reordered").replace("{a}", subs[index].displayName(lang))
                        )
                    )
                }
        }
    }

    fun reorderCategoryByDrag(
        snapshot: BudgetSnapshot,
        sourceCatId: String,
        targetCatId: String,
        insertBefore: Boolean,
        lang: String
    ) {
        val srcCat = snapshot.categories.firstOrNull { it.id == sourceCatId } ?: return
        viewModelScope.launch {
            repository.reorderCategoryByDrag(
                activeCategories = snapshot.activeCategories,
                sourceCatId = sourceCatId,
                targetCatId = targetCatId,
                insertBefore = insertBefore
            ).onSuccess {
                _snackbarEvents.tryEmit(
                    SnackbarEvent(
                        Strings.get(lang, "snack.reordered").replace("{a}", srcCat.displayName(lang))
                    )
                )
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    fun reorderSubcategoryByDrag(
        snapshot: BudgetSnapshot,
        sourceSub: SubcategoryDoc,
        targetCatId: String,
        targetSubId: String,
        insertBefore: Boolean,
        lang: String
    ) {
        viewModelScope.launch {
            repository.reorderSubcategoryByDrag(
                sourceSub = sourceSub,
                targetCatId = targetCatId,
                targetActiveSubs = snapshot.activeSubcategoriesFor(targetCatId),
                targetSubId = targetSubId,
                insertBefore = insertBefore,
                allTransactions = snapshot.transactions,
                currentMonth = snapshot.effectiveMonth()
            ).onSuccess {
                _snackbarEvents.tryEmit(
                    SnackbarEvent(
                        Strings.get(lang, "snack.reordered").replace("{a}", sourceSub.displayName(lang))
                    )
                )
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    fun showBlockedThirdLevelWarning(lang: String) {
        _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.subSubBlocked")))
    }

    fun setCategoryLimit(catId: String, amount: Double?, isAuto: Boolean, lang: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.setCategoryLimit(catId, amount, isAuto)
                .onSuccess {
                    _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.settingsSaved")))
                    onDone()
                }
                .onFailure { e -> _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error")) }
        }
    }

    fun setSubcategoryLimit(subId: String, amount: Double?, lang: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.setSubcategoryLimit(subId, amount)
                .onSuccess {
                    _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.settingsSaved")))
                    onDone()
                }
                .onFailure { e -> _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error")) }
        }
    }

    fun deleteOrArchiveCategory(
        snapshot: BudgetSnapshot,
        catId: String,
        moveToCatId: String?
    ) {
        val subs = snapshot.allSubcategoriesFor(catId)
        val txs = snapshot.transactions.filter { it.categoryId == catId }
        val fallbackSubId = moveToCatId?.let { target ->
            snapshot.activeSubcategoriesFor(target).firstOrNull()?.id
                ?: snapshot.allSubcategoriesFor(target).firstOrNull()?.id
        }
        viewModelScope.launch {
            repository.deleteOrArchiveCategory(catId, subs, txs, moveToCatId, fallbackSubId)
                .onFailure { e -> _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error")) }
        }
    }

    fun deleteOrArchiveSubcategory(snapshot: BudgetSnapshot, subId: String) {
        val hasTx = snapshot.transactions.any { it.subcategoryId == subId }
        viewModelScope.launch {
            repository.deleteOrArchiveSubcategory(subId, hasTx)
                .onFailure { e -> _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error")) }
        }
    }

    fun restoreCategory(snapshot: BudgetSnapshot, cat: CategoryDoc, lang: String) {
        viewModelScope.launch {
            repository.restoreArchivedCategory(cat, snapshot.allSubcategoriesFor(cat.id))
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        SnackbarEvent(Strings.get(lang, "snack.restored").replace("{a}", cat.displayName(lang)))
                    )
                }
        }
    }

    fun restoreSubcategory(snapshot: BudgetSnapshot, sub: SubcategoryDoc, lang: String) {
        val parent = snapshot.categories.firstOrNull { it.id == sub.categoryId } ?: return
        viewModelScope.launch {
            repository.restoreArchivedSubcategory(parent, sub)
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        SnackbarEvent(Strings.get(lang, "snack.restored").replace("{a}", sub.displayName(lang)))
                    )
                }
        }
    }

    fun nestCategoryInto(
        snapshot: BudgetSnapshot,
        sourceCat: CategoryDoc,
        targetCat: CategoryDoc,
        limitAction: String,
        addPercentToTarget: Boolean,
        lang: String
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.nestCategoryInto(
                sourceCat = sourceCat,
                targetCat = targetCat,
                sourceSubs = snapshot.allSubcategoriesFor(sourceCat.id),
                targetActiveSubs = snapshot.activeSubcategoriesFor(targetCat.id),
                allTransactions = snapshot.transactions,
                currentMonth = snapshot.effectiveMonth(),
                limitAction = limitAction,
                addPercentToTarget = addPercentToTarget,
                autoBudgeting = snapshot.userSettings?.autoBudgeting == true,
                monthlyIncome = snapshot.userSettings?.monthlyIncome
            )
            _isMutating.value = false
            res.onSuccess {
                _snackbarEvents.tryEmit(
                    SnackbarEvent(
                        Strings.get(lang, "snack.nested")
                            .replace("{a}", sourceCat.displayName(lang))
                            .replace("{b}", targetCat.displayName(lang))
                    )
                )
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    fun reparentSubcategory(
        snapshot: BudgetSnapshot,
        sub: SubcategoryDoc,
        targetCat: CategoryDoc,
        lang: String
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.reparentSubcategory(
                sub = sub,
                targetCat = targetCat,
                targetActiveSubs = snapshot.activeSubcategoriesFor(targetCat.id),
                allTransactions = snapshot.transactions,
                currentMonth = snapshot.effectiveMonth()
            )
            _isMutating.value = false
            res.onSuccess {
                _snackbarEvents.tryEmit(
                    SnackbarEvent(
                        Strings.get(lang, "snack.reparented")
                            .replace("{a}", sub.displayName(lang))
                            .replace("{b}", targetCat.displayName(lang))
                    )
                )
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    fun promoteSubcategoryToMain(snapshot: BudgetSnapshot, sub: SubcategoryDoc, lang: String) {
        val nextOrder = (snapshot.categories.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.promoteSubcategoryToMain(
                sub = sub,
                nextOrderIndex = nextOrder,
                allTransactions = snapshot.transactions,
                currentMonth = snapshot.effectiveMonth()
            )
            _isMutating.value = false
            res.onSuccess {
                _snackbarEvents.tryEmit(
                    SnackbarEvent(
                        Strings.get(lang, "snack.promoted").replace("{a}", sub.displayName(lang))
                    )
                )
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    // ============ INCOME & AUTO-BUDGET ============

    fun saveIncome(snapshot: BudgetSnapshot, newIncome: Double, lang: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.saveIncomeAndRecalc(
                newIncome = newIncome,
                autoBudgeting = snapshot.userSettings?.autoBudgeting == true,
                categories = snapshot.categories
            )
            _isMutating.value = false
            res.onSuccess {
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.settingsSaved")))
                onDone()
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    fun saveAutoBudget(income: Double, pcts: Map<String, Double>, lang: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.saveAutoBudget(income, pcts, enabled = true)
            _isMutating.value = false
            res.onSuccess {
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.settingsSaved")))
                onDone()
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    fun autoBalanceToLargestCategory(snapshot: BudgetSnapshot, lang: String) {
        val active = snapshot.activeCategories
        val income = snapshot.userSettings?.monthlyIncome ?: return
        if (active.isEmpty() || income <= 0.0) return
        val sum = active.sumOf { it.percentage }
        val diff = 100.0 - sum
        val largest = active.maxByOrNull { it.percentage } ?: active.first()
        val updated = active.associate { cat ->
            cat.id to if (cat.id == largest.id) (cat.percentage + diff).coerceIn(0.0, 100.0) else cat.percentage
        }
        saveAutoBudget(income, updated, lang) {}
    }

    fun toggleAutoBudgeting(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoBudgetingEnabled(enabled)
        }
    }

    // ============ MONTHLY TRANSITION ============

    fun completeMonthTransition(
        snapshot: BudgetSnapshot,
        prevMonth: String,
        newMonth: String,
        unusedBudget: Double,
        rolloverChoice: String,
        newIncomeInput: Double?,
        limitStrategy: String,
        lang: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.completeMonthTransition(
                prevMonth = prevMonth,
                newMonth = newMonth,
                prevIncome = snapshot.userSettings?.monthlyIncome,
                prevAutoBudgeting = snapshot.userSettings?.autoBudgeting == true,
                unusedBudget = unusedBudget,
                rolloverChoice = rolloverChoice,
                newIncomeInput = newIncomeInput,
                limitStrategy = limitStrategy,
                categories = snapshot.categories,
                subcategories = snapshot.subcategories
            )
            _isMutating.value = false
            res.onSuccess {
                _viewingMonth.value = null
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.settingsSaved")))
                onDone()
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Error"))
            }
        }
    }

    // ============ IMPORT / EXPORT / RESET ============

    fun exportJson(snapshot: BudgetSnapshot): String {
        return repository.exportToJsonString(
            settings = snapshot.userSettings,
            categories = snapshot.categories,
            subcategories = snapshot.subcategories,
            transactions = snapshot.transactions,
            monthlyRecords = snapshot.monthlyRecords
        )
    }

    fun exportCsv(snapshot: BudgetSnapshot, lang: String): String {
        val catMap = snapshot.categories.associateBy { it.id }
        val subMap = snapshot.subcategories.associateBy { it.id }
        val sb = StringBuilder("\uFEFF")
        val headers = if (lang == "vi") {
            "Ngày,Giờ,Danh mục,Danh mục con,Tên chi tiêu,Số tiền,Tháng"
        } else {
            "Date,Time,Category,Sub-category,Name,Amount,Month"
        }
        sb.appendLine(headers)
        snapshot.transactions.forEach { tx ->
            val catName = catMap[tx.categoryId]?.displayName(lang) ?: ""
            val subName = subMap[tx.subcategoryId]?.displayName(lang) ?: ""
            sb.appendLine(
                listOf(
                    FormatUtils.escapeCsv(tx.date),
                    FormatUtils.escapeCsv(tx.time),
                    FormatUtils.escapeCsv(catName),
                    FormatUtils.escapeCsv(subName),
                    FormatUtils.escapeCsv(tx.name),
                    tx.amount.toString(),
                    FormatUtils.escapeCsv(tx.month)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun importJson(jsonString: String, lang: String) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.importFromJson(jsonString)
            _isMutating.value = false
            res.onSuccess {
                _viewingMonth.value = null
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.imported")))
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Import failed"))
            }
        }
    }

    fun resetAllData(lang: String) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = repository.resetAllUserData()
            _isMutating.value = false
            res.onSuccess {
                _viewingMonth.value = null
                _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "snack.settingsSaved")))
            }.onFailure { e ->
                _snackbarEvents.tryEmit(SnackbarEvent(e.localizedMessage ?: "Reset failed"))
            }
        }
    }

    // ============ AUTO-FETCH UPDATES ============

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAutoCheckUpdates(enabled) }
    }

    fun setUpdateFeedUrl(url: String, lang: String) {
        viewModelScope.launch {
            prefsRepository.setUpdateFeedUrl(url)
            if (url.isNotBlank()) {
                checkForUpdatesNow(url, lang, silentIfUpToDate = false)
            }
        }
    }

    fun autoFetchUpdatesIfNeeded(prefs: AppPreferences, lang: String) {
        if (didAutoFetchUpdates) return
        if (!prefs.autoCheckUpdates || prefs.updateFeedUrl.isBlank()) return
        didAutoFetchUpdates = true
        checkForUpdatesNow(prefs.updateFeedUrl, lang, silentIfUpToDate = true)
    }

    fun checkForUpdatesNow(feedUrl: String, lang: String, silentIfUpToDate: Boolean = false) {
        if (feedUrl.isBlank()) {
            if (!silentIfUpToDate) {
                _updateCheckStatus.value = Strings.get(lang, "updates.needFeedUrl")
            }
            return
        }
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            _updateCheckStatus.value = null
            val res = UpdateChecker.fetchLatestUpdate(feedUrl)
            _isCheckingUpdates.value = false
            prefsRepository.setLastUpdateCheckedMs(System.currentTimeMillis())
            res.onSuccess { info ->
                if (info.isUpdateAvailable) {
                    _availableUpdate.value = info
                    _showUpdateDialog.value = true
                    _updateCheckStatus.value = Strings.get(lang, "updates.availableTitle")
                        .replace("{ver}", info.latestVersionName)
                } else {
                    _availableUpdate.value = null
                    _showUpdateDialog.value = false
                    if (!silentIfUpToDate) {
                        _updateCheckStatus.value = "${Strings.get(lang, "updates.upToDate")} (${info.latestVersionName})"
                    }
                }
            }.onFailure { e ->
                if (!silentIfUpToDate) {
                    _updateCheckStatus.value = when (e) {
                        is UpdateFeedException -> when (e.code) {
                            UpdateFeedErrorCode.NO_RELEASES_YET -> Strings.get(lang, "updates.noReleasesYet")
                            UpdateFeedErrorCode.REPO_NOT_FOUND_OR_PRIVATE -> Strings.get(lang, "updates.github404Hint")
                        }
                        else -> e.localizedMessage ?: "Failed to check updates"
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate(update: UpdateInfo, lang: String) {
        if (_isDownloadingUpdate.value) return
        viewModelScope.launch {
            _isDownloadingUpdate.value = true
            _updateDownloadProgress.value = null
            _updateCheckStatus.value = Strings.get(lang, "updates.downloading")
            val res = UpdateChecker.downloadApk(
                context = appContext,
                rawUrl = update.downloadUrl,
                versionLabel = update.latestVersionName,
                onProgress = { progress ->
                    _updateDownloadProgress.value = progress
                }
            )
            _isDownloadingUpdate.value = false
            _updateDownloadProgress.value = null
            res.onSuccess { result ->
                when (result) {
                    is ApkDownloadResult.NotAnApk -> {
                        _updateCheckStatus.value = Strings.get(lang, "updates.noApkAssetFallback")
                        _snackbarEvents.tryEmit(SnackbarEvent(Strings.get(lang, "updates.noApkAssetFallback")))
                        UpdateChecker.openUpdateInBrowser(appContext, result.url)
                        _showUpdateDialog.value = false
                    }
                    is ApkDownloadResult.Downloaded -> {
                        _pendingApkFile.value = result.file
                        launchApkInstaller(result.file, lang)
                    }
                }
            }.onFailure { e ->
                val err = e.localizedMessage ?: "Download failed"
                _updateCheckStatus.value = err
                _snackbarEvents.tryEmit(SnackbarEvent(err))
            }
        }
    }

    fun installDownloadedApk(lang: String) {
        val file = _pendingApkFile.value?.takeIf { it.exists() } ?: return
        launchApkInstaller(file, lang)
    }

    private fun launchApkInstaller(file: File, lang: String) {
        when (UpdateChecker.installApk(appContext, file)) {
            InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                val msg = Strings.get(lang, "updates.needUnknownSources")
                _updateCheckStatus.value = msg
                _snackbarEvents.tryEmit(SnackbarEvent(msg))
            }
            InstallLaunchResult.INSTALLER_LAUNCHED -> {
                _showUpdateDialog.value = false
            }
        }
    }

    fun dismissUpdateBanner() {
        _showUpdateDialog.value = false
    }
}

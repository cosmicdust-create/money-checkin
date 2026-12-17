package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CategoryDoc
import com.example.model.MonthlyRecordDoc
import com.example.model.OnboardingSetupChoice
import com.example.model.SubcategoryDoc
import com.example.model.SuggestedCategories
import com.example.model.TransactionDoc
import com.example.model.UserSettingsDoc
import com.example.util.FormatUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class BudgetRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)

    private fun userDocRef(uid: String) = db.collection("users").document(uid)
    private fun categoriesCol(uid: String) = userDocRef(uid).collection("categories")
    private fun subcategoriesCol(uid: String) = userDocRef(uid).collection("subcategories")
    private fun transactionsCol(uid: String) = userDocRef(uid).collection("transactions")
    private fun monthlyRecordsCol(uid: String) = userDocRef(uid).collection("monthlyRecords")

    // ============ OBSERVE REALTIME STREAMS ============

    fun observeUserSettings(userId: String): Flow<UserSettingsDoc?> = flow {
        val path = "users/$userId"
        emitAll(
            userDocRef(userId).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserSettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeCategories(userId: String): Flow<List<CategoryDoc>> = flow {
        val path = "users/$userId/categories"
        emitAll(
            categoriesCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(CategoryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeSubcategories(userId: String): Flow<List<SubcategoryDoc>> = flow {
        val path = "users/$userId/subcategories"
        emitAll(
            subcategoriesCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(SubcategoryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeTransactions(userId: String): Flow<List<TransactionDoc>> = flow {
        val path = "users/$userId/transactions"
        emitAll(
            transactionsCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(TransactionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMonthlyRecords(userId: String): Flow<List<MonthlyRecordDoc>> = flow {
        val path = "users/$userId/monthlyRecords"
        emitAll(
            monthlyRecordsCol(userId).snapshots()
                .map { snap ->
                    snap.toObjects(MonthlyRecordDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // ============ ONBOARDING & SEEDING ============

    suspend fun completeOnboarding(
        choice: OnboardingSetupChoice,
        autoBudgeting: Boolean
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/onboarding") {
        val uid = requireUserId()
        val nowMonth = FormatUtils.getCurrentMonthKey()
        val prevMonth = FormatUtils.shiftMonth(nowMonth, -1)
        val batch = db.batch()

        val catIdsByName = mutableMapOf<String, String>()
        val firstSubIdByName = mutableMapOf<String, String>()
        val allSubIdsByCat = mutableMapOf<String, MutableList<String>>()
        val sampleIncome = if (choice == OnboardingSetupChoice.SAMPLE) 6_500_000.0 else null

        if (choice == OnboardingSetupChoice.SUGGESTED || choice == OnboardingSetupChoice.SAMPLE) {
            SuggestedCategories.defaults.forEachIndexed { index, seed ->
                val catId = "cat_${newId()}"
                catIdsByName[seed.nameEn] = catId
                val limitVal = if (autoBudgeting && sampleIncome != null) {
                    sampleIncome * seed.percentage / 100.0
                } else null

                val catPayload = buildMap<String, Any> {
                    put("userId", uid)
                    put("name", seed.name)
                    put("nameEn", seed.nameEn)
                    put("orderIndex", index.toLong())
                    if (limitVal != null) put("limitAmount", limitVal)
                    put("limitAuto", autoBudgeting && limitVal != null)
                    put("percentage", seed.percentage)
                    put("archived", false)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(categoriesCol(uid).document(catId), catPayload)

                val subList = mutableListOf<String>()
                seed.subs.forEachIndexed { sIdx, (viName, enName) ->
                    val subId = "sub_${newId()}"
                    subList.add(subId)
                    if (sIdx == 0) firstSubIdByName[seed.nameEn] = subId
                    val subPayload = mapOf(
                        "userId" to uid,
                        "categoryId" to catId,
                        "name" to viName,
                        "nameEn" to enName,
                        "orderIndex" to sIdx.toLong(),
                        "limitAuto" to false,
                        "archived" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(subcategoriesCol(uid).document(subId), subPayload)
                }
                allSubIdsByCat[seed.nameEn] = subList
            }
        }

        if (choice == OnboardingSetupChoice.SAMPLE) {
            val foodCat = catIdsByName["Food"]
            val houseCat = catIdsByName["Housing"]
            val transCat = catIdsByName["Transportation"]
            val foodSub0 = allSubIdsByCat["Food"]?.getOrNull(0)
            val foodSub1 = allSubIdsByCat["Food"]?.getOrNull(1)
            val houseSub0 = allSubIdsByCat["Housing"]?.getOrNull(0)
            val transSub2 = allSubIdsByCat["Transportation"]?.getOrNull(2)

            val nowMs = System.currentTimeMillis()
            val sampleTxs = listOfNotNull(
                if (foodCat != null && foodSub0 != null) Triple(550_000.0, "Siêu thị CoopMart", Triple(foodCat, foodSub0, "$prevMonth-15" to "18:45")) else null,
                if (houseCat != null && houseSub0 != null) Triple(1_800_000.0, "Tiền phòng trọ", Triple(houseCat, houseSub0, "$prevMonth-05" to "09:00")) else null,
                if (transCat != null && transSub2 != null) Triple(70_000.0, "Đổ xăng xe máy", Triple(transCat, transSub2, "$nowMonth-08" to "17:30")) else null,
                if (foodCat != null && foodSub1 != null) Triple(65_000.0, "Cơm tấm sườn & trà đá", Triple(foodCat, foodSub1, "$nowMonth-10" to "12:15")) else null
            )
            sampleTxs.forEachIndexed { idx, (amt, title, meta) ->
                val (cId, sId, dateTime) = meta
                val (dateStr, timeStr) = dateTime
                val txId = "tx_${newId()}"
                batch.set(
                    transactionsCol(uid).document(txId),
                    mapOf(
                        "userId" to uid,
                        "amount" to amt,
                        "name" to title,
                        "categoryId" to cId,
                        "subcategoryId" to sId,
                        "date" to dateStr,
                        "time" to timeStr,
                        "month" to dateStr.take(7),
                        "createdAtEpochMs" to (nowMs - (4 - idx) * 600_000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                monthlyRecordsCol(uid).document(prevMonth),
                mapOf(
                    "userId" to uid,
                    "month" to prevMonth,
                    "income" to 6_200_000.0,
                    "rolloverAmount" to 0.0,
                    "autoBudgeting" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        val userPayload = buildMap<String, Any> {
            put("userId", uid)
            put("autoBudgeting", autoBudgeting)
            if (sampleIncome != null) put("monthlyIncome", sampleIncome)
            put("currentMonth", nowMonth)
            put("onboardingComplete", true)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        batch.set(userDocRef(uid), userPayload)
        batch.commit().await()
    }

    // ============ TRANSACTIONS ============

    suspend fun addTransaction(
        amount: Double,
        name: String,
        categoryId: String,
        subcategoryId: String,
        date: String,
        time: String,
        existingId: String? = null
    ): Result<String> = runFirestoreWrite("users/${auth.currentUser?.uid}/transactions") {
        val uid = requireUserId()
        require(amount >= 0.0) { "Amount cannot be negative" }
        require(categoryId.isNotBlank() && subcategoryId.isNotBlank()) { "Category and sub-category required" }
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "tx_${newId()}"
        val payload = mapOf(
            "userId" to uid,
            "amount" to amount,
            "name" to name.trim().take(100),
            "categoryId" to categoryId,
            "subcategoryId" to subcategoryId,
            "date" to date,
            "time" to time,
            "month" to date.take(7),
            "createdAtEpochMs" to System.currentTimeMillis(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        transactionsCol(uid).document(docId).set(payload).await()
        docId
    }

    suspend fun restoreTransaction(tx: TransactionDoc): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/transactions/${tx.id}") {
            val uid = requireUserId()
            val docId = tx.id.takeIf { it.isNotBlank() } ?: "tx_${newId()}"
            val payload = mapOf(
                "userId" to uid,
                "amount" to tx.amount.coerceAtLeast(0.0),
                "name" to tx.name.take(100),
                "categoryId" to tx.categoryId,
                "subcategoryId" to tx.subcategoryId,
                "date" to tx.date,
                "time" to tx.time,
                "month" to tx.month,
                "createdAtEpochMs" to tx.createdAtEpochMs.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            transactionsCol(uid).document(docId).set(payload).await()
        }

    suspend fun updateTransaction(
        txId: String,
        amount: Double,
        name: String,
        categoryId: String,
        subcategoryId: String,
        date: String,
        time: String
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/transactions/$txId") {
        val uid = requireUserId()
        require(txId.isNotBlank())
        require(amount >= 0.0)
        transactionsCol(uid).document(txId).update(
            mapOf(
                "amount" to amount,
                "name" to name.trim().take(100),
                "categoryId" to categoryId,
                "subcategoryId" to subcategoryId,
                "date" to date,
                "time" to time,
                "month" to date.take(7),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteTransaction(txId: String): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/transactions/$txId", OperationType.DELETE) {
            val uid = requireUserId()
            require(txId.isNotBlank())
            transactionsCol(uid).document(txId).delete().await()
        }

    suspend fun createSubcategoryAndAddTransaction(
        categoryId: String,
        subName: String,
        orderIndex: Long,
        amount: Double,
        txName: String,
        date: String,
        time: String
    ): Result<Pair<String, String>> = runFirestoreWrite("users/${auth.currentUser?.uid}/transactions") {
        val uid = requireUserId()
        val trimmed = subName.trim().take(60)
        require(trimmed.isNotEmpty())
        val subId = "sub_${newId()}"
        val txId = "tx_${newId()}"
        val batch = db.batch()
        batch.set(
            subcategoriesCol(uid).document(subId),
            mapOf(
                "userId" to uid,
                "categoryId" to categoryId,
                "name" to trimmed,
                "nameEn" to trimmed,
                "orderIndex" to orderIndex,
                "limitAuto" to false,
                "archived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            transactionsCol(uid).document(txId),
            mapOf(
                "userId" to uid,
                "amount" to amount.coerceAtLeast(0.0),
                "name" to txName.trim().take(100),
                "categoryId" to categoryId,
                "subcategoryId" to subId,
                "date" to date,
                "time" to time,
                "month" to date.take(7),
                "createdAtEpochMs" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        subId to txId
    }

    // ============ CATEGORIES & SUBCATEGORIES ============

    suspend fun addCategory(name: String, orderIndex: Long): Result<String> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/categories") {
            val uid = requireUserId()
            val clean = name.trim().take(60)
            require(clean.isNotEmpty())
            val catId = "cat_${newId()}"
            val subId = "sub_${newId()}"
            val batch = db.batch()
            batch.set(
                categoriesCol(uid).document(catId),
                mapOf(
                    "userId" to uid,
                    "name" to clean,
                    "nameEn" to clean,
                    "orderIndex" to orderIndex,
                    "limitAuto" to false,
                    "percentage" to 0.0,
                    "archived" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                subcategoriesCol(uid).document(subId),
                mapOf(
                    "userId" to uid,
                    "categoryId" to catId,
                    "name" to "Chung",
                    "nameEn" to "General",
                    "orderIndex" to 0L,
                    "limitAuto" to false,
                    "archived" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            catId
        }

    suspend fun renameCategory(catId: String, newName: String): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/categories/$catId", OperationType.UPDATE) {
            val uid = requireUserId()
            val clean = newName.trim().take(60)
            require(clean.isNotEmpty())
            categoriesCol(uid).document(catId).update(
                mapOf(
                    "name" to clean,
                    "nameEn" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun addSubcategory(catId: String, name: String, orderIndex: Long): Result<String> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories") {
            val uid = requireUserId()
            val clean = name.trim().take(60)
            require(clean.isNotEmpty())
            val subId = "sub_${newId()}"
            subcategoriesCol(uid).document(subId).set(
                mapOf(
                    "userId" to uid,
                    "categoryId" to catId,
                    "name" to clean,
                    "nameEn" to clean,
                    "orderIndex" to orderIndex,
                    "limitAuto" to false,
                    "archived" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            subId
        }

    suspend fun renameSubcategory(subId: String, newName: String): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories/$subId", OperationType.UPDATE) {
            val uid = requireUserId()
            val clean = newName.trim().take(60)
            require(clean.isNotEmpty())
            subcategoriesCol(uid).document(subId).update(
                mapOf(
                    "name" to clean,
                    "nameEn" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun swapCategoryOrders(catA: CategoryDoc, catB: CategoryDoc): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/categories") {
            val uid = requireUserId()
            val batch = db.batch()
            batch.update(
                categoriesCol(uid).document(catA.id),
                mapOf("orderIndex" to catB.orderIndex, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                categoriesCol(uid).document(catB.id),
                mapOf("orderIndex" to catA.orderIndex, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
        }

    suspend fun updateCategoryOrders(orderedIds: List<String>): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/categories") {
            val uid = requireUserId()
            val batch = db.batch()
            orderedIds.forEachIndexed { idx, id ->
                batch.update(
                    categoriesCol(uid).document(id),
                    mapOf("orderIndex" to idx.toLong(), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
        }

    suspend fun swapSubcategoryOrders(subA: SubcategoryDoc, subB: SubcategoryDoc): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories") {
            val uid = requireUserId()
            val batch = db.batch()
            batch.update(
                subcategoriesCol(uid).document(subA.id),
                mapOf("orderIndex" to subB.orderIndex, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                subcategoriesCol(uid).document(subB.id),
                mapOf("orderIndex" to subA.orderIndex, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
        }

    suspend fun reorderCategoryByDrag(
        activeCategories: List<CategoryDoc>,
        sourceCatId: String,
        targetCatId: String,
        insertBefore: Boolean
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/categories") {
        val uid = requireUserId()
        if (sourceCatId == targetCatId) return@runFirestoreWrite
        val mutable = activeCategories.sortedBy { it.orderIndex }.toMutableList()
        val srcIdx = mutable.indexOfFirst { it.id == sourceCatId }
        if (srcIdx == -1) return@runFirestoreWrite
        val moved = mutable.removeAt(srcIdx)
        var tgtIdx = mutable.indexOfFirst { it.id == targetCatId }
        if (tgtIdx == -1) return@runFirestoreWrite
        if (!insertBefore) tgtIdx += 1
        mutable.add(tgtIdx.coerceIn(0, mutable.size), moved)

        val batch = db.batch()
        mutable.forEachIndexed { idx, cat ->
            batch.update(
                categoriesCol(uid).document(cat.id),
                mapOf("orderIndex" to idx.toLong(), "updatedAt" to FieldValue.serverTimestamp())
            )
        }
        batch.commit().await()
    }

    suspend fun reorderSubcategoryByDrag(
        sourceSub: SubcategoryDoc,
        targetCatId: String,
        targetActiveSubs: List<SubcategoryDoc>,
        targetSubId: String,
        insertBefore: Boolean,
        allTransactions: List<TransactionDoc>,
        currentMonth: String
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories/${sourceSub.id}") {
        val uid = requireUserId()
        if (sourceSub.id == targetSubId) return@runFirestoreWrite
        val mutable = targetActiveSubs
            .filter { it.id != sourceSub.id }
            .sortedBy { it.orderIndex }
            .toMutableList()

        var tgtIdx = mutable.indexOfFirst { it.id == targetSubId }
        if (tgtIdx == -1) tgtIdx = mutable.size else if (!insertBefore) tgtIdx += 1
        mutable.add(tgtIdx.coerceIn(0, mutable.size), sourceSub)

        val batch = db.batch()
        mutable.forEachIndexed { idx, sub ->
            if (sub.id == sourceSub.id && sourceSub.categoryId != targetCatId) {
                batch.update(
                    subcategoriesCol(uid).document(sub.id),
                    mapOf(
                        "categoryId" to targetCatId,
                        "orderIndex" to idx.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    subcategoriesCol(uid).document(sub.id),
                    mapOf("orderIndex" to idx.toLong(), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
        }

        if (sourceSub.categoryId != targetCatId) {
            allTransactions.forEach { tx ->
                if (tx.month >= currentMonth && tx.subcategoryId == sourceSub.id) {
                    batch.update(
                        transactionsCol(uid).document(tx.id),
                        mapOf(
                            "categoryId" to targetCatId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
        }

        batch.commit().await()
    }

    suspend fun setCategoryLimit(catId: String, limitAmount: Double?, limitAuto: Boolean): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/categories/$catId", OperationType.UPDATE) {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any?>(
                "limitAmount" to limitAmount?.takeIf { it > 0.0 },
                "limitAuto" to limitAuto,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            categoriesCol(uid).document(catId).update(updates).await()
        }

    suspend fun setSubcategoryLimit(subId: String, limitAmount: Double?): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories/$subId", OperationType.UPDATE) {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any?>(
                "limitAmount" to limitAmount?.takeIf { it > 0.0 },
                "limitAuto" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            subcategoriesCol(uid).document(subId).update(updates).await()
        }

    suspend fun deleteOrArchiveCategory(
        catId: String,
        subsOfCat: List<SubcategoryDoc>,
        txsOfCat: List<TransactionDoc>,
        moveToCatId: String?,
        fallbackSubId: String?
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/categories/$catId") {
        val uid = requireUserId()
        val batch = db.batch()
        if (txsOfCat.isEmpty()) {
            subsOfCat.forEach { batch.delete(subcategoriesCol(uid).document(it.id)) }
            batch.delete(categoriesCol(uid).document(catId))
        } else if (moveToCatId != null && fallbackSubId != null) {
            txsOfCat.forEach { tx ->
                batch.update(
                    transactionsCol(uid).document(tx.id),
                    mapOf(
                        "categoryId" to moveToCatId,
                        "subcategoryId" to fallbackSubId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            subsOfCat.forEach { batch.delete(subcategoriesCol(uid).document(it.id)) }
            batch.delete(categoriesCol(uid).document(catId))
        } else {
            batch.update(
                categoriesCol(uid).document(catId),
                mapOf("archived" to true, "updatedAt" to FieldValue.serverTimestamp())
            )
        }
        batch.commit().await()
    }

    suspend fun deleteOrArchiveSubcategory(
        subId: String,
        hasTransactions: Boolean
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories/$subId") {
        val uid = requireUserId()
        if (hasTransactions) {
            subcategoriesCol(uid).document(subId).update(
                mapOf("archived" to true, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        } else {
            subcategoriesCol(uid).document(subId).delete().await()
        }
    }

    suspend fun restoreArchivedCategory(
        cat: CategoryDoc,
        subsOfCat: List<SubcategoryDoc>
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/categories/${cat.id}") {
        val uid = requireUserId()
        val batch = db.batch()
        batch.update(
            categoriesCol(uid).document(cat.id),
            mapOf("archived" to false, "updatedAt" to FieldValue.serverTimestamp())
        )
        val activeSubs = subsOfCat.filter { !it.archived }
        if (activeSubs.isEmpty()) {
            if (subsOfCat.isNotEmpty()) {
                batch.update(
                    subcategoriesCol(uid).document(subsOfCat.first().id),
                    mapOf("archived" to false, "updatedAt" to FieldValue.serverTimestamp())
                )
            } else {
                val subId = "sub_${newId()}"
                batch.set(
                    subcategoriesCol(uid).document(subId),
                    mapOf(
                        "userId" to uid,
                        "categoryId" to cat.id,
                        "name" to "Chung",
                        "nameEn" to "General",
                        "orderIndex" to 0L,
                        "limitAuto" to false,
                        "archived" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
        batch.commit().await()
    }

    suspend fun restoreArchivedSubcategory(
        parentCat: CategoryDoc,
        sub: SubcategoryDoc
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories/${sub.id}") {
        val uid = requireUserId()
        val batch = db.batch()
        if (parentCat.archived) {
            batch.update(
                categoriesCol(uid).document(parentCat.id),
                mapOf("archived" to false, "updatedAt" to FieldValue.serverTimestamp())
            )
        }
        batch.update(
            subcategoriesCol(uid).document(sub.id),
            mapOf("archived" to false, "updatedAt" to FieldValue.serverTimestamp())
        )
        batch.commit().await()
    }

    // ============ NEST / REPARENT / PROMOTE ============

    suspend fun nestCategoryInto(
        sourceCat: CategoryDoc,
        targetCat: CategoryDoc,
        sourceSubs: List<SubcategoryDoc>,
        targetActiveSubs: List<SubcategoryDoc>,
        allTransactions: List<TransactionDoc>,
        currentMonth: String,
        limitAction: String, // "addTarget" | "keepSubOnly" | "drop"
        addPercentToTarget: Boolean,
        autoBudgeting: Boolean,
        monthlyIncome: Double?
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/categories/${sourceCat.id}") {
        val uid = requireUserId()
        val batch = db.batch()

        val existingNames = targetActiveSubs.map { it.name.lowercase() }.toSet()
        var candidateName = sourceCat.name
        var candidateNameEn = sourceCat.nameEn
        var suffix = 2
        while (candidateName.lowercase() in existingNames) {
            candidateName = "${sourceCat.name} ($suffix)"
            candidateNameEn = "${sourceCat.nameEn} ($suffix)"
            suffix++
        }

        val newSubId = "sub_${newId()}"
        val srcLimit = sourceCat.limitAmount
        val subLimit = if ((limitAction == "addTarget" || limitAction == "keepSubOnly") && (srcLimit ?: 0.0) > 0.0) {
            srcLimit
        } else null

        val newSubMap = buildMap<String, Any> {
            put("userId", uid)
            put("categoryId", targetCat.id)
            put("name", candidateName.take(60))
            put("nameEn", candidateNameEn.take(60))
            put("orderIndex", targetActiveSubs.size.toLong())
            if (subLimit != null) put("limitAmount", subLimit)
            put("limitAuto", false)
            put("archived", false)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        batch.set(subcategoriesCol(uid).document(newSubId), newSubMap)

        // Archive source sub-categories and move them under target for historical continuity
        sourceSubs.forEach { sub ->
            batch.update(
                subcategoriesCol(uid).document(sub.id),
                mapOf(
                    "categoryId" to targetCat.id,
                    "archived" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        // Update current+future month transactions
        val sourceSubIds = sourceSubs.map { it.id }.toSet()
        allTransactions.forEach { tx ->
            if (tx.month >= currentMonth && (tx.categoryId == sourceCat.id || tx.subcategoryId in sourceSubIds)) {
                batch.update(
                    transactionsCol(uid).document(tx.id),
                    mapOf(
                        "categoryId" to targetCat.id,
                        "subcategoryId" to newSubId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        // Update target category limit & percentage
        val targetUpdates = mutableMapOf<String, Any?>(
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (limitAction == "addTarget" && srcLimit != null && srcLimit > 0.0) {
            targetUpdates["limitAmount"] = (targetCat.limitAmount ?: 0.0) + srcLimit
            targetUpdates["limitAuto"] = false
        }
        if (autoBudgeting && addPercentToTarget && sourceCat.percentage > 0.0) {
            val newPct = (targetCat.percentage + sourceCat.percentage).coerceIn(0.0, 100.0)
            targetUpdates["percentage"] = newPct
            if (monthlyIncome != null && monthlyIncome > 0.0 && targetCat.limitAuto) {
                targetUpdates["limitAmount"] = monthlyIncome * newPct / 100.0
                targetUpdates["limitAuto"] = true
            }
        }
        batch.update(categoriesCol(uid).document(targetCat.id), targetUpdates)

        // Delete source category (or archive if past transactions still reference its categoryId)
        val hasPastTxs = allTransactions.any { it.month < currentMonth && it.categoryId == sourceCat.id }
        if (hasPastTxs) {
            batch.update(
                categoriesCol(uid).document(sourceCat.id),
                mapOf(
                    "archived" to true,
                    "percentage" to 0.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } else {
            batch.delete(categoriesCol(uid).document(sourceCat.id))
        }

        batch.commit().await()
    }

    suspend fun reparentSubcategory(
        sub: SubcategoryDoc,
        targetCat: CategoryDoc,
        targetActiveSubs: List<SubcategoryDoc>,
        allTransactions: List<TransactionDoc>,
        currentMonth: String
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories/${sub.id}") {
        val uid = requireUserId()
        val batch = db.batch()

        val existingNames = targetActiveSubs.map { it.name.lowercase() }.toSet()
        var candidateName = sub.name
        var candidateNameEn = sub.nameEn
        var suffix = 2
        while (candidateName.lowercase() in existingNames) {
            candidateName = "${sub.name} ($suffix)"
            candidateNameEn = "${sub.nameEn} ($suffix)"
            suffix++
        }

        batch.update(
            subcategoriesCol(uid).document(sub.id),
            mapOf(
                "categoryId" to targetCat.id,
                "name" to candidateName.take(60),
                "nameEn" to candidateNameEn.take(60),
                "orderIndex" to targetActiveSubs.size.toLong(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        allTransactions.forEach { tx ->
            if (tx.month >= currentMonth && tx.subcategoryId == sub.id) {
                batch.update(
                    transactionsCol(uid).document(tx.id),
                    mapOf(
                        "categoryId" to targetCat.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        batch.commit().await()
    }

    suspend fun promoteSubcategoryToMain(
        sub: SubcategoryDoc,
        nextOrderIndex: Long,
        allTransactions: List<TransactionDoc>,
        currentMonth: String
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/subcategories/${sub.id}") {
        val uid = requireUserId()
        val batch = db.batch()
        val newCatId = "cat_${newId()}"
        val chungSubId = "sub_${newId()}"

        val catPayload = buildMap<String, Any> {
            put("userId", uid)
            put("name", sub.name.take(60))
            put("nameEn", sub.nameEn.take(60))
            put("orderIndex", nextOrderIndex)
            if (sub.limitAmount != null && sub.limitAmount > 0.0) put("limitAmount", sub.limitAmount)
            put("limitAuto", false)
            put("percentage", 0.0)
            put("archived", false)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        batch.set(categoriesCol(uid).document(newCatId), catPayload)

        batch.set(
            subcategoriesCol(uid).document(chungSubId),
            mapOf(
                "userId" to uid,
                "categoryId" to newCatId,
                "name" to "Chung",
                "nameEn" to "General",
                "orderIndex" to 0L,
                "limitAuto" to false,
                "archived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        allTransactions.forEach { tx ->
            if (tx.month >= currentMonth && tx.subcategoryId == sub.id) {
                batch.update(
                    transactionsCol(uid).document(tx.id),
                    mapOf(
                        "categoryId" to newCatId,
                        "subcategoryId" to chungSubId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        val hasPastTxs = allTransactions.any { it.month < currentMonth && it.subcategoryId == sub.id }
        if (hasPastTxs) {
            batch.update(
                subcategoriesCol(uid).document(sub.id),
                mapOf("archived" to true, "updatedAt" to FieldValue.serverTimestamp())
            )
        } else {
            batch.delete(subcategoriesCol(uid).document(sub.id))
        }

        batch.commit().await()
    }

    // ============ INCOME & AUTO-BUDGETING ============

    suspend fun saveIncomeAndRecalc(
        newIncome: Double,
        autoBudgeting: Boolean,
        categories: List<CategoryDoc>
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}") {
        val uid = requireUserId()
        require(newIncome > 0.0)
        val batch = db.batch()
        batch.update(
            userDocRef(uid),
            mapOf(
                "monthlyIncome" to newIncome,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        if (autoBudgeting) {
            categories.filter { !it.archived && it.limitAuto }.forEach { cat ->
                val newLimit = newIncome * cat.percentage / 100.0
                batch.update(
                    categoriesCol(uid).document(cat.id),
                    mapOf(
                        "limitAmount" to newLimit,
                        "limitAuto" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
        batch.commit().await()
    }

    suspend fun saveAutoBudget(
        income: Double,
        percentagesByCatId: Map<String, Double>,
        enabled: Boolean = true
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}") {
        val uid = requireUserId()
        require(income > 0.0)
        val batch = db.batch()
        batch.update(
            userDocRef(uid),
            mapOf(
                "monthlyIncome" to income,
                "autoBudgeting" to enabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        percentagesByCatId.forEach { (catId, pct) ->
            val cleanPct = pct.coerceIn(0.0, 100.0)
            batch.update(
                categoriesCol(uid).document(catId),
                mapOf(
                    "percentage" to cleanPct,
                    "limitAmount" to (income * cleanPct / 100.0),
                    "limitAuto" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
    }

    suspend fun setAutoBudgetingEnabled(enabled: Boolean): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}", OperationType.UPDATE) {
            val uid = requireUserId()
            userDocRef(uid).update(
                mapOf(
                    "autoBudgeting" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    // ============ MONTHLY TRANSITION ============

    suspend fun completeMonthTransition(
        prevMonth: String,
        newMonth: String,
        prevIncome: Double?,
        prevAutoBudgeting: Boolean,
        unusedBudget: Double,
        rolloverChoice: String, // "rollover" | "historical"
        newIncomeInput: Double?,
        limitStrategy: String, // "recalculate" | "keep" | "disable"
        categories: List<CategoryDoc>,
        subcategories: List<SubcategoryDoc>
    ): Result<Unit> = runFirestoreWrite("users/${auth.currentUser?.uid}/monthlyRecords/$prevMonth") {
        val uid = requireUserId()
        val batch = db.batch()

        val recordPayload = buildMap<String, Any> {
            put("userId", uid)
            put("month", prevMonth)
            if (prevIncome != null && prevIncome >= 0.0) put("income", prevIncome)
            if (unusedBudget > 0.0) put("rolloverChoice", rolloverChoice)
            put("rolloverAmount", unusedBudget.coerceAtLeast(0.0))
            put("autoBudgeting", prevAutoBudgeting)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        batch.set(monthlyRecordsCol(uid).document(prevMonth), recordPayload)

        var finalIncome = newIncomeInput ?: prevIncome
        if (rolloverChoice == "rollover" && unusedBudget > 0.0) {
            finalIncome = (finalIncome ?: 0.0) + unusedBudget
        }

        val nextAuto = when (limitStrategy) {
            "keep", "disable" -> false
            else -> prevAutoBudgeting
        }

        val userUpdates = mutableMapOf<String, Any?>(
            "currentMonth" to newMonth,
            "autoBudgeting" to nextAuto,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (finalIncome != null && finalIncome >= 0.0) {
            userUpdates["monthlyIncome"] = finalIncome
        }
        batch.update(userDocRef(uid), userUpdates)

        when (limitStrategy) {
            "keep" -> {
                categories.filter { it.limitAmount != null }.forEach { cat ->
                    batch.update(
                        categoriesCol(uid).document(cat.id),
                        mapOf("limitAuto" to false, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }
            "disable" -> {
                categories.filter { it.limitAmount != null || it.limitAuto }.forEach { cat ->
                    batch.update(
                        categoriesCol(uid).document(cat.id),
                        mapOf(
                            "limitAmount" to null,
                            "limitAuto" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                subcategories.filter { it.limitAmount != null }.forEach { sub ->
                    batch.update(
                        subcategoriesCol(uid).document(sub.id),
                        mapOf("limitAmount" to null, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }
            else -> {
                if (prevAutoBudgeting && finalIncome != null && finalIncome > 0.0) {
                    categories.filter { !it.archived }.forEach { cat ->
                        val newLim = finalIncome * cat.percentage / 100.0
                        batch.update(
                            categoriesCol(uid).document(cat.id),
                            mapOf(
                                "limitAmount" to newLim,
                                "limitAuto" to true,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }
        }

        batch.commit().await()
    }

    // ============ IMPORT / EXPORT / RESET ============

    suspend fun resetAllUserData(): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/reset") {
            val uid = requireUserId()
            val cats = categoriesCol(uid).get().await()
            val subs = subcategoriesCol(uid).get().await()
            val txs = transactionsCol(uid).get().await()
            val records = monthlyRecordsCol(uid).get().await()

            val refs = (txs.documents + subs.documents + cats.documents + records.documents).map { it.reference }
            refs.chunked(400).forEach { chunk ->
                val b = db.batch()
                chunk.forEach { b.delete(it) }
                b.commit().await()
            }

            userDocRef(uid).set(
                mapOf(
                    "userId" to uid,
                    "autoBudgeting" to false,
                    "currentMonth" to FormatUtils.getCurrentMonthKey(),
                    "onboardingComplete" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun importFromJson(jsonString: String): Result<Unit> =
        runFirestoreWrite("users/${auth.currentUser?.uid}/import") {
            val uid = requireUserId()
            val root = JSONObject(jsonString)
            val catsArr = root.getJSONArray("categories")
            val txsArr = root.getJSONArray("transactions")

            // Clear existing first
            val existingCats = categoriesCol(uid).get().await()
            val existingSubs = subcategoriesCol(uid).get().await()
            val existingTxs = transactionsCol(uid).get().await()
            val existingRecords = monthlyRecordsCol(uid).get().await()
            val oldRefs = (existingTxs.documents + existingSubs.documents + existingCats.documents + existingRecords.documents).map { it.reference }
            oldRefs.chunked(400).forEach { chunk ->
                val b = db.batch()
                chunk.forEach { b.delete(it) }
                b.commit().await()
            }

            val pctMapObj = root.optJSONObject("categoryPercentages")
            val autoBudget = root.optBoolean("autoBudgeting", false)
            val monthlyIncome = if (root.has("monthlyIncome") && !root.isNull("monthlyIncome")) {
                root.optDouble("monthlyIncome", -1.0).takeIf { it >= 0.0 }
            } else null
            val currentMonth = root.optString("currentMonth", FormatUtils.getCurrentMonthKey())
                .takeIf { Regex("^[0-9]{4}-[0-9]{2}$").matches(it) }
                ?: FormatUtils.getCurrentMonthKey()

            val writeOps = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            val userPayload = buildMap<String, Any> {
                put("userId", uid)
                put("autoBudgeting", autoBudget)
                if (monthlyIncome != null) put("monthlyIncome", monthlyIncome)
                put("currentMonth", currentMonth)
                put("onboardingComplete", true)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            writeOps.add(userDocRef(uid) to userPayload)

            val safeIdMap = mutableMapOf<String, String>()
            for (i in 0 until catsArr.length()) {
                val c = catsArr.getJSONObject(i)
                val rawId = c.optString("id", "cat_$i").replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                val catId = rawId.ifBlank { "cat_${newId()}" }.take(100)
                safeIdMap[c.optString("id", catId)] = catId
                val cName = c.optString("name", "Category").take(60).ifBlank { "Category" }
                val cNameEn = c.optString("nameEn", cName).take(60).ifBlank { cName }
                val limitVal = if (c.has("limit") && !c.isNull("limit")) c.optDouble("limit", -1.0).takeIf { it >= 0 } else null
                val pct = pctMapObj?.optDouble(c.optString("id"), 0.0) ?: c.optDouble("percentage", 0.0)

                val catMap = buildMap<String, Any> {
                    put("userId", uid)
                    put("name", cName)
                    put("nameEn", cNameEn)
                    put("orderIndex", c.optLong("order", i.toLong()).coerceIn(0L, 10000L))
                    if (limitVal != null) put("limitAmount", limitVal)
                    put("limitAuto", c.optBoolean("limitAuto", false))
                    put("percentage", pct.coerceIn(0.0, 100.0))
                    put("archived", c.optBoolean("archived", false))
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                writeOps.add(categoriesCol(uid).document(catId) to catMap)

                val subsArr = c.optJSONArray("subcategories") ?: JSONArray()
                for (j in 0 until subsArr.length()) {
                    val s = subsArr.getJSONObject(j)
                    val rawSubId = s.optString("id", "sub_${i}_$j").replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    val subId = rawSubId.ifBlank { "sub_${newId()}" }.take(100)
                    safeIdMap[s.optString("id", subId)] = subId
                    val sName = s.optString("name", "General").take(60).ifBlank { "General" }
                    val sNameEn = s.optString("nameEn", sName).take(60).ifBlank { sName }
                    val sLimit = if (s.has("limit") && !s.isNull("limit")) s.optDouble("limit", -1.0).takeIf { it >= 0 } else null

                    val subMap = buildMap<String, Any> {
                        put("userId", uid)
                        put("categoryId", catId)
                        put("name", sName)
                        put("nameEn", sNameEn)
                        put("orderIndex", s.optLong("order", j.toLong()).coerceIn(0L, 10000L))
                        if (sLimit != null) put("limitAmount", sLimit)
                        put("limitAuto", s.optBoolean("limitAuto", false))
                        put("archived", s.optBoolean("archived", false))
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    writeOps.add(subcategoriesCol(uid).document(subId) to subMap)
                }
            }

            for (i in 0 until txsArr.length()) {
                val tx = txsArr.getJSONObject(i)
                val rawTxId = tx.optString("id", "tx_$i").replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                val txId = rawTxId.ifBlank { "tx_${newId()}" }.take(100)
                val catId = safeIdMap[tx.optString("categoryId")] ?: continue
                val subId = safeIdMap[tx.optString("subcategoryId")] ?: continue
                val date = tx.optString("date", FormatUtils.getLocalDateString()).take(10)
                val time = tx.optString("time", "12:00").take(5)
                val month = tx.optString("month", date.take(7)).take(7)

                val txMap = mapOf(
                    "userId" to uid,
                    "amount" to tx.optDouble("amount", 0.0).coerceAtLeast(0.0),
                    "name" to tx.optString("name", "").take(100),
                    "categoryId" to catId,
                    "subcategoryId" to subId,
                    "date" to date,
                    "time" to time,
                    "month" to month,
                    "createdAtEpochMs" to tx.optLong("createdAt", System.currentTimeMillis()).coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                writeOps.add(transactionsCol(uid).document(txId) to txMap)
            }

            val recordsObj = root.optJSONObject("monthlyRecords")
            if (recordsObj != null) {
                val keys = recordsObj.keys()
                while (keys.hasNext()) {
                    val mKey = keys.next()
                    if (!Regex("^[0-9]{4}-[0-9]{2}$").matches(mKey)) continue
                    val rec = recordsObj.getJSONObject(mKey)
                    val recIncome = if (rec.has("income") && !rec.isNull("income")) rec.optDouble("income", -1.0).takeIf { it >= 0 } else null
                    val rollObj = rec.optJSONObject("rolloverDecision")
                    val rollChoice = rollObj?.optString("choice")?.takeIf { it == "rollover" || it == "historical" }
                    val rollAmt = rollObj?.optDouble("amount", 0.0)?.coerceAtLeast(0.0) ?: 0.0
                    val recMap = buildMap<String, Any> {
                        put("userId", uid)
                        put("month", mKey)
                        if (recIncome != null) put("income", recIncome)
                        if (rollChoice != null) put("rolloverChoice", rollChoice)
                        put("rolloverAmount", rollAmt)
                        put("autoBudgeting", rec.optBoolean("autoBudgeting", false))
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    writeOps.add(monthlyRecordsCol(uid).document(mKey) to recMap)
                }
            }

            writeOps.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, map) -> batch.set(ref, map) }
                batch.commit().await()
            }
        }

    fun exportToJsonString(
        settings: UserSettingsDoc?,
        categories: List<CategoryDoc>,
        subcategories: List<SubcategoryDoc>,
        transactions: List<TransactionDoc>,
        monthlyRecords: List<MonthlyRecordDoc>
    ): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("autoBudgeting", settings?.autoBudgeting ?: false)
        if (settings?.monthlyIncome != null) root.put("monthlyIncome", settings.monthlyIncome)
        root.put("currentMonth", settings?.currentMonth ?: FormatUtils.getCurrentMonthKey())

        val pctObj = JSONObject()
        val catsArr = JSONArray()
        categories.sortedBy { it.orderIndex }.forEach { cat ->
            pctObj.put(cat.id, cat.percentage)
            val cObj = JSONObject().apply {
                put("id", cat.id)
                put("name", cat.name)
                put("nameEn", cat.nameEn)
                put("order", cat.orderIndex)
                if (cat.limitAmount != null) put("limit", cat.limitAmount)
                put("limitAuto", cat.limitAuto)
                put("archived", cat.archived)
            }
            val subsArr = JSONArray()
            subcategories.filter { it.categoryId == cat.id }.sortedBy { it.orderIndex }.forEach { sub ->
                subsArr.put(JSONObject().apply {
                    put("id", sub.id)
                    put("name", sub.name)
                    put("nameEn", sub.nameEn)
                    put("order", sub.orderIndex)
                    if (sub.limitAmount != null) put("limit", sub.limitAmount)
                    put("limitAuto", sub.limitAuto)
                    put("archived", sub.archived)
                })
            }
            cObj.put("subcategories", subsArr)
            catsArr.put(cObj)
        }
        root.put("categoryPercentages", pctObj)
        root.put("categories", catsArr)

        val txsArr = JSONArray()
        transactions.forEach { tx ->
            txsArr.put(JSONObject().apply {
                put("id", tx.id)
                put("amount", tx.amount)
                put("name", tx.name)
                put("categoryId", tx.categoryId)
                put("subcategoryId", tx.subcategoryId)
                put("date", tx.date)
                put("time", tx.time)
                put("month", tx.month)
                put("createdAt", tx.createdAtEpochMs)
            })
        }
        root.put("transactions", txsArr)

        val recObj = JSONObject()
        monthlyRecords.forEach { rec ->
            val r = JSONObject().apply {
                put("month", rec.month)
                if (rec.income != null) put("income", rec.income)
                put("autoBudgeting", rec.autoBudgeting)
                if (rec.rolloverChoice != null) {
                    put("rolloverDecision", JSONObject().apply {
                        put("choice", rec.rolloverChoice)
                        put("amount", rec.rolloverAmount)
                    })
                }
            }
            recObj.put(rec.month, r)
        }
        root.put("monthlyRecords", recObj)
        return root.toString(2)
    }

    private suspend inline fun <T> runFirestoreWrite(
        path: String,
        operationType: OperationType = OperationType.WRITE,
        crossinline block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, operationType, path)
            Result.failure(e)
        }
    }
}

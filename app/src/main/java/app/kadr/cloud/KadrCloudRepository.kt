package app.kadr.cloud

import android.content.Context
import app.kadr.R
import app.kadr.imaging.ProCore
import app.kadr.model.AiCritique
import app.kadr.model.CameraOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class KadrCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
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

    fun observePreferences(userId: String): Flow<UserPreferences?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, docRef.path, uid)
                    throw error
                }
        )
    }

    suspend fun savePreferences(userId: String, displayName: String, options: CameraOptions): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user preference write." }
            val safeName = displayName.trim().take(80)
            val docRef = db.collection("users").document(uid)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "lang" to options.lang.name,
                        "theme" to options.theme.name,
                        "aspect" to options.aspect.name,
                        "enhance" to options.enhance,
                        "hdr" to options.hdr,
                        "watermark" to options.watermark,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "lang" to options.lang.name,
                        "theme" to options.theme.name,
                        "aspect" to options.aspect.name,
                        "enhance" to options.enhance,
                        "hdr" to options.hdr,
                        "watermark" to options.watermark,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeCritiques(userId: String): Flow<List<SavedCritique>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val colRef = db.collection("users").document(uid).collection("critiques")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SavedCritique::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, colRef.path, uid)
                    throw error
                }
        )
    }

    suspend fun saveCritique(userId: String, photoTitle: String, critique: AiCritique): Result<Unit> {
        var docPath = "users/$userId/critiques"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user critique write." }
            val safeTitle = photoTitle.trim().ifBlank { "Kadr Photo" }.take(120)
            val safeHeadline = critique.headline.trim().ifBlank { "AI Critique" }.take(240)
            val safeStrengths = critique.strengths.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(5)
            val safeImprovements = critique.improvements.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(5)
            val safePrinciples = critique.suggestedPrinciples.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(4)
            val safeHint = critique.studioHint.trim().take(400)
            val safeScore = critique.overallScore.coerceIn(1, 10).toLong()

            val docRef = db.collection("users").document(uid).collection("critiques").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "photoTitle" to safeTitle,
                    "overallScore" to safeScore,
                    "headline" to safeHeadline,
                    "strengths" to safeStrengths,
                    "improvements" to safeImprovements,
                    "suggestedPrinciples" to safePrinciples,
                    "studioHint" to safeHint,
                    "recipeWb" to critique.recipe.wb,
                    "recipeDefringe" to critique.recipe.defringe,
                    "recipeHarmony" to critique.recipe.harmony,
                    "recipeClarity" to critique.recipe.clarity,
                    "recipeLift" to critique.recipe.lift,
                    "recipeRolloff" to critique.recipe.rolloff,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCritique(userId: String, critiqueId: String): Result<Unit> {
        val docPath = "users/$userId/critiques/$critiqueId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user critique delete." }
            require(critiqueId.isNotBlank()) { "Critique ID must not be blank." }
            db.collection("users").document(uid).collection("critiques").document(critiqueId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeRecipes(userId: String): Flow<List<SavedRecipe>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val colRef = db.collection("users").document(uid).collection("recipes")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SavedRecipe::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, colRef.path, uid)
                    throw error
                }
        )
    }

    suspend fun saveRecipe(userId: String, name: String, opts: ProCore.Opts): Result<Unit> {
        var docPath = "users/$userId/recipes"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user recipe write." }
            val safeName = name.trim().take(60)
            require(safeName.isNotEmpty()) { "Recipe name cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("recipes").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "wb" to opts.wb,
                    "defringe" to opts.defringe,
                    "harmony" to opts.harmony,
                    "clarity" to opts.clarity,
                    "lift" to opts.lift,
                    "rolloff" to opts.rolloff,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecipe(userId: String, recipeId: String): Result<Unit> {
        val docPath = "users/$userId/recipes/$recipeId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user recipe delete." }
            require(recipeId.isNotBlank()) { "Recipe ID must not be blank." }
            db.collection("users").document(uid).collection("recipes").document(recipeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}

package app.kadr.cloud

import androidx.annotation.Keep
import app.kadr.model.StudioRecipeSuggestion
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val lang: String = "AR",
    val theme: String = "NIGHT",
    val aspect: String = "RATIO_4_3",
    val enhance: Boolean = true,
    val hdr: Boolean = false,
    val watermark: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedCritique(
    @DocumentId val id: String = "",
    val userId: String = "",
    val photoTitle: String = "",
    val overallScore: Long = 7L,
    val headline: String = "",
    val strengths: List<String> = emptyList(),
    val improvements: List<String> = emptyList(),
    val suggestedPrinciples: List<String> = emptyList(),
    val studioHint: String = "",
    val recipeWb: Boolean = true,
    val recipeDefringe: Boolean = true,
    val recipeHarmony: Boolean = true,
    val recipeClarity: Boolean = true,
    val recipeLift: Boolean = true,
    val recipeRolloff: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toRecipeSuggestion() = StudioRecipeSuggestion(
        wb = recipeWb,
        defringe = recipeDefringe,
        harmony = recipeHarmony,
        clarity = recipeClarity,
        lift = recipeLift,
        rolloff = recipeRolloff
    )
}

@Keep
@IgnoreExtraProperties
data class SavedRecipe(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val wb: Boolean = true,
    val defringe: Boolean = true,
    val harmony: Boolean = true,
    val clarity: Boolean = true,
    val lift: Boolean = true,
    val rolloff: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toRecipeSuggestion() = StudioRecipeSuggestion(
        wb = wb,
        defringe = defringe,
        harmony = harmony,
        clarity = clarity,
        lift = lift,
        rolloff = rolloff
    )
}

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

package app.kadr.cloud

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kadr.R
import app.kadr.imaging.ProCore
import app.kadr.model.AiCritique
import app.kadr.model.CameraOptions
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CloudViewModel(
    private val repository: KadrCloudRepository,
    private val currentUserId: String
) : ViewModel() {

    val preferencesState: StateFlow<CloudUiState<UserPreferences?>> =
        repository.observePreferences(currentUserId)
            .map<UserPreferences?, CloudUiState<UserPreferences?>> { CloudUiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Error observing preferences", root)
                emit(CloudUiState.Error(root.localizedMessage ?: "Failed to sync preferences"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), CloudUiState.Loading)

    val critiquesState: StateFlow<CloudUiState<List<SavedCritique>>> =
        repository.observeCritiques(currentUserId)
            .map<List<SavedCritique>, CloudUiState<List<SavedCritique>>> { CloudUiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Error observing critiques", root)
                emit(CloudUiState.Error(root.localizedMessage ?: "Failed to load saved critiques"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), CloudUiState.Loading)

    val recipesState: StateFlow<CloudUiState<List<SavedRecipe>>> =
        repository.observeRecipes(currentUserId)
            .map<List<SavedRecipe>, CloudUiState<List<SavedRecipe>>> { CloudUiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Error observing recipes", root)
                emit(CloudUiState.Error(root.localizedMessage ?: "Failed to load saved recipes"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), CloudUiState.Loading)

    private val _events = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val events: SharedFlow<Int> = _events.asSharedFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun syncPreferences(displayName: String, options: CameraOptions, notifyUser: Boolean = false) {
        viewModelScope.launch {
            _lastError.value = null
            repository.savePreferences(currentUserId, displayName, options)
                .onSuccess { if (notifyUser) _events.tryEmit(R.string.cloud_prefs_synced) }
                .onFailure { err -> _lastError.value = err.localizedMessage }
        }
    }

    fun saveCritique(photoTitle: String, critique: AiCritique) {
        viewModelScope.launch {
            _lastError.value = null
            repository.saveCritique(currentUserId, photoTitle, critique)
                .onSuccess { _events.tryEmit(R.string.cloud_critique_saved) }
                .onFailure { err -> _lastError.value = err.localizedMessage }
        }
    }

    fun deleteCritique(critiqueId: String) {
        viewModelScope.launch {
            _lastError.value = null
            repository.deleteCritique(currentUserId, critiqueId)
                .onFailure { err -> _lastError.value = err.localizedMessage }
        }
    }

    fun saveRecipe(name: String, opts: ProCore.Opts) {
        viewModelScope.launch {
            _lastError.value = null
            repository.saveRecipe(currentUserId, name, opts)
                .onSuccess { _events.tryEmit(R.string.cloud_recipe_saved) }
                .onFailure { err -> _lastError.value = err.localizedMessage }
        }
    }

    fun deleteRecipe(recipeId: String) {
        viewModelScope.launch {
            _lastError.value = null
            repository.deleteRecipe(currentUserId, recipeId)
                .onFailure { err -> _lastError.value = err.localizedMessage }
        }
    }

    fun clearError() {
        _lastError.value = null
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val TAG = "CloudVM"
    }
}

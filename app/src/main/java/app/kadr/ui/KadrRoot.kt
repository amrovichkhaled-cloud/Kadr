package app.kadr.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.kadr.KadrViewModel
import app.kadr.R
import app.kadr.cloud.AuthScreen
import app.kadr.cloud.CloudUiState
import app.kadr.cloud.CloudViewModel
import app.kadr.cloud.KadrCloudRepository
import app.kadr.cloud.authStateFlow
import app.kadr.model.AppLang
import app.kadr.model.AppTheme
import app.kadr.model.AspectMode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable
data object RouteCamera

@Serializable
data object RouteGallery

@Serializable
data class RouteMediaViewer(val uri: String)

@Serializable
data class RouteStudio(val uri: String? = null)

@Serializable
data object RouteCloud

@Composable
fun KadrRoot(vm: KadrViewModel) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val activeUser = currentUser
    if (activeUser == null) {
        AuthScreen(
            vm = vm,
            onAuthSuccess = { /* AuthStateListener advances automatically */ }
        )
        return
    }

    key(activeUser.uid) {
        val app = context.applicationContext as Application
        val cloudVm: CloudViewModel = viewModel(
            key = activeUser.uid,
            factory = viewModelFactory {
                initializer {
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    CloudViewModel(KadrCloudRepository(db), activeUser.uid)
                }
            }
        )

        val options by vm.options.collectAsStateWithLifecycle()
        val prefsState by cloudVm.preferencesState.collectAsStateWithLifecycle()
        var hydratedFromCloud by remember(activeUser.uid) { mutableStateOf(false) }

        LaunchedEffect(prefsState) {
            if (!hydratedFromCloud && prefsState is CloudUiState.Success) {
                hydratedFromCloud = true
                val cloudPrefs = (prefsState as CloudUiState.Success).data
                if (cloudPrefs != null) {
                    val cloudLang = runCatching { AppLang.valueOf(cloudPrefs.lang) }.getOrNull()
                    val cloudTheme = runCatching { AppTheme.valueOf(cloudPrefs.theme) }.getOrNull()
                    val cloudAspect = runCatching { AspectMode.valueOf(cloudPrefs.aspect) }.getOrNull()
                    vm.updateOptions { current ->
                        current.copy(
                            aspect = cloudAspect ?: current.aspect,
                            enhance = cloudPrefs.enhance,
                            hdr = cloudPrefs.hdr,
                            watermark = cloudPrefs.watermark,
                            theme = cloudTheme ?: current.theme
                        )
                    }
                    if (cloudLang != null) {
                        vm.setLanguage(cloudLang)
                    }
                } else {
                    cloudVm.syncPreferences(activeUser.displayName.orEmpty(), vm.options.value, notifyUser = false)
                }
            }
        }

        LaunchedEffect(
            hydratedFromCloud,
            options.lang,
            options.theme,
            options.aspect,
            options.enhance,
            options.hdr,
            options.watermark
        ) {
            if (!hydratedFromCloud) return@LaunchedEffect
            val cloudPrefs = (prefsState as? CloudUiState.Success)?.data
            val matchesCloud = cloudPrefs != null &&
                cloudPrefs.lang == options.lang.name &&
                cloudPrefs.theme == options.theme.name &&
                cloudPrefs.aspect == options.aspect.name &&
                cloudPrefs.enhance == options.enhance &&
                cloudPrefs.hdr == options.hdr &&
                cloudPrefs.watermark == options.watermark
            if (matchesCloud) return@LaunchedEffect
            delay(500)
            cloudVm.syncPreferences(activeUser.displayName.orEmpty(), options, notifyUser = false)
        }

        fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

        var granted by remember { mutableStateOf(hasPermission()) }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { map ->
            granted = map[Manifest.permission.CAMERA] == true || hasPermission()
        }

        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasPermission() }
        LaunchedEffect(Unit) {
            if (!granted) launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }

        if (granted) {
            val navController = rememberNavController()
            NavHost(
                navController = navController,
                startDestination = RouteCamera,
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(320)) +
                        fadeIn(tween(260))
                },
                exitTransition = {
                    scaleOut(targetScale = 0.96f, animationSpec = tween(280)) +
                        fadeOut(tween(220))
                },
                popEnterTransition = {
                    scaleIn(initialScale = 0.96f, animationSpec = tween(280)) +
                        fadeIn(tween(260))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(300)) +
                        fadeOut(tween(220))
                }
            ) {
                composable<RouteCamera> {
                    CameraScreen(
                        vm = vm,
                        onOpenGallery = { navController.navigate(RouteGallery) },
                        onOpenStudio = { navController.navigate(RouteStudio(null)) },
                        cloudVm = cloudVm,
                        onOpenCloud = { navController.navigate(RouteCloud) }
                    )
                }
                composable<RouteGallery> {
                    GalleryScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() },
                        onOpenItem = { item ->
                            navController.navigate(RouteMediaViewer(item.uri.toString()))
                        },
                        onOpenCloud = { navController.navigate(RouteCloud) }
                    )
                }
                composable<RouteMediaViewer> { backStackEntry ->
                    val route = backStackEntry.toRoute<RouteMediaViewer>()
                    MediaViewerScreen(
                        vm = vm,
                        uriString = route.uri,
                        onBack = { navController.popBackStack() },
                        onEditInStudio = { uri ->
                            navController.navigate(RouteStudio(uri.toString()))
                        },
                        onGhostSelected = {
                            navController.popBackStack(RouteCamera, inclusive = false)
                        },
                        cloudVm = cloudVm
                    )
                }
                composable<RouteStudio> { backStackEntry ->
                    val route = backStackEntry.toRoute<RouteStudio>()
                    StudioScreen(
                        vm = vm,
                        initialUri = route.uri?.let { Uri.parse(it) },
                        onClose = { navController.popBackStack() },
                        cloudVm = cloudVm,
                        onOpenCloud = { navController.navigate(RouteCloud) }
                    )
                }
                composable<RouteCloud> {
                    CloudScreen(
                        vm = vm,
                        cloudVm = cloudVm,
                        onApplyRecipeInStudio = { recipe ->
                            vm.queueStudioRecipe(recipe)
                            navController.navigate(RouteStudio(null))
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        } else {
            PermissionScreen(
                onGrant = { launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                onSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                }
            )
        }
    }
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit, onSettings: () -> Unit) {
    val c = KadrThemeTokens.colors
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        c.bg,
                        c.quality.copy(alpha = if (c.isDark) 0.08f else 0.06f),
                        c.bg
                    )
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        KadrFeatureCard(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            accent = c.capture,
            highlighted = true
        ) {
            Column(
                Modifier.fillMaxWidth().padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                KadrEmblemMark(size = 64.dp, animated = true, onDarkSurface = c.isDark)
                Text(
                    stringResource(R.string.perm_title),
                    color = c.textPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    stringResource(R.string.perm_body),
                    color = c.textDim,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onGrant,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.quality, contentColor = c.onAccent),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("permission_grant_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.perm_grant), fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = onSettings,
                    modifier = Modifier.height(48.dp).testTag("permission_settings_button")
                ) {
                    Text(stringResource(R.string.perm_settings), color = c.textDim)
                }
            }
        }
    }
}

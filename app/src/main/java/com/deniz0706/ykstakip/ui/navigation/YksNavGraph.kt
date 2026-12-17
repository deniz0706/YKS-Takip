package com.deniz0706.ykstakip.ui.navigation

import android.app.Application
import android.content.Context
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.deniz0706.ykstakip.ui.theme.clayRaised
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.asLiveData
import androidx.lifecycle.lifecycleScope
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.deniz0706.ykstakip.data.AppSettings
import com.deniz0706.ykstakip.data.ReviewXpRepository
import com.deniz0706.ykstakip.data.AiMemoryRepository
import com.deniz0706.ykstakip.data.LegacyLearningRepositoryAdapter
import com.deniz0706.ykstakip.data.repository.SqlExamRepository
import com.deniz0706.ykstakip.data.StudyPlanRepository
import com.deniz0706.ykstakip.data.ThemeManager
import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.domain.model.QuestionCard
import com.deniz0706.ykstakip.domain.repository.LearningRepository
import com.deniz0706.ykstakip.util.ReviewAdvisor

import com.deniz0706.ykstakip.ui.ai.PremiumAiCoachScreen
import com.deniz0706.ykstakip.ui.history.PremiumExamDetailScreen
import com.deniz0706.ykstakip.ui.history.ExamEntryScreen
import com.deniz0706.ykstakip.ui.history.PremiumExamsScreen
import com.deniz0706.ykstakip.ui.home.PremiumHomeDashboard
import com.deniz0706.ykstakip.ui.settings.PremiumSettingsScreen
import com.deniz0706.ykstakip.ui.statistics.PremiumStatisticsScreen
import com.deniz0706.ykstakip.ui.study.PremiumStudyScreen
import com.deniz0706.ykstakip.ui.theme.YksTokens
import com.deniz0706.ykstakip.ui.theme.YksTheme
import com.deniz0706.ykstakip.ui.viewmodel.HomeViewModel
import com.deniz0706.ykstakip.viewmodel.ExamViewModel
import com.deniz0706.ykstakip.viewmodel.SettingsViewModel
import com.deniz0706.ykstakip.viewmodel.StudyViewModel
import com.deniz0706.ykstakip.viewmodel.AiCoachViewModel
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Adaptive shell that chooses NavigationBar (phone) or NavigationRail (tablet). */
@Composable
fun YksShell(
    context: Context,
    onDestinationChange: ((YksNavDestination) -> Unit)? = null
) {
    var currentDestination by remember { mutableStateOf<YksNavDestination>(YksNavDestination.Home) }
    val navController = rememberNavController()

    onDestinationChange?.invoke(currentDestination)

    val contextState = remember(context) { ContextStateHolder(context) }

    YksTheme {
        val configuration = LocalConfiguration.current
        val isTablet = configuration.screenWidthDp >= 600
        if (isTablet) {
            YksTabletShell(
                navController = navController,
                currentDestination = currentDestination,
                onDestinationSelected = { destination ->
                    currentDestination = destination
                    if (destination !is YksNavDestination.ExamDetail) {
                        navController.navigate(destination.route) {
                            popUpTo(YksNavDestination.Home.route) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    }
                },
                context = contextState.applicationContext,
                onDestinationChange = onDestinationChange
            )
        } else {
            YksPhoneShell(
                navController = navController,
                currentDestination = currentDestination,
                onDestinationSelected = { destination ->
                    currentDestination = destination
                    if (destination !is YksNavDestination.ExamDetail) {
                        navController.navigate(destination.route) {
                            popUpTo(YksNavDestination.Home.route) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    }
                },
                context = contextState.applicationContext,
                onDestinationChange = onDestinationChange
            )
        }
    }
}

/** Holds the application context for ViewModel creation across recompositions. */
private class ContextStateHolder(private val context: Context) {
    val applicationContext: Context = context.applicationContext
}

/** Phone shell with bottom NavigationBar. */
@Composable
private fun YksPhoneShell(
    navController: NavHostController,
    currentDestination: YksNavDestination,
    onDestinationSelected: (YksNavDestination) -> Unit,
    context: Context,
    onDestinationChange: ((YksNavDestination) -> Unit)?
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Full-bleed content remains behind the dock instead of being pushed above it.
        YksNavHost(
            navController = navController,
            onDestinationChange = onDestinationChange,
            context = context
        )
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            ClayBottomBar(
                currentDestination = currentDestination,
                onDestinationSelected = onDestinationSelected,
                onQuickAdd = { navController.navigate("exams/new") }
            )
        }
    }
}

/** Tablet shell with left NavigationRail and content area. */
/** Tablet shell: content first, floating dock at the bottom on every orientation. */
@Composable
private fun YksTabletShell(
    navController: NavHostController,
    currentDestination: YksNavDestination,
    onDestinationSelected: (YksNavDestination) -> Unit,
    context: Context,
    onDestinationChange: ((YksNavDestination) -> Unit)?
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Keep the app canvas edge-to-edge; individual screens own their internal spacing.
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier.fillMaxSize()
                    .widthIn(max = YksTokens.Space.maxContentWidth)
            ) {
                YksNavHost(
                    navController = navController,
                    onDestinationChange = onDestinationChange,
                    context = context
                )
            }
        }
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            ClayBottomBar(
                currentDestination = currentDestination,
                onDestinationSelected = onDestinationSelected,
                onQuickAdd = { navController.navigate("exams/new") }
            )
        }
    }
}

/** Navigation host with all typed destinations wired to real ViewModels and repositories. */
@Composable
fun YksNavHost(
    navController: NavHostController,
    onDestinationChange: ((YksNavDestination) -> Unit)? = null,
    context: Context
) {
    val appContext = context.applicationContext
    val coroutineScope = rememberCoroutineScope()

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModelFactory(appContext as android.app.Application)
    )
    val homeUiState by homeViewModel.uiState.collectAsState()

    val examViewModel: ExamViewModel = viewModel(
        factory = ExamViewModelFactory(appContext as android.app.Application)
    )
    val exams by examViewModel.exams.asFlow().collectAsState(initial = emptyList())

    val studyViewModel: StudyViewModel = viewModel(
        factory = StudyViewModelFactory(appContext as android.app.Application)
    )
    val studyDays by studyViewModel.days.asFlow().collectAsState(initial = emptyList())

    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModelFactory(appContext as android.app.Application)
    )
    val theme by settingsViewModel.theme.asFlow().collectAsState(initial = "light")
    var hasAiKey by remember(appContext) { mutableStateOf(AiSecretStoreHasApiKey(appContext)) }

    // Study screen: load persisted data off the main thread.
    val studyPlanRepository = remember(appContext) { StudyPlanRepository(appContext) }
    var studyPlan by remember { mutableStateOf(emptyList<com.deniz0706.ykstakip.domain.model.StudyPlanItem>()) }
    var studyGoal by remember { mutableStateOf(AppSettings.getDailyGoal(appContext)) }
    var studyTimeGoalHours by remember { mutableStateOf(AppSettings.getDailyStudyGoalHours(appContext)) }

    val learningRepository = remember(appContext) { com.deniz0706.ykstakip.data.LearningRepository.getInstance(appContext) }
    var learningOutcomes by remember { mutableStateOf(emptyList<LearningOutcome>()) }
    var learningQuestions by remember { mutableStateOf(emptyList<QuestionCard>()) }
    val refreshLearningData = {
        coroutineScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                learningRepository.outcomes() to learningRepository.questions()
            }
            learningOutcomes = loaded.first
            learningQuestions = loaded.second
        }
    }
    val refreshStudyPlan = {
        coroutineScope.launch {
            studyPlan = withContext(Dispatchers.IO) { studyPlanRepository.getAll() }
        }
    }
    androidx.compose.runtime.LaunchedEffect(learningRepository) {
        val loaded = withContext(Dispatchers.IO) {
            learningRepository.outcomes() to learningRepository.questions()
        }
        learningOutcomes = loaded.first
        learningQuestions = loaded.second
    }
    androidx.compose.runtime.LaunchedEffect(studyPlanRepository) {
        studyPlan = withContext(Dispatchers.IO) { studyPlanRepository.getAll() }
    }

    var pendingCameraPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingGalleryQuestionId by remember { mutableStateOf<String?>(null) }
    val cameraPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val pending = pendingCameraPhoto
        pendingCameraPhoto = null
        if (pending != null) {
            if (saved && learningRepository.attachCapturedPhoto(pending.first, pending.second)) refreshLearningData()
            else learningRepository.discardCameraPhoto(pending.second)
        }
    }
    val galleryPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val questionId = pendingGalleryQuestionId
        pendingGalleryQuestionId = null
        if (uri != null && questionId != null && learningRepository.attachGalleryPhoto(questionId, uri)) {
            refreshLearningData()
        }
    }

    // File operation state for settings import/export
    var lastStudyImportJson by remember { mutableStateOf<String?>(null) }
    var fullBackupBusy by remember { mutableStateOf(false) }
    var learningZipBusy by remember { mutableStateOf(false) }
    var reviewXpRevision by remember { mutableStateOf(0) }
    val reviewXpRepository = remember(appContext) { ReviewXpRepository(appContext) }
    var reviewXpByDate by remember { mutableStateOf(emptyMap<String, Int>()) }
    androidx.compose.runtime.LaunchedEffect(reviewXpRevision) {
        reviewXpByDate = withContext(Dispatchers.IO) { reviewXpRepository.getAll() }
    }

    // Activity Result launchers for file operations
    val exportFullLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let { destination ->
            coroutineScope.launch {
                fullBackupBusy = true
                try {
                    withContext(Dispatchers.IO) {
                        com.deniz0706.ykstakip.data.FullBackupManager.exportTo(appContext, destination)
                    }
                } catch (_: Exception) {
                    // The screen presents a non-destructive error state.
                } finally {
                    fullBackupBusy = false
                }
            }
        }
    }
    val importFullLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { source ->
            coroutineScope.launch {
                fullBackupBusy = true
                try {
                    val imported = withContext(Dispatchers.IO) {
                        val prepared = com.deniz0706.ykstakip.data.FullBackupManager.prepareImport(appContext, source)
                        com.deniz0706.ykstakip.data.FullBackupManager.merge(appContext, prepared)
                    }
                    examViewModel.refresh()
                    studyViewModel.refresh()
                    refreshLearningData()
                    refreshStudyPlan()
                    reviewXpRevision++
                    studyGoal = AppSettings.getDailyGoal(appContext)
                    studyTimeGoalHours = AppSettings.getDailyStudyGoalHours(appContext)
                    android.widget.Toast.makeText(
                        appContext,
                        "Yedek içe aktarıldı: +${imported.examsAdded} deneme, +${imported.studyDaysAdded} çalışma günü, +${imported.learning.questionsAdded} soru.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                } catch (e: Exception) {
                    android.widget.Toast.makeText(
                        appContext,
                        "Yedek içe aktarılamadı: ${e.message ?: "Bilinmeyen hata"}",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                } finally {
                    fullBackupBusy = false
                }
            }
        }
    }
    val exportExamJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { destination ->
            coroutineScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        com.deniz0706.ykstakip.data.BackupManager.writeToUri(
                            appContext.contentResolver, destination, homeUiState.exams
                        )
                    }
                }.onFailure {
                    android.widget.Toast.makeText(appContext, "Deneme yedeği oluşturulamadı.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val importExamJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { source ->
            coroutineScope.launch {
                val result = withContext(Dispatchers.IO) {
                    com.deniz0706.ykstakip.data.BackupManager.readFromUri(appContext.contentResolver, source)
                }
                when (result) {
                    is com.deniz0706.ykstakip.data.BackupManager.ImportResult.Success -> {
                        result.exams.forEach { examViewModel.saveExam(it) }
                        examViewModel.refresh()
                        android.widget.Toast.makeText(appContext, "${result.exams.size} deneme içe aktarıldı.", android.widget.Toast.LENGTH_LONG).show()
                    }
                    is com.deniz0706.ykstakip.data.BackupManager.ImportResult.Error -> {
                        android.widget.Toast.makeText(appContext, result.message, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }
    val exportSettingsJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { destination ->
            coroutineScope.launch {
                runCatching {
                    val json = withContext(Dispatchers.IO) {
                        com.deniz0706.ykstakip.data.SettingsBackupManager.exportJson(appContext)
                    }
                    withContext(Dispatchers.IO) {
                        appContext.contentResolver.openOutputStream(destination)?.use { it.write(json.toByteArray()) }
                    }
                }.onFailure {
                    android.widget.Toast.makeText(appContext, "Ayar yedeği oluşturulamadı.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val importSettingsJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { source ->
            coroutineScope.launch {
                runCatching {
                    val raw = withContext(Dispatchers.IO) {
                        appContext.contentResolver.openInputStream(source)?.use {
                            java.io.BufferedReader(java.io.InputStreamReader(it)).readText()
                        } ?: throw java.io.IOException("Dosya okunamadı.")
                    }
                    withContext(Dispatchers.IO) {
                        com.deniz0706.ykstakip.data.SettingsBackupManager.importJson(appContext, raw)
                    }
                    studyGoal = AppSettings.getDailyGoal(appContext)
                    studyTimeGoalHours = AppSettings.getDailyStudyGoalHours(appContext)
                    navController.navigate("settings") {
                        popUpTo("settings") { inclusive = true }
                        launchSingleTop = true
                    }
                    android.widget.Toast.makeText(appContext, "Ayarlar geri yüklendi.", android.widget.Toast.LENGTH_LONG).show()
                }.onFailure {
                    android.widget.Toast.makeText(appContext, it.message ?: "Ayar yedeği okunamadı.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val exportStudyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { destination ->
            coroutineScope.launch {
                try {
                    val days = withContext(Dispatchers.IO) {
                        com.deniz0706.ykstakip.data.StudyRepository(appContext).getAll()
                    }
                    val json = com.deniz0706.ykstakip.data.StudyBackupManager.exportJson(days)
                    withContext(Dispatchers.IO) {
                        appContext.contentResolver.openOutputStream(destination)?.use { output ->
                            output.write(json.toByteArray())
                        }
                    }
                } catch (_: Exception) {
                    // The screen presents a non-destructive error state.
                }
            }
        }
    }
    val importStudyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { source ->
            coroutineScope.launch {
                try {
                    val parsed = withContext(Dispatchers.IO) {
                        val text = appContext.contentResolver.openInputStream(source)?.use {
                            java.io.BufferedReader(java.io.InputStreamReader(it)).readText()
                        } ?: throw java.io.IOException("Dosya okunamadı.")
                        lastStudyImportJson = text
                        com.deniz0706.ykstakip.data.StudyBackupManager.parseJson(text)
                    }
                    withContext(Dispatchers.IO) {
                        com.deniz0706.ykstakip.data.StudyRepository(appContext).importDays(parsed.days, overwrite = false)
                    }
                    studyViewModel.refresh()
                } catch (_: Exception) {
                    // The screen presents a non-destructive error state.
                }
            }
        }
    }
    val exportLearningLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let {
            try {
                learningZipBusy = true
                com.deniz0706.ykstakip.data.LearningArchiveManager(appContext).exportTo(it)
            } catch (e: Exception) {
                // Error feedback handled by caller
            } finally {
                learningZipBusy = false
            }
        }
    }
    val importLearningLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            try {
                learningZipBusy = true
                val prepared = com.deniz0706.ykstakip.data.LearningArchiveManager(appContext).prepareImport(it)
                com.deniz0706.ykstakip.data.LearningArchiveManager(appContext).merge(prepared)
                refreshLearningData()
            } catch (e: Exception) {
                // Error feedback handled by caller
            } finally {
                learningZipBusy = false
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = YksNavDestination.Home.route,
        enterTransition = {
            fadeIn(animationSpec = tween(260)) +
                slideInHorizontally(animationSpec = tween(340), initialOffsetX = { it / 12 }) +
                scaleIn(initialScale = 0.975f, animationSpec = tween(340))
        },
        exitTransition = {
            fadeOut(animationSpec = tween(150)) +
                slideOutHorizontally(animationSpec = tween(180), targetOffsetX = { -it / 24 }) +
                scaleOut(targetScale = 0.985f, animationSpec = tween(180))
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(260)) +
                slideInHorizontally(animationSpec = tween(340), initialOffsetX = { -it / 12 }) +
                scaleIn(initialScale = 0.975f, animationSpec = tween(340))
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(150)) +
                slideOutHorizontally(animationSpec = tween(180), targetOffsetX = { it / 24 }) +
                scaleOut(targetScale = 0.985f, animationSpec = tween(180))
        }
    ) {
        composable(
            route = "home",
            arguments = emptyList(),
            deepLinks = listOf(
                navDeepLink { uriPattern = "yks://home" }
            )
        ) { backStackEntry ->
            val aiCoachAdvice = homeUiState.aiCoachAdvice
            val aiCoachDate = homeUiState.aiCoachDate

            PremiumHomeDashboard(
                exams = homeUiState.exams,
                onOpenNewExam = { navController.navigate("exams/new?type=TYT") },
                onOpenLearning = { subject, topic ->
                    if (subject.isNotBlank() && topic.isNotBlank()) {
                        val matching = learningOutcomes.firstOrNull {
                            it.subject.equals(subject, ignoreCase = true) &&
                                it.topic.equals(topic, ignoreCase = true)
                        }
                        val examType = homeUiState.exams.lastOrNull { exam ->
                            exam.subjects.any { result ->
                                result.subject.equals(subject, ignoreCase = true) &&
                                    result.weakTopics.any { it.equals(topic, ignoreCase = true) }
                            }
                        }?.type?.name ?: "TYT"
                        val outcome = matching ?: learningRepository.addOutcome(
                            examType, subject, topic, topic
                        )
                        learningRepository.requestReview(outcome.id)
                        refreshLearningData()
                    }
                    navController.navigate("study?section=learning")
                },
                aiCoachAdvice = aiCoachAdvice,
                aiCoachDate = aiCoachDate,
                reviewAlertCount = remember(learningOutcomes, learningQuestions, homeUiState.exams) {
                    ReviewAdvisor.recommendations(
                        outcomes = learningOutcomes,
                        questions = learningQuestions,
                        exams = homeUiState.exams
                    ).count { it.urgent }
                },
                learningDoneCount = learningOutcomes.count { it.completed },
                learningTotalCount = learningOutcomes.size,
                 daysLeft = homeUiState.daysLeft,
                todayQuestions = studyDays.firstOrNull {
                    it.date == java.time.LocalDate.now().toString()
                }?.questionCount ?: 0,
                dailyGoal = studyGoal,
                dailyStudyGoalMinutes = studyTimeGoalHours * 60,
                studyDays = studyDays,
                obp = AppSettings.getObp(appContext)?.toDouble(),
                targetTyt = AppSettings.getTargetNet(appContext, ExamType.TYT),
                targetAyt = AppSettings.getTargetNet(appContext, ExamType.AYT),
                daysLeftAyt = homeUiState.daysLeftAyt,
                reviewXpByDate = reviewXpByDate,
                dailyTaggedErrorQuestDone = learningQuestions.any {
                    it.errorReason.isNotBlank() && it.createdAt == java.time.LocalDate.now().toString()
                }
            )
            onDestinationChange?.invoke(YksNavDestination.Home)
        }

        composable(
            route = "exams",
            arguments = emptyList(),
            deepLinks = listOf(
                navDeepLink { uriPattern = "yks://exams" }
            )
        ) { backStackEntry ->
            PremiumExamsScreen(
                exams = exams,
                onExamClick = { examId ->
                    navController.navigate("exams/$examId")
                },
                onNewExam = {
                    navController.navigate("exams/new")
                },
                colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
            )
            onDestinationChange?.invoke(YksNavDestination.Exams)
        }

        composable(
            route = "exams/new?type={type}",
            arguments = listOf(navArgument("type") {
                type = NavType.StringType
                defaultValue = "TYT"
            })
        ) { backStackEntry ->
            val initialType = runCatching {
                ExamType.valueOf(backStackEntry.arguments?.getString("type") ?: "TYT")
            }.getOrDefault(ExamType.TYT)
            ExamEntryScreen(
                initialType = initialType,
                onBack = { navController.popBackStack() },
                onSave = { exam ->
                    coroutineScope.launch {
                        val studyRepository = com.deniz0706.ykstakip.data.StudyRepository(appContext)
                        val previousDay = studyRepository.get(exam.date)
                        if (studyRepository.hasUnreadableLegacyData()) {
                            android.widget.Toast.makeText(
                                appContext,
                                "Günlük soru geçmişi okunamadığı için deneme güvenli biçimde kaydedilemedi.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                            return@launch
                        }
                        runCatching {
                            try {
                                examViewModel.saveExam(exam)
                                val day = previousDay
                                    ?: com.deniz0706.ykstakip.domain.model.StudyDay(exam.date, 0, 0)
                                studyRepository.save(day.copy(
                                    questionCount = day.questionCount + exam.totalQuestions
                                ))
                            } catch (error: Exception) {
                                runCatching { examViewModel.deleteExam(exam.id) }
                                throw error
                            }
                        }.onSuccess {
                            navController.popBackStack()
                        }.onFailure { error ->
                            android.widget.Toast.makeText(
                                appContext,
                                error.message ?: "Deneme kaydedilemedi.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            )
        }

        composable(
            route = "exams/{examId}/edit",
            arguments = listOf(navArgument("examId") { type = androidx.navigation.NavType.LongType })
        ) { backStackEntry ->
            val examId = backStackEntry.arguments?.getLong("examId") ?: -1L
            val editingExam = exams.firstOrNull { it.id == examId }
            if (editingExam == null) {
                navController.popBackStack()
            } else {
                ExamEntryScreen(
                    initialExam = editingExam,
                    onBack = { navController.popBackStack() },
                    onSave = { updated ->
                        coroutineScope.launch {
                            val studyRepository = com.deniz0706.ykstakip.data.StudyRepository(appContext)
                            val previousOldDay = studyRepository.get(editingExam.date)
                            val previousNewDay = if (editingExam.date == updated.date) {
                                previousOldDay
                            } else {
                                studyRepository.get(updated.date)
                            }
                            if (studyRepository.hasUnreadableLegacyData()) {
                                android.widget.Toast.makeText(
                                    appContext,
                                    "Günlük soru geçmişi okunamadığı için deneme güvenli biçimde güncellenemedi.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                                return@launch
                            }
                            runCatching {
                                try {
                                    examViewModel.saveExam(updated)
                                    if (editingExam.date == updated.date) {
                                        val day = previousOldDay
                                            ?: com.deniz0706.ykstakip.domain.model.StudyDay(updated.date, 0, 0)
                                        studyRepository.save(day.copy(
                                            questionCount = (day.questionCount + updated.totalQuestions - editingExam.totalQuestions).coerceAtLeast(0)
                                        ))
                                    } else {
                                        if (previousOldDay != null) {
                                            studyRepository.save(previousOldDay.copy(
                                                questionCount = (previousOldDay.questionCount - editingExam.totalQuestions).coerceAtLeast(0)
                                            ))
                                        }
                                        val newDay = previousNewDay
                                            ?: com.deniz0706.ykstakip.domain.model.StudyDay(updated.date, 0, 0)
                                        studyRepository.save(newDay.copy(
                                            questionCount = newDay.questionCount + updated.totalQuestions
                                        ))
                                    }
                                } catch (error: Exception) {
                                    runCatching { examViewModel.saveExam(editingExam) }
                                    runCatching {
                                        if (previousOldDay != null) studyRepository.save(previousOldDay)
                                        else studyRepository.delete(editingExam.date)
                                        if (updated.date != editingExam.date) {
                                            if (previousNewDay != null) studyRepository.save(previousNewDay)
                                            else studyRepository.delete(updated.date)
                                        }
                                    }
                                    throw error
                                }
                            }.onSuccess {
                                navController.popBackStack()
                            }.onFailure { error ->
                                android.widget.Toast.makeText(
                                    appContext,
                                    error.message ?: "Deneme güncellenemedi.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                )
            }
        }

        composable(
            route = "exams/{examId}",
            arguments = listOf(navArgument("examId") { type = androidx.navigation.NavType.LongType }),
            deepLinks = listOf(
                navDeepLink { uriPattern = "yks://exams/{examId}" }
            )
        ) { backStackEntry ->
            val examId = backStackEntry.arguments?.getLong("examId") ?: -1L
            val exam = exams.firstOrNull { it.id == examId }
                ?: Exam(
                    id = examId,
                    title = "",
                    date = "",
                    type = ExamType.TYT,
                    subjects = emptyList()
                )

            PremiumExamDetailScreen(
                exam = exam,
                onBack = { navController.popBackStack() },
                onEdit = {
                    navController.navigate("exams/${exam.id}/edit")
                },
                onDelete = {
                    coroutineScope.launch {
                        val studyRepository = com.deniz0706.ykstakip.data.StudyRepository(appContext)
                        val previousDay = studyRepository.get(exam.date)
                        if (studyRepository.hasUnreadableLegacyData()) {
                            android.widget.Toast.makeText(
                                appContext,
                                "Günlük soru geçmişi okunamadığı için deneme güvenli biçimde silinemedi.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                            return@launch
                        }
                        val updatedDay = previousDay?.copy(
                            questionCount = (previousDay.questionCount - exam.totalQuestions).coerceAtLeast(0)
                        )
                        runCatching {
                            if (updatedDay != null) studyRepository.save(updatedDay)
                            try {
                                examViewModel.deleteExam(exam.id)
                            } catch (error: Exception) {
                                if (previousDay != null) studyRepository.save(previousDay)
                                throw error
                            }
                        }.onSuccess {
                            navController.popBackStack()
                        }.onFailure { error ->
                            android.widget.Toast.makeText(
                                appContext,
                                error.message ?: "Deneme silinemedi.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                },
                onOpenLearning = { _, _, _ ->
                    navController.navigate("study?section=learning")
                },
                colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
            )
            onDestinationChange?.invoke(YksNavDestination.ExamDetail(examId))
        }

        composable(
            route = "study?section={section}",
            arguments = listOf(navArgument("section") {
                type = androidx.navigation.NavType.StringType
                defaultValue = "today"
            }),
            deepLinks = listOf(
                navDeepLink { uriPattern = "yks://study" }
            )
        ) { backStackEntry ->
            PremiumStudyScreen(
                days = studyDays,
                plan = studyPlan,
                initialSection = backStackEntry.arguments?.getString("section") ?: "today",
                goal = studyGoal,
                onStudyRefresh = { studyViewModel.refresh() },
                onImportErrorSuggestion = { suggestion ->
                    val outcomeId = suggestion.linkedOutcomeId ?: learningRepository.addOutcome(
                        suggestion.examType,
                        suggestion.examSubject,
                        suggestion.topic,
                        suggestion.topic
                    ).id
                    learningRepository.addQuestion(
                        outcomeId = outcomeId,
                        title = suggestion.topic,
                        notes = "[deneme-kaynak:${suggestion.sourceKey}]\n" +
                            "Deneme: ${suggestion.examTitle} · ${suggestion.examDate}\n" +
                            "Yanlış: ${suggestion.wrongCount} · Boş: ${suggestion.blankCount}",
                        status = com.deniz0706.ykstakip.domain.model.QuestionStatus.GERI_DON
                    )
                    learningRepository.requestReview(outcomeId)
                    refreshLearningData()
                },
                exams = homeUiState.exams,
                learningOutcomes = learningOutcomes,
                learningQuestions = learningQuestions,
                learningField = AppSettings.getLearningField(appContext),
                onLearningFieldChange = { field ->
                    AppSettings.setLearningField(appContext, field)
                },
                onLearningComplete = { id, completed ->
                    learningRepository.setCompleted(id, completed)
                    refreshLearningData()
                },
                onLearningSubtopicComplete = { id, subtopic, completed ->
                    learningRepository.setSubtopicCompleted(id, subtopic, completed)
                    refreshLearningData()
                },
                onLearningWrong = { id ->
                    learningRepository.markWrong(id)
                    refreshLearningData()
                },
                onLearningRequestReview = { id ->
                    learningRepository.requestReview(id)
                    refreshLearningData()
                },
                onLearningReviewed = { id ->
                    learningRepository.reviewOutcome(id)
                    refreshLearningData()
                },
                onLearningPostpone = { id ->
                    learningRepository.postponeReview(id)
                    refreshLearningData()
                },
                onLearningCreate = { examType, subject, topic, title ->
                    learningRepository.addOutcome(examType, subject, topic, title)
                    refreshLearningData()
                },
                onLearningDelete = { id ->
                    coroutineScope.launch {
                        learningRepository.deleteCustomOutcome(id)
                        refreshLearningData()
                    }
                },
                onQuestionCreate = { title, notes, photos, status, errorReason ->
                    // Use an existing outcome or create a default one for standalone questions
                    val outcomeId = learningOutcomes.firstOrNull()?.id
                        ?: run {
                            val defaultId = "genel-sorular"
                            learningRepository.addOutcome("TYT", "Genel", "Sorular", "Genel Sorular").id
                        }
                    val card = learningRepository.addQuestion(outcomeId, title, notes, status, errorReason)
                    refreshLearningData()
                    card.id
                },
                onQuestionDelete = { id ->
                    learningRepository.deleteQuestion(id)
                    refreshLearningData()
                },
                onQuestionReview = { id, solved ->
                    learningRepository.reviewQuestion(id, solved)
                    refreshLearningData()
                },
                onQuestionQuizReview = { id, solved, intervalDays ->
                    learningRepository.reviewQuestion(id, solved, intervalDays)
                    if (solved) {
                        reviewXpRepository.awardSuccessfulReview()
                        reviewXpRevision++
                    }
                    refreshLearningData()
                },
                onQuestionUnsolved = { id ->
                    learningRepository.markQuestionUnsolved(id)
                    refreshLearningData()
                },
                onQuestionCapture = { id ->
                    try {
                        val (filename, file) = learningRepository.newCameraPhoto()
                        pendingCameraPhoto = id to filename
                        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.reviewphotos", file)
                        cameraPhotoLauncher.launch(uri)
                    } catch (_: Exception) {
                        pendingCameraPhoto?.second?.let(learningRepository::discardCameraPhoto)
                        pendingCameraPhoto = null
                    }
                },
                onQuestionGallery = { id ->
                    pendingGalleryQuestionId = id
                    galleryPhotoLauncher.launch("image/*")
                },
                onQuestionPhotoRemove = { id, filename ->
                    learningRepository.removePhoto(id, filename)
                    refreshLearningData()
                },
                onRequestReviewNotifications = {
                    com.deniz0706.ykstakip.data.ReviewReminderScheduler.rescheduleAll(appContext, learningOutcomes)
                },
                onSaveDay = { date, questions, minutes ->
                    coroutineScope.launch {
                        withContext(Dispatchers.IO) {
                            com.deniz0706.ykstakip.data.StudyRepository(appContext).save(
                                com.deniz0706.ykstakip.domain.model.StudyDay(
                                    date = date,
                                    questionCount = questions,
                                    studyMinutes = minutes
                                )
                            )
                        }
                        studyViewModel.refresh()
                    }
                },
                onAddPlan = { dayOfWeek, start, end, subject, topic ->
                    val newId = (studyPlan.maxByOrNull { it.id }?.id ?: 0L) + 1
                    studyPlanRepository.save(
                        com.deniz0706.ykstakip.domain.model.StudyPlanItem(
                            id = newId,
                            dayOfWeek = dayOfWeek,
                            startTime = start,
                            endTime = end,
                            subject = subject,
                            topic = topic
                        )
                    )
                    refreshStudyPlan()
                },
                onEditPlan = { item ->
                    studyPlanRepository.save(item)
                    refreshStudyPlan()
                },
                onTogglePlan = { id ->
                    studyPlanRepository.toggleCompleted(id)
                    refreshStudyPlan()
                },
                onOpenLearningFromPlan = { item ->
                    navController.navigate("study?section=learning")
                },
                onDeletePlan = { item ->
                    studyPlanRepository.delete(item.id)
                    refreshStudyPlan()
                }
            )
            onDestinationChange?.invoke(YksNavDestination.Study)
        }

        composable(
            route = "statistics",
            arguments = emptyList(),
            deepLinks = listOf(
                navDeepLink { uriPattern = "yks://statistics" }
            )
        ) { backStackEntry ->
            PremiumStatisticsScreen(
                exams = homeUiState.exams,
                obp = AppSettings.getObp(appContext)?.toDouble(),
                targetTyt = AppSettings.getTargetNet(appContext, com.deniz0706.ykstakip.domain.model.ExamType.TYT),
                targetAyt = AppSettings.getTargetNet(appContext, com.deniz0706.ykstakip.domain.model.ExamType.AYT)
            )
            onDestinationChange?.invoke(YksNavDestination.Statistics)
        }

        composable(
            route = "ai-coach",
            arguments = emptyList(),
            deepLinks = listOf(
                navDeepLink { uriPattern = "yks://ai-coach" }
            )
        ) { backStackEntry ->
            val aiCoachViewModel: AiCoachViewModel = viewModel(
                factory = AiCoachViewModelFactory(appContext as android.app.Application)
            )
            PremiumAiCoachScreen(
                viewModel = aiCoachViewModel,
                onApiKeyMissing = { navController.navigate("settings") }
            )
            onDestinationChange?.invoke(YksNavDestination.AiCoach)
        }

        composable(
            route = "settings",
            arguments = emptyList(),
            deepLinks = listOf(
                navDeepLink { uriPattern = "yks://settings" }
            )
        ) { backStackEntry ->
            PremiumSettingsScreen(
                selectedTheme = theme,
                themeXp = studyDays.sumOf { it.studyMinutes.coerceAtLeast(0) + it.questionCount.coerceAtLeast(0) },
                onThemeChange = { mode ->
                    settingsViewModel.setTheme(mode)
                },
                tyt = AppSettings.getTargetNet(appContext, com.deniz0706.ykstakip.domain.model.ExamType.TYT)?.toString() ?: "",
                ayt = AppSettings.getTargetNet(appContext, com.deniz0706.ykstakip.domain.model.ExamType.AYT)?.toString() ?: "",
                obp = AppSettings.getObp(appContext)?.toString() ?: "",
                daily = AppSettings.getDailyGoal(appContext)?.toString() ?: "",
                studyHours = studyTimeGoalHours.toString(),
                onSave = { tytVal, aytVal, obpVal, dailyVal, studyHoursVal ->
                    val tytFloat = if (tytVal.isNotBlank()) tytVal.toFloatOrNull() else null
                    val aytFloat = if (aytVal.isNotBlank()) aytVal.toFloatOrNull() else null
                    val obpFloat = if (obpVal.isNotBlank()) obpVal.toFloatOrNull() else null
                    val dailyInt = if (dailyVal.isNotBlank()) dailyVal.toIntOrNull() else null
                    val studyHoursInt = studyHoursVal.toIntOrNull() ?: studyTimeGoalHours
                    AppSettings.setTargetNet(appContext, com.deniz0706.ykstakip.domain.model.ExamType.TYT, tytFloat)
                    AppSettings.setTargetNet(appContext, com.deniz0706.ykstakip.domain.model.ExamType.AYT, aytFloat)
                    AppSettings.setObp(appContext, obpFloat)
                    AppSettings.setDailyGoal(appContext, dailyInt)
                    AppSettings.setDailyStudyGoalHours(appContext, studyHoursInt)
                    studyGoal = AppSettings.getDailyGoal(appContext)
                    studyTimeGoalHours = AppSettings.getDailyStudyGoalHours(appContext)
                    null
                },
                aiBaseUrl = AppSettings.getAiBaseUrl(appContext),
                aiModel = AppSettings.getAiModel(appContext),
                hasAiKey = hasAiKey,
                onSaveAi = { key, _, _ ->
                    when {
                        key.isBlank() && !AiSecretStoreHasApiKey(appContext) ->
                            "Önce NVIDIA'dan aldığın API anahtarını yukarıdaki alana yapıştır."
                        key.isNotBlank() && key.trim().length < 12 ->
                            "API anahtarı çok kısa görünüyor. NVIDIA panelinden tamamını yeniden kopyala."
                        else -> try {
                            if (key.isNotBlank()) {
                                com.deniz0706.ykstakip.data.AiSecretStore.saveApiKey(appContext, key.trim())
                            }
                            // The app owns the provider endpoint and model configuration.
                            AppSettings.setAiBaseUrl(appContext, "https://integrate.api.nvidia.com/v1")
                            AppSettings.setAiModel(appContext, "mistralai/mistral-large-4-1t-a52b")
                            hasAiKey = AiSecretStoreHasApiKey(appContext)
                            null
                        } catch (error: Exception) {
                            error.message ?: "AI ayarları kaydedilemedi."
                        }
                    }
                },
                onTestAi = {
                    coroutineScope.launch {
                        val result = runCatching {
                            com.deniz0706.ykstakip.data.NvidiaAiService(appContext).testConnection()
                        }
                        val message = result.fold(
                            { "AI bağlantısı başarılı: " + it.take(100) },
                            { "AI bağlantısı başarısız: " + (it.message ?: "Bilinmeyen hata") }
                        )
                        android.widget.Toast.makeText(appContext, message, android.widget.Toast.LENGTH_LONG).show()
                    }
                },
                onImportExamJson = {
                    importExamJsonLauncher.launch(arrayOf("application/json"))
                },
                onExportExamJson = {
                    exportExamJsonLauncher.launch("yks-exams-backup.json")
                },
                onImportSettingsJson = {
                    importSettingsJsonLauncher.launch(arrayOf("application/json"))
                },
                onExportSettingsJson = {
                    exportSettingsJsonLauncher.launch("yks-settings-backup.json")
                },
                onImportStudy = {
                    importStudyLauncher.launch(arrayOf("application/json"))
                },
                onExportStudy = {
                    exportStudyLauncher.launch("yks-study-backup.json")
                },
                onUndoStudyImport = {
                    coroutineScope.launch {
                        withContext(Dispatchers.IO) {
                            com.deniz0706.ykstakip.data.StudyRepository(appContext).undoLastImport()
                        }
                        studyViewModel.refresh()
                    }
                },
                learningZipBusy = learningZipBusy,
                onExportLearningZip = {
                    exportLearningLauncher.launch("yks-learning-backup.zip")
                },
                onImportLearningZip = {
                    importLearningLauncher.launch(arrayOf("application/zip"))
                },
                fullBackupBusy = fullBackupBusy,
                onExportFullBackup = {
                    exportFullLauncher.launch("yks-full-backup.zip")
                },
                onImportFullBackup = {
                    importFullLauncher.launch(arrayOf("*/*"))
                },
                colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
            )
            onDestinationChange?.invoke(YksNavDestination.Settings)
        }
    }
}

/** Bottom navigation bar for compact (phone) layouts. */
@Composable
fun YksBottomNavigation(
    currentDestination: YksNavDestination,
    navController: NavHostController,
    onDestinationSelected: (YksNavDestination) -> Unit
) {
    val c = MaterialTheme.colorScheme

    NavigationBar(
        containerColor = c.surfaceContainer
    ) {
        BOTTOM_NAV_DESTINATIONS.forEach { destination ->
            val selected = currentDestination == destination ||
                (currentDestination is YksNavDestination.ExamDetail && destination == YksNavDestination.Exams)
            NavigationBarItem(
                icon = {
                    Text(
                        text = destinationIcon(destination),
                        fontSize = 24.sp,
                        color = if (selected) c.primary else c.onSurfaceVariant
                    )
                },
                label = {
                    Text(
                        text = destinationLabel(destination),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) c.primary else c.onSurfaceVariant
                    )
                },
                selected = selected,
                onClick = { onDestinationSelected(destination) },
                alwaysShowLabel = true
            )
        }
    }
}

/** Backwards-compatible wrapper for the old YksNavigation API. */
@Deprecated(
    message = "Use YksShell / YksNavHost with Navigation Compose instead",
    level = DeprecationLevel.ERROR
)
@Composable
fun YksNavigation(
    currentScreen: Any,
    onScreenChange: (Any) -> Unit,
    content: @Composable (Any) -> Unit
) {
    error("YksNavigation is deprecated. Use YksShell and YksNavHost instead.")
}

/** Returns whether an AI API key is stored. */
private fun AiSecretStoreHasApiKey(context: Context): Boolean {
    return try {
        com.deniz0706.ykstakip.data.AiSecretStore.hasApiKey(context)
    } catch (_: Exception) {
        false
    }
}

/** ViewModel factory for HomeViewModel. */
private class HomeViewModelFactory(
    private val application: android.app.Application
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val examRepo: com.deniz0706.ykstakip.domain.repository.ExamRepository = SqlExamRepository(application)
        val learningRepo: com.deniz0706.ykstakip.domain.repository.LearningRepository = LegacyLearningRepositoryAdapter(application)
        return HomeViewModel(application, examRepo, learningRepo) as T
    }
}

/** ViewModel factory for ExamViewModel. */
private class ExamViewModelFactory(
    private val application: android.app.Application
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ExamViewModel(application) as T
    }
}

/** ViewModel factory for StudyViewModel. */
private class StudyViewModelFactory(
    private val application: android.app.Application
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return StudyViewModel(application) as T
    }
}

/** ViewModel factory for SettingsViewModel. */
private class SettingsViewModelFactory(
    private val application: android.app.Application
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SettingsViewModel(application) as T
    }
}

/** ViewModel factory for StatisticsViewModel. */
/** ViewModel factory for AiCoachViewModel. */
private class AiCoachViewModelFactory(
    private val application: android.app.Application
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AiCoachViewModel(application) as T
    }
}

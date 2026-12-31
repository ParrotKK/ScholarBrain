package com.scholarbrain.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.scholarbrain.app.AppContainer
import com.scholarbrain.app.R
import com.scholarbrain.app.ui.chat.ChatScreen
import com.scholarbrain.app.ui.chat.ChatViewModel
import com.scholarbrain.app.ui.knowledge.KnowledgeScreen
import com.scholarbrain.app.ui.knowledge.KnowledgeViewModel
import com.scholarbrain.app.ui.settings.SettingsScreen
import com.scholarbrain.app.ui.settings.SettingsViewModel
import com.scholarbrain.app.ui.study.StudyScreen
import com.scholarbrain.app.ui.study.StudyViewModel
import com.scholarbrain.app.ui.theme.ScholarColors
import com.scholarbrain.app.ui.theme.ScholarType

enum class TopLevelDestination(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int
) {
    CHAT("chat", "糯米", R.drawable.ic_lucide_sparkles),
    KNOWLEDGE("knowledge", "知识库", R.drawable.ic_lucide_book_open),
    STUDY("study", "学习", R.drawable.ic_lucide_layers),
    SETTINGS("settings", "设置", R.drawable.ic_lucide_sliders_horizontal)
}

@Composable
fun ScholarBrainRoot(
    container: AppContainer,
    initialTabRoute: String? = null
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val startRoute = when (initialTabRoute) {
        TopLevelDestination.KNOWLEDGE.route -> TopLevelDestination.KNOWLEDGE.route
        TopLevelDestination.STUDY.route -> TopLevelDestination.STUDY.route
        TopLevelDestination.SETTINGS.route, "settings_api" -> TopLevelDestination.SETTINGS.route
        else -> TopLevelDestination.CHAT.route
    }
    var settingsSection by rememberSaveable {
        mutableIntStateOf(if (initialTabRoute == "settings_api") 1 else 0)
    }

    val chatViewModel: ChatViewModel = viewModel(
        factory = ChatViewModel.factory(
            appContext = container.appContext,
            settingsRepository = container.settingsRepository,
            knowledgeRepository = container.knowledgeRepository,
            studyRepository = container.studyRepository,
            chatHistoryRepository = container.chatHistoryRepository,
            agentEngine = container.agentEngine
        )
    )
    val knowledgeViewModel: KnowledgeViewModel = viewModel(
        factory = KnowledgeViewModel.factory(
            knowledgeRepository = container.knowledgeRepository,
            settingsRepository = container.settingsRepository
        )
    )
    val studyViewModel: StudyViewModel = viewModel(
        factory = StudyViewModel.factory(
            studyRepository = container.studyRepository,
            settingsRepository = container.settingsRepository,
            chatHistoryRepository = container.chatHistoryRepository,
            briefingRepository = container.briefingRepository
        )
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(
            appContext = container.appContext,
            settingsRepository = container.settingsRepository,
            llmClient = container.llmClient,
            briefingRepository = container.briefingRepository,
            briefingGenerator = container.briefingGenerator
        )
    )

    val navigateToTab: (TopLevelDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(initialTabRoute) {
        when (initialTabRoute) {
            TopLevelDestination.CHAT.route -> navigateToTab(TopLevelDestination.CHAT)
            TopLevelDestination.KNOWLEDGE.route -> navigateToTab(TopLevelDestination.KNOWLEDGE)
            TopLevelDestination.STUDY.route -> navigateToTab(TopLevelDestination.STUDY)
            TopLevelDestination.SETTINGS.route -> {
                settingsSection = 0
                navigateToTab(TopLevelDestination.SETTINGS)
            }
            "settings_api" -> {
                settingsSection = 1
                navigateToTab(TopLevelDestination.SETTINGS)
            }
        }
    }

    Scaffold(
        containerColor = ScholarColors.Background,
        bottomBar = {
            ScholarBottomNavBar(
                currentRoute = currentDestination?.route,
                isHierarchySelected = { dest ->
                    currentDestination?.hierarchy?.any { it.route == dest.route } == true
                },
                onSelect = navigateToTab
            )
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(TopLevelDestination.CHAT.route) {
                ChatScreen(
                    viewModel = chatViewModel,
                    onNavigateToSettings = {
                        settingsSection = 1
                        navigateToTab(TopLevelDestination.SETTINGS)
                    },
                    onNavigateToStudy = { navigateToTab(TopLevelDestination.STUDY) }
                )
            }
            composable(TopLevelDestination.KNOWLEDGE.route) {
                KnowledgeScreen(viewModel = knowledgeViewModel)
            }
            composable(TopLevelDestination.STUDY.route) {
                StudyScreen(
                    viewModel = studyViewModel,
                    onOpenChatSession = { session ->
                        chatViewModel.openSession(session)
                        navigateToTab(TopLevelDestination.CHAT)
                    }
                )
            }
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    initialSection = settingsSection
                )
            }
        }
    }
}

/**
 * Ultra-Clean Modern Minimalist White Dock (Ref 2 Screen 2 style):
 * Crisp icons + subtle pill indicator on pure white surface, no bulky pastel rectangles.
 */
@Composable
private fun ScholarBottomNavBar(
    currentRoute: String?,
    isHierarchySelected: (TopLevelDestination) -> Boolean,
    onSelect: (TopLevelDestination) -> Unit
) {
    Surface(
        color = ScholarColors.Surface,
        shadowElevation = 10.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopLevelDestination.entries.forEach { dest ->
                val selected = isHierarchySelected(dest) || currentRoute == dest.route
                val iconTint by animateColorAsState(
                    targetValue = if (selected) ScholarColors.Obsidian else ScholarColors.InkMuted,
                    animationSpec = tween(180),
                    label = "tab_tint"
                )
                val dotColor by animateColorAsState(
                    targetValue = if (selected) ScholarColors.PeriwinkleDeep else Color.Transparent,
                    animationSpec = tween(180),
                    label = "tab_dot"
                )
                val interaction = remember { MutableInteractionSource() }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = { onSelect(dest) }
                        )
                        .padding(vertical = 2.dp)
                ) {
                    Icon(
                        painter = painterResource(dest.iconRes),
                        contentDescription = dest.label,
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = dest.label,
                        style = ScholarType.NavLabel,
                        color = iconTint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 16.dp, height = 3.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
        }
    }
}

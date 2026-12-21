package com.uncap.navigator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddTask
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.uncap.navigator.ui.UncapViewModel
import com.uncap.navigator.ui.browser.LiveBrowserScreen
import com.uncap.navigator.ui.components.UncapLogoMark
import com.uncap.navigator.ui.dashboard.HistoryScreen
import com.uncap.navigator.ui.dashboard.HomeDashboardScreen
import com.uncap.navigator.ui.dashboard.NewTaskScreen
import com.uncap.navigator.ui.dashboard.SettingsScreen
import com.uncap.navigator.ui.theme.UNCAPTheme
import com.uncap.navigator.ui.theme.UncapTheme
import kotlinx.coroutines.delay

private data class NavItem(val route: String, val label: String, val icon: ImageVector)

private val NavItems = listOf(
    NavItem("home", "Home", Icons.Outlined.Home),
    NavItem("tasks", "Tasks", Icons.Outlined.AddTask),
    NavItem("browser", "Browser", Icons.Outlined.Language),
    NavItem("history", "History", Icons.Outlined.History),
    NavItem("settings", "Settings", Icons.Outlined.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }

        val vm = ViewModelProvider(
            this,
            ViewModelProvider.AndroidViewModelFactory.getInstance(application)
        )[UncapViewModel::class.java]

        setContent {
            val settings by vm.settings.collectAsState()
            UNCAPTheme(darkTheme = settings.darkTheme) {
                UncapShell(vm)
            }
        }
    }
}

@Composable
private fun UncapShell(vm: UncapViewModel) {
    val uc = UncapTheme.colors
    val haptic = LocalHapticFeedback.current
    val settings by vm.settings.collectAsState()
    val toast by vm.toast.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var route by rememberSaveable { mutableStateOf("home") }

    LaunchedEffect(Unit) {
        delay(if (settings.reducedMotion) 250L else 950L)
        showSplash = false
    }

    LaunchedEffect(toast) {
        if (toast.isNotBlank()) {
            snackbar.showSnackbar(toast)
            vm.clearToast()
        }
    }

    val ambientBg = Brush.verticalGradient(
        listOf(
            if (uc.isDark) Color(0xFF0A162D) else Color(0xFFE6EEFF),
            uc.bg
        )
    )

    Box(modifier = Modifier.fillMaxSize().background(ambientBg)) {
        Scaffold(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                // Floating translucent Liquid Glass bottom nav bar
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(uc.glassElevated)
                            .border(1.dp, uc.glassBorder, RoundedCornerShape(26.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NavItems.forEach { item ->
                            val selected = route == item.route
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (selected) uc.primary.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable {
                                        if (settings.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        route = item.route
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(item.icon, contentDescription = item.label, tint = if (selected) uc.secondary else uc.textSecondary, modifier = Modifier.size(20.dp))
                                Text(item.label, color = if (selected) uc.textPrimary else uc.textSecondary, fontSize = 9.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        ) { inner ->
            val animMs = if (settings.reducedMotion) 0 else 200
            Box(modifier = Modifier.fillMaxSize().padding(inner)) {
                AnimatedContent(
                    targetState = route,
                    transitionSpec = { fadeIn(tween(animMs)) togetherWith fadeOut(tween(animMs)) },
                    label = "uncapNav"
                ) { current ->
                    when (current) {
                        "home" -> HomeDashboardScreen(vm) { route = it }
                        "tasks" -> NewTaskScreen(vm) { route = "browser" }
                        "browser" -> LiveBrowserScreen(vm)
                        "history" -> HistoryScreen(vm)
                        "settings" -> SettingsScreen(vm)
                    }
                }
            }
        }

        AnimatedVisibility(visible = showSplash, exit = fadeOut(tween(if (settings.reducedMotion) 0 else 320))) {
            var started by remember { mutableStateOf(false) }
            val progress by animateFloatAsState(
                targetValue = if (started) 1f else 0.15f,
                animationSpec = tween(750, easing = FastOutSlowInEasing),
                label = "unlock"
            )
            LaunchedEffect(Unit) { started = true }
            Box(modifier = Modifier.fillMaxSize().background(uc.bg), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    UncapLogoMark(size = 98.dp, unlockProgress = progress)
                    Spacer(Modifier.height(16.dp))
                    Text("UNCAP", color = uc.textPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("INTELLIGENT WEB NAVIGATION", color = uc.secondary, fontSize = 10.sp, letterSpacing = 2.sp)
                }
            }
        }
    }
}

package com.argus.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        handleShare(intent)
        setContent {
            ArgusTheme {
                Box(Modifier.fillMaxSize().background(C.bg).systemBarsPadding()) {
                    ArgusApp(vm) { finish() }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { vm.importText(it) }
        }
    }
}

@Composable
fun ArgusApp(vm: AppViewModel, onExit: () -> Unit) {
    BackHandler { if (!vm.back()) onExit() }
    when (val s = vm.stack.last()) {
        is Screen.Home -> HomeScreen(vm)
        is Screen.Review -> vm.review?.let { ReviewScreen(vm, it) }
        is Screen.Puzzles -> vm.puzzles?.let { PuzzleScreen(vm, it) }
        is Screen.Openings -> OpeningListScreen(vm)
        is Screen.Trainer -> vm.trainer?.let { TrainerScreen(vm, it) }
        is Screen.Analysis -> vm.analysis?.let { AnalysisScreen(vm, it) }
        is Screen.Editor -> vm.editor?.let { EditorScreen(vm, it) }
    }
}

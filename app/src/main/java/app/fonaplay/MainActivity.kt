package app.fonaplay

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Pl.connect(this)
        setContent { FonaTheme { Root() } }
    }

    override fun onStop() {
        super.onStop()
        Repo.saveAll()
    }
}

@Composable
fun Root() {
    val pal = LocalPal.current
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Box(Modifier.fillMaxSize().background(pal.bg)) {
        AnimatedContent(Repo.acc != null, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) }, label = "root") { logged ->
            if (logged) Shell() else AccountsScreen()
        }
        val msg = Repo.toast
        LaunchedEffect(msg) { if (msg != null) { delay(3500); if (Repo.toast == msg) Repo.toast = null } }
        AnimatedVisibility(msg != null, Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
            Box(Modifier.padding(top = 48.dp, start = 16.dp, end = 16.dp).clip(RoundedCornerShape(16.dp)).background(pal.card.copy(alpha = 0.97f)).padding(14.dp)) {
                Text(msg.orEmpty(), color = Color.White)
            }
        }
    }
}

@Composable
fun Shell() {
    val pal = LocalPal.current
    var tab by rememberSaveable { mutableStateOf(0) }
    var full by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            bottomBar = {
                Column {
                    AnimatedVisibility(Pl.current != null, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                        MiniPlayer { full = true }
                    }
                    NavigationBar(containerColor = pal.card) {
                        val items = listOf("Главная" to Icons.Rounded.Home, "Поиск" to Icons.Rounded.Search,
                            "Библиотека" to Icons.Rounded.LibraryMusic, "Профиль" to Icons.Rounded.Person)
                        items.forEachIndexed { i, (n, ic) ->
                            NavigationBarItem(tab == i, { tab = i }, { Icon(ic, n) }, label = { Text(n) },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = Color.White, selectedTextColor = Color.White,
                                    indicatorColor = pal.a1.copy(alpha = 0.45f), unselectedIconColor = Color.Gray, unselectedTextColor = Color.Gray))
                        }
                    }
                }
            },
        ) { pad ->
            AnimatedContent(tab, Modifier.padding(pad), transitionSpec = {
                (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 24 }) togetherWith fadeOut(tween(120))
            }, label = "tabs") { t ->
                when (t) { 0 -> HomeScreen(); 1 -> SearchScreen(); 2 -> LibraryScreen(); else -> ProfileScreen() }
            }
        }
        AnimatedVisibility(full && Pl.current != null,
            enter = slideInVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically(tween(260)) { it } + fadeOut()) {
            NowPlaying { full = false }
        }
    }
    BackHandler(full) { full = false }
}

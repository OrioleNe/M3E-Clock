@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.materialclock.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.ui.input.nestedscroll.nestedScroll
import app.materialclock.ui.sheets.LanguageDialog
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Settings
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.ContextCompat
import app.materialclock.alarm.Notifications
import app.materialclock.core.Alarm
import app.materialclock.core.CityNames
import app.materialclock.core.WorldCity
import app.materialclock.ui.screens.AlarmsScreen
import app.materialclock.ui.screens.StopwatchScreen
import app.materialclock.ui.screens.TimersScreen
import app.materialclock.ui.screens.WorldClockScreen
import app.materialclock.ui.sheets.AddCitySheet
import app.materialclock.ui.sheets.AllSettingsSheet
import app.materialclock.ui.sheets.AlarmEditSheet
import app.materialclock.ui.theme.ClockTheme
import java.time.ZoneId

/** Breathing room between the dock and the navigation bar. */
private val DOCK_CLEARANCE = 20.dp

/**
 * How much of the bottom of every screen the floating dock is standing on.
 *
 * Derived from [DOCK_HEIGHT] rather than restated as a number. It was written out as a literal 96
 * once ("64 of pill, 20 under it, 12 above the last row"), and the moment the pill grew to 72 the
 * comment was still true and the constant was silently 8 dp short, which shows up as the last row
 * of every list tucked a little too far under the dock. There is nothing to notice and nothing to
 * fail; it just quietly looks wrong.
 */
private val DOCK_RESERVE = DOCK_HEIGHT + DOCK_CLEARANCE + 100.dp

enum class Tab(val labelRes: Int, val icon: ImageVector, val key: String) {
    ALARMS(app.materialclock.R.string.tab_alarms, Icons.Outlined.Alarm, Notifications.TAB_ALARMS),
    WORLD(app.materialclock.R.string.tab_world, Icons.Outlined.Public, "world"),
    TIMERS(app.materialclock.R.string.tab_timer, Icons.Outlined.HourglassEmpty, Notifications.TAB_TIMERS),
    STOPWATCH(app.materialclock.R.string.tab_stopwatch, Icons.Outlined.Timer, Notifications.TAB_STOPWATCH),
}

/**
 * The app shell.
 *
 * Navigation is [ClockDock], a floating pill with a detached add button and no navigation bar, so
 * the alarm grid and the world-clock list run full-bleed to the bottom edge. That component owes
 * the accessibility contract a `ShortNavigationBar` would have supplied for free; see its own
 * documentation for what it pays and why.
 *
 * ## Where the settings are
 *
 * The title and overflow menu open the same app-wide settings sheet, where preferences are grouped
 * by feature rather than duplicated between tabs.
 */
@Composable
fun ClockApp(startTab: String? = null, vm: ClockViewModel = viewModel()) {
    // ghi lại tab đang mở ở cuối hàm Compose qua SideEffect bên dưới
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var deviceZone by remember { mutableStateOf(ZoneId.systemDefault()) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                if (intent?.action == android.content.Intent.ACTION_TIMEZONE_CHANGED) {
                    deviceZone = ZoneId.systemDefault()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            android.content.IntentFilter(android.content.Intent.ACTION_TIMEZONE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    val homeZone = remember(settings.world.homeTimeZoneId, deviceZone) {
        settings.world.homeTimeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: deviceZone
    }
    LaunchedEffect(settings.world.autoHomeClock, homeZone, deviceZone) {
        if (settings.world.autoHomeClock && homeZone != deviceZone) {
            val (city, region) = CityNames.lookup(homeZone.id)
            vm.addCity(WorldCity(homeZone, city, region))
        }
    }

    ClockTheme(settings.theme) {
        // A window opened beside or over this one (pop-up, split screen) is a new instance, so the tab is
        // kept on disk as well and the new window opens on the tab this one was on. A shortcut that
        // names a tab still wins.
        val tabPrefs = remember { context.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE) }
        var tab by rememberSaveable {
            mutableStateOf(
                startTab?.let { k -> Tab.entries.firstOrNull { it.key == k } }
                    ?: Tab.entries.firstOrNull { it.key == tabPrefs.getString("tab", null) }
                    ?: Tab.ALARMS,
            )
        }
        androidx.compose.runtime.LaunchedEffect(tab) { tabPrefs.edit().putString("tab", tab.key).apply() }
        var editing by remember { mutableStateOf<Alarm?>(null) }
        var bedtime by remember { mutableStateOf(false) }
        // Bumped whenever the bedtime schedule or its card's prompt changes, so the card re-reads.
        var bedtimeTick by remember { mutableIntStateOf(0) }
        androidx.compose.runtime.LaunchedEffect(app.materialclock.ui.LaunchRequest.newAlarm) {
            if (app.materialclock.ui.LaunchRequest.newAlarm) {
                editing = vm.blankAlarm()
                app.materialclock.ui.LaunchRequest.newAlarm = false
            }
        }
        var showSettings by remember { mutableStateOf(false) }
        var showLanguages by remember { mutableStateOf(false) }
        var addingCity by remember { mutableStateOf(false) }
        var addingTimer by remember { mutableStateOf(false) }
        val hasTimers = vm.timers.collectAsStateWithLifecycle().value.isNotEmpty()
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val createBackup = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) scope.launch {
                try {
                    val content = vm.createBackup()
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: throw IOException()
                        output.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                    }
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_created))
                } catch (error: IOException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_write_error))
                } catch (error: SecurityException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_write_denied))
                } catch (error: IllegalArgumentException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_location_invalid))
                } catch (error: IllegalStateException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_data_error))
                }
            }
        }
        val openBackup = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) scope.launch {
                try {
                    val content = withContext(Dispatchers.IO) { readBackup(context, uri) }
                    vm.restoreBackup(content)
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_restored))
                } catch (error: IOException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_read_error))
                } catch (error: SecurityException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_read_denied))
                } catch (error: org.json.JSONException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_invalid))
                } catch (error: IllegalArgumentException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_invalid))
                } catch (error: java.time.DateTimeException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_timezone_invalid))
                } catch (error: IllegalStateException) {
                    snackbar.showSnackbar(context.getString(app.materialclock.R.string.backup_data_error))
                }
            }
        }

        // Asked once, on first composition. Denying it costs the notifications and nothing else.
        // The alarm still rings, because the ringer is a foreground service and audio, not a post.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(Unit) { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }

        androidx.compose.runtime.SideEffect { app.materialclock.CurrentTab.name = tab.name }

        // Tracks how far the page has scrolled under the top bar, for the fade behind it. A page
        // with nothing to scroll never moves it, so it never gets a fade.
        val barScroll = TopAppBarDefaults.pinnedScrollBehavior()
        // Another tab starts at the top, so it must not inherit the last tab's fade.
        LaunchedEffect(tab) { barScroll.state.contentOffset = 0f }
        val fadeInPx = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }

        Scaffold(
            modifier = Modifier.fillMaxSize().nestedScroll(barScroll.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopFade(amount = { (-barScroll.state.contentOffset / fadeInPx).coerceIn(0f, 1f) }) {
                TopAppBar(
                    title = {
                        val interaction = remember { MutableInteractionSource() }
                        Text(
                            stringResource(tab.labelRes),
                            style = MaterialTheme.typography.headlineSmall,
                            // No indication: the point is that it does not announce itself.
                            modifier = Modifier.clickable(
                                interactionSource = interaction,
                                indication = null,
    
                                onClickLabel = stringResource(app.materialclock.R.string.action_open_settings),
                            ) { showSettings = true },
                        )
                    },
                    actions = {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        var menu by remember { mutableStateOf(false) }
                        var converter by remember { mutableStateOf(false) }
                        var editor by remember { mutableStateOf(false) }
                        var sleepTimer by remember { mutableStateOf(false) }
                        var deskMode by remember { mutableStateOf(false) }
                        var routine by remember { mutableStateOf(false) }
                        fun item(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, run: () -> Unit): @androidx.compose.runtime.Composable () -> Unit = {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(label) },
                                leadingIcon = { androidx.compose.material3.Icon(icon, contentDescription = null) },
                                onClick = { menu = false; run() },
                            )
                        }
                        androidx.compose.material3.IconButton(shapes = androidx.compose.material3.IconButtonDefaults.shapes(), onClick = { menu = true }) {
                            androidx.compose.material3.Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(app.materialclock.R.string.action_more))
                        }
                        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)) {
                            item(context.getString(app.materialclock.R.string.menu_float_clock), Icons.Outlined.PictureInPictureAlt) {
                                generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<app.materialclock.MainActivity>().firstOrNull()?.enterFloating()
                            }()
                            if (tab == Tab.ALARMS) item(context.getString(app.materialclock.R.string.menu_bedtime), Icons.Outlined.Bedtime) { bedtime = true }()
                            item(context.getString(app.materialclock.R.string.menu_desk_mode), Icons.Outlined.DesktopWindows) { deskMode = true }()
                            if (tab == Tab.TIMERS) item(context.getString(app.materialclock.R.string.menu_routine), Icons.Outlined.Repeat) { routine = true }()
                            if (tab == Tab.TIMERS) item(context.getString(app.materialclock.R.string.menu_sleep_timer), Icons.Outlined.Bedtime) { sleepTimer = true }()
                            if (tab == Tab.WORLD) item(context.getString(app.materialclock.R.string.menu_convert_timezone), Icons.Outlined.Public) { converter = true }()
                            if (tab == Tab.ALARMS || tab == Tab.WORLD) item(context.getString(app.materialclock.R.string.menu_edit_sort), Icons.Outlined.Edit) { editor = true }()
                            // Hidden: hold Settings for five seconds to get the language picker.
                            // A tap still opens Settings as usual; a hold that long swallows the tap.
                            var languageHeld by remember { mutableStateOf(false) }
                            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(context.getString(app.materialclock.R.string.menu_settings)) },
                                leadingIcon = { androidx.compose.material3.Icon(Icons.Outlined.Settings, contentDescription = null) },
                                onClick = {
                                    if (languageHeld) {
                                        languageHeld = false
                                    } else {
                                        menu = false
                                        showSettings = true
                                    }
                                },
                                modifier = Modifier.pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        var released = false
                                        withTimeoutOrNull(5000L) {
                                            waitForUpOrCancellation()
                                            released = true
                                        }
                                        if (!released) {
                                            languageHeld = true
                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                            menu = false
                                            showLanguages = true
                                        }
                                    }
                                },
                            )
                        }
                        if (editor && tab == Tab.ALARMS) {
                            val alarms by vm.alarms.collectAsStateWithLifecycle()
                            ListEditor(context.getString(app.materialclock.R.string.edit_alarms), alarms.map { "${it.time}  ${it.label}" to it.time.toSecondOfDay() }, { editor = false }) { order ->
                                vm.editAlarms(order.map { alarms[it].id })
                            }
                        }
                        if (editor && tab == Tab.WORLD) {
                            val list by vm.cities.collectAsStateWithLifecycle()
                            val now = java.time.Instant.now()
                            ListEditor(context.getString(app.materialclock.R.string.edit_cities), list.map { it.city to it.zone.rules.getOffset(now).totalSeconds }, { editor = false }) { order ->
                                vm.editCities(order.map { list[it] })
                            }
                        }
                        if (sleepTimer) app.materialclock.ui.sheets.SleepTimerDialog { sleepTimer = false }
                        if (deskMode) app.materialclock.ui.sheets.DeskMode { deskMode = false }
                        if (bedtime) {
                            app.materialclock.ui.sheets.BedtimeSheet(
                                onDismiss = { bedtime = false; bedtimeTick++ },
                                onApply = { e, b, w, bl, wl ->
                                    vm.setBedtime(e, b, w, bl, wl)
                                    bedtimeTick++
                                },
                            )
                        }
                        if (routine) {
                            app.materialclock.ui.sheets.RoutineDialog(
                                onDismiss = { routine = false },
                                onStart = { f, b, r -> vm.startRoutine(f, b, r) },
                            )
                        }
                        if (converter) {
                            val cities by vm.cities.collectAsStateWithLifecycle()
                            ZoneConverter(cities) { converter = false }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        // The bar itself stays clear when scrolled; TopFade does the darkening.
                        scrolledContainerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    scrollBehavior = barScroll,
                )
                }
            },
        ) { padding ->
            // Keep the bars' insets but let each screen own its horizontal margin, so a grid
            // and a full-bleed dial can differ without fighting the Scaffold.
            //
            // The dock floats over the content rather than displacing it, so the space it occupies
            // has to be reserved here by hand; otherwise the last alarm tile sits under the pill.
            val ld = LocalLayoutDirection.current
            // On its side + is beside the bar, so nothing has to be kept free above it.
            val underDock = padding.calculateBottomPadding() +
                if (isLandscapeLayout()) DOCK_HEIGHT + DOCK_CLEARANCE + 8.dp else DOCK_RESERVE
            val body = PaddingValues(
                start = padding.calculateStartPadding(ld) + 16.dp,
                end = padding.calculateEndPadding(ld) + 16.dp,
                top = padding.calculateTopPadding(),
                bottom = underDock,
            )
            // The sides matter when the phone is on its side: the camera cut-out is on one edge and
            // a three-button navigation bar on the other, and content must stay out from under both.
            val edgeToEdge = PaddingValues(
                start = padding.calculateStartPadding(ld),
                end = padding.calculateEndPadding(ld),
                top = padding.calculateTopPadding(),
                bottom = underDock,
            )

          Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    // Trượt ngang như lật ảnh: sang tab bên phải thì nội dung mới vào từ phải
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    val move = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.85f, stiffness = 380f)
                    (slideInHorizontally(move) { it * dir } + fadeIn(spring(stiffness = 380f))) togetherWith
                        (slideOutHorizontally(move) { -it * dir / 3 } + fadeOut(spring(stiffness = 380f)))
                },
                label = "tab",
            ) { current ->
                when (current) {
                    Tab.ALARMS -> {
                        val alarms by vm.alarms.collectAsStateWithLifecycle()
                        AlarmsScreen(
                            alarms = alarms,
                            weekStart = settings.alarms.weekStart,
                            onToggle = vm::toggleAlarm,
                            onEdit = { editing = it },
                            onSkip = { vm.toggleSkipNext(it) },
                            contentPadding = body,
                            header = {
                              androidx.compose.foundation.layout.Column {
                                app.materialclock.ui.sheets.ReliabilityCard()
                                app.materialclock.ui.sheets.BedtimeCard(
                                    version = bedtimeTick,
                                    onOpen = { bedtime = true },
                                    onDismissPrompt = {
                                        context.getSharedPreferences("bedtime", android.content.Context.MODE_PRIVATE)
                                            .edit().putBoolean("promptDismissed", true).apply()
                                        bedtimeTick++
                                    },
                                )
                              }
                            },
                        )
                    }

                    Tab.WORLD -> {
                        val cities by vm.cities.collectAsStateWithLifecycle()
                        val now by rememberWallTicker()
                        WorldClockScreen(
                            cities = cities,
                            home = homeZone,
                            nowUtcMillis = now,
                            settings = settings.world,
                            // Swiping a city away is instant and undoable, rather than instant and
                            // final or safe and nagging. The snackbar is the spec's own mitigation
                            // for a destructive swipe, and it costs one tap instead of one per
                            // deletion the way a confirmation dialog did.
                            onRemove = { city ->
                                vm.removeCity(city.zone)
                                scope.launch {
                                    val r = snackbar.showSnackbar(
                                        message = context.getString(app.materialclock.R.string.city_deleted, city.city),
                                        actionLabel = context.getString(app.materialclock.R.string.undo),
                                        // Short, explicitly. With an action label the default is
                                        // Indefinite, which leaves a bar you have to dismiss by
                                        // hand sitting over the list after every swipe, and the
                                        // separate dismiss affordance it needs then crowds the
                                        // action itself. An undo that expires is the normal one.
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (r == SnackbarResult.ActionPerformed) vm.addCity(city)
                                }
                            },
                            contentPadding = edgeToEdge,
                        )
                    }

                    Tab.TIMERS -> {
                        val timers by vm.timers.collectAsStateWithLifecycle()
                        // Only tick while something is counting.
                        val now by rememberElapsedTicker(
                            active = timers.any {
                                it.state == app.materialclock.core.TimerState.RUNNING ||
                                    it.state == app.materialclock.core.TimerState.FINISHED
                            },
                        )
                        TimersScreen(
                            timers = timers,
                            draft = vm.draftDuration,
                            nowElapsedMillis = now,
                            adding = addingTimer,
                            onDismissAdd = { addingTimer = false },
                            onDigit = vm::pressDigit,
                            onBackspace = vm::backspace,
                            onWind = vm::windToMinutes,
                            onStart = { vm.startTimer() },
                            onToggle = { vm.toggleTimer(it) },
                            onAddMinute = { vm.addTimerMinute(it) },
                            onReset = { vm.resetTimer(it) },
                            onDelete = { vm.deleteTimer(it) },
                            onRename = { id, name -> vm.renameTimer(id, name) },
                            onDigitLimit = vm::setDigitLimit,
                            contentPadding = edgeToEdge,
                        )
                    }

                    Tab.STOPWATCH -> {
                        val sw by vm.stopwatch.collectAsStateWithLifecycle()
                        val now by rememberElapsedTicker(active = sw.running)
                        StopwatchScreen(
                            stopwatch = sw,
                            nowElapsedMillis = now,
                            onToggle = { vm.toggleStopwatch() },
                            onLap = { vm.lap() },
                            onReset = { vm.resetStopwatch() },
                            contentPadding = edgeToEdge,
                        )
                    }
                }
            }

            ClockDock(
                destinations = Tab.entries,
                selected = tab,
                onSelect = { tab = it },
                // With no timer the keypad is already on screen, and Stopwatch has nothing to add.
                showAdd = tab == Tab.ALARMS || tab == Tab.WORLD || (tab == Tab.TIMERS && hasTimers),
                addLabel = stringResource(
                    when (tab) {
                        Tab.WORLD -> app.materialclock.R.string.action_add_city
                        Tab.TIMERS -> app.materialclock.R.string.add
                        else -> app.materialclock.R.string.action_add_alarm
                    },
                ),
                onAdd = {
                    when (tab) {
                        Tab.WORLD -> addingCity = true
                        Tab.TIMERS -> addingTimer = true
                        else -> editing = vm.blankAlarm()
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // Bottom for the gesture bar or buttons, and the sides for a navigation bar or
                    // a camera cut-out that is on the left or right in landscape.
                    .windowInsetsPadding(
                        WindowInsets.systemBars.union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    )
                    .padding(bottom = DOCK_CLEARANCE),
            )
          }
        }

        editing?.let { draft ->
            AlarmEditSheet(
                initial = draft,
                weekStart = settings.alarms.weekStart,
                onDismiss = { editing = null },
                onSave = { vm.saveAlarm(it) },
                onDelete = if (draft.id == 0L) null else ({ id -> vm.deleteAlarm(id) }),
            )
        }

        if (addingCity) {
            val cities by vm.cities.collectAsStateWithLifecycle()
            val now by rememberWallTicker(60_000L)
            AddCitySheet(
                existing = cities,
                nowUtcMillis = now,
                onAdd = vm::addCity,
                onDismiss = { addingCity = false },
            )
        }

        if (showLanguages) {
            LanguageDialog(onDismiss = { showLanguages = false })
        }

        if (showSettings) {
            AllSettingsSheet(
                settings = settings,
                onChange = vm::updateSettings,
                onBackupExportRequested = { createBackup.launch(
                    context.getString(app.materialclock.R.string.app_name)
                        .replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
                        .ifBlank { "Clock" } + "-backup.json"
                ) },
                onBackupRestoreRequested = {
                    openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
                onDismiss = { showSettings = false },
            )
        }
    }
}

private fun readBackup(context: android.content.Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException()
    val output = ByteArrayOutputStream()
    input.use { stream ->
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            if (total > 1_048_576) throw IOException(context.getString(app.materialclock.R.string.backup_too_large))
            output.write(buffer, 0, count)
        }
    }
    return output.toString(Charsets.UTF_8.name())
}

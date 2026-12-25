package app.today.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.today.launcher.R
import app.today.launcher.data.AppItem
import app.today.launcher.data.Place
import app.today.launcher.data.filterByLabel

@Composable
private fun SearchField(value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier, onSubmit: () -> Unit) =
    Row(
        modifier.fillMaxWidth().height(54.dp).sunken(CircleShape, wide = true).padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(R.drawable.ic_search, null, 20.dp, color = Muted)
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value, onChange, Modifier.weight(1f).semantics { contentDescription = hint },
            textStyle = TextStyle(Ink, 17.sp, FontWeight.Medium, fontFamily = Urbanist),
            singleLine = true,
            cursorBrush = SolidColor(Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            decorationBox = { field ->
                Box { if (value.isEmpty()) Label(hint, 17f, color = Muted); field() }
            },
        )
        if (value.isNotEmpty()) {
            val clear = stringResource(R.string.clear)
            Box(
                Modifier.size(48.dp).press { onChange("") }.clearAndSetSemantics { contentDescription = clear },
                Alignment.Center,
            ) {
                Label("×", 24f, color = Muted)
            }
        }
    }

@Composable
fun DrawerScreen(apps: List<AppItem>, onLaunch: (AppItem) -> Unit, onMenu: (AppItem) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, query) { filterByLabel(apps, query) { it.searchLabel } }
    val list = rememberLazyListState()
    val focus = LocalFocusManager.current
    LaunchedEffect(query) { list.scrollToItem(0) }
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) focus.clearFocus() }

    // Tažení dolů na začátku seznamu zavře přehled.
    val close by rememberUpdatedState(onClose)
    val threshold = with(LocalDensity.current) { 90.dp.toPx() }
    val pullToClose = remember(threshold) {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    pulled = if (available.y > 0) pulled + available.y else 0f
                    if (pulled > threshold) { pulled = 0f; close() }
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { pulled = 0f; return Velocity.Zero }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Surface).windowInsetsPadding(WindowInsets.safeDrawing).nestedScroll(pullToClose),
    ) {
        SearchField(
            query, stringResource(R.string.search_apps), { query = it },
            Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 10.dp),
        ) { shown.firstOrNull()?.let(onLaunch) }
        if (shown.isEmpty() && query.isNotBlank()) {
            Label(stringResource(R.string.no_apps), 26f, Modifier.padding(32.dp), Thin)
        }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            itemsIndexed(shown, key = { _, app -> app.key }) { i, app ->
                val letter = app.searchLabel.initial()
                val first = query.isBlank() && (i == 0 || shown[i - 1].searchLabel.initial() != letter)
                Row(
                    Modifier.fillMaxWidth().press(onLongClick = { onMenu(app) }) { onLaunch(app) }.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Label(if (first) letter else "", 24f, Modifier.width(38.dp), Thin)
                    Image(app.icon, null, Modifier.size(42.dp))
                    Label(app.label, 17f, Modifier.padding(start = 18.dp), FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun String.initial() = firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "#"

/** Nabídka po podržení aplikace. */
@Composable
fun AppMenu(
    app: AppItem, pinned: Boolean, canUninstall: Boolean,
    onPin: () -> Unit, onInfo: () -> Unit, onUninstall: () -> Unit, onDismiss: () -> Unit,
) = Box(
    Modifier.fillMaxSize().background(Surface.copy(alpha = 0.75f))
        .clickable(null, null, onClick = onDismiss),
    Alignment.BottomCenter,
) {
    Column(
        Modifier
            .navigationBarsPadding()
            .padding(24.dp)
            .fillMaxWidth()
            .raised(RoundedCornerShape(30.dp), 10.dp)
            .clickable(null, null) {}
            .padding(vertical = 14.dp),
    ) {
        Row(Modifier.padding(horizontal = 22.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(app.icon, null, Modifier.size(42.dp))
            Label(app.label, 20f, Modifier.padding(start = 16.dp), FontWeight.Bold)
        }
        MenuRow(stringResource(if (pinned) R.string.unpin else R.string.pin), onPin)
        MenuRow(stringResource(R.string.app_info), onInfo)
        if (canUninstall) MenuRow(stringResource(R.string.uninstall), onUninstall)
    }
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit) =
    Label(text, 17f, Modifier.fillMaxWidth().press(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp))

data class SettingsState(
    val isDefault: Boolean = false,
    /** null = varianta bez přístupu k oznámením, volba se nezobrazí. */
    val hasListener: Boolean? = null,
    val showStatusBar: Boolean = false,
    val followLocation: Boolean = false,
    val place: Place? = null,
    val results: List<Place> = emptyList(),
    val message: Int? = null,
)

interface SettingsActions {
    fun chooseLauncher() {}
    fun openListenerSettings() {}
    fun openAppInfo() {}
    fun toggleStatusBar() {}
    fun useLocation() {}
    fun searchCity(query: String) {}
    fun choose(place: Place) {}
}

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    var query by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    Column(
        Modifier.fillMaxSize().background(Surface).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Label(stringResource(R.string.settings), 34f, Modifier.padding(bottom = 4.dp), Thin)

        Option(
            stringResource(R.string.default_launcher),
            stringResource(if (state.isDefault) R.string.default_launcher_on else R.string.default_launcher_off),
            state.isDefault, actions::chooseLauncher,
        )
        state.hasListener?.let { allowed ->
            Option(
                stringResource(R.string.notification_access),
                stringResource(if (allowed) R.string.notification_access_on else R.string.notification_access_off),
                allowed, actions::openListenerSettings,
            )
        }
        if (state.hasListener == false) {
            Label(
                stringResource(R.string.restricted_hint), 13.5f,
                Modifier.press { actions.openAppInfo() }.padding(horizontal = 22.dp), color = Muted, maxLines = 4,
            )
        }
        Option(
            stringResource(R.string.status_bar),
            stringResource(if (state.showStatusBar) R.string.status_bar_on else R.string.status_bar_off),
            state.showStatusBar, actions::toggleStatusBar,
        )

        Label(
            stringResource(R.string.weather_city), 20f, Modifier.padding(start = 4.dp, top = 12.dp), FontWeight.Bold,
        )
        Option(
            stringResource(R.string.use_location),
            if (state.followLocation) stringResource(R.string.use_location_on) else state.place?.name.orEmpty(),
            state.followLocation, actions::useLocation,
        )
        SearchField(query, stringResource(R.string.search_city), { query = it }, Modifier) {
            focus.clearFocus()
            if (query.isNotBlank()) actions.searchCity(query)
        }
        state.message?.let { Label(stringResource(it), 15f, Modifier.padding(horizontal = 22.dp), color = Accent) }
        state.results.forEach { place ->
            Column(
                Modifier.fillMaxWidth().press { query = ""; actions.choose(place) }.padding(horizontal = 22.dp, vertical = 6.dp),
            ) {
                Label(place.name, 17f, weight = FontWeight.SemiBold)
                if (place.region.isNotEmpty()) Label(place.region, 13.5f, color = Muted)
            }
        }
        Label(stringResource(R.string.weather_source), 12.5f, Modifier.padding(start = 4.dp, top = 8.dp), color = Muted)
    }
}

@Composable
private fun Option(title: String, detail: String, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().press(onClick = onClick).raised(RoundedCornerShape(26.dp), 6.dp)
        .padding(horizontal = 22.dp, vertical = 15.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Label(title, 17f, weight = FontWeight.Bold)
        if (detail.isNotEmpty()) Label(detail, 13.5f, color = Muted, maxLines = 2)
    }
    Box(Modifier.size(22.dp).sunken(CircleShape), Alignment.Center) {
        Box(Modifier.size(10.dp).background(if (on) Accent else Color.Transparent, CircleShape))
    }
}

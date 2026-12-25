package app.today.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.telecom.TelecomManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

class Apps(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val icons = ConcurrentHashMap<String, ImageBitmap>()

    /** Seznam aplikací včetně pracovního profilu; po instalaci či odebrání se pošle znovu. */
    val all: Flow<List<AppItem>> = callbackFlow {
        fun changed(packages: Iterable<String>) {
            packages.forEach { name -> icons.keys.removeAll { it.startsWith("$name/") } }
            trySend(Unit)
        }
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(name: String, user: UserHandle) = changed(listOf(name))
            override fun onPackageChanged(name: String, user: UserHandle) = changed(listOf(name))
            override fun onPackageRemoved(name: String, user: UserHandle) = changed(listOf(name))
            override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) =
                changed(names.asList())
            override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) =
                changed(names.asList())
        }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        trySend(Unit)
        awaitClose { launcherApps.unregisterCallback(callback) }
    }.conflate().map { load() }.flowOn(Dispatchers.IO)

    private fun load(): List<AppItem> {
        return users.userProfiles
            .flatMap { launcherApps.getActivityList(null, it) }
            .filter { it.componentName.packageName != context.packageName }
            .map(::toItem)
            // Bez národního řazení: Chrome má být pod C, ne až za H.
            .sortedBy { it.searchLabel }
    }

    private fun toItem(info: LauncherActivityInfo): AppItem {
        val key = "${info.componentName.flattenToString()}#${users.getSerialNumberForUser(info.user)}"
        val icon = icons.getOrPut(key) {
            val round = roundIcon(info.getIcon(0), (56 * context.resources.displayMetrics.density).toInt())
            // Pracovní profil dostane systémový odznak.
            val badged = context.packageManager.getUserBadgedIcon(
                round.toDrawable(context.resources), info.user,
            )
            if (badged is android.graphics.drawable.BitmapDrawable && badged.bitmap === round) round.asImageBitmap()
            else createBitmap(round.width, round.height).also {
                badged.setBounds(0, 0, it.width, it.height)
                badged.draw(Canvas(it))
            }.asImageBitmap()
        }
        return AppItem(key, info.label.toString(), info.componentName, info.user, icon)
    }

    fun launch(app: AppItem) = launcherApps.startMainActivity(app.component, app.user, null, null)

    fun showInfo(app: AppItem) = launcherApps.startAppDetailsActivity(app.component, app.user, null, null)

    /** Výchozí telefon, fotoaparát a prohlížeč pro první spuštění. */
    fun defaultFavorites(apps: List<AppItem>): List<String> {
        val pm = context.packageManager
        fun handler(intent: Intent) = intent.resolveActivity(pm)?.packageName
        return listOfNotNull(
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            handler(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            handler(Intent(Intent.ACTION_VIEW, "https://example.com".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)),
        ).distinct().mapNotNull { name -> apps.firstOrNull { it.component.packageName == name }?.key }
    }
}

/** Sjednotí ikony na kruh: adaptivní vyplní celý, staré se zmenší na bílý podklad. */
internal fun roundIcon(drawable: Drawable, size: Int): Bitmap {
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val half = size / 2f
    if (drawable is AdaptiveIconDrawable) {
        val layer = createBitmap(size, size)
        // Vrstvy adaptivní ikony mají 108 dp, viditelných je prostředních 72 dp.
        val bleed = size / 4
        Canvas(layer).let { c ->
            listOfNotNull(drawable.background, drawable.foreground).forEach {
                it.setBounds(-bleed, -bleed, size + bleed, size + bleed)
                it.draw(c)
            }
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.BitmapShader(
            layer, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(half, half, half, paint)
    } else {
        canvas.drawCircle(half, half, half, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.clipPath(Path().apply { addCircle(half, half, half, Path.Direction.CW) })
        val inset = (size * 0.16f).toInt()
        drawable.setBounds(inset, inset, size - inset, size - inset)
        drawable.draw(canvas)
    }
    return bitmap
}

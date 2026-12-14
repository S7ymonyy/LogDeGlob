package pl.getdatrip

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb

internal fun hasNetwork(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

open class PassportWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        drawWidget(context, AppState.get(context), manager, ids, this is WishlistWidget)
    }
}
class WishlistWidget : PassportWidget()

internal fun refreshTravelWidgets(context: Context, state: AppState) {
    runCatching {
        val manager = AppWidgetManager.getInstance(context)
        listOf(PassportWidget::class.java, WishlistWidget::class.java).forEach { kind ->
            drawWidget(context, state, manager, manager.getAppWidgetIds(ComponentName(context,kind)),kind == WishlistWidget::class.java)
        }
    }
}

private fun drawWidget(context: Context, state: AppState, manager: AppWidgetManager, ids: IntArray, plans: Boolean) {
    if (ids.isEmpty()) return
    val intent = Intent(context, MainActivity::class.java).setAction(if (plans) "pl.getdatrip.PLANS" else "pl.getdatrip.BOOK")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val action = PendingIntent.getActivity(context, if (plans) 2 else 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    AppTranslations.initialize(context.assets)
    fun labelText(pl: String, en: String): String = when (state.language) {
        AppLanguage.Polish -> pl
        AppLanguage.English -> en
        else -> AppTranslations.translate(state.language.code, en)
    }
    val label = if (plans) labelText("Chcę odwiedzić","Wishlist") else labelText("Paszport","Passport")
    val line = if (plans) state.wishlist.firstOrNull()?.name ?: labelText("Dodaj cel","Add a place")
        else "${state.discoveredCount} · " + labelText("Miejsca","Places")
    val detail = if (plans) "${state.wishlist.size} · " + labelText("W planach","Planned")
        else "${TravelStats(state.verified, state.journal.visits, localDay()).xp} XP  ·  ${state.pointBalance} " + labelText("pkt","pts")
    val view = RemoteViews(context.packageName, R.layout.travel_widget)
    view.setOnClickPendingIntent(R.id.travel_widget, action)
    view.setTextViewText(R.id.widget_caption, "LogDeGlobe   /   $label")
    view.setTextColor(R.id.widget_caption, state.accent.color.toArgb())
    view.setTextViewText(R.id.widget_value, line)
    view.setTextViewText(R.id.widget_detail, detail)
    manager.updateAppWidget(ids, view)
}

package io.github.srejitk.elio.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.github.srejitk.elio.MainActivity
import io.github.srejitk.elio.engine.Activity as ElioActivity

/** No-UI hop between a widget button and the app: records the tap in [PendingWidgetAction], opens MainActivity, finishes. */
class WidgetActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = when (intent.getStringExtra(EXTRA_TYPE)) {
            TYPE_COFFEE -> WidgetAction.Coffee
            TYPE_START -> intent.getStringExtra(EXTRA_ACTIVITY)
                ?.let { n -> runCatching { ElioActivity.valueOf(n) }.getOrNull() }
                ?.takeIf { it != ElioActivity.EVERYDAY }
                ?.let { WidgetAction.Start(it) }
            else -> null
        }
        if (action != null) PendingWidgetAction.set(action, System.currentTimeMillis())
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    companion object {
        const val EXTRA_TYPE = "type"
        const val EXTRA_ACTIVITY = "activity"
        const val TYPE_COFFEE = "coffee"
        const val TYPE_START = "start"

        fun coffee(context: android.content.Context) =
            Intent(context, WidgetActionActivity::class.java).putExtra(EXTRA_TYPE, TYPE_COFFEE)

        fun start(context: android.content.Context, a: ElioActivity) =
            Intent(context, WidgetActionActivity::class.java).putExtra(EXTRA_TYPE, TYPE_START).putExtra(EXTRA_ACTIVITY, a.name)
    }
}

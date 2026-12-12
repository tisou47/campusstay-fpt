package bid.campusstay.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The channel Firebase makes by itself has an English name and never shows over other apps.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("campusstay", "Thông báo KTX", NotificationManager.IMPORTANCE_HIGH),
            )
        }
    }

    /** lib/push.dart asks for this at logout. */
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "campusstay/notifications").setMethodCallHandler { call, result ->
            if (call.method == "clear") {
                getSystemService(NotificationManager::class.java).cancelAll()
                result.success(null)
            } else {
                result.notImplemented()
            }
        }
    }
}

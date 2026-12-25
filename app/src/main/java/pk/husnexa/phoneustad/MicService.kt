package pk.husnexa.phoneustad

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build

/** Android needs this to allow the microphone while WhatsApp is in front. Its notice stays until Stop. */
class MicService : Service() {
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("rec", Lang.of(this).getString(R.string.rec_note), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "rec").setSmallIcon(R.drawable.ic_fg).setOngoing(true)
            .setContentTitle(Lang.of(this).getString(R.string.rec_note))
            .setContentIntent(open).build()
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(1, n)
        } catch (_: Exception) { stopSelf() }
        return START_NOT_STICKY
    }
    companion object {
        /** The app is in front when this is called, so a plain start is enough and a refusal cannot crash it. */
        fun start(c: Context) { try { c.startService(Intent(c, MicService::class.java)) } catch (_: IllegalStateException) {} }
        fun stop(c: Context) { c.stopService(Intent(c, MicService::class.java)) }
    }
}

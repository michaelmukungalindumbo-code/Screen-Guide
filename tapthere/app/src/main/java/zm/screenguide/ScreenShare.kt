package zm.screenguide

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

// v0.178 (the owner's tablet, 29 Dec: "I thought you said photos"): only Android 11 and later let ScreenGuide take a picture of the screen itself.
// Older phones have Android's own screen sharing: the phone asks "Start now?", shows its sign at the top while it runs, and the person can stop it
// there too. Only for live help, only when they chose "Show my screen". What it sees stays on the phone: a picture goes to the helper only through
// GuideService.livePicture, with every check and all the paint of the other way.
object ScreenShare {
    @Volatile internal var force = false                     // LiveGuideTest: the old way on GitHub's phone (Android 11)
    fun needed() = Build.VERSION.SDK_INT < 30 || force
    @Volatile private var service: ShareService? = null
    @Volatile private var held: Image? = null                // the newest picture of the screen; the one before is let go at once
    private var projection: MediaProjection? = null; private var display: VirtualDisplay? = null; private var reader: ImageReader? = null; private var thread: HandlerThread? = null
    private var w = 0; private var h = 0
    val on: Boolean get() = projection != null
    // How long the newest picture may still be on its way after the screen was checked
    const val SETTLE_MS = 160L

    fun ask(c: Context): Intent = (c.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).createScreenCaptureIntent()
    fun start(c: Context, code: Int, data: Intent) =
        ContextCompat.startForegroundService(c, Intent(c, ShareService::class.java).putExtra("code", code).putExtra("data", data))

    @Synchronized internal fun begin(s: ShareService, code: Int, data: Intent) {
        stop(); service = s
        val p = (s.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).getMediaProjection(code, data) ?: throw IllegalStateException("no screen")
        val t = HandlerThread("share").also { it.start() }; thread = t
        p.registerCallback(object : MediaProjection.Callback() { override fun onStop() { if (projection === p) { stop(); Live.pictures = false } } }, Handler(t.looper))   // stopped at the top of the phone: the words, from now on
        projection = p; show(s)
    }
    private fun size(c: Context): Pair<Int, Int> { val d = DisplayMetrics(); @Suppress("DEPRECATION") (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(d)
        return LiveShot.WIDTH to LiveShot.tall(d.widthPixels, d.heightPixels) }
    private fun show(c: Context) {
        val (nw, nh) = size(c); w = nw; h = nh
        val r = ImageReader.newInstance(nw, nh, PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ from ->
            synchronized(this) { if (from === reader) try { from.acquireLatestImage()?.let { held?.close(); held = it } } catch (_: Exception) { } }
        }, Handler(thread!!.looper))
        held?.close(); held = null; val old = reader; reader = r; val d = display
        if (d == null) display = projection?.createVirtualDisplay("${App.name} live help", nw, nh, c.resources.displayMetrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null)
        else { d.resize(nw, nh, c.resources.displayMetrics.densityDpi); d.surface = r.surface }
        old?.close()
    }
    // The screen as it is now; null: none yet (the phone was just turned round, or sharing has only begun)
    fun bitmap(): Bitmap? {
        val s = service ?: return null
        Thread.sleep(SETTLE_MS)
        synchronized(this) {
            if (projection == null) return null
            if (size(s) != w to h) { show(s); return null }
            val i = held ?: return null
            return try {
                val p = i.planes[0]; val wide = p.rowStride / p.pixelStride
                val b = Bitmap.createBitmap(wide, i.height, Bitmap.Config.ARGB_8888); p.buffer.rewind(); b.copyPixelsFromBuffer(p.buffer)
                if (wide == i.width) b else Bitmap.createBitmap(b, 0, 0, i.width, i.height)
            } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
        }
    }
    @Synchronized fun stop() {
        val p = projection; projection = null
        try { display?.release() } catch (_: Exception) {}; display = null
        try { held?.close() } catch (_: Exception) {}; held = null
        try { reader?.close() } catch (_: Exception) {}; reader = null
        try { p?.stop() } catch (_: Exception) {}
        thread?.quitSafely(); thread = null
        val s = service; service = null; s?.end()
    }
}

// Android wants a sign in the notifications while a screen is shared; tapping it opens ScreenGuide, where it can be stopped
class ShareService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Live help", NotificationManager.IMPORTANCE_LOW).apply { description = "While your helper can see your screen" })
        val open = PendingIntent.getActivity(this, ID, Intent(this, App.home).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(App.name).setContentText(LiveShot.SHARING).setContentIntent(open).setOngoing(true).build()
        @Suppress("DEPRECATION") val data = i?.getParcelableExtra<Intent>("data")
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(ID, n)
            ScreenShare.begin(this, i?.getIntExtra("code", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED, data ?: throw IllegalStateException("not agreed"))
        } catch (_: Exception) { Live.pictures = false; ScreenShare.stop(); end() }   // this phone cannot: the words
        return START_NOT_STICKY
    }
    internal fun end() { @Suppress("DEPRECATION") stopForeground(true); stopSelf() }
    override fun onDestroy() { super.onDestroy(); ScreenShare.stop() }
    companion object { private const val CHANNEL = "live"; private const val ID = 4200 }
}

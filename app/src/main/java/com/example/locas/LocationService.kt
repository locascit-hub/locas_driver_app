package com.example.locas
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import android.app.Notification
import android.app.NotificationChannel
import androidx.core.app.NotificationCompat
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.google.android.gms.location.*
import org.greenrobot.eventbus.EventBus
import kotlinx.coroutines.*
import okhttp3.*
import org.json.JSONObject
import java.io.IOException

class LocationService : Service() {

    companion object {
        var term = "ok"
        const val CHANNEL_ID = "12345"
        const val NOTIFICATION_ID = 12345
        var intentStr = ""
        var busNo = 0
        var minint = 5000L
        var renderLink = ""
        var workerUrl= ""
        var isRunning = false
        var startedAt: Long = 0L
        var location: Location? = null
        var timerMinutes = 0
        var mobno = ""
        var firstLoc = true
    }

    // Replace your local worker dev URL or internal IP as needed
    private val cloudFlareUrl = "https://citlocastransportbackend.ezhilsrikanthm-csbs2022.workers.dev"

    private var fusedLocationProviderClient: FusedLocationProviderClient? = null
    private var locationCallback: LocationCallback? = null
    private var locationRequest: LocationRequest? = null
    private var notificationManager: NotificationManager? = null

    private val client = OkHttpClient()

    override fun onCreate() {
        super.onCreate()
        fusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(this)
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val notificationChannel =
                NotificationChannel(CHANNEL_ID, "locations", NotificationManager.IMPORTANCE_LOW)
            notificationManager?.createNotificationChannel(notificationChannel)
        }
    }

    @Suppress("MissingPermission")
    private fun createLocationRequest() {
        try {
            fusedLocationProviderClient?.requestLocationUpdates(
                locationRequest!!, locationCallback!!, null
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun removeLocationUpdates() {
        locationCallback?.let {
            fusedLocationProviderClient?.removeLocationUpdates(it)
        }

        // Send final "bus_stopped" event
        sendBusUpdate(
            event = "bus_stopped",
            lat = location?.latitude,
            long = location?.longitude
        )
    }

    private fun checkTimerAndStopIfNeeded(): Boolean {
        val elapsed = System.currentTimeMillis() - startedAt
        val limit = timerMinutes * 60 * 1000L
        return if (elapsed >= limit) {
            stopSelf()
            term = "Stop"
            EventBus.getDefault().postSticky(
                LocationEvent(
                    latitude = location?.latitude,
                    longitude = location?.longitude,
                    busNo = busNo,
                    terminal = term,
                    startedAt = startedAt
                )
            )
            Log.d("TIMER", "Timer expired, location sharing stopped")
            true
        } else false
    }

    private fun onNewLocation(locationResult: LocationResult) {
        location = locationResult.lastLocation

        if (checkTimerAndStopIfNeeded()) return

        startForeground(NOTIFICATION_ID, getNotification())

        EventBus.getDefault().postSticky(
            LocationEvent(
                latitude = location?.latitude,
                longitude = location?.longitude,
                busNo = busNo,
                terminal = term,
                startedAt = startedAt
            )
        )

        if (renderLink.isNotEmpty() && workerUrl.isNotEmpty()) {
            if (firstLoc) {
                sendBusUpdate("bus_started", location?.latitude, location?.longitude)
                firstLoc = false
            } else {
                sendBusUpdate("new_loc", location?.latitude, location?.longitude)
            }
        }
    }

    private fun getNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Location")
            .setContentText("Latitude: ${location?.latitude}, Longitude: ${location?.longitude}")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification.setChannelId(CHANNEL_ID)
        }
        return notification.build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        isRunning = true
        startedAt = System.currentTimeMillis()

        intentStr = intent?.getStringExtra("busno").toString()
        val i1 = intentStr.indexOf("@")
        val i2 = intentStr.indexOf("#")
        val i3 = intentStr.indexOf("-")

        minint = intentStr.substring(i1 + 1, i2).toLong()
        timerMinutes = intentStr.substring(i2 + 1, i3).toIntOrNull() ?: 10
        busNo = intentStr.substringBefore("@").toInt()
        mobno = intentStr.substringAfter("-")

        startForeground(NOTIFICATION_ID, getNotification())

        EventBus.getDefault().postSticky(
            LocationEvent(
                latitude = location?.latitude,
                longitude = location?.longitude,
                busNo = busNo,
                terminal = term,
                startedAt = startedAt
            )
        )

        term = "start"
        locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
            minint
        )
            .setMinUpdateIntervalMillis(minint)
            .setGranularity(Granularity.GRANULARITY_FINE)
            .build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                super.onLocationResult(locationResult)
                onNewLocation(locationResult)
            }

            override fun onLocationAvailability(p0: LocationAvailability) {
                super.onLocationAvailability(p0)
                checkTimerAndStopIfNeeded()
            }
        }

        createLocationRequest()

        // fetch render link async
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = Request.Builder()
                    .url("$cloudFlareUrl/driversocketurl?bNo=$busNo&pin=$mobno")
                    .get()
                    .build()

                val response = client.newCall(request).execute()
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    val json = JSONObject(body ?: "")
                    val data = json.getJSONObject("data")

                    withContext(Dispatchers.Main) {
                        workerUrl = data.getString("mininter")
                        renderLink=data.getString("sslimit")
                        println("✅ Got backend URL: $renderLink , $workerUrl")
                    }
                } else {
                    Log.e("MAIN", "API Error: ${response.code}")
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        return START_STICKY
    }

    /**
     * Send bus update as HTTP POST request.
     */
    private fun sendBusUpdate(event: String, lat: Double?, long: Double?) {
        if (lat == null || long == null || renderLink.isEmpty() || workerUrl.isEmpty()) return

        val json = """
        {
            "event": "$event",
            "busNo": $busNo,
            "lat": $lat,
            "long": $long,
            "ts": ${System.currentTimeMillis()}
        }
    """.trimIndent()

        val body = json.toRequestBody("application/json".toMediaType())

        val urls = listOf(
            "$workerUrl/updatebus?busNo=$busNo",
            "$renderLink/updatebus?busNo=$busNo"
        )

        urls.forEach { url ->
            try {
                val request = Request.Builder()
                    .url(url)
                    .post(body)
                    .build()

                client.newCall(request).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                       // Log.e("BUS_UPDATE", "❌ Failed to send $event to $url: ${e.message}")
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.close() // always close
                        //Log.d("BUS_UPDATE", "✅ Sent $event to $url (non-blocking)")
                    }
                })
            } catch (e: Exception) {
                //Log.e("BUS_UPDATE", "❌ Exception sending $event to $url: ${e.message}")
            }
        }
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        firstLoc = true
        stopForeground(STOP_FOREGROUND_REMOVE)
        removeLocationUpdates()
    }
}

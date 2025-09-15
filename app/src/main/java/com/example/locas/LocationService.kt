package com.example.locas

import android.annotation.SuppressLint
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
import android.widget.Toast
import com.google.android.gms.location.*
import org.greenrobot.eventbus.EventBus
import java.util.Calendar
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.concurrent.CountedCompleter
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import org.json.JSONObject
import kotlin.math.log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class RenderLink(
    val mininter: String,
)

class LocationService : Service() {
    val client = OkHttpClient()

    private val supabase = createSupabaseClient(
        supabaseUrl = BuildConfig.SUPABASE_URL, // Replace with your Supabase project URL
        supabaseKey = BuildConfig.SUPABASE_ANON_KEY
    ) {
        install(Postgrest)
        httpEngine = OkHttp.create()
    }

    companion object{
        var term="ok"
        const val CHANNEL_ID = "12345"
        const val NOTIFICATION_ID=12345
        //var start=0
        var time=0
        var min=0
        var sec=0
        var intentStr=""
        var busNo=0
        var date=0
        var minint=10000L
        var startLimit=0
        var stopLimit=0
        var renderLink=""

    }

    private var fusedLocationProviderClient: FusedLocationProviderClient? = null
    private var locationCallback: LocationCallback? = null
    private var locationRequest: LocationRequest? = null
    private var notificationManager: NotificationManager? = null
    private var location:Location?=null

    override fun onCreate() {
        super.onCreate()
        fusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(this)
        notificationManager = this.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val notificationChannel =
                NotificationChannel(CHANNEL_ID, "locations", NotificationManager.IMPORTANCE_LOW)
            notificationManager?.createNotificationChannel(notificationChannel)
        }
    }

    @Suppress("MissingPermission")
    private fun createLocationRequest(){
        try {
            fusedLocationProviderClient?.requestLocationUpdates(
                locationRequest!!,locationCallback!!,null
            )
        }catch (e:Exception){
            e.printStackTrace()
        }

    }

    private fun removeLocationUpdates(){
        locationCallback?.let {
            fusedLocationProviderClient?.removeLocationUpdates(it)
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                supabase.postgrest["Location"]
                    .update(buildJsonObject {
                        put("i",-1)
                    }) {
                        filter {
                            eq("clgNo", busNo)
                        }
                    }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

    }

    private fun onNewLocation(locationResult: LocationResult) {
        location = locationResult.lastLocation

        startForeground(NOTIFICATION_ID, getNotification())

        time = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        min = Calendar.getInstance().get(Calendar.MINUTE)
        sec = Calendar.getInstance().get(Calendar.SECOND)

        // default update data
        val data = buildJsonObject {
            put("lat", location?.latitude)
            put("long", location?.longitude)
            put("last", "$time:$min:$sec@$date")
        }

        Log.d("LOG","${startLimit},${time},${stopLimit},${minint}")

        if (time < startLimit || time >= stopLimit) {
            term = "Stop"
            Toast.makeText(applicationContext, "App is allowed only to use between ${startLimit} and ${stopLimit} !", Toast.LENGTH_SHORT).show()
            // only update the stop flag instead of overwriting everything
            stopSelf()
        }

        EventBus.getDefault().post(
            LocationEvent(
                latitude = location?.latitude,
                longitude = location?.longitude,
                busNo = busNo,
                terminal = term
            )
        )

        CoroutineScope(Dispatchers.IO).launch {
            try {
                supabase.postgrest["Location"]
                    .update(data) {
                        filter {
                            eq("clgNo", busNo)
                        }
                    }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if(renderLink!="") {
            sendNewLocation(locationResult, busNo, renderLink)
        }
    }

    private fun getNotification():Notification{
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
            .setContentText(
                "\nLatitude: ${location?.latitude}Longitude: ${location?.longitude}"
            )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)

        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O){
            notification.setChannelId(CHANNEL_ID)
        }
        return notification.build()
    }

    fun infoBusStart(busNo: Int, renderLink: String) {
        val request = Request.Builder()
            .url("${renderLink}/busstarted?bNo=${busNo}")
            .build()

        fun sendRequest(retry: Boolean) {
            Thread {
                try {
                    client.newCall(request).execute().use { response: Response ->
                        if (!response.isSuccessful) {
                            println("Request failed: $response")
                            if (retry) {
                                println("Retrying after 15s...")
                                Thread.sleep(15000)
                                sendRequest(false) // retry only once
                            }
                        } else {
                            println("Request sent successfully")
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    if (retry) {
                        println("Retrying after 15s due to exception...")
                        Thread.sleep(15000)
                        sendRequest(false)
                    }
                }
            }.start()
        }

        sendRequest(true) // first attempt with retry enabled
    }



    fun sendNewLocation(location: LocationResult, busNo: Int,renderLink: String) {
        // Create JSON payload
        val json = JSONObject().apply {
            put("lat", location.lastLocation?.latitude)
            put("lon", location.lastLocation?.longitude)
            put("bNo", busNo)
            put("ts",System.currentTimeMillis())
        }.toString()

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = json.toRequestBody(mediaType)

        val request = Request.Builder()
            .url("${renderLink}/nearbyfeature") // replace with your server endpoint
            .post(requestBody)
            .build()

        // Run network call in background
        Thread {
            try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        println("Location sent successfully: ${response.body?.string()}")
                    } else {
                        println("Failed to send location: ${response.code}")
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        intentStr= intent?.getStringExtra("busno").toString()
        date=Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

        val i1=intentStr.indexOf("@")
        val i2=intentStr.indexOf("#")

        minint=intentStr.substring(i1.plus(1),i2).toLong()
        val ssLimit=intentStr.substring(i2.plus(1))
        startLimit=ssLimit.split("-")[0].toInt()
        stopLimit= ssLimit.split("-")[1].toInt()
        busNo= intentStr.substringBefore("@").toInt()

        val servernum= busNo/20
        Log.d("SERVER","$servernum")


        //start=Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        term="start"
        locationRequest =
            LocationRequest.Builder(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,  // Uses GPS only when needed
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
        }

        createLocationRequest()

        CoroutineScope(Dispatchers.IO).launch{
            try {
                val row = supabase.postgrest["driver_app"]
                    .select(columns = Columns.list("mininter")){ //this mininter is the render link
                        filter {
                            eq("id", servernum.toString()) // Fetch record where id = 1
                        }
                    }     // Supabase filter, not Kotlin collections
                    .decodeSingle<RenderLink>()

                supabase.postgrest["Location"].update(
                    buildJsonObject{
                        put("i",1)
                    }
                ){
                    filter {
                        eq("clgNo", busNo)
                    }
                }

                withContext(Dispatchers.Main) {
                    Log.d("LINK",  row.mininter)
                    Log.d("TEST", minint.toString())
                    renderLink=row.mininter
                    infoBusStart(busNo, renderLink)
                }
            } catch (e: Exception) {
                Log.d("MAIN",  "err pa")
                e.printStackTrace()
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        removeLocationUpdates()
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
    }

}
package com.example.locas

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import androidx.core.app.NotificationCompat
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.IBinder
import com.google.android.gms.location.*
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import org.greenrobot.eventbus.EventBus
import java.util.Calendar
import com.google.firebase.FirebaseOptions
import com.google.firebase.ktx.app
import com.google.firebase.ktx.initialize
import java.util.concurrent.CountedCompleter
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

class LocationService : Service() {


    companion object{
        var route=""
        var counter=0
        var k=0
        var term="ok"
        const val CHANNEL_ID = "12345"
        const val NOTIFICATION_ID=12345
        var prev= doubleArrayOf(0.0,0.0)
        var current=0
        @SuppressLint("StaticFieldLeak")
        var db=Firebase.firestore
        var start=0
        var time=0
        var min=0
        var n="0"
        var speed=0
        var date=0
        var duration=400
        var timeint=18000L
        val options2 = FirebaseOptions.Builder()
        .setProjectId("locas2-cf356")
        .setApplicationId("1:487681972851:android:b4571fca43374055f5e806")
        .setApiKey("AIzaSyDXQjbAcY7onrush7j1XLSssPey_UXIG0bU")
        .setStorageBucket("locas2-cf356.appspot.com")
        .build()
        val options3 = FirebaseOptions.Builder()
        .setProjectId("locas3-16017")
        .setApplicationId("1:806035589305:android:4d206d8209cb1d755df368")
        .setApiKey("AIzaSyChNkJG1oYhNcii-cfuRJW8vC2ptPX2FpQ")
        .setStorageBucket("locas3-16017.appspot.com")
        .build()
        val options4 = FirebaseOptions.Builder()
            .setProjectId("locas4")
            .setApplicationId("1:806035589305:android:4d206d8209cb1d755df368")
            .setApiKey("AIzaSyC3PVsMRhZDV_bu7ANuSlTCQ8tDed2C2Xk")
            .setStorageBucket("locas4.appspot.com")
            .build()
        val options5 = FirebaseOptions.Builder()
        .setProjectId("locas5")
        .setApplicationId("1:586318132368:android:5abc467ce81be877d85415")
        .setApiKey("AIzaSyD9Dr1YeD0UnTQjtNnDQRjcTqUqsGzqSLc")
        .setStorageBucket("locas5.appspot.com")
        .build()
        val options6 = FirebaseOptions.Builder()
            .setProjectId("locas6")
            .setApplicationId("1:327610179117:android:a3f78e4f6139a33a6162a4")
            .setApiKey("AIzaSyCsmtDLUaFjlFwR79-L7NVEzK5XSuKehNI")
            .setStorageBucket("locas6.appspot.com")
            .build()
        val options1=FirebaseOptions.Builder()
            .setProjectId("locas-1d277")
            .setApplicationId("1:736126126818:android:021856507b881b01afacbb")
            .setApiKey("AIzaSyAq_9a-jJJZEKXxHKhYOcSdQ47K_6WAVIM")
            .setStorageBucket("locas-1d277.appspot.com")
            .build()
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
        stopSelf()
    }

    private fun onNewLocation(locationResult: LocationResult) {
        location = locationResult.lastLocation
        counter = counter.plus(1)
        if(start<5 && time>=8){
            counter= duration
        }
        time=Calendar.getInstance().get(Calendar.HOUR)
        min=Calendar.getInstance().get(Calendar.MINUTE)
        this.speed(doubleArrayOf(location?.longitude!!, location?.latitude!!))
        this.kun(location?.longitude!!, location?.latitude!!)
        if(duration.minus(counter)==0){
            term="Stop"
            speed=-1
        }
        db.collection("locas").document(n).set(
            mapOf("lat" to location?.latitude,"long" to location?.longitude,"count" to counter,"time" to "$time:$min@$date","interval" to timeint,"dura" to duration,"sp" to speed,"r" to route,"k" to k)
        )
        if(counter>= duration){
            counter=0
            onDestroy()}
        EventBus.getDefault().post(LocationEvent(
            latitude = location?.latitude,
            longitude = location?.longitude,
            count= counter,
            bus= n,
            terminal = term
        ))
        startForeground(NOTIFICATION_ID,getNotification())
    }


    private fun kun(lon:Double,lat:Double){
        if(lat>12.97723 && lat<=13.03067){
            if(lon<=80.14905 && lon>80.09189) {
            k=1
            }
            else{
                k=0
            }
        }
    }
    private fun speed(floatArray: DoubleArray) {
        if (prev[0] != 0.0) {
            //(double lat1, double lon1, double lat2, double
            //      lon2) {
            val theta = prev[0] - floatArray[0]
            var dist = sin((prev[1]).times(3.14.div(180))).times(
                sin(
                    (floatArray[1]).times(
                        3.14.div(180)
                    )
                )
            )
                .plus(
                    cos((prev[1]).times(3.14.div(180)))
                        .times(cos((floatArray[1]).times(3.14.div(180))))
                        .times(cos((theta).times(3.14.div(180))))
                )
            dist = acos(dist)
            dist = (dist.times(180.div(3.14)))
            dist *= 60 * 1.1515
            speed = (dist*1000).toInt()
            prev[0]=floatArray[0]
            prev[1]=floatArray[1]
        }
        else{
            prev[0]=floatArray[0]
            prev[1]=floatArray[1]
        }
    }

    private fun getNotification():Notification{
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Location")
            .setContentText(
                "\nLatitude: ${location?.latitude}Longitude: ${location?.longitude}"
            )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O){
            notification.setChannelId(CHANNEL_ID)
        }
        return notification.build()
    }


    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        n= intent?.getStringExtra("busno").toString()
        date=Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        timeint=n.substring(n.indexOf("@").plus(1),n.indexOf("#")).toLong()
        duration=n.substring(n.indexOf("#").plus(1),n.indexOf('%')).toInt()
        route=n.substringAfter('%')
        n=n.substringBefore("@")
        if(n.toInt() in 1..8) {
            if(current!=1){
                current=1
                Firebase.initialize(this, options1,"first")}
            val fir=Firebase.app("first")
            db=Firebase.firestore(fir)
        }
        else if(n.toInt() in 9..15){
            if(current!=2){
            current=2
            Firebase.initialize(this, options2,"secondary")}
            val sec=Firebase.app("secondary")
            db=Firebase.firestore(sec)}
        else if(n.toInt() in 16..23){
            if(current!=3){
                current=3
            Firebase.initialize(this, options3,"third")}
            val thir=Firebase.app("third")
            db=Firebase.firestore(thir)}
        else if(n.toInt() in 24..31){
            if(current!=4){
                current=4
            Firebase.initialize(this, options4,"fourth")}
            val four=Firebase.app("fourth")
            db=Firebase.firestore(four)}
        else if(n.toInt() in 32..39){
            if(current!=5){
                current=5
            Firebase.initialize(this, options5,"fifth")}
            val five=Firebase.app("fifth")
            db=Firebase.firestore(five)}
        else if(n.toInt()>=40){
            if(current!=6){
                current=6
            Firebase.initialize(this, options6,"sixth")}
            val six=Firebase.app("sixth")
            db=Firebase.firestore(six)}


        start=Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        term="start"
        locationRequest =
            LocationRequest.Builder(Priority.PRIORITY_LOW_POWER,0).setIntervalMillis(timeint).build()
        locationCallback = object : LocationCallback() {

            override fun onLocationResult(locationResult: LocationResult) {
                super.onLocationResult(locationResult)
                onNewLocation(locationResult)
            }
        }
        createLocationRequest()
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        removeLocationUpdates()
    }
}
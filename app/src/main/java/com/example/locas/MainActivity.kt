package com.example.locas
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.LocationManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.text.method.LinkMovementMethod
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.text.isDigitsOnly
import com.example.locas.databinding.ActivityMainBinding

import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.serialization.Serializable

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns

import android.os.PowerManager
import android.net.Uri


@Serializable
data class DriverApp(
    val mininter: String,
    val sslimit:String
)

class MainActivity : AppCompatActivity() {

    companion object{
        var busno="00"
        var mininter="5000"
        var ssLimit="5-8" //startStopLimit
    }

    private val supabase = createSupabaseClient(
        supabaseUrl = BuildConfig.SUPABASE_URL, // Replace with your Supabase project URL
        supabaseKey = BuildConfig.SUPABASE_ANON_KEY
    ) {
        install(Postgrest)
        httpEngine = OkHttp.create()
    }


    private var _binding: ActivityMainBinding? = null
    private val binding: ActivityMainBinding get() = _binding!!


    private var service: Intent?=null
    private var inter:Intent?=null


    private val backgroundLocation =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ActivityCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS
                )
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                }
            }
        }

    private val locationPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            when {
                it.getOrDefault(android.Manifest.permission.ACCESS_COARSE_LOCATION, false) -> {

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (ActivityCompat.checkSelfPermission(
                                this,
                                android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
                            ) != PackageManager.PERMISSION_GRANTED
                       ) {
                                backgroundLocation.launch(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        }
                    }
                }
                it.getOrDefault(android.Manifest.permission.ACCESS_FINE_LOCATION, false) -> {

                }
            }
        }

    private fun View.hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(windowToken, 0)
    }


    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checkPermissions()


        CoroutineScope(Dispatchers.IO).launch{
            try {
                val row = supabase.postgrest["driver_app"]
                    .select(columns = Columns.list("mininter","sslimit")){
                        filter {
                            eq("id", "driver_app") // Fetch record where id = 1
                        }
                    }     // Supabase filter, not Kotlin collections
                    .decodeSingle<DriverApp>()

                withContext(Dispatchers.Main) {
                    mininter = row.mininter
                    ssLimit = row.sslimit
                    Log.d("MAIN",  row.mininter)
                }
            } catch (e: Exception) {
                Log.d("MAIN",  "err pa")
                e.printStackTrace()
            }
        }


        if(!isDeviceOnline(this.applicationContext)){
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                inter=Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS)
            }
            startActivity(inter)
        }

        _binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)


        service = Intent(this,LocationService::class.java)

        binding.apply {
            start.setOnClickListener {
                input.clearFocus()
                busno= input.text.toString()
                if(TextUtils.isEmpty(busno) || !(busno.isDigitsOnly())){
                    input.requestFocus()
                }
                else{
                    if(!islocation(this@MainActivity.applicationContext)){
                        inter=Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                        startActivity(inter)
                    }
                    else{
                        service?.putExtra("busno", "${busno}@${mininter}#${ssLimit}")
                        startService(service)
                        start.visibility=View.INVISIBLE
                        input.hideKeyboard()
                        binding.busgif.visibility=View.VISIBLE
                        binding.frame.visibility=View.INVISIBLE
                       busgif.setBackgroundColor(Color.BLUE)
                }}
            }

            stop.setOnClickListener {
                stopService(service)
                input.setText("")
                tvLatitude.text=""
                tvLongitude.text=""
                counter.text=""
                busgif.visibility=View.INVISIBLE
                frame.visibility=View.VISIBLE
                start.visibility=View.VISIBLE
            }
        }

    }

    @SuppressLint("ResourceType")
    override fun onStart() {
        super.onStart()
        if(!EventBus.getDefault().isRegistered(this)){
            EventBus.getDefault().register(this)
        }
    }

    private fun checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (ActivityCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED || ActivityCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                locationPermissions.launch(
                    arrayOf(
                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }}
    }


    private fun isDeviceOnline(context: Context): Boolean {
        val connManager = context.getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val networkCapabilities = connManager.getNetworkCapabilities(connManager.activeNetwork)
        return networkCapabilities != null
    }


    private fun islocation(context: Context): Boolean {
        val mLocationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return mLocationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }












    override fun onDestroy() {
        super.onDestroy()
        if(EventBus.getDefault().isRegistered(this)){
            EventBus.getDefault().unregister(this)}
        sendBroadcast(service)}



    @SuppressLint("SetTextI18n")
    @Subscribe
    fun receiveLocationEvent(locationEvent: LocationEvent){
        binding.tvLatitude.text = "Latitude -> ${locationEvent.latitude}"
        binding.tvLongitude.text = "Longitude -> ${locationEvent.longitude}"
        binding.counter.text="Location Sharing will auto-end in ${ssLimit.split("-")[1]}\nBus - ${locationEvent.busNo}"
        if(locationEvent.terminal=="Stop"){
            binding.apply {
                start.visibility = View.VISIBLE
                tvLatitude.text = ""
                tvLongitude.text = ""
                counter.text = ""
                input.setText("")
                busgif.visibility=View.INVISIBLE
                frame.visibility=View.VISIBLE
            }
        }
}
}

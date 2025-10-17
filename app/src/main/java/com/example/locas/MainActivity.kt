package com.example.locas
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.text.isDigitsOnly
import com.example.locas.databinding.ActivityMainBinding

import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import android.os.PowerManager
import android.net.Uri
import android.widget.ProgressBar
import android.widget.RelativeLayout
import kotlinx.coroutines.CoroutineScope
import java.util.Calendar

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject



class MainActivity : AppCompatActivity() {

    companion object{
        var busno="00"
        var mininter="5000"
        var ssLimit="5-8" //startStopLimit
        var defaultTimerMinutes=10
        var mobno=""
        var fetchGoing=false
    }

    private lateinit var loader: ProgressBar
    private lateinit var mainContent: RelativeLayout

    private val cloudFlareUrl="https://citlocastransportbackend.ezhilsrikanthm-csbs2022.workers.dev"



    private var _binding: ActivityMainBinding? = null
    private val binding: ActivityMainBinding get() = _binding!!


    private var service: Intent?=null

    private val client = OkHttpClient()


    private var noInternetDialog: androidx.appcompat.app.AlertDialog? = null
    private var noLocationDialog: androidx.appcompat.app.AlertDialog? = null



    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)


        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        connectivityManager.registerDefaultNetworkCallback(networkCallback)
        checkPermissions()


        _binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        loader = findViewById(R.id.loader)
        mainContent = findViewById(R.id.mainContent)


        service = Intent(this,LocationService::class.java)

        val prefs = getSharedPreferences("MyAppPrefs", Context.MODE_PRIVATE)
        val savedMobNo = prefs.getString("mobNo", null)
        if (savedMobNo != null) {
            binding.mobnoinput.setText(savedMobNo)
        }

        binding.apply {
            start.setOnClickListener {
                if (!isDeviceOnline(this@MainActivity)) {
                    showNoInternetDialog()
                } else {
                    input.clearFocus()
                    busno = input.text.toString()
                    defaultTimerMinutes = timerInput.text.toString().toIntOrNull() ?: defaultTimerMinutes
                    mobno=mobnoinput.text.toString()

                    println(mobno.length)

                    if (TextUtils.isEmpty(busno) || !(busno.isDigitsOnly() || defaultTimerMinutes==0) || defaultTimerMinutes>200) {
                        input.requestFocus()
                    }
                    else if(mobno.length!=5){
                        openMobAlert()
                    }
                    else {
                        if (!islocation(this@MainActivity.applicationContext)) {
                            showNoLocationDialog()
                        } else {
                            service?.putExtra(
                                "busno",
                                "${busno}@${mininter}#${defaultTimerMinutes}-${mobno}"
                            )
                            startService(service)
                            startUI("user")
                            if (mobno.isNotBlank()) {
                                prefs.edit().putString("mobNo", mobno).apply()
                            }
                        }
                    }
                }
            }

            stop.setOnClickListener {
                stopService(service)
                // Clear the sticky event before stopping UI
                EventBus.getDefault().removeStickyEvent(LocationEvent::class.java)
                stopUI()
            }
        }
    }

    @SuppressLint("ResourceType")
    override fun onStart() {
        super.onStart()
        if(!EventBus.getDefault().isRegistered(this)){
            EventBus.getDefault().register(this)
        }

        val lastEvent = EventBus.getDefault().getStickyEvent(LocationEvent::class.java)
        if (lastEvent != null){
            print("I am running again using old")
            updateUI(lastEvent)
        }else{
            if (LocationService.isRunning) {
                updateUI(
                    LocationEvent(
                        latitude = LocationService.location?.latitude,
                        longitude = LocationService.location?.longitude,
                        busNo = LocationService.busNo,
                        terminal = "start",
                        startedAt = LocationService.startedAt
                    )
                )
            }
        }
        if(LocationService.isRunning) {
            busno = LocationService.busNo.toString()
            defaultTimerMinutes = LocationService.timerMinutes
            startUI("system")
        }
    }

    override fun onResume() {
        super.onResume()
        // Just a safety net
        if (!isDeviceOnline(this)) {
            showNoInternetDialog()
        } else {
            noInternetDialog?.dismiss()
            fetchFromSupabase()
        }
    }


    override fun onDestroy(){
        super.onDestroy()
        connectivityManager.unregisterNetworkCallback(networkCallback)
        if(EventBus.getDefault().isRegistered(this)){
            EventBus.getDefault().unregister(this)}
        sendBroadcast(service)}


    private fun openMobAlert(){
            val builder = androidx.appcompat.app.AlertDialog.Builder(this)
            builder.setTitle("Invalid Login")
                .setMessage("Pin எண்னை சரிபார்க்கவும்\nInvalid Pin")
                .setCancelable(true)
                .setPositiveButton("OK") { dialog, _ ->
                    dialog.dismiss()
                }
                .show()
    }


    private fun showNoInternetDialog(){
        // 🔥 Add a Close (X) button only if service is running
        if (LocationService.isRunning) {
            return
        }
        val builder = androidx.appcompat.app.AlertDialog.Builder(this)
        builder.setTitle("கவனத்திற்கு (No Network)") // Tamil for "Attention"
        builder.setMessage("மொபைல் டேட்டா அல்லது வைஃபை ஐ ஆன் செய்யுங்கள்,\nPlease turn ON mobile data or wifi") // "Please on the mobile data or wifi"

        builder.setCancelable(false) // Cannot dismiss without action

        builder.setPositiveButton("அமைப்புகள்") { _, _ ->
            // Open network settings
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Android 10 (API 29) and above → go to network operator settings
                Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS)
            } else {
                // Older versions → go to wireless settings
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            }
            startActivity(intent)
        }

        noInternetDialog = builder.create()
        noInternetDialog!!.show()
    }



    private fun showNoLocationDialog() {
        val builder = androidx.appcompat.app.AlertDialog.Builder(this)
        builder.setTitle("கவனத்திற்கு (No Location)") // Tamil for "Attention"
        builder.setMessage("லொகேஷன் சேவைகளை ஐ ஆன் செய்யுங்கள்,\nPlease turn ON location services") // "Please on the mobile data or wifi"

        builder.setCancelable(false) // Cannot dismiss without action

        builder.setPositiveButton("அமைப்புகள்") { _, _ ->
            // Open network settings
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            startActivity(intent)
        }

        noLocationDialog = builder.create()
        noLocationDialog!!.show()
    }

    private fun setTimerInput(){
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val limitParts = ssLimit.split("-").map { it.toInt() }
        val startLimitHour = limitParts[0]
        val stopLimitHour = limitParts[1]

        defaultTimerMinutes = if (currentHour in startLimitHour until stopLimitHour) {
            // Remaining minutes until stopLimit
            val remainingHours = stopLimitHour - currentHour
            val remainingMinutes = remainingHours * 60 - Calendar.getInstance().get(Calendar.MINUTE)
            remainingMinutes.coerceAtLeast(1) // minimum 1 minute
        } else {
            10
        }

        binding.timerInput.setText(defaultTimerMinutes.toString())
    }

    private fun fetchFromSupabase(){
        if(fetchGoing){
            return
        }
        if(LocationService.isRunning){
            return
        }
        fetchGoing=true

        loader.visibility = View.VISIBLE
        mainContent.visibility = View.GONE

        CoroutineScope(Dispatchers.IO).launch{
            try {

                val request = Request.Builder()
                    .url("$cloudFlareUrl/getdriverapp")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw Exception("Unexpected code $response")

                    val body = response.body?.string() ?: throw Exception("Empty response")
                    val json = JSONObject(body)
                    val data = json.getJSONObject("data")

                    withContext(Dispatchers.Main) {
                        mininter = data.getString("mininter")
                        ssLimit = data.getString("sslimit")
                        Log.d("MAIN", "API fetched: $mininter, $ssLimit")

                        // Update UI
                        setTimerInput()
                        loader.visibility = View.GONE
                        mainContent.visibility = View.VISIBLE
                    }
                }
            } catch (e: Exception) {
                Log.d("MAIN", "API error: ${e.message}")
            }
            fetchGoing=false
        }
    }


    private lateinit var connectivityManager: ConnectivityManager
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: android.net.Network) {
            runOnUiThread {
                fetchFromSupabase() // retry fetch when internet comes back
                noInternetDialog?.dismiss()
            }
        }

        override fun onLost(network: android.net.Network) {
            runOnUiThread {
                showNoInternetDialog()
            }
        }
    }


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

    @SuppressLint("BatteryLife")
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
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


    private fun islocation(context: Context): Boolean {
        val mLocationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return mLocationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }

    @SuppressLint("ServiceCast")
    private fun isDeviceOnline(context: Context): Boolean {
        val connManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connManager.activeNetwork ?: return false
        val networkCapabilities = connManager.getNetworkCapabilities(network) ?: return false
        return networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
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


    private fun startUI(by:String){
        binding.apply {
            start.visibility = View.INVISIBLE
            input.hideKeyboard()
            mobnoinput.hideKeyboard()
            if(by == "system" && busno!="00"){
                input.setText(busno)
                timerInput.setText(defaultTimerMinutes.toString())
            }
            binding.busgif.visibility=View.VISIBLE
            binding.frame.visibility=View.INVISIBLE
            busgif.setBackgroundColor(Color.BLUE)
            timerInput.isEnabled = false
            input.isEnabled=false
            mobnoinput.isEnabled=false
        }
    }


    private fun stopUI(){
        binding.apply {
            start.visibility = View.VISIBLE
            tvLatitude.text = ""
            tvLongitude.text = ""
            counter.text = ""
            input.setText("")
            timerInput.setText("")
            busgif.visibility = View.INVISIBLE
            frame.visibility = View.VISIBLE
            timerInput.isEnabled = true
            input.isEnabled=true
            mobnoinput.isEnabled=true
        }
        setTimerInput()
    }


    @SuppressLint("SetTextI18n")
    private fun updateUI(locationEvent: LocationEvent) {
        binding.tvLatitude.text = "Latitude -> ${locationEvent.latitude}"
        binding.tvLongitude.text = "Longitude -> ${locationEvent.longitude}"

        val currentTime = System.currentTimeMillis()
        val elapsedMinutes = (currentTime - locationEvent.startedAt) / 60000 // millis → minutes
        val totalTimerMinutes = binding.timerInput.text.toString().toIntOrNull() ?: 10
        val remainingMinutes = (totalTimerMinutes - elapsedMinutes).coerceAtLeast(0)

        binding.counter.text = "Auto-OFF in $remainingMinutes mins\nBus - ${locationEvent.busNo}"


        if (locationEvent.terminal == "Stop") {
            stopUI()
        }
    }


    @Subscribe(sticky = true)
    @SuppressLint("unused")
    fun receiveLocationEvent(locationEvent: LocationEvent) {
        updateUI(locationEvent)
    }

}
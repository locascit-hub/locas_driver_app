package com.example.locas
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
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
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import java.util.Calendar


class MainActivity : AppCompatActivity(), AdapterView.OnItemSelectedListener {
    companion object{
        var num="00"
        var timeinter="60000"
        var dura="30"
        var route=""
        var date=0
    }

    private var _binding: ActivityMainBinding? = null
    private val binding: ActivityMainBinding get() = _binding!!


    private var service: Intent?=null
    private var inter:Intent?=null


    private val backgroundLocation =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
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
                       ){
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

    private var routes = arrayOf("route/ரூட்"
        ,"ENNORE/என்னூர்",
        "THANDAYARPET/தண்டையார்பேட்டை",
        "TRIPLICANE/டிரிப்லிகேன்",
        "KOTTURPURAM/கோட்டூர்புரம்",
        "KODUNGAIYUR/கொடுங்கையூர்",
        "MATHUR/மதுர்",
        "MOOLAKADAI/மூலக்கடை",
        "PERIYAR NAGAR/பெரியார் நகர்",
        "VILLIVAKKAM/வில்லிவாக்கம்",
        "KORATTUR/கொரட்டூர்",
        "MOGAPPAIR EAST/மொகப்பைர் கிழக்கு",
        "MOGAPPAIR WEST/மொகப்பைர் மேற்கு",
        "AYAPAKKAM/ஆயபாக்கம்",
        "REDHILLS/சிவப்பு மலை",
        "AMBATTUR OT/அம்பத்தூர் ஓட்டீ",
        "THIRUMULLAIVOYAL/திருமுள்ளைவாயாள்",
        "THIRUVALLUR/திருவள்ளூர்",
        "MITTANAMALLE/மித்தணமல்லே",
        "AVADI/ஆவடி",
        "KANCHIPURAM/காஞ்சிபுரம்",
        "ARCOT/ஆர்கட்",
        "CHENGALPET/செங்கல்பட்டு",
        "GUDUVANCHERY/குடுவாஞ்சேரி",
        "KELAMBAKKAM/கேளம்பாக்கம்",
        "PERUNGALATHUR/பெருங்காளத்தூர்",
        "THIRUVANMIYUR/திருவான்மியூர்",
        "PALLIKARANAI/பள்ளிக்காரணை",
        "SITHALAPAKKAM/சிதாலபாக்கம்",
        "KOVILAMPAKKAM/கோவிலம்பாக்கம்",
        "HASTINAPURAM/ஹஸ்தினபுரம்",
        "TAMBARAM/தாம்பரம்",
        "ADAMBAKKAM/ஆதம்பாக்கம்",
        "VELACHERY/வேளச்சேரி",
        "MADIPAKKAM/மாடிபாக்கம்",
        "KEELKATTALAI/கீழ்கட்டலை",
        "THIRUNEERMALAI/திருநீர்மலை",
        "POZHICHALUR/பொழிச்சலூர்",
        "PERUNGUDI/பெருங்குடி",
        "ASHOK PILLAR/ஆசோக் பில்லர்",
        "KK NAGAR/கேகே நகர்",
        "KOYAMBEDU/கொயம்பேடு",
        "VALASARAVAKKAM/வளசரவாக்கம்",
        "IYAPPANTHANGAL/ஐயப்பன்தங்கல்",
        "MUGALIVAKKAM/முகாலிவாக்கம்",
        "MADHANATHAPURAM/மதனதாபுரம்",
        "GERUGAMPAKKAM/கெருகம்பாக்கம்",
        "KUNDRATHUR/குண்ட்ரதூர்",
        "MANGADU/மங்காடு")



    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checkPermissions()
        Firebase.firestore.collection("locas").document("01main").get().addOnSuccessListener { res->
            binding.apply{
                timeint.text=res["interval"].toString()
                duration.text=res["countend"].toString()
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

        val aa = ArrayAdapter(this, R.layout.spinner_list, routes)
        aa.setDropDownViewResource(R.layout.spinner_list)
        with(binding.mySpinner)
        {
            adapter = aa
            setSelection(0, false)
            onItemSelectedListener = this@MainActivity
            prompt = "select route/ரூட் தேர்வு"
            gravity = Gravity.CENTER


        }

        service = Intent(this,LocationService::class.java)

        binding.apply {
            start.setOnClickListener {
                input.clearFocus()
                num= input.text.toString()
                if(TextUtils.isEmpty(num) || !(num.isDigitsOnly())){
                    input.requestFocus()
                }
                else if(route=="" || route=="route"){
                    mySpinner.requestFocus()
                }
                else{
                    if(timeint.text.isNotBlank()){
                        timeinter=timeint.text.toString()
                        dura=duration.text.toString()
                    }
                    if(!islocation(this@MainActivity.applicationContext)){
                        inter=Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                        startActivity(inter)
                    }
                    else{
                        Firebase.firestore.collection("locas").document(num).set(mapOf( "r" to route ))
                        service?.putExtra("busno", "${num}@${timeinter}#${dura}%${route}")
                        startService(service)
                        start.visibility=View.INVISIBLE
                        input.hideKeyboard()
                        binding.busgif.visibility=View.VISIBLE
                        binding.frame.visibility=View.INVISIBLE
                       busgif.setBackgroundColor(Color.BLUE)
                }}
            }

            msg.setOnClickListener {
                    msg.movementMethod = LinkMovementMethod.getInstance()
            }
            stop.setOnClickListener {
                stopService(service)
                input.setText("")
                tvLatitude.text=""
                tvLongitude.text=""
                counter.text=""
                status.text=""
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
        binding.counter.text="Remaining:${((dura.toInt()-(locationEvent.count!!)).times(timeinter.toInt()))/1000} secs\nBUS NO:${locationEvent.bus}"
        binding.status.text= route
        if(locationEvent.terminal=="Stop"){
            binding.apply {
                start.visibility = View.VISIBLE
                tvLatitude.text = ""
                tvLongitude.text = ""
                counter.text = ""
                status.text = ""
                input.setText("")
                busgif.visibility=View.INVISIBLE
                frame.visibility=View.VISIBLE
            }
        }
}

    override fun onItemSelected(p0: AdapterView<*>?, p1: View?, p2: Int, p3: Long) {
        route=routes[p2].substringBefore('/')
    }

    override fun onNothingSelected(p0: AdapterView<*>?) {
    }
}

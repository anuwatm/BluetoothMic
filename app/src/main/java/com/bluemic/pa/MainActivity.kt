package com.bluemic.pa

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.*
import android.graphics.Color

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var meter: ProgressBar
    private lateinit var live: Button
    private lateinit var ptt: Button
    private var held = false
    private var pendingStartAt = 0L
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private lateinit var devices: TextView
    private val refresh = object: Runnable {
        override fun run() {
            if (MicService.running) pendingStartAt = 0L
            status.text = MicService.status
            meter.progress = MicService.level
            live.text = if (MicService.mode == "LIVE") "หยุดประกาศ" else "เปิดไมค์ต่อเนื่อง"
            val am = getSystemService(AudioManager::class.java)
            val a2dp = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            devices.text = a2dp.joinToString { it.productName.toString() }.ifEmpty { "ยังไม่พบลำโพง Bluetooth A2DP" }
            val connected = a2dp.isNotEmpty()
            live.isEnabled = connected && MicService.mode != "PTT" && MicService.mode != "STOPPING"
            ptt.isEnabled = held || (connected && MicService.mode != "LIVE" && MicService.mode != "STOPPING")
            if (MicService.running) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (MicService.clipping) status.append(" • CLIP")
            handler.postDelayed(this, 100)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setBackgroundColor(Color.rgb(12,20,33))
        }
        fun label(s: String, size: Float = 18f): TextView = TextView(this).apply {
            text=s; textSize=size; setTextColor(Color.WHITE); setPadding(0,dp(6),0,dp(6)); layout.addView(this)
        }
        fun button(s: String, action: () -> Unit): Button = Button(this).apply {
            text=s; minHeight=dp(48); setOnClickListener { action() }; layout.addView(this)
        }
        label("BlueMic PA",32f)
        label("ไมโครโฟนประชาสัมพันธ์ • Android 13+")
        devices=label("")
        button("ตั้งค่า Bluetooth") { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        status=label("พร้อมใช้งาน")
        live=button("เปิดไมค์ต่อเนื่อง") { if(MicService.running) stopMic() else startMic() }
        ptt=button("กดค้างเพื่อประกาศ (แตะเพื่อสลับใน TalkBack)") {
            if (MicService.mode == "PTT") stopMic(true) else if (!MicService.running) startMic("PTT")
        }
        ptt.setOnTouchListener { _,e ->
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { held = !MicService.running && startMic("PTT"); true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if(held) stopMic(true); held=false; true }
                else -> true
            }
        }
        button("หยุดไมค์ทันที") { stopMic() }
        label("ระดับสัญญาณเสียง")
        meter=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply {
            max=100; contentDescription="ระดับสัญญาณเสียง"; layout.addView(this)
        }
        val gainLabel=label("Gain ${(MicService.gain*100).toInt()}%")
        val gainBar=SeekBar(this).apply {
            id=View.generateViewId(); max=200; progress=(MicService.gain*100).toInt()
            contentDescription="Gain $progress%"
            setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    MicService.gain=p/100f; gainLabel.text="Gain $p%"; contentDescription="Gain $p%"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        gainLabel.labelFor=gainBar.id; layout.addView(gainBar)
        val volumeLabel=label("ระดับเสียงส่งออก ${(MicService.volume*100).toInt()}%")
        val volumeBar=SeekBar(this).apply {
            id=View.generateViewId(); max=100; progress=(MicService.volume*100).toInt()
            contentDescription="ระดับเสียงส่งออก $progress%"
            setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    MicService.volume=p/100f; volumeLabel.text="ระดับเสียงส่งออก $p%"; contentDescription="ระดับเสียงส่งออก $p%"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        volumeLabel.labelFor=volumeBar.id; layout.addView(volumeBar)
        label("เริ่มจากเสียงเบา วางลำโพงห่างจากไมค์ เพื่อป้องกันเสียงหอน",14f)
        setContentView(ScrollView(this).apply {
            addView(layout)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars=insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom); insets
            }
            requestApplyInsets()
        })
        if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),2)
    }
    private fun startMic(mode: String = "LIVE"): Boolean {
        if (!getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }) return false
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),1); return false
        }
        pendingStartAt = SystemClock.elapsedRealtime()
        startForegroundService(Intent(this,MicService::class.java).setAction(mode)); return true
    }
    private fun stopMic(pttOnly: Boolean = false) {
        val pending = pendingStartAt > 0L && SystemClock.elapsedRealtime() - pendingStartAt < 2000L
        if (!MicService.running && !pending) return
        if (pttOnly && !pending && MicService.mode != "PTT") return
        pendingStartAt = 0L
        runCatching { startService(Intent(this,MicService::class.java).setAction(if(pttOnly) "STOP_PTT" else "STOP")) }
    }
    override fun onStart() { super.onStart(); handler.post(refresh) }
    override fun onStop() { if(held) { stopMic(true); held=false }; handler.removeCallbacks(refresh); super.onStop() }
}

package com.bluemic.pa

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.*
import android.media.audiofx.AcousticEchoCanceler
import android.os.*
import kotlin.math.*

class MicService : Service() {
    enum class State { IDLE, STARTING, ACTIVE_VERIFIED, STOPPING, ERROR }
    data class Snapshot(
        val state: State,
        val mode: String,
        val status: String,
        val level: Int,
        val clipping: Boolean,
        val diagnostics: String,
        val activeOutputId: Int,
        val activeOutputName: String,
        val activeInputId: Int,
        val activeInputName: String,
        val activeSinceElapsedMs: Long,
        val protectionAttenuation: Float,
        val aecState: String
    ) {
        val busy: Boolean get() = state == State.STARTING || state == State.ACTIVE_VERIFIED || state == State.STOPPING
    }
    companion object {
        @Volatile var running = false; private set
        @Volatile var status = "พร้อมใช้งาน"; private set
        @Volatile var mode = "IDLE"; private set
        @Volatile var level = 0; private set
        @Volatile var clipping = false; private set
        @Volatile var gain = .5f
        @Volatile var volume = .25f
        @Volatile var nativeAec = false
        @Volatile var echoSuppress = false
        @Volatile var feedbackProtect = true
        @Volatile var noiseGate = false
        @Volatile var manualDelay = 0
        @Volatile var diagnostics = ""
        @Volatile private var protectionAttenuation = 1f
        @Volatile private var lastError = false
        private val lock = Any()
        private var active: Session? = null
        private var sequence = SystemClock.elapsedRealtimeNanos()
        private var pending = 0L
        private var cancelled = false
        fun busy(): Boolean = synchronized(lock) { pending != 0L || active != null }
        fun snapshot(): Snapshot = synchronized(lock) {
            val s = active
            val st = when {
                s != null && !s.alive -> State.STOPPING
                s != null && s.verified -> State.ACTIVE_VERIFIED
                s != null || pending != 0L -> State.STARTING
                lastError -> State.ERROR
                else -> State.IDLE
            }
            Snapshot(
                state = st,
                mode = mode,
                status = status,
                level = level,
                clipping = clipping,
                diagnostics = diagnostics,
                activeOutputId = if (s != null && s.verified) s.output else -1,
                activeOutputName = if (s != null && s.verified) s.outputName else "",
                activeInputId = if (s != null && s.verified) s.input else -1,
                activeInputName = if (s != null && s.verified) s.inputName else "",
                activeSinceElapsedMs = if (s != null && s.verified) s.verifiedAtElapsedMs else 0L,
                protectionAttenuation = if (s != null && s.verified) protectionAttenuation else 1f,
                aecState = s?.aecState ?: "ยังไม่ตรวจสอบ"
            )
        }
        fun reserve(): Long = synchronized(lock) {
            if (pending != 0L || active != null) return@synchronized 0L
            pending = ++sequence; cancelled = false; lastError = false; status = "กำลังเริ่มบริการ"; pending
        }
        fun startFailed(token: Long, reason: String) = synchronized(lock) {
            if (pending == token) { pending = 0L; cancelled = false; lastError = true; status = reason }
        }
        fun currentToken(): Long = synchronized(lock) { active?.id ?: pending }
        fun cancel(token: Long) = synchronized(lock) {
            if (token == 0L) return@synchronized
            if (pending == token) { cancelled = true; lastError = false; status = "ยกเลิกการเริ่มไมค์" }
            active?.takeIf { it.id == token }?.let { it.owner.halt(it,"หยุดประกาศแล้ว", isError = false) }
        }
    }
    private class Session(val id: Long, val owner: MicService, val mode: String) {
        @Volatile var alive = true
        var verified = false
        var verifiedAtElapsedMs = 0L
        var output = -1
        var outputName = ""
        var input = -1
        var inputName = ""
        var aecState = "ยังไม่ตรวจสอบ"
        var track: AudioTrack? = null
        var rec: AudioRecord? = null
    }
    private lateinit var am: AudioManager
    private val main = Handler(Looper.getMainLooper())
    private fun silence(s: Session) {
        s.track?.let { t ->
            runCatching { t.setVolume(0f) }; runCatching { t.pause() }; runCatching { t.flush() }
        }
    }
    private fun halt(s: Session, reason: String, isError: Boolean = true) = synchronized(lock) {
        if (active === s && s.alive) {
            s.alive = false; lastError = isError; status = reason; mode = "STOPPING"; silence(s)
        }
    }
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            synchronized(lock) { active?.takeIf { it.owner === this@MicService }?.let { s ->
                if (removed.any { it.id == s.output || it.id == s.input }) halt(s,"อุปกรณ์เสียงหลุด — หยุดไมค์")
            } }
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); am = getSystemService(AudioManager::class.java); am.registerAudioDeviceCallback(callback, main) }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val token = intent?.getLongExtra("token",0L) ?: 0L
        if (intent?.action == "STOP") {
            cancel(token)
            if (!busy()) stopSelf(startId)
            return START_NOT_STICKY
        }
        // Promote even a cancelled start before disposing of it.
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("mic","Microphone",NotificationManager.IMPORTANCE_LOW))
            val stopIntent = Intent(this,MicService::class.java).setAction("STOP")
                .setData(android.net.Uri.parse("bluemic://stop/$token")).putExtra("token",token)
            val stop = PendingIntent.getService(this,1,stopIntent,PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(this,"mic").setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("BlueMic").setContentText("กำลังใช้งานไมโครโฟน")
                .addAction(Notification.Action.Builder(null,"หยุด",stop).build()).setOngoing(true).build()
            startForeground(1,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } catch(e: RuntimeException) {
            startFailed(token,"เริ่มบริการไม่ได้: ${e.javaClass.simpleName}")
            stopSelf(startId); return START_NOT_STICKY
        }
        synchronized(lock) {
            if (active != null) return START_NOT_STICKY
            if (token == 0L || pending != token || cancelled) {
                if (pending == token) { pending=0L; cancelled=false }
                stopSelf(startId); return START_NOT_STICKY
            }
            pending=0L
            val s = Session(token,this,if(intent?.action == "PTT") "PTT" else "LIVE")
            active = s; running = true; mode = s.mode; status = "กำลังตรวจสอบเส้นทางเสียง"
            Thread { stream(s) }.start()
        }
        return START_NOT_STICKY
    }
    private fun stream(s: Session) {
        val dsp = AcousticDsp()
        var aec: AcousticEchoCanceler? = null
        var rec: AudioRecord? = null; var track: AudioTrack? = null; var focus: AudioFocusRequest? = null
        val listener = AudioRouting.OnRoutingChangedListener {
            synchronized(lock) {
                if (s.alive && s.verified && (s.track?.routedDevice?.id != s.output || s.rec?.routedDevice?.id != s.input)) halt(s,"เส้นทางเสียงเปลี่ยน — หยุดไมค์")
            }
        }
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val out = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP } ?: error("ไม่พบลำโพง Bluetooth")
            val mic = am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC } ?: error("ไม่พบไมค์มือถือ")
            val attr = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            val request = AudioFocusRequest.Builder(if(s.mode == "LIVE") AudioManager.AUDIOFOCUS_GAIN else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attr).setOnAudioFocusChangeListener({ if(it < 0) halt(s,"หยุดเนื่องจาก Audio Focus") },main).build()
            focus = request
            check(am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { "ไม่ได้รับ Audio Focus — ปิดแอปเสียงอื่นแล้วลองใหม่" }
            val rate = 48000
            val inMin = AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
            val outMin = AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT)
            check(inMin > 0 && outMin > 0) { "อุปกรณ์ไม่รองรับรูปแบบเสียง 48kHz Mono" }
            val r = AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC).setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(max(inMin,1920)).build(); rec = r
            val t = AudioTrack.Builder().setAudioAttributes(attr).setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(max(outMin,1920)).setTransferMode(AudioTrack.MODE_STREAM).build(); track = t
            var aecLabel = "AEC off"
            synchronized(lock) {
                if (!s.alive) return
                s.rec = r; s.track = t
                s.output = out.id; s.outputName = out.productName?.toString().orEmpty()
                s.input = mic.id; s.inputName = mic.productName?.toString().orEmpty()
                check(r.state == AudioRecord.STATE_INITIALIZED && t.state == AudioTrack.STATE_INITIALIZED) { "เริ่มต้นระบบเสียงไม่สำเร็จ — ลองเปิดไมค์ใหม่" }
                check(r.setPreferredDevice(mic) && t.setPreferredDevice(out)) { "กำหนดเส้นทางเสียงไม่ได้ — ตรวจสอบการเชื่อมต่อ Bluetooth" }
                r.addOnRoutingChangedListener(listener,main); t.addOnRoutingChangedListener(listener,main)
                val requested = nativeAec
                aec = if(requested && AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(r.audioSessionId) }.getOrNull() else null
                val enabled = runCatching { aec?.let { it.setEnabled(requested); it.enabled } ?: false }.getOrDefault(false)
                aecLabel = if(enabled) "AEC active (unverified efficacy)" else if(requested) "AEC unavailable/failed" else "AEC off"
                s.aecState = aecLabel
                diagnostics = aecLabel
                t.setVolume(0f); r.startRecording(); t.play()
            }
            val buf = ShortArray(480); var previous = 0f; var filtered = 0f
            val alpha = (1.0/(1.0+2.0*PI*120/rate)).toFloat()
            val deadline = SystemClock.elapsedRealtime()+2000; var hold = 0L; var lastDecay = 0L; var clipHold = 0L; var lastDiag = 0L
            var lastRead = SystemClock.elapsedRealtime()
            while(s.alive) {
                if (!s.verified && SystemClock.elapsedRealtime() > deadline) { halt(s,"หมดเวลาตรวจสอบเส้นทางเสียง"); return }
                val n = r.read(buf,0,buf.size,AudioRecord.READ_NON_BLOCKING)
                check(n >= 0) { "อ่านเสียงไม่สำเร็จ (code $n)" }
                if(n == 0) {
                    if(SystemClock.elapsedRealtime()-lastRead >= 1000) { halt(s,"ไมโครโฟนไม่ส่งข้อมูล — หยุดไมค์"); return }
                    Thread.sleep(2); continue
                }
                lastRead = SystemClock.elapsedRealtime()
                val routed = synchronized(lock) {
                    if (!s.alive) return
                    val ok = t.routedDevice?.id == out.id && r.routedDevice?.id == mic.id
                    if (!ok) {
                        if(s.verified || SystemClock.elapsedRealtime() > deadline) { halt(s,"เส้นทางเสียงไม่ตรง — หยุดไมค์"); return }
                    } else if (!s.verified) {
                        s.verified = true; s.verifiedAtElapsedMs = SystemClock.elapsedRealtime()
                        status = "กำลังประกาศ"; t.setVolume(1f)
                    }
                    ok
                }
                if (!routed) {
                    buf.fill(0); dsp.process(buf,n,false,false,false,0)
                } else {
                    dsp.process(buf,n,echoSuppress,feedbackProtect,noiseGate,manualDelay)
                    protectionAttenuation = dsp.attenuation
                    if(dsp.trip) { halt(s,"Feedback protection — หยุดไมค์ กรุณาลดเสียง"); return }
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastDiag >= 250) {
                        lastDiag = now
                        diagnostics = "$aecLabel | delay ${dsp.delayMs} ms (estimate), corr ${(dsp.correlation*100).toInt()}%, protection ${(dsp.attenuation*100).toInt()}%"
                    }
                    var peak = 0f
                    for(i in 0 until n) {
                        val x = buf[i].toFloat(); filtered = alpha*(filtered+x-previous); previous=x
                        val y = filtered*gain; peak=max(peak,abs(y)); buf[i]=(y*volume).coerceIn(-29000f,29000f).toInt().toShort()
                    }
                    val p = (peak/32768*100).toInt().coerceIn(0,100)
                    if(p >= level) { level=p; hold=now+350; lastDecay=now }
                    else if(now > hold && now - lastDecay >= 10) {
                        val steps = ((now - lastDecay) / 10).toInt().coerceAtLeast(1)
                        level = max(p, level - 2 * steps); lastDecay = now
                    }
                    if(peak>=29000f) clipHold=now+500
                    clipping=now<clipHold
                }
                var offset=0; var zeroSince=0L
                while(offset<n && s.alive) {
                    val now = SystemClock.elapsedRealtime()
                    if (!s.verified && now > deadline) { halt(s,"หมดเวลาตรวจสอบเส้นทางเสียง"); return }
                    val written = synchronized(lock) {
                        if(!s.alive) return
                        if(s.verified && (t.routedDevice?.id != out.id || r.routedDevice?.id != mic.id)) { halt(s,"เส้นทางเสียงเปลี่ยน — หยุดไมค์"); return }
                        t.write(buf,offset,n-offset,AudioTrack.WRITE_NON_BLOCKING)
                    }
                    check(written>=0) { "ส่งเสียงไม่สำเร็จ (code $written)" }
                    if(written==0) {
                        if (zeroSince == 0L) zeroSince = now
                        else if (s.verified && now - zeroSince > 1000) { halt(s,"ลำโพงไม่ตอบสนอง — หยุดไมค์"); return }
                        Thread.sleep(2)
                    } else { dsp.reference(buf,offset,written); offset+=written; zeroSince=0L }
                }
            }
        } catch(e: Exception) { halt(s,e.message ?: "Audio error") }
        finally {
            synchronized(lock) { s.alive=false; silence(s); s.track=null; s.rec=null }
            runCatching { rec?.removeOnRoutingChangedListener(listener) }; runCatching { track?.removeOnRoutingChangedListener(listener) }
            dsp.clear(); runCatching { aec?.release() }; runCatching { rec?.stop() }; runCatching { rec?.release() }; runCatching { track?.release() }
            focus?.let { runCatching { am.abandonAudioFocusRequest(it) } }
            main.post { synchronized(lock) { if(active === s) { active=null; running=false; mode="IDLE"; level=0; clipping=false; protectionAttenuation=1f; diagnostics=""; stopSelf() } } }
        }
    }
    override fun onDestroy() {
        synchronized(lock) { active?.takeIf { it.owner === this }?.let { halt(it,"หยุดบริการ", isError = false) } }
        am.unregisterAudioDeviceCallback(callback); stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy()
    }
}

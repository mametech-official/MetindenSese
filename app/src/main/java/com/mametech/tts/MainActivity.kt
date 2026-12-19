package com.mametech.tts

import android.app.Activity
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {

    // assets icindeki model klasoru adi (README'ye bak)
    private val modelDir = "vits-piper-tr_TR-fettah-medium"
    private val modelFile = "tr_TR-fettah-medium.onnx"

    private var tts: OfflineTts? = null
    private var track: AudioTrack? = null
    private var lastAudio: GeneratedAudio? = null

    private lateinit var etText: EditText
    private lateinit var tvStatus: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var sbSpeed: SeekBar
    private lateinit var btnSpeak: Button
    private lateinit var btnSave: Button

    // 0..15 -> 0.5x .. 2.0x
    private fun speed(): Float = 0.5f + sbSpeed.progress * 0.1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etText = findViewById(R.id.etText)
        tvStatus = findViewById(R.id.tvStatus)
        tvSpeed = findViewById(R.id.tvSpeed)
        sbSpeed = findViewById(R.id.sbSpeed)
        btnSpeak = findViewById(R.id.btnSpeak)
        btnSave = findViewById(R.id.btnSave)

        sbSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                tvSpeed.text = "Hız: %.1fx".format(speed())
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        tvSpeed.text = "Hız: %.1fx".format(speed())

        btnSpeak.isEnabled = false
        btnSave.isEnabled = false
        tvStatus.text = "Model yükleniyor..."

        // Modeli arka planda yukle
        Thread {
            try {
                // espeak-ng-data gercek dosya yolu ister: ilk acilista
                // modeli assets'ten telefonun icine kopyala
                val base = File(filesDir, "tts")
                val target = File(base, modelDir)
                val marker = File(base, "$modelDir.done")
                if (!marker.exists()) {
                    runOnUiThread { tvStatus.text = "İlk açılış: model hazırlanıyor..." }
                    target.deleteRecursively()
                    copyAssetDir(modelDir, target)
                    marker.parentFile?.mkdirs()
                    marker.writeText("ok")
                }
                val dir = target.absolutePath
                modelPath = dir
                val config = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        vits = OfflineTtsVitsModelConfig(
                            model = "$dir/$modelFile",
                            tokens = "$dir/tokens.txt",
                            dataDir = "$dir/espeak-ng-data"
                        ),
                        numThreads = 2,
                        debug = false,
                        provider = "cpu"
                    )
                )
                tts = OfflineTts(config = config)
                runOnUiThread {
                    tvStatus.text = "Hazır"
                    btnSpeak.isEnabled = true
                }
            } catch (e: Throwable) {
                runOnUiThread { tvStatus.text = "Model yüklenemedi: ${e.message}" }
            }
        }.start()

        btnSpeak.setOnClickListener { speak() }
        btnSave.setOnClickListener { saveWav() }
    }

    private fun speak() {
        val text = etText.text.toString().trim()
        val engine = tts ?: return
        if (text.isEmpty()) return

        btnSpeak.isEnabled = false
        tvStatus.text = "Ses üretiliyor..."
        val sp = speed()

        Thread {
            try {
                val audio = engine.generate(text = text, sid = 0, speed = sp)
                if (audio.samples.isEmpty()) {
                    val d = diag()
                    runOnUiThread { tvStatus.text = "Ses üretilemedi (boş çıktı)\n$d" }
                    return@Thread
                }
                lastAudio = audio
                runOnUiThread {
                    tvStatus.text = "Çalıyor"
                    btnSave.isEnabled = true
                }
                play(audio)
                runOnUiThread { tvStatus.text = "Hazır" }
            } catch (e: Throwable) {
                runOnUiThread { tvStatus.text = "Hata: ${e.message}" }
            } finally {
                runOnUiThread { btnSpeak.isEnabled = true }
            }
        }.start()
    }

    private var modelPath = ""

    // Boş çıktıda hangi dosyalar var/yok gösterir
    private fun diag(): String {
        val e = File(modelPath, "espeak-ng-data")
        val names = listOf("phontab", "phondata", "phonindex", "intonations", "tr_dict", "lang", "voices")
        val flags = names.joinToString(" ") { n -> n + "=" + (if (File(e, n).exists()) "var" else "YOK") }
        val count = e.walkTopDown().count { it.isFile }
        val onnxMb = File(modelPath, modelFile).length() / 1024 / 1024
        val rate = tts?.sampleRate() ?: -1
        return "onnx=${onnxMb}MB, espeak dosya=$count, rate=$rate\n$flags"
    }

    private fun copyAssetDir(path: String, out: File) {
        val list = assets.list(path) ?: emptyArray()
        if (list.isEmpty()) {
            out.parentFile?.mkdirs()
            assets.open(path).use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            }
        } else {
            out.mkdirs()
            for (name in list) copyAssetDir("$path/$name", File(out, name))
        }
    }

    private fun play(audio: GeneratedAudio) {
        track?.release()
        val samples = audio.samples
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(audio.sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * 4)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        t.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        track = t
        t.play()
        // Bitene kadar bekle
        val ms = samples.size * 1000L / audio.sampleRate
        Thread.sleep(ms + 200)
    }

    private fun saveWav() {
        val audio = lastAudio ?: return
        val dir = getExternalFilesDir(null) ?: filesDir
        val file = File(dir, "ses_${System.currentTimeMillis()}.wav")
        val ok = audio.save(file.absolutePath)
        tvStatus.text = if (ok) "Kaydedildi: ${file.absolutePath}" else "Kaydedilemedi"
    }

    override fun onDestroy() {
        track?.release()
        tts?.release()
        super.onDestroy()
    }
}

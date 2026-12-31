package com.hvsa20.caloria

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private var photoUri: Uri? = null

    private lateinit var editPeso: EditText
    private lateinit var txtStatus: TextView
    private lateinit var imgPreview: ImageView
    private lateinit var btnAnalisar: Button
    private lateinit var progress: ProgressBar
    private lateinit var txtResultado: TextView

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) showPreview()
    }

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            photoUri = uri
            showPreview()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        editPeso = findViewById(R.id.editPeso)
        txtStatus = findViewById(R.id.txtStatus)
        imgPreview = findViewById(R.id.imgPreview)
        btnAnalisar = findViewById(R.id.btnAnalisar)
        progress = findViewById(R.id.progress)
        txtResultado = findViewById(R.id.txtResultado)

        findViewById<Button>(R.id.btnCamera).setOnClickListener {
            val dir = File(cacheDir, "fotos").apply { mkdirs() }
            val file = File.createTempFile("foto_", ".jpg", dir)
            photoUri = FileProvider.getUriForFile(this, packageName + ".fileprovider", file)
            cameraLauncher.launch(photoUri)
        }

        findViewById<Button>(R.id.btnGaleria).setOnClickListener {
            galleryLauncher.launch("image/*")
        }

        findViewById<Button>(R.id.btnSettings).setOnClickListener { showApiKeyDialog() }

        btnAnalisar.setOnClickListener { analyze() }
    }

    private fun showPreview() {
        txtStatus.text = getString(R.string.sem_foto).let { "Foto pronta! Toque em Analisar." }
        imgPreview.visibility = View.VISIBLE
        btnAnalisar.isEnabled = true
        try {
            imgPreview.setImageURI(photoUri)
        } catch (_: Exception) {
            imgPreview.visibility = View.GONE
        }
    }

    private fun analyze() {
        val key = prefs.apiKey
        if (key.isBlank()) {
            showApiKeyDialog()
            return
        }
        val uri = photoUri ?: return
        val weight = editPeso.text.toString().trim().toIntOrNull()

        btnAnalisar.isEnabled = false
        progress.visibility = View.VISIBLE
        txtResultado.text = getString(R.string.aguardando)

        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    GeminiService.analyze(key, encodeImage(uri), weight)
                }
            }
            progress.visibility = View.GONE
            btnAnalisar.isEnabled = true
            result.onSuccess { txtResultado.text = it }
                .onFailure {
                    txtResultado.text = getString(R.string.erro_analise) + "\n" + (it.message ?: it.toString())
                }
        }
    }

    private fun encodeImage(uri: Uri): String {
        val bitmap = loadBitmap(uri, 1280)
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        return android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
    }

    private fun loadBitmap(uri: Uri, maxSize: Int): Bitmap {
        return if (android.os.Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = minOf(maxSize.toFloat() / w, maxSize.toFloat() / h, 1f)
                if (scale < 1f) {
                    decoder.setTargetSize((w * scale).toInt(), (h * scale).toInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSize) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            contentResolver.openInputStream(uri).use {
                BitmapFactory.decodeStream(it, null, opts) ?: throw Exception("Nao foi possivel ler a imagem")
            } ?: throw Exception("Nao foi possivel ler a imagem")
        }
    }

    private fun showApiKeyDialog() {
        val input = EditText(this)
        input.hint = "AIza..."
        input.setText(prefs.apiKey)
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_titulo)
            .setMessage(R.string.dialog_msg)
            .setView(input)
            .setPositiveButton("Salvar") { _, _ ->
                prefs.apiKey = input.text.toString()
                android.widget.Toast.makeText(this, "Chave salva!", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}

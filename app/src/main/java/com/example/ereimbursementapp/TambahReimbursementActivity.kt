package com.example.ereimbursementapp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.firestore.FirebaseFirestore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.regex.Pattern
import kotlin.math.max
import kotlin.math.min

class TambahReimbursementActivity : AppCompatActivity() {

    private var currentPhotoUri: Uri? = null
    private var tempPhotoUri: Uri? = null // Tracker for the "in-progress" capture
    private lateinit var ivStruk: ImageView
    private lateinit var etTanggal: EditText
    private lateinit var etTotal: EditText
    private lateinit var etNamaToko: EditText

    // Variabel UI Baru untuk Material Design
    private lateinit var dropdownKategori: AutoCompleteTextView
    private lateinit var etDeskripsi: TextInputEditText

    private lateinit var btnSimpan: Button

    // 1. Permission Launcher
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            prepareAndLaunchCamera()
        } else {
            Toast.makeText(this, "Izin kamera diperlukan untuk fitur ini", Toast.LENGTH_LONG).show()
        }
    }

    // 2. Camera Launcher
    private val takePictureLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            // 🔥 Only lock in the new photo if the camera successfully took a picture!
            currentPhotoUri = tempPhotoUri

            currentPhotoUri?.let { uri ->
                ivStruk.setImageURI(uri)
                processOcr(uri)
            }
        } else {
            Toast.makeText(this, "Foto dibatalkan", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            enableEdgeToEdge()
            setContentView(R.layout.activity_tambah_reimbursement)

            // Inisialisasi View
            ivStruk = findViewById(R.id.ivStruk)
            etTanggal = findViewById(R.id.etTanggal)
            etTotal = findViewById(R.id.etTotal)
            etNamaToko = findViewById(R.id.etNamaToko)
            dropdownKategori = findViewById(R.id.dropdownKategori)
            etDeskripsi = findViewById(R.id.etDeskripsi)
            val btnPilihGambar = findViewById<Button>(R.id.btnPilihGambar)
            btnSimpan = findViewById(R.id.btnSimpan)

            // Setup Dropdown Kategori
            val kategoriList = listOf(
                "Konsumsi",
                "Transportasi",
                "Akomodasi",
                "Perlengkapan Kantor",
                "Lain-lain"
            )
            val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, kategoriList)
            dropdownKategori.setAdapter(adapter)

            // 🔥 STABILITY: Ensure fields are enabled by default as a fallback
            etTanggal.isEnabled = true
            etTotal.isEnabled = true

            // Restore state safely (Handle phone rotation)
            if (savedInstanceState != null) {
                currentPhotoUri = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    savedInstanceState.getParcelable("photo_uri", Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    savedInstanceState.getParcelable("photo_uri")
                }

                tempPhotoUri = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    savedInstanceState.getParcelable("temp_photo_uri", Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    savedInstanceState.getParcelable("temp_photo_uri")
                }

                currentPhotoUri?.let { ivStruk.setImageURI(it) }
            }

            // Auto-launch camera only on first fresh start
            if (savedInstanceState == null) {
                checkPermissionAndLaunch()
            }

            btnPilihGambar.setOnClickListener { checkPermissionAndLaunch() }
            btnSimpan.setOnClickListener { saveData() }

        } catch (e: Exception) {
            Log.e("TambahActivity", "Startup Error", e)
            Toast.makeText(this, "Kesalahan: ${e.message}", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun checkPermissionAndLaunch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            prepareAndLaunchCamera()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun prepareAndLaunchCamera() {
        // 🔥 Generate the path into the temporary variable first
        tempPhotoUri = createImageUri()
        tempPhotoUri?.let { uri ->
            try {
                takePictureLauncher.launch(uri)
            } catch (ex: Exception) {
                Toast.makeText(this, "Gagal membuka kamera: ${ex.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun createImageUri(): Uri? {
        return try {
            val imagesDir = File(externalCacheDir, "camera")
            if (!imagesDir.exists()) imagesDir.mkdirs()

            // 🔥 Physically create the empty file on the storage drive
            val imageFile = File.createTempFile("receipt_", ".jpg", imagesDir)

            FileProvider.getUriForFile(this, "${packageName}.fileprovider", imageFile)
        } catch (e: Exception) {
            Log.e("Camera", "Gagal membuat file", e)
            null
        }
    }

    private fun processOcr(uri: Uri) {
        Toast.makeText(this, "Membaca struk...", Toast.LENGTH_SHORT).show()
        try {
            val image = InputImage.fromFilePath(this, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val rawText = visionText.text

                    // 1. Detect Store Brand with Smart Fallback
                    etNamaToko.setText(detectStore(rawText))

                    // 2. Extract and Clean Date
                    val dateMatcher = DATE_PATTERN.matcher(rawText)
                    if (dateMatcher.find()) {
                        val cleanDate = dateMatcher.group(0)?.replace(Regex("\\s+"), "")
                        etTanggal.setText(cleanDate)
                        // 🔥 Smart Locking: Only disable if OCR successfully found the date
                        etTanggal.isEnabled = false
                    } else {
                        etTanggal.isEnabled = true
                    }

                    // 3. Extract and Clean Total Price
                    val totalMatcher = TOTAL_PATTERN.matcher(rawText)
                    var finalTotal = ""
                    while (totalMatcher.find()) {
                        finalTotal = totalMatcher.group(1)?.replace(Regex("\\D"), "") ?: ""
                    }

                    if (finalTotal.isNotEmpty()) {
                        etTotal.setText(finalTotal)
                        // 🔥 Smart Locking: Only disable if OCR successfully found the total
                        etTotal.isEnabled = false
                    } else {
                        etTotal.isEnabled = true
                    }

                    Toast.makeText(this, "Data Berhasil Terisi", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal OCR", Toast.LENGTH_SHORT).show()
        }
    }

    private fun detectStore(rawText: String): String {
        val upperText = rawText.uppercase()

        // 1. Check known stores first for 100% accuracy
        when {
            upperText.contains("INDOMARET") -> return "Indomaret"
            upperText.contains("ALFAMART") -> return "Alfamart"
            upperText.contains("SUPERINDO") -> return "Superindo"
            upperText.contains("LAWSON") -> return "Lawson"
            upperText.contains("HYPERMART") -> return "Hypermart"
        }

        // 2. SMART FALLBACK: If not found, grab the very first line of the receipt
        val firstLine = rawText.lines().firstOrNull { it.isNotBlank() }

        // 3. Clean it up and format it
        return if (firstLine != null && firstLine.length > 2) {
            firstLine.lowercase().split(" ").joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        } else {
            "Toko Tidak Dikenal"
        }
    }

    private fun saveData() {
        val uri = currentPhotoUri
        val tgl = etTanggal.text.toString()
        val totalValue = etTotal.text.toString()
        val kat = dropdownKategori.text.toString()
        val toko = etNamaToko.text.toString()
        val deskripsi = etDeskripsi.text.toString()

        // Validasi Logika
        if (tgl.isEmpty()) {
            Toast.makeText(this, "Harap isi tanggal pengeluaran!", Toast.LENGTH_SHORT).show()
            return
        }
        if (totalValue.isEmpty()) {
            Toast.makeText(this, "Harap isi total nominal!", Toast.LENGTH_SHORT).show()
            return
        }
        if (kat.isEmpty() || kat == "Kategori Pengeluaran") {
            Toast.makeText(this, "Harap pilih kategori pengeluaran!", Toast.LENGTH_SHORT).show()
            return
        }
        if (uri == null) {
            Toast.makeText(this, "Harap ambil foto struk terlebih dahulu!", Toast.LENGTH_SHORT).show()
            return
        }

        btnSimpan.isEnabled = false
        btnSimpan.text = "Memeriksa Duplikasi..."

        val sharedPrefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val email = sharedPrefs.getString("USER_EMAIL", "unknown@user.com")

        // 🔥 Cek Duplikasi Klaim (Mencegah Fraud)
        FirebaseFirestore.getInstance().collection("reimbursements")
            .whereEqualTo("userEmail", email)
            .whereEqualTo("tanggal", tgl)
            .whereEqualTo("namaToko", toko)
            .whereEqualTo("total", totalValue)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    btnSimpan.isEnabled = true
                    btnSimpan.text = "Simpan Data"
                    Toast.makeText(this, "❌ DITOLAK: Kuitansi ini sudah pernah Anda klaim sebelumnya!", Toast.LENGTH_LONG).show()
                } else {
                    btnSimpan.text = "Menyimpan..."
                    lanjutkanSimpanData(uri, tgl, totalValue, kat, toko, deskripsi, email)
                }
            }
            .addOnFailureListener { e ->
                btnSimpan.isEnabled = true
                btnSimpan.text = "Simpan Data"
                Toast.makeText(this, "Gagal memeriksa database: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun lanjutkanSimpanData(uri: Uri, tgl: String, totalValue: String, kat: String, toko: String, deskripsi: String, email: String?) {
        lifecycleScope.launch {
            try {
                val base64Image = withContext(Dispatchers.IO) {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }

                    val targetSize = 1024
                    options.inSampleSize = max(1, min(options.outWidth / targetSize, options.outHeight / targetSize))
                    options.inJustDecodeBounds = false

                    val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    val baos = ByteArrayOutputStream()
                    bitmap?.compress(Bitmap.CompressFormat.JPEG, 60, baos)
                    bitmap?.recycle()
                    Base64.encodeToString(baos.toByteArray(), Base64.DEFAULT)
                }

                val data = hashMapOf(
                    "namaToko" to toko,
                    "tanggal" to tgl,
                    "kategori" to kat,
                    "total" to totalValue,
                    "deskripsi" to deskripsi,
                    "imageBase64" to base64Image,
                    "status" to "Pending",
                    "userEmail" to (email ?: "unknown")
                )

                FirebaseFirestore.getInstance().collection("reimbursements").add(data)
                    .addOnSuccessListener {
                        Toast.makeText(this@TambahReimbursementActivity, "Tersimpan!", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                    .addOnFailureListener {
                        btnSimpan.isEnabled = true
                        btnSimpan.text = "Simpan Data"
                        Toast.makeText(this@TambahReimbursementActivity, "Gagal simpan ke database: ${it.message}", Toast.LENGTH_LONG).show()
                    }
            } catch (e: Exception) {
                btnSimpan.isEnabled = true
                btnSimpan.text = "Simpan Data"
                Toast.makeText(this@TambahReimbursementActivity, "Gagal mengolah foto: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putParcelable("photo_uri", currentPhotoUri)
        outState.putParcelable("temp_photo_uri", tempPhotoUri)
    }

    companion object {
        private val DATE_PATTERN = Pattern.compile("\\d{2}\\s*[/\\-.]\\s*\\d{2}\\s*[/\\-.]\\s*\\d{2,4}")
        private val TOTAL_PATTERN = Pattern.compile("(?i)TOTAL\\D*(\\d{1,3}(?:[.,\\s]*\\d{3})*)")
    }
}

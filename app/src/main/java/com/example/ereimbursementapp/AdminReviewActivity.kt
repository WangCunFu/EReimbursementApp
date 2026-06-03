package com.example.ereimbursementapp

import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.util.Base64
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat

class AdminReviewActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var documentId: String

    private val btnApprove by lazy { findViewById<Button>(R.id.btnApprove) }
    private val btnMarkTransferred by lazy { findViewById<Button>(R.id.btnMarkTransferred) }
    private val btnReject by lazy { findViewById<Button>(R.id.btnReject) }
    private val btnDelete by lazy { findViewById<Button>(R.id.btnDelete) } // 🆕 Tambahan Tombol Delete
    private val btnBack by lazy { findViewById<ImageView>(R.id.btnBack) }

    private val ivReceipt by lazy { findViewById<ImageView>(R.id.ivReceipt) }
    private val tvDiajukanOleh by lazy { findViewById<TextView>(R.id.tvDiajukanOleh) }
    private val tvNamaToko by lazy { findViewById<TextView>(R.id.tvNamaToko) }
    private val tvTanggal by lazy { findViewById<TextView>(R.id.tvTanggal) }
    private val tvKategori by lazy { findViewById<TextView>(R.id.tvKategori) }
    private val tvTotal by lazy { findViewById<TextView>(R.id.tvTotal) }
    private val tvStatus by lazy { findViewById<TextView>(R.id.tvStatus) }
    private val tvDeskripsi by lazy { findViewById<TextView>(R.id.tvDeskripsi) }

    // 🆕 btnDelete dimasukkan ke list agar otomatis di-disable saat loading
    private val actionButtons by lazy { listOf(btnApprove, btnMarkTransferred, btnReject, btnDelete) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_admin_review)

        db = FirebaseFirestore.getInstance()
        documentId = intent.getStringExtra("DOCUMENT_ID") ?: ""

        btnBack.setOnClickListener { finish() }

        if (documentId.isNotEmpty()) {
            loadData(documentId)
        } else {
            finish()
        }

        btnApprove.setOnClickListener { updateStatus("Disetujui") }
        btnMarkTransferred.setOnClickListener { updateStatus("Transferred") }
        btnReject.setOnClickListener { updateStatus("Ditolak") }

        // 🆕 Aksi ketika tombol Delete ditekan
        btnDelete.setOnClickListener { deleteData() }
    }

    private fun loadData(id: String) {
        db.collection("reimbursements").document(id).get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    tvDiajukanOleh.text = "Oleh: ${document.getString("userEmail") ?: "N/A"}"
                    tvNamaToko.text = document.getString("namaToko") ?: "Toko Tidak Dikenal"
                    tvTanggal.text = "Tanggal: ${document.getString("tanggal") ?: "-"}"
                    tvKategori.text = "Kategori: ${document.getString("kategori") ?: "-"}"
                    tvDeskripsi.text = document.getString("deskripsi") ?: "Tidak ada deskripsi"

                    // Format nominal uang agar rapi
                    val rawTotal = document.getString("total")?.toIntOrNull() ?: 0
                    val formatter = DecimalFormat("#,###")
                    tvTotal.text = "Total: Rp ${formatter.format(rawTotal)}"

                    // Atur teks dan warna Status secara dinamis
                    val status = document.getString("status") ?: "Pending"
                    tvStatus.text = "STATUS: ${status.uppercase()}"

                    when (status) {
                        "Disetujui" -> {
                            tvStatus.setTextColor(Color.parseColor("#10B981"))
                            tvStatus.setBackgroundColor(Color.parseColor("#D1FAE5"))
                        }
                        "Transferred" -> {
                            tvStatus.setTextColor(Color.parseColor("#2563EB"))
                            tvStatus.setBackgroundColor(Color.parseColor("#DBEAFE"))
                        }
                        "Ditolak" -> {
                            tvStatus.setTextColor(Color.parseColor("#EF4444"))
                            tvStatus.setBackgroundColor(Color.parseColor("#FEE2E2"))
                        }
                        else -> { // Pending
                            tvStatus.setTextColor(Color.parseColor("#F59E0B"))
                            tvStatus.setBackgroundColor(Color.parseColor("#FEF3C7"))
                        }
                    }

                    // Tampilkan gambar menggunakan Coroutines
                    val base64Image = document.getString("imageBase64") ?: ""
                    if (base64Image.isNotEmpty()) {
                        decodeAndShowImage(base64Image)
                    }
                }
            }
    }

    private fun decodeAndShowImage(base64String: String) {
        lifecycleScope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    val decodedString = Base64.decode(base64String, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(decodedString, 0, decodedString.size)
                }
                ivReceipt.setImageBitmap(bitmap)
            } catch (e: Exception) {
                // Ignore silent crash if image fails
            }
        }
    }

    private fun updateStatus(newStatus: String) {
        setButtonsEnabled(false)
        db.collection("reimbursements").document(documentId).update("status", newStatus)
            .addOnSuccessListener {
                Toast.makeText(this, "Berhasil!", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener {
                setButtonsEnabled(true)
                Toast.makeText(this, "Gagal mengubah status", Toast.LENGTH_SHORT).show()
            }
    }

    // 🆕 Fungsi Baru untuk Menghapus Data Secara Permanen
    private fun deleteData() {
        setButtonsEnabled(false) // Mengunci semua tombol
        db.collection("reimbursements").document(documentId).delete()
            .addOnSuccessListener {
                Toast.makeText(this, "Data dihapus secara permanen!", Toast.LENGTH_SHORT).show()
                finish() // Kembali ke daftar pengajuan
            }
            .addOnFailureListener {
                setButtonsEnabled(true)
                Toast.makeText(this, "Gagal menghapus data", Toast.LENGTH_SHORT).show()
            }
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        actionButtons.forEach { it.isEnabled = enabled }
    }
}
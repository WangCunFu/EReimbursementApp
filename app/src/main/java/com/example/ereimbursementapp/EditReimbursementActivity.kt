package com.example.ereimbursementapp

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.firebase.firestore.FirebaseFirestore

class EditReimbursementActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var documentId: String

    private lateinit var etNamaToko: EditText
    private lateinit var dropdownKategori: AutoCompleteTextView
    private lateinit var etTanggal: EditText
    private lateinit var etTotal: EditText
    private lateinit var etDeskripsi: EditText

    private lateinit var tvStatusWarning: TextView
    private lateinit var btnUpdate: MaterialButton
    private lateinit var btnDelete: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_edit_reimbursement)

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        db = FirebaseFirestore.getInstance()

        // Bind views
        etNamaToko = findViewById(R.id.etEditNamaToko)
        dropdownKategori = findViewById(R.id.dropdownEditKategori)
        etTanggal = findViewById(R.id.etEditTanggal)
        etTotal = findViewById(R.id.etEditTotal)
        etDeskripsi = findViewById(R.id.etEditDeskripsi)

        tvStatusWarning = findViewById(R.id.tvStatusWarning)
        btnUpdate = findViewById(R.id.btnUpdate)
        btnDelete = findViewById(R.id.btnDelete)

        // 1. Buka Kunci untuk kolom yang boleh diedit
        etNamaToko.isEnabled = true
        dropdownKategori.isEnabled = true
        etDeskripsi.isEnabled = true

        // 2. Setup Dropdown Kategori
        val kategoriList = listOf(
            "Konsumsi",
            "Transportasi",
            "Akomodasi",
            "Perlengkapan Kantor",
            "Lain-lain"
        )
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, kategoriList)
        dropdownKategori.setAdapter(adapter)

        // 3. Pastikan tombol Update dan Delete muncul secara default
        btnUpdate.visibility = View.VISIBLE
        btnDelete.visibility = View.VISIBLE

        documentId = intent.getStringExtra("DOCUMENT_ID") ?: ""

        if (documentId.isNotEmpty()) {
            loadDocumentData(documentId)
        } else {
            Toast.makeText(this, "Data tidak valid!", Toast.LENGTH_SHORT).show()
            finish()
        }

        // 4. Aksi untuk menyimpan perubahan
        btnUpdate.setOnClickListener {
            updateDataKeFirebase()
        }

        // 5. Aksi untuk menghapus data
        btnDelete.setOnClickListener {
            hapusDataDariFirebase()
        }
    }

    private fun loadDocumentData(id: String) {
        db.collection("reimbursements").document(id).get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    etNamaToko.setText(document.getString("namaToko") ?: "")

                    // Gunakan parameter 'false' agar dropdown tidak langsung terbuka saat teks diisi
                    dropdownKategori.setText(document.getString("kategori") ?: "", false)

                    etTanggal.setText(document.getString("tanggal") ?: "")
                    etTotal.setText(document.getString("total") ?: "")
                    etDeskripsi.setText(document.getString("deskripsi") ?: "")

                    val status = document.getString("status") ?: "Pending"
                    tvStatusWarning.text = "Status Pengajuan: $status"

                    val statusColor = when (status) {
                        "Disetujui", "Transferred" -> Color.parseColor("#10B981") // Hijau
                        "Ditolak" -> Color.parseColor("#EF4444") // Merah
                        else -> Color.parseColor("#F59E0B") // Kuning/Oranye
                    }
                    tvStatusWarning.setTextColor(statusColor)

                    // LOGIKA KEAMANAN: Jika sudah disetujui/ditransfer, staf tidak boleh ngedit atau hapus lagi!
                    if (status == "Disetujui" || status == "Transferred") {
                        etNamaToko.isEnabled = false
                        dropdownKategori.isEnabled = false
                        etDeskripsi.isEnabled = false

                        // Sembunyikan tombol aksi
                        btnUpdate.visibility = View.GONE
                        btnDelete.visibility = View.GONE

                        tvStatusWarning.text = "Status: $status (Data telah dikunci)"
                    }
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Gagal memuat data dari server", Toast.LENGTH_SHORT).show()
            }
    }

    private fun updateDataKeFirebase() {
        val tokoBaru = etNamaToko.text.toString().trim()
        val kategoriBaru = dropdownKategori.text.toString().trim()
        val deskripsiBaru = etDeskripsi.text.toString().trim()

        // Validasi input
        if (tokoBaru.isEmpty() || kategoriBaru.isEmpty() || deskripsiBaru.isEmpty()) {
            Toast.makeText(this, "Semua kolom yang bisa diedit harus diisi!", Toast.LENGTH_SHORT).show()
            return
        }

        btnUpdate.isEnabled = false
        btnUpdate.text = "Menyimpan..."
        btnDelete.isEnabled = false // Kunci juga tombol delete agar tidak diklik ganda

        // Hanya update field yang diizinkan (Tanggal, Total, dan Foto tetap aman)
        val updateMap = mapOf(
            "namaToko" to tokoBaru,
            "kategori" to kategoriBaru,
            "deskripsi" to deskripsiBaru
        )

        db.collection("reimbursements").document(documentId)
            .update(updateMap)
            .addOnSuccessListener {
                Toast.makeText(this, "Perubahan berhasil disimpan!", Toast.LENGTH_SHORT).show()
                finish() // Tutup halaman dan kembali
            }
            .addOnFailureListener { e ->
                btnUpdate.isEnabled = true
                btnDelete.isEnabled = true
                btnUpdate.text = "Simpan Perubahan"
                Toast.makeText(this, "Gagal menyimpan: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun hapusDataDariFirebase() {
        btnDelete.isEnabled = false
        btnUpdate.isEnabled = false
        btnDelete.text = "Menghapus..."

        db.collection("reimbursements").document(documentId).delete()
            .addOnSuccessListener {
                Toast.makeText(this, "Data berhasil dihapus!", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                btnDelete.isEnabled = true
                btnUpdate.isEnabled = true
                btnDelete.text = "Hapus Pengajuan"
                Toast.makeText(this, "Gagal menghapus data: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }
}
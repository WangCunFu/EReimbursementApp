package com.example.ereimbursementapp

import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.FirebaseFirestore

class ReportActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_report)

        // 1. Connect the Back Button to close this screen safely
        findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            finish()
        }

        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)

        // Enable JavaScript and DOM Storage for robust rendering
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true

        // Connect the ProgressBar to the WebView loading state
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress == 100) {
                    progressBar.visibility = android.view.View.GONE
                } else {
                    progressBar.visibility = android.view.View.VISIBLE
                    progressBar.progress = newProgress
                }
            }
        }

        db = FirebaseFirestore.getInstance()
        generateReport()
    }

    private fun generateReport() {
        val sharedPreferences = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val role = sharedPreferences.getString("ROLE", "STAFF")
        val loggedInEmail = sharedPreferences.getString("USER_EMAIL", "")

        val collectionReference = db.collection("reimbursements")
        val query = if (role == "ADMIN") {
            collectionReference // Admin sees company-wide report
        } else {
            collectionReference.whereEqualTo("userEmail", loggedInEmail) // Staff sees personal report
        }

        // Show progress bar while fetching data from Firestore
        progressBar.visibility = android.view.View.VISIBLE

        query.get()
            .addOnSuccessListener { documents ->
                var totalExpenses = 0
                var approvedCount = 0
                var pendingCount = 0
                var rejectedCount = 0

                val tableRowsBuilder = java.lang.StringBuilder()
                val formatter = java.text.DecimalFormat("#,###")

                for (document in documents) {
                    val tanggal = document.getString("tanggal") ?: "-"
                    val kategori = document.getString("kategori") ?: "-"
                    val status = document.getString("status") ?: "Pending"
                    val total = document.getString("total")?.toIntOrNull() ?: 0

                    // Hitung jumlah berdasarkan status asli
                    when (status) {
                        "Disetujui", "Transferred" -> {
                            totalExpenses += total
                            approvedCount++
                        }
                        "Ditolak" -> {
                            rejectedCount++
                        }
                        else -> {
                            pendingCount++
                        }
                    }

                    // Warna sesuai brand palette
                    val statusColor = when(status) {
                        "Disetujui" -> "#10B981" // Emerald
                        "Ditolak" -> "#EF4444" // Rose Red
                        "Transferred" -> "#2563EB" // Tech Blue
                        else -> "#F59E0B" // Amber
                    }

                    // PERBAIKAN: Memperpendek teks status agar rapi di tabel
                    val displayStatus = when(status) {
                        "Disetujui" -> "Setuju"
                        "Transferred" -> "Selesai"
                        "Ditolak" -> "Tolak"
                        else -> "Pending"
                    }

                    tableRowsBuilder.append("""
                        <tr>
                            <td>$tanggal</td>
                            <td>$kategori</td>
                            <td>Rp ${formatter.format(total)}</td>
                            <td><span style="color: $statusColor; font-weight: bold;">$displayStatus</span></td>
                        </tr>
                    """.trimIndent())
                }

                val tableRows = tableRowsBuilder.toString()
                val formattedTotalExpenses = formatter.format(totalExpenses)

                // UPGRADED HTML/CSS: Menambahkan white-space nowrap dan scroll container
                val htmlContent = """
                    <!DOCTYPE html>
                    <html>
                    <head>
                        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                        <style>
                            * { box-sizing: border-box; }
                            
                            body { margin: 0; padding: 20px; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #0F172A; background-color: #F8FAFC; }
                            h2 { text-align: center; color: #0F172A; font-size: 22px; margin-bottom: 24px;}
                            
                            .summary-card { width: 100%; background-color: #FFFFFF; padding: 20px; border-radius: 12px; margin-bottom: 24px; border: 1px solid #E2E8F0; border-left: 6px solid #2563EB; box-shadow: 0 1px 3px rgba(0,0,0,0.05); }
                            .summary-card p { margin: 0 0 4px 0; color: #64748B; font-size: 14px; }
                            .summary-card h3 { margin: 0 0 16px 0; font-size: 28px; color: #2563EB; }
                            
                            .stats-row { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 8px; font-size: 13px; font-weight: 600; color: #475569; }
                            
                            /* Container baru agar tabel bisa digeser jika kepanjangan */
                            .table-container { width: 100%; overflow-x: auto; background-color: #FFFFFF; border-radius: 12px; border: 1px solid #E2E8F0; box-shadow: 0 1px 3px rgba(0,0,0,0.05); }
                            
                            table { width: 100%; border-collapse: collapse; min-width: 400px; font-size: 13px; }
                            
                            /* Perbaikan teks memotong ke bawah */
                            th, td { padding: 14px 12px; text-align: left; border-bottom: 1px solid #F1F5F9; white-space: nowrap; }
                            
                            th { background-color: #F8FAFC; color: #64748B; font-weight: 700; text-transform: uppercase; font-size: 11px; letter-spacing: 0.5px; }
                            
                            /* Mengizinkan kategori memotong ke bawah HANYA JIKA sangat terpaksa */
                            td:nth-child(2) { white-space: normal; word-break: break-word; min-width: 90px; }
                            
                            tr:last-child td { border-bottom: none; }
                        </style>
                    </head>
                    <body>
                        <h2>Ringkasan Keuangan</h2>
                        
                        <div class="summary-card">
                            <p>Total Pengeluaran Disetujui</p>
                            <h3>Rp $formattedTotalExpenses</h3>
                            <div class="stats-row">
                                <span style="color: #10B981">✔ $approvedCount Disetujui</span>
                                <span style="color: #F59E0B">⏳ $pendingCount Menunggu</span>
                                <span style="color: #EF4444">✖ $rejectedCount Ditolak</span>
                            </div>
                        </div>

                        <div class="table-container">
                            <table>
                                <tr>
                                    <th>Tanggal</th>
                                    <th>Kategori</th>
                                    <th>Total</th>
                                    <th>Status</th>
                                </tr>
                                $tableRows
                            </table>
                        </div>
                    </body>
                    </html>
                """.trimIndent()

                // Load the HTML string. The WebChromeClient will handle hiding the progress bar automatically.
                webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
            }
            .addOnFailureListener {
                progressBar.visibility = android.view.View.GONE
                Toast.makeText(this, "Gagal memuat data laporan", Toast.LENGTH_SHORT).show()
            }
    }
}
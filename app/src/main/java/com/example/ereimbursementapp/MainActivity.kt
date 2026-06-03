package com.example.ereimbursementapp

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class MainActivity : AppCompatActivity() {

    private lateinit var rvReimbursement: RecyclerView
    private lateinit var reimbursementList: ArrayList<Reimbursement>
    private lateinit var adapter: ReimbursementAdapter
    private lateinit var db: FirebaseFirestore
    private var firestoreListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        // 1. Unified User Preference Access
        val sharedPreferences = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val role = sharedPreferences.getString("ROLE", "STAFF") ?: "STAFF"
        val loggedInEmail = sharedPreferences.getString("USER_EMAIL", "") ?: ""

        setupUI(role, sharedPreferences)
        setupRecyclerView(role)
        setupSearch()

        fetchData(role, loggedInEmail)
    }

    private fun setupUI(role: String, sharedPreferences: android.content.SharedPreferences) {
        val btnTambah = findViewById<Button>(R.id.btnTambah)

        // 🔥 UI SECURITY: Hide the button if the user is an Admin
        if (role == "ADMIN") {
            btnTambah.visibility = View.GONE
        } else {
            btnTambah.visibility = View.VISIBLE
            btnTambah.setOnClickListener {
                startActivity(Intent(this, TambahReimbursementActivity::class.java))
            }
        }

        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            com.google.firebase.auth.FirebaseAuth.getInstance().signOut()
            sharedPreferences.edit().clear().apply()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        findViewById<Button>(R.id.btnLaporan).setOnClickListener {
            startActivity(Intent(this, ReportActivity::class.java))
        }
    }

    private fun setupRecyclerView(role: String) {
        rvReimbursement = findViewById(R.id.rvReimbursement)
        rvReimbursement.layoutManager = LinearLayoutManager(this)
        rvReimbursement.setHasFixedSize(true)

        reimbursementList = arrayListOf()
        adapter = ReimbursementAdapter(reimbursementList, userRole = role)
        rvReimbursement.adapter = adapter
    }

    private fun setupSearch() {
        findViewById<EditText>(R.id.etSearch).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filter(s.toString())
            }
        })
    }

    private fun filter(text: String) {
        val searchText = text.lowercase()
        val filteredList = if (searchText.isEmpty()) {
            reimbursementList
        } else {
            reimbursementList.filter {(it.kategori?.lowercase()?.contains(searchText) ?: false) ||
                    (it.tanggal?.lowercase()?.contains(searchText) ?: false)
            }
        }
        adapter.filterList(ArrayList(filteredList))
    }

    private fun fetchData(role: String, loggedInEmail: String) {
        db = FirebaseFirestore.getInstance()
        val collection = db.collection("reimbursements")

        // RBAC: Secure query filtering at the source
        val query = if (role == "ADMIN") {
            collection
        } else {
            collection.whereEqualTo("userEmail", loggedInEmail)
        }

        firestoreListener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e("MainActivity", "Firestore Listen Error", error)
                return@addSnapshotListener
            }

            snapshot?.let {
                // Efficiently map documents to objects and inject the Document ID
                val items = it.documents.mapNotNull { doc ->
                    doc.toObject(Reimbursement::class.java)?.apply { id = doc.id }
                }

                reimbursementList.clear()
                reimbursementList.addAll(items)
                adapter.filterList(reimbursementList)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Stop the listener to prevent memory leaks
        firestoreListener?.remove()
    }
}
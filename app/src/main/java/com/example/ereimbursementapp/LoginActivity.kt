package com.example.ereimbursementapp

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    override fun onStart() {
        super.onStart()
        // 🔥 IMPROVEMENT: Auto-login if session exists
        if (auth.currentUser != null) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val etEmail = findViewById<EditText>(R.id.etEmail)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)

        btnLogin.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString()

            if (email.isNotEmpty() && password.isNotEmpty()) {
                // UI Feedback: Disable button to prevent double-tap
                btnLogin.isEnabled = false
                btnLogin.text = "Mohon Tunggu..."

                auth.signInWithEmailAndPassword(email, password)
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            fetchUserRoleAndNavigate(email)
                        } else {
                            btnLogin.isEnabled = true
                            btnLogin.text = "Login"
                            Toast.makeText(this, "Login Gagal: ${task.exception?.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
            } else {
                Toast.makeText(this, "Isi semua bidang!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun fetchUserRoleAndNavigate(email: String) {
        // 🔥 THESIS BEST PRACTICE: Fetch role from Firestore instead of hardcoding
        db.collection("users").document(email).get()
            .addOnSuccessListener { document ->
                val role = document.getString("role") ?: "STAFF" // Default to STAFF

                getSharedPreferences("UserPrefs", MODE_PRIVATE).edit().apply {
                    putString("USER_EMAIL", email)
                    putString("ROLE", role)
                    apply()
                }

                Toast.makeText(this, "Login Berhasil ($role)", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
            .addOnFailureListener {
                // If role fetch fails, we still have the Auth session, but we can't determine RBAC
                auth.signOut()
                findViewById<Button>(R.id.btnLogin).isEnabled = true
                Toast.makeText(this, "Gagal sinkronisasi role", Toast.LENGTH_SHORT).show()
            }
    }
}
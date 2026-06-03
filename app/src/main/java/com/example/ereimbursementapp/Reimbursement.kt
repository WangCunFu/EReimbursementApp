package com.example.ereimbursementapp

data class Reimbursement(
    var id: String = "",
    var namaToko: String = "", // 🆕 Added to match Firestore
    var tanggal: String = "",
    var kategori: String = "",
    var total: String = "",
    var deskripsi: String = "",
    var status: String = "",
    var imageBase64: String = "",
    var userEmail: String = ""
)
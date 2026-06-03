package com.example.ereimbursementapp

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ReimbursementAdapter(
    private var reimbursementList: ArrayList<Reimbursement>,
    private val userRole: String
) : RecyclerView.Adapter<ReimbursementAdapter.ReimbursementViewHolder>() {

    class ReimbursementViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvNamaToko: TextView = itemView.findViewById(R.id.tvNamaToko)
        val tvKategori: TextView = itemView.findViewById(R.id.tvKategori)
        val tvTanggal: TextView = itemView.findViewById(R.id.tvTanggal)
        val tvTotal: TextView = itemView.findViewById(R.id.tvTotal)
        val tvStatus: TextView = itemView.findViewById(R.id.tvStatus)
        val ivStruk: ImageView = itemView.findViewById(R.id.ivStruk)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReimbursementViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_reimbursement, parent, false)
        return ReimbursementViewHolder(view)
    }

    override fun onBindViewHolder(holder: ReimbursementViewHolder, position: Int) {
        val currentItem = reimbursementList[position]
        val context = holder.itemView.context

        holder.tvNamaToko.text = currentItem.namaToko
        holder.tvKategori.text = currentItem.kategori
        holder.tvTanggal.text = currentItem.tanggal
        holder.tvTotal.text = "Rp ${currentItem.total}"
        holder.tvStatus.text = currentItem.status

        val statusColor = when(currentItem.status) {
            "Disetujui" -> Color.parseColor("#10B981")
            "Ditolak" -> Color.parseColor("#EF4444")
            "Transferred" -> Color.parseColor("#2563EB")
            else -> Color.parseColor("#F59E0B")
        }
        holder.tvStatus.setTextColor(statusColor)

        if (currentItem.imageBase64.isNotEmpty()) {
            try {
                val imageBytes = Base64.decode(currentItem.imageBase64, Base64.DEFAULT)
                val decodedImage = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                holder.ivStruk.setImageBitmap(decodedImage)
            } catch (e: Exception) { }
        }

        holder.itemView.setOnClickListener {
            val destination = if (userRole == "ADMIN") AdminReviewActivity::class.java
            else EditReimbursementActivity::class.java

            val intent = Intent(context, destination).apply {
                putExtra("DOCUMENT_ID", currentItem.id)
                if (userRole != "ADMIN") {
                    putExtra("NAMA_TOKO", currentItem.namaToko)
                    putExtra("TANGGAL", currentItem.tanggal)
                    putExtra("KATEGORI", currentItem.kategori)
                    putExtra("TOTAL", currentItem.total)
                    putExtra("DESKRIPSI", currentItem.deskripsi)
                }
            }
            context.startActivity(intent)
        }
    }

    override fun getItemCount(): Int {
        return reimbursementList.size
    }

    fun filterList(filteredList: ArrayList<Reimbursement>) {
        reimbursementList = filteredList
        notifyDataSetChanged()
    }
}

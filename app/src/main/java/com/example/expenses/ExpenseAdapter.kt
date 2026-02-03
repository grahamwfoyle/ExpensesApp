package com.example.expenses

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

class ExpenseAdapter(private val onItemClick: (Expense) -> Unit) :
    ListAdapter<Expense, ExpenseAdapter.ExpenseViewHolder>(ExpenseDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ExpenseViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_expense, parent, false)
        return ExpenseViewHolder(view, onItemClick)
    }

    override fun onBindViewHolder(holder: ExpenseViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ExpenseViewHolder(itemView: View, val onItemClick: (Expense) -> Unit) :
        RecyclerView.ViewHolder(itemView) {
        private val descriptionView: TextView = itemView.findViewById(R.id.textViewDescription)
        private val dateView: TextView = itemView.findViewById(R.id.textViewDate)
        private val amountView: TextView = itemView.findViewById(R.id.textViewAmount)
        private var currentExpense: Expense? = null

        init {
            itemView.setOnClickListener {
                currentExpense?.let { onItemClick(it) }
            }
        }

        fun bind(expense: Expense) {
            currentExpense = expense
            descriptionView.text = expense.description
            amountView.text = String.format("£%.2f", expense.amount)
            
            val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            dateView.text = dateFormat.format(Date(expense.date))
        }
    }

    class ExpenseDiffCallback : DiffUtil.ItemCallback<Expense>() {
        override fun areItemsTheSame(oldItem: Expense, newItem: Expense): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: Expense, newItem: Expense): Boolean {
            return oldItem == newItem
        }
    }
}

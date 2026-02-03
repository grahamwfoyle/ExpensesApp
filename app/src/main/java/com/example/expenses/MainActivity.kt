package com.example.expenses

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.utils.ColorTemplate
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private val expenseViewModel: ExpenseViewModel by viewModels()
    private lateinit var adapter: ExpenseAdapter
    private lateinit var totalAmountTextView: TextView
    private lateinit var monthSelectorTextView: TextView
    private lateinit var clearFilterButton: ImageButton
    private lateinit var showChartButton: Button
    
    private val categories = arrayOf("Council Tax", "Water Rates", "Electricity", "Gas", "Rent", "Mortgage", "Internet", "Groceries")
    
    private var filteredMonth = -1
    private var filteredYear = -1
    private var currentFilteredExpenses: List<Expense> = emptyList()

    private val createCsvFileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                writeCsvToUri(uri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        totalAmountTextView = findViewById(R.id.textViewTotalAmount)
        monthSelectorTextView = findViewById(R.id.textViewMonthSelector)
        clearFilterButton = findViewById(R.id.buttonClearFilter)
        showChartButton = findViewById(R.id.buttonShowChart)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val recyclerView = findViewById<RecyclerView>(R.id.recyclerViewExpenses)
        adapter = ExpenseAdapter { expense ->
            showEditDeleteDialog(expense)
        }
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)

        expenseViewModel.allExpenses.observe(this) { expenses ->
            applyFilterAndDisplay(expenses)
        }

        findViewById<FloatingActionButton>(R.id.fabAddExpense).setOnClickListener {
            showAddExpenseDialog()
        }

        monthSelectorTextView.setOnClickListener {
            showMonthYearPickerDialog()
        }

        clearFilterButton.setOnClickListener {
            resetFilter()
        }

        showChartButton.setOnClickListener {
            showPieChartDialog()
        }
    }

    private fun resetFilter() {
        filteredMonth = -1
        filteredYear = -1
        monthSelectorTextView.text = getString(R.string.all_time)
        clearFilterButton.visibility = View.GONE
        expenseViewModel.allExpenses.value?.let { applyFilterAndDisplay(it) }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menu?.add(Menu.NONE, 1, Menu.NONE, getString(R.string.export_to_csv))
        menu?.add(Menu.NONE, 2, Menu.NONE, getString(R.string.help))
        menu?.add(Menu.NONE, 3, Menu.NONE, getString(R.string.delete_all_data))
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            1 -> promptToSaveCsv()
            2 -> showHelpDialog()
            3 -> {
                AlertDialog.Builder(this)
                    .setTitle(getString(R.string.delete_all_data))
                    .setMessage(getString(R.string.delete_all_confirmation))
                    .setPositiveButton(getString(R.string.delete)) { _, _ ->
                        expenseViewModel.allExpenses.value?.forEach { expenseViewModel.delete(it) }
                        resetFilter()
                    }
                    .setNegativeButton(getString(R.string.cancel), null)
                    .show()
            }
        }
        return super.onOptionsItemSelected(item)
    }

    private fun showHelpDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_help, null)
        AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton(getString(R.string.got_it), null)
            .show()
    }

    private fun promptToSaveCsv() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/csv"
            putExtra(Intent.EXTRA_TITLE, "household_expenses.csv")
        }
        createCsvFileLauncher.launch(intent)
    }

    private fun writeCsvToUri(uri: Uri) {
        val expenses = currentFilteredExpenses.ifEmpty { expenseViewModel.allExpenses.value } ?: emptyList()
        if (expenses.isEmpty()) {
            Toast.makeText(this, getString(R.string.no_data_to_export), Toast.LENGTH_SHORT).show()
            return
        }

        val header = "Date,Description,Amount\n"
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        
        val csvContent = StringBuilder(header)
        for (expense in expenses) {
            val date = sdf.format(Date(expense.date))
            csvContent.append("\"$date\",\"${expense.description}\",${expense.amount}\n")
        }

        try {
            contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(csvContent.toString().toByteArray())
            }
            Toast.makeText(this, getString(R.string.exported_successfully), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            val failedMsg = getString(R.string.export_failed, e.message)
            Toast.makeText(this, failedMsg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyFilterAndDisplay(expenses: List<Expense>) {
        currentFilteredExpenses = expenses.filter { expense ->
            val cal = Calendar.getInstance()
            cal.timeInMillis = expense.date
            val matchesYear = if (filteredYear == -1) true else cal.get(Calendar.YEAR) == filteredYear
            val matchesMonth = if (filteredMonth == -1) true else cal.get(Calendar.MONTH) == filteredMonth
            matchesYear && matchesMonth
        }
        adapter.submitList(currentFilteredExpenses)
        updateTotal(currentFilteredExpenses)
    }

    private fun showMonthYearPickerDialog() {
        val monthsStrings = arrayOf("Whole Year", "January", "February", "March", "April", "May", "June", 
                            "July", "August", "September", "October", "November", "December")
        val cal = Calendar.getInstance()
        val years = mutableListOf<String>()
        val currentYear = cal.get(Calendar.YEAR)
        val startYear = if (currentYear < 2025) 2025 else currentYear
        for (i in startYear downTo 2020) {
            years.add(i.toString())
        }

        AlertDialog.Builder(this)
            .setTitle("Select Year First")
            .setItems(years.toTypedArray()) { _, yearIndex ->
                val pickedYear = years[yearIndex].toInt()
                AlertDialog.Builder(this)
                    .setTitle("Select Month for $pickedYear")
                    .setItems(monthsStrings) { _, monthIndex ->
                        if (monthIndex == 0) {
                            filteredMonth = -1
                            filteredYear = pickedYear
                            monthSelectorTextView.text = getString(R.string.all_year, pickedYear)
                        } else {
                            filteredMonth = monthIndex - 1
                            filteredYear = pickedYear
                            monthSelectorTextView.text = "${monthsStrings[monthIndex]} $pickedYear"
                        }
                        clearFilterButton.visibility = View.VISIBLE
                        expenseViewModel.allExpenses.value?.let { applyFilterAndDisplay(it) }
                    }
                    .show()
            }
            .show()
    }

    private fun updateTotal(expenses: List<Expense>) {
        val total = expenses.sumOf { it.amount }
        totalAmountTextView.text = String.format("£%.2f", total)
    }

    private fun showPieChartDialog() {
        if (currentFilteredExpenses.isEmpty()) {
            AlertDialog.Builder(this).setMessage("No data to display in chart.").setPositiveButton(getString(R.string.got_it), null).show()
            return
        }

        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_chart, null)
        val pieChart = dialogView.findViewById<PieChart>(R.id.pieChart)
        val titleView = dialogView.findViewById<TextView>(R.id.textViewChartTitle)
        
        titleView.text = "Breakdown: ${monthSelectorTextView.text}"

        val groupedData = currentFilteredExpenses.groupBy { it.description }
            .mapValues { entry -> entry.value.sumOf { it.amount } }

        val entries = groupedData.map { (desc, total) ->
            PieEntry(total.toFloat(), desc)
        }

        val dataSet = PieDataSet(entries, "")
        dataSet.colors = ColorTemplate.MATERIAL_COLORS.toList()
        dataSet.valueTextSize = 14f
        
        dataSet.valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                return String.format("£%.2f", value)
            }
        }
        
        val data = PieData(dataSet)
        pieChart.data = data
        pieChart.description.isEnabled = false
        pieChart.centerText = "Expenses"
        pieChart.animateY(1000)
        pieChart.invalidate()

        AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton(getString(R.string.got_it), null)
            .show()
    }

    private fun showAddExpenseDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_expense, null)
        val editDescription = dialogView.findViewById<AutoCompleteTextView>(R.id.autoCompleteDescription)
        val editAmount = dialogView.findViewById<TextInputEditText>(R.id.editTextAmount)
        val editDate = dialogView.findViewById<TextInputEditText>(R.id.editTextDate)

        val categoryAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, categories)
        editDescription.setAdapter(categoryAdapter)

        var selectedDate = System.currentTimeMillis()
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        editDate.setText(sdf.format(Date(selectedDate)))

        editDate.setOnClickListener {
            val datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(getString(R.string.select_date))
                .setSelection(selectedDate)
                .build()

            datePicker.addOnPositiveButtonClickListener { selection ->
                selectedDate = selection
                editDate.setText(sdf.format(Date(selectedDate)))
            }
            datePicker.show(supportFragmentManager, "DATE_PICKER")
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.add_new_expense))
            .setView(dialogView)
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                val description = editDescription.text.toString()
                val amount = editAmount.text.toString().toDoubleOrNull() ?: 0.0
                if (description.isNotEmpty()) {
                    val expense = Expense(description = description, amount = amount, date = selectedDate)
                    expenseViewModel.insert(expense)
                }
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private fun showEditDeleteDialog(expense: Expense) {
        val options = arrayOf(getString(R.string.update), getString(R.string.delete))
        AlertDialog.Builder(this)
            .setTitle(expense.description)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showEditExpenseDialog(expense)
                    1 -> expenseViewModel.delete(expense)
                }
            }
            .show()
    }

    private fun showEditExpenseDialog(expense: Expense) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_expense, null)
        val dialogTitle = dialogView.findViewById<TextView>(R.id.textViewDialogTitle)
        dialogTitle.text = getString(R.string.edit_expense)
        
        val editDescription = dialogView.findViewById<AutoCompleteTextView>(R.id.autoCompleteDescription)
        val editAmount = dialogView.findViewById<TextInputEditText>(R.id.editTextAmount)
        val editDate = dialogView.findViewById<TextInputEditText>(R.id.editTextDate)

        editDescription.setText(expense.description)
        editAmount.setText(expense.amount.toString())
        
        var selectedDate = expense.date
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        editDate.setText(sdf.format(Date(selectedDate)))

        val categoryAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, categories)
        editDescription.setAdapter(categoryAdapter)

        editDate.setOnClickListener {
            val datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(getString(R.string.select_date))
                .setSelection(selectedDate)
                .build()

            datePicker.addOnPositiveButtonClickListener { selection ->
                selectedDate = selection
                editDate.setText(sdf.format(Date(selectedDate)))
            }
            datePicker.show(supportFragmentManager, "DATE_PICKER")
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.edit_expense))
            .setView(dialogView)
            .setPositiveButton(getString(R.string.update)) { _, _ ->
                val description = editDescription.text.toString()
                val amount = editAmount.text.toString().toDoubleOrNull() ?: 0.0
                if (description.isNotEmpty()) {
                    val updatedExpense = expense.copy(description = description, amount = amount, date = selectedDate)
                    expenseViewModel.update(updatedExpense)
                }
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }
}

package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.CustomerRecord
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentRecord
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageHealthStats(
    val tempCacheBytes: Long,
    val protectedDocBytes: Long,
    val protectedDocCount: Int,
    val customerRecordCount: Int,
    val paymentRecordCount: Int,
    val freeTierLimitBytes: Long = 1024L * 1024L * 1024L // 1 GiB Firestore free tier
) {
    val estimatedCloudBytes: Long
        get() = protectedDocBytes + (customerRecordCount * 2048L) + (paymentRecordCount * 768L)
    val usageFraction: Float
        get() = (estimatedCloudBytes.toFloat() / freeTierLimitBytes.toFloat()).coerceIn(0f, 1f)
    val isApproachingLimit: Boolean
        get() = usageFraction >= 0.80f
}

object ReportExporter {

    private val dateFormatter = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
    }

    private fun formatTimestamp(epochMs: Long = System.currentTimeMillis()): String =
        dateFormatter.get()?.format(Date(epochMs)).orEmpty()

    private fun getExportsDir(context: Context): File {
        return File(context.cacheDir, "exports").apply { mkdirs() }
    }

    fun calculateTempCacheBytes(context: Context): Long {
        fun dirSize(file: File): Long {
            if (!file.exists()) return 0L
            if (file.isFile) return file.length()
            return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
        }
        return dirSize(context.cacheDir)
    }

    fun clearTemporaryCache(context: Context): Long {
        val before = calculateTempCacheBytes(context)
        context.cacheDir.listFiles()?.forEach { child ->
            child.deleteRecursively()
        }
        val after = calculateTempCacheBytes(context)
        return (before - after).coerceAtLeast(0L)
    }

    fun exportBusinessReportPdf(
        context: Context,
        customers: List<CustomerRecord>,
        payments: List<PaymentRecord>
    ): Result<File> {
        return try {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            val titlePaint = Paint().apply {
                color = Color.rgb(11, 59, 46)
                textSize = 20f
                isFakeBoldText = true
            }
            val headerPaint = Paint().apply {
                color = Color.rgb(18, 113, 83)
                textSize = 13f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(22, 34, 30)
                textSize = 10.5f
            }

            var y = 48f
            canvas.drawText("SMART MOBILE FINANCE — BUSINESS REPORT", 36f, y, titlePaint)
            y += 20f
            canvas.drawText("Generated: ${formatTimestamp()} | Currency: PKR (Pakistan)", 36f, y, bodyPaint)
            y += 26f

            val totalSales = customers.sumOf { it.totalPricePkr }
            val totalDown = customers.sumOf { it.downPaymentPkr }
            val totalCollected = customers.sumOf { it.totalPaidPkr }
            val totalRemaining = customers.sumOf { it.remainingBalancePkr }
            val activeCount = customers.count { it.financingStatus == "ACTIVE" }
            val overdueCount = customers.count { it.financingStatus == "OVERDUE" }
            val completedCount = customers.count { it.financingStatus == "COMPLETED" }
            val lockedCount = customers.count { it.deviceLockStatus == "LOCKED" }
            val releasedCount = customers.count { it.deviceLockStatus == "RELEASED" }

            canvas.drawText("PORTFOLIO SUMMARY", 36f, y, headerPaint)
            y += 18f
            listOf(
                "Total Customers: ${customers.size} | Active: $activeCount | Overdue: $overdueCount | Completed: $completedCount",
                "Total Sales Revenue: ${InstallmentCalculator.formatPkr(totalSales)} | Down Payments: ${InstallmentCalculator.formatPkr(totalDown)}",
                "Total Received (incl. Down): ${InstallmentCalculator.formatPkr(totalCollected)} | Outstanding: ${InstallmentCalculator.formatPkr(totalRemaining)}",
                "Device Status — Locked: $lockedCount | Released: $releasedCount | Verified Payments: ${payments.count { it.verificationStatus == "VERIFIED" }}"
            ).forEach { line ->
                canvas.drawText(line, 36f, y, bodyPaint)
                y += 16f
            }

            y += 14f
            canvas.drawText("CUSTOMER ACCOUNTS & DEVICE STATUS (TOP 20)", 36f, y, headerPaint)
            y += 18f
            customers.take(20).forEach { c ->
                val row = "${c.customerCode} | ${c.fullName} | ${c.mobileBrand} ${c.mobileModel} | Rem: ${InstallmentCalculator.formatPkr(c.remainingBalancePkr)} | ${c.financingStatus} / ${c.deviceLockStatus}"
                canvas.drawText(row.take(92), 36f, y, bodyPaint)
                y += 15f
            }

            doc.finishPage(page)
            val file = File(getExportsDir(context), "SmartMobileFinance_Report_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportPaymentReceiptPdf(
        context: Context,
        customer: CustomerRecord,
        payment: PaymentRecord
    ): Result<File> {
        return try {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 420, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            val titlePaint = Paint().apply {
                color = Color.rgb(11, 59, 46)
                textSize = 18f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(22, 34, 30)
                textSize = 12f
            }
            var y = 44f
            canvas.drawText("SMART MOBILE FINANCE — OFFICIAL RECEIPT", 36f, y, titlePaint)
            y += 28f
            listOf(
                "Receipt No: ${payment.receiptNumber}",
                "Date: ${formatTimestamp(payment.paidAtEpochMs)}",
                "Customer: ${customer.fullName} (${customer.customerCode}) | CNIC: ${customer.cnicNumber}",
                "Device: ${customer.mobileBrand} ${customer.mobileModel} | IMEI: ${customer.imei1}",
                "Installment #: ${payment.installmentNumber} of ${customer.totalInstallments}",
                "Amount Paid: ${InstallmentCalculator.formatPkr(payment.amountPkr)} via ${payment.paymentMethod}",
                "Reference: ${payment.referenceNumber.ifBlank { "N/A" }} | Status: ${payment.verificationStatus}",
                "Remaining Balance: ${InstallmentCalculator.formatPkr(customer.remainingBalancePkr)}"
            ).forEach { line ->
                canvas.drawText(line, 36f, y, bodyPaint)
                y += 22f
            }
            doc.finishPage(page)
            val file = File(getExportsDir(context), "Receipt_${payment.receiptNumber}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportBusinessReportExcelXml(
        context: Context,
        customers: List<CustomerRecord>,
        payments: List<PaymentRecord>
    ): Result<File> {
        return try {
            fun esc(s: String): String = s
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")

            val sb = StringBuilder()
            sb.append("""<?xml version="1.0"?>""")
            sb.append("""<?mso-application progid="Excel.Sheet"?>""")
            sb.append("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")

            // Sheet 1: Customers
            sb.append("""<Worksheet ss:Name="Customers"><Table>""")
            val custHeaders = listOf(
                "Customer ID", "Full Name", "CNIC", "Phone", "Brand", "Model", "IMEI 1",
                "Condition", "Total Price PKR", "Down Payment PKR", "Paid PKR",
                "Remaining PKR", "Monthly PKR", "Financing Status", "Lock Status", "Enrollment"
            )
            sb.append("<Row>")
            custHeaders.forEach { sb.append("""<Cell><Data ss:Type="String">${esc(it)}</Data></Cell>""") }
            sb.append("</Row>")
            customers.forEach { c ->
                sb.append("<Row>")
                listOf(
                    c.customerCode, c.fullName, c.cnicNumber, c.primaryPhone,
                    c.mobileBrand, c.mobileModel, c.imei1, c.deviceConditionType,
                    c.totalPricePkr.toString(), c.downPaymentPkr.toString(),
                    c.totalPaidPkr.toString(), c.remainingBalancePkr.toString(),
                    c.monthlyInstallmentPkr.toString(), c.financingStatus,
                    c.deviceLockStatus, c.enrollmentStatus
                ).forEach { cell ->
                    sb.append("""<Cell><Data ss:Type="String">${esc(cell)}</Data></Cell>""")
                }
                sb.append("</Row>")
            }
            sb.append("</Table></Worksheet>")

            // Sheet 2: Payments
            sb.append("""<Worksheet ss:Name="Payments"><Table>""")
            val payHeaders = listOf(
                "Receipt No", "Customer ID", "Customer Name", "Amount PKR",
                "Method", "Reference", "Installment #", "Status", "Paid Date"
            )
            sb.append("<Row>")
            payHeaders.forEach { sb.append("""<Cell><Data ss:Type="String">${esc(it)}</Data></Cell>""") }
            sb.append("</Row>")
            payments.forEach { p ->
                sb.append("<Row>")
                listOf(
                    p.receiptNumber, p.customerCode, p.customerName,
                    p.amountPkr.toString(), p.paymentMethod, p.referenceNumber,
                    p.installmentNumber.toString(), p.verificationStatus,
                    formatTimestamp(p.paidAtEpochMs)
                ).forEach { cell ->
                    sb.append("""<Cell><Data ss:Type="String">${esc(cell)}</Data></Cell>""")
                }
                sb.append("</Row>")
            }
            sb.append("</Table></Worksheet>")
            sb.append("</Workbook>")

            val file = File(getExportsDir(context), "SmartMobileFinance_Ledger_${System.currentTimeMillis()}.xls")
            file.writeText(sb.toString())
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildShareFileIntent(context: Context, file: File, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

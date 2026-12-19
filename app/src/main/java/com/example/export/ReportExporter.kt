package com.example.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import com.example.data.model.CustomerDocType
import com.example.data.model.CustomerDocument
import com.example.data.model.CustomerRecord
import com.example.data.model.ExpenseRecord
import com.example.data.model.InstallmentCalculator
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataLedgerRow
import com.example.data.model.PaymentRecord
import com.example.util.ImageCompressor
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
        payments: List<PaymentRecord>,
        shopName: String = "Smart Mobile Finance"
    ): Result<File> {
        return try {
            val effectiveShop = shopName.ifBlank { "Smart Mobile Finance" }.uppercase(Locale.US)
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
            canvas.drawText("$effectiveShop — BUSINESS REPORT", 36f, y, titlePaint)
            y += 20f
            canvas.drawText("Generated: ${formatTimestamp()} | Currency: Rs. (Pakistan)", 36f, y, bodyPaint)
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
        payment: PaymentRecord,
        shopName: String = "Smart Mobile Finance"
    ): Result<File> {
        return try {
            val effectiveShop = shopName.ifBlank { "Smart Mobile Finance" }.uppercase(Locale.US)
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
            canvas.drawText("$effectiveShop — OFFICIAL RECEIPT", 36f, y, titlePaint)
            y += 28f
            listOf(
                "Receipt No: ${payment.receiptNumber}",
                "Date: ${formatTimestamp(payment.paidAtEpochMs)}",
                "Customer: ${customer.fullName} (${customer.customerCode}) | CNIC: ${customer.cnicNumber}",
                "Device: ${customer.mobileBrand} ${customer.mobileModel} | IMEI: ${customer.imei1}",
                "Installment #: ${payment.installmentNumber} of ${customer.totalInstallments}",
                "Amount Paid: ${InstallmentCalculator.formatPkr(payment.amountPkr)} via ${payment.resolvedMethod().label}",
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
                "Condition", "Total Price (Rs.)", "Down Payment (Rs.)", "Paid (Rs.)",
                "Remaining (Rs.)", "Monthly (Rs.)", "Financing Status", "Lock Status", "Enrollment"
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
                "Receipt No", "Customer ID", "Customer Name", "Amount (Rs.)",
                "Method", "Reference", "Installment #", "Status", "Paid Date"
            )
            sb.append("<Row>")
            payHeaders.forEach { sb.append("""<Cell><Data ss:Type="String">${esc(it)}</Data></Cell>""") }
            sb.append("</Row>")
            payments.forEach { p ->
                sb.append("<Row>")
                listOf(
                    p.receiptNumber, p.customerCode, p.customerName,
                    p.amountPkr.toString(), p.resolvedMethod().label, p.referenceNumber,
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

    fun exportInstallmentAgreementPdf(
        context: Context,
        shopName: String,
        customer: CustomerRecord,
        documents: List<CustomerDocument>
    ): Result<File> {
        return try {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            val effectiveShop = shopName.ifBlank { "Smart Mobile Finance" }
            val titlePaint = Paint().apply {
                color = Color.rgb(11, 20, 38)
                textSize = 18f
                isFakeBoldText = true
            }
            val sectionPaint = Paint().apply {
                color = Color.rgb(180, 138, 30)
                textSize = 12f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(25, 32, 44)
                textSize = 10.5f
            }

            var y = 44f
            canvas.drawText(effectiveShop.uppercase(Locale.US), 36f, y, titlePaint)
            y += 18f
            canvas.drawText("MOBILE INSTALLMENT & DEVICE PROTECTION AGREEMENT (${customer.agreementVersion})", 36f, y, sectionPaint)
            y += 18f
            canvas.drawText("Account: ${customer.customerCode} | Date: ${formatTimestamp(customer.saleDateEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis())}", 36f, y, bodyPaint)
            y += 22f

            // Customer Photo thumbnail top-right
            val photoDoc = documents.firstOrNull { it.docType == CustomerDocType.CUSTOMER_PHOTO.name }
            if (photoDoc != null) {
                decodeDocumentBitmapForPdf(photoDoc.base64Data, 240)?.let { bmp ->
                    canvas.drawBitmap(bmp, null, Rect(465, 40, 555, 130), null)
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }

            canvas.drawText("1. CUSTOMER & GUARANTOR DETAILS", 36f, y, sectionPaint)
            y += 16f
            val (gName, gPhone) = InstallmentCalculator.parseGuarantorContact(customer.emergencyContact)
            listOf(
                "Customer Name: ${customer.fullName} | Father: ${customer.fatherName}",
                "CNIC: ${customer.cnicNumber} | Mobile: ${customer.primaryPhone}",
                "Address: ${customer.address.take(80)}",
                "Guarantor (Zamin): ${gName.ifBlank { "N/A" }} | Phone: ${gPhone.ifBlank { "N/A" }}"
            ).forEach {
                canvas.drawText(it, 36f, y, bodyPaint)
                y += 15f
            }

            y += 10f
            canvas.drawText("2. DEVICE & FINANCIAL SCHEDULE", 36f, y, sectionPaint)
            y += 16f
            val startLabel = if (customer.nextPaymentDateEpochMs > 0L) formatTimestamp(customer.nextPaymentDateEpochMs) else "As scheduled"
            val endLabel = if (customer.finalPaymentDateEpochMs > 0L) formatTimestamp(customer.finalPaymentDateEpochMs) else "As scheduled"
            listOf(
                "Mobile: ${customer.mobileBrand} ${customer.mobileModel} (${customer.deviceConditionType})",
                "IMEI 1: ${customer.imei1} | Serial: ${customer.serialNumber}",
                "Total Plan Price: ${InstallmentCalculator.formatPkr(customer.totalPricePkr)} | Down Payment: ${InstallmentCalculator.formatPkr(customer.downPaymentPkr)}",
                "Monthly Installment: ${InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr)} x ${customer.totalInstallments} months",
                "First Installment: $startLabel | Final Date: $endLabel (Grace: ${customer.gracePeriodDays}d)",
                "Total Paid: ${InstallmentCalculator.formatPkr(customer.totalPaidPkr)} | Remaining: ${InstallmentCalculator.formatPkr(customer.remainingBalancePkr)}"
            ).forEach {
                canvas.drawText(it, 36f, y, bodyPaint)
                y += 15f
            }

            y += 10f
            canvas.drawText("3. KEY PROTECTION TERMS", 36f, y, sectionPaint)
            y += 16f
            listOf(
                "• Device remains protected under financed management until remaining balance reaches Rs. 0.",
                "• Overdue installments past the grace period may trigger automated device restriction until payment.",
                "• Upon full settlement (Rs. 0), an official NOC is issued and all restrictions are removed."
            ).forEach {
                canvas.drawText(it, 36f, y, bodyPaint)
                y += 14f
            }

            // CNIC thumbnails
            val cnicFront = documents.firstOrNull { it.docType == CustomerDocType.CNIC_FRONT.name }
            val cnicBack = documents.firstOrNull { it.docType == CustomerDocType.CNIC_BACK.name }
            if (cnicFront != null || cnicBack != null) {
                y += 14f
                canvas.drawText("4. VERIFIED KYC SCANS", 36f, y, sectionPaint)
                y += 10f
                val imgTop = y.toInt()
                val imgBottom = imgTop + 115
                cnicFront?.let { docItem ->
                    decodeDocumentBitmapForPdf(docItem.base64Data, 360)?.let { bmp ->
                        canvas.drawBitmap(bmp, null, Rect(36, imgTop, 250, imgBottom), null)
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
                cnicBack?.let { docItem ->
                    decodeDocumentBitmapForPdf(docItem.base64Data, 360)?.let { bmp ->
                        canvas.drawBitmap(bmp, null, Rect(275, imgTop, 489, imgBottom), null)
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
                y = imgBottom + 24f
            } else {
                y += 20f
            }

            val sigHeading = if (customer.signatureVerificationType() == "THUMBPRINT") {
                "CUSTOMER THUMB IMPRESSION (ANGOOTHA)"
            } else {
                "CUSTOMER SIGNATURE / THUMB IMPRESSION"
            }
            canvas.drawText(sigHeading, 36f, y, sectionPaint)
            y += 10f
            val sigDoc = documents.firstOrNull { it.docType == CustomerDocType.CUSTOMER_SIGNATURE.name }
            if (sigDoc != null) {
                decodeDocumentBitmapForPdf(sigDoc.base64Data, 360)?.let { bmp ->
                    val top = y.toInt().coerceAtMost(715)
                    canvas.drawBitmap(bmp, null, Rect(36, top, 276, top + 90), null)
                    if (!bmp.isRecycled) bmp.recycle()
                    y = (top + 104).toFloat()
                }
            } else {
                canvas.drawText(
                    if (customer.agreementSigned) "Digitally Accepted (${formatTimestamp(customer.agreementSignedEpochMs)})"
                    else "Pending Customer Signature / Thumb Impression",
                    36f,
                    y + 14f,
                    bodyPaint
                )
            }

            doc.finishPage(page)
            val file = File(getExportsDir(context), "Agreement_${customer.customerCode}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportNocClearancePdf(
        context: Context,
        shopName: String,
        customer: CustomerRecord
    ): Result<File> {
        if (customer.remainingBalancePkr > 0L) {
            return Result.failure(
                IllegalStateException("NOC can only be issued after remaining balance reaches Rs. 0.")
            )
        }
        return try {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 520, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            val effectiveShop = shopName.ifBlank { "Smart Mobile Finance" }
            val titlePaint = Paint().apply {
                color = Color.rgb(16, 185, 129)
                textSize = 20f
                isFakeBoldText = true
            }
            val subtitlePaint = Paint().apply {
                color = Color.rgb(180, 138, 30)
                textSize = 13f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(22, 34, 30)
                textSize = 11.5f
            }

            var y = 52f
            canvas.drawText("NO OBJECTION & CLEARANCE CERTIFICATE (NOC)", 36f, y, titlePaint)
            y += 22f
            canvas.drawText("Issued by: $effectiveShop | Date: ${formatTimestamp()}", 36f, y, subtitlePaint)
            y += 28f

            listOf(
                "This certifies that the installment financing agreement below is 100% PAID IN FULL:",
                "",
                "Customer Name: ${customer.fullName}",
                "Account Code: ${customer.customerCode}",
                "CNIC Number: ${customer.cnicNumber}",
                "Mobile Handset: ${customer.mobileBrand} ${customer.mobileModel}",
                "IMEI 1: ${customer.imei1} | Serial: ${customer.serialNumber}",
                "Total Plan Amount: ${InstallmentCalculator.formatPkr(customer.totalPricePkr)}",
                "Total Paid: ${InstallmentCalculator.formatPkr(customer.totalPaidPkr)}",
                "Remaining Balance: Rs. 0 (CLEARED)",
                "",
                "All device financing locks and management obligations have been permanently released.",
                "Ownership rights vest solely with the customer named above."
            ).forEach { line ->
                canvas.drawText(line, 36f, y, bodyPaint)
                y += 20f
            }

            doc.finishPage(page)
            val file = File(getExportsDir(context), "NOC_${customer.customerCode}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportBusinessKhataCsv(
        context: Context,
        customers: List<CustomerRecord>,
        payments: List<PaymentRecord>,
        expenses: List<ExpenseRecord>
    ): Result<File> {
        return try {
            fun csvEsc(s: String): String = "\"${s.replace("\"", "\"\"")}\""
            val sb = StringBuilder()
            sb.appendLine("SECTION,CODE/RECEIPT,NAME/TITLE,DETAILS,PURCHASE_COST_RS,AMOUNT_RS,REMAINING_RS,STATUS,DATE")
            customers.forEach { c ->
                sb.appendLine(
                    listOf(
                        "SALE",
                        csvEsc(c.customerCode),
                        csvEsc(c.fullName),
                        csvEsc("${c.mobileBrand} ${c.mobileModel} (${c.imei1})"),
                        c.purchaseCostPkr.toString(),
                        c.totalPricePkr.toString(),
                        c.remainingBalancePkr.toString(),
                        csvEsc(c.financingStatus),
                        csvEsc(formatTimestamp(c.saleDateEpochMs))
                    ).joinToString(",")
                )
            }
            payments.forEach { p ->
                sb.appendLine(
                    listOf(
                        "PAYMENT",
                        csvEsc(p.receiptNumber),
                        csvEsc(p.customerName),
                        csvEsc("${p.resolvedMethod().label} ${p.referenceNumber}".trim()),
                        "0",
                        p.amountPkr.toString(),
                        p.lateFeePkr.toString(),
                        csvEsc(p.verificationStatus),
                        csvEsc(formatTimestamp(p.paidAtEpochMs))
                    ).joinToString(",")
                )
            }
            expenses.forEach { e ->
                sb.appendLine(
                    listOf(
                        "EXPENSE",
                        csvEsc(e.category),
                        csvEsc(e.title),
                        csvEsc(e.notes),
                        "0",
                        "-${e.amountPkr}",
                        "0",
                        "RECORDED",
                        csvEsc(formatTimestamp(e.spentAtEpochMs))
                    ).joinToString(",")
                )
            }
            val file = File(getExportsDir(context), "ShopKhata_${System.currentTimeMillis()}.csv")
            file.writeText(sb.toString())
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportCustomerKhataPdf(
        context: Context,
        shopName: String,
        customer: CustomerRecord,
        timelineRows: List<KhataLedgerRow>
    ): Result<File> {
        return try {
            val effectiveShop = shopName.ifBlank { "Smart Mobile Finance" }
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas

            val headerBgPaint = Paint().apply { color = Color.rgb(17, 24, 39) }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 18f
                isFakeBoldText = true
            }
            val subHeaderPaint = Paint().apply {
                color = Color.rgb(209, 213, 219)
                textSize = 10.5f
            }
            val sectionPaint = Paint().apply {
                color = Color.rgb(13, 148, 136)
                textSize = 12f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(17, 24, 39)
                textSize = 10f
            }
            val jamaPaint = Paint().apply {
                color = Color.rgb(13, 148, 136)
                textSize = 10f
                isFakeBoldText = true
            }
            val udhaarPaint = Paint().apply {
                color = Color.rgb(220, 38, 38)
                textSize = 10f
                isFakeBoldText = true
            }
            val mutedPaint = Paint().apply {
                color = Color.rgb(107, 114, 128)
                textSize = 9f
            }
            val linePaint = Paint().apply {
                color = Color.rgb(229, 231, 235)
                strokeWidth = 1f
            }

            canvas.drawRect(0f, 0f, 595f, 92f, headerBgPaint)
            canvas.drawText(effectiveShop.uppercase(Locale.US), 32f, 38f, titlePaint)
            canvas.drawText("DIGITAL KHATA STATEMENT  •  ${formatTimestamp()}", 32f, 58f, subHeaderPaint)
            canvas.drawText("${customer.fullName} (${customer.customerCode})  •  ${customer.primaryPhone}", 32f, 76f, subHeaderPaint)

            var y = 120f
            canvas.drawText("ACCOUNT SUMMARY", 32f, y, sectionPaint)
            y += 18f
            canvas.drawText("Handset: ${customer.mobileBrand} ${customer.mobileModel}  •  IMEI: ${customer.imei1}", 32f, y, bodyPaint)
            y += 16f
            canvas.drawText(
                "Total Sale: ${InstallmentCalculator.formatPkr(customer.totalPricePkr)}   |   Total Jama: ${InstallmentCalculator.formatPkr(customer.totalPaidPkr)}   |   Net Baqi: ${InstallmentCalculator.formatPkr(customer.remainingBalancePkr)}",
                32f,
                y,
                bodyPaint
            )
            y += 24f
            canvas.drawText("KHATA TRANSACTIONS", 32f, y, sectionPaint)
            y += 12f
            canvas.drawLine(32f, y, 563f, y, linePaint)
            y += 16f

            var pageNum = 1
            timelineRows.forEach { row ->
                if (y > 780f) {
                    doc.finishPage(page)
                    pageNum++
                    val nextPageInfo = PdfDocument.PageInfo.Builder(595, 842, pageNum).create()
                    page = doc.startPage(nextPageInfo)
                    canvas = page.canvas
                    y = 48f
                }
                val signPrefix = when (row.type) {
                    KhataEntryType.JAMA -> "- "
                    KhataEntryType.UDHAAR -> "+ "
                    KhataEntryType.SALE_OPENING -> ""
                }
                val amountPaint = when (row.type) {
                    KhataEntryType.JAMA -> jamaPaint
                    KhataEntryType.UDHAAR -> udhaarPaint
                    KhataEntryType.SALE_OPENING -> bodyPaint
                }
                canvas.drawText(row.title.take(44), 32f, y, bodyPaint)
                canvas.drawText("$signPrefix${InstallmentCalculator.formatPkr(row.amountPkr)}", 325f, y, amountPaint)
                canvas.drawText("Baqi: ${InstallmentCalculator.formatPkr(row.runningBalancePkr)}", 445f, y, bodyPaint)
                y += 13f
                canvas.drawText("${formatTimestamp(row.timestampEpochMs)}  •  ${row.subtitle.take(64)}", 32f, y, mutedPaint)
                y += 10f
                canvas.drawLine(32f, y, 563f, y, linePaint)
                y += 15f
            }

            doc.finishPage(page)
            val file = File(getExportsDir(context), "Khata_${customer.customerCode}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportDigitalParchiImage(
        context: Context,
        shopName: String,
        customer: CustomerRecord,
        row: KhataLedgerRow
    ): Result<File> {
        return try {
            val width = 900
            val height = 1080
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Warm Pearl background
            canvas.drawColor(Color.rgb(246, 247, 249))

            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRoundRect(RectF(40f, 40f, 860f, 1040f), 40f, 40f, cardPaint)

            val isJama = row.type == KhataEntryType.JAMA
            val isUdhaar = row.type == KhataEntryType.UDHAAR
            val accentColor = when {
                isJama -> Color.rgb(13, 148, 136)
                isUdhaar -> Color.rgb(220, 38, 38)
                else -> Color.rgb(17, 24, 39)
            }

            val topHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(17, 24, 39) }
            canvas.drawRoundRect(RectF(40f, 40f, 860f, 240f), 40f, 40f, topHeaderPaint)
            canvas.drawRect(40f, 190f, 860f, 240f, topHeaderPaint)

            val shopTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 36f
                isFakeBoldText = true
            }
            val subWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(209, 213, 219)
                textSize = 24f
            }
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 24f
                isFakeBoldText = true
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(107, 114, 128)
                textSize = 24f
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(17, 24, 39)
                textSize = 28f
                isFakeBoldText = true
            }
            val heroAmountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                textSize = 62f
                isFakeBoldText = true
            }
            val dividerPaint = Paint().apply {
                color = Color.rgb(229, 231, 235)
                strokeWidth = 2f
            }

            val effectiveShop = shopName.ifBlank { "Smart Mobile Finance" }
            canvas.drawText(effectiveShop.take(28), 84f, 120f, shopTitlePaint)
            canvas.drawText("DIGITAL KHATA PARCHI  •  VERIFIED ENTRY", 84f, 168f, subWhitePaint)

            val pillText = when (row.type) {
                KhataEntryType.JAMA -> "JAMA / RECEIVED"
                KhataEntryType.UDHAAR -> "UDHAAR / CHARGE"
                KhataEntryType.SALE_OPENING -> "OPENING SALE"
            }
            canvas.drawRoundRect(RectF(84f, 276f, 410f, 336f), 30f, 30f, badgePaint)
            canvas.drawText(pillText, 112f, 315f, badgeTextPaint)

            val signPrefix = when (row.type) {
                KhataEntryType.JAMA -> "- "
                KhataEntryType.UDHAAR -> "+ "
                KhataEntryType.SALE_OPENING -> ""
            }
            canvas.drawText("$signPrefix${InstallmentCalculator.formatPkr(row.amountPkr)}", 84f, 424f, heroAmountPaint)
            canvas.drawText(row.title.take(40), 84f, 472f, valuePaint)
            canvas.drawText(formatTimestamp(row.timestampEpochMs), 84f, 514f, labelPaint)

            canvas.drawLine(84f, 550f, 816f, 550f, dividerPaint)

            var cy = 606f
            listOf(
                "Customer" to "${customer.fullName} (${customer.customerCode})",
                "Phone" to customer.primaryPhone,
                "Device" to "${customer.mobileBrand} ${customer.mobileModel}".trim(),
                "Details" to row.subtitle.take(36),
                "Reference" to row.reference.ifBlank { "KHATA" }
            ).forEach { (k, v) ->
                canvas.drawText(k, 84f, cy, labelPaint)
                canvas.drawText(v, 310f, cy, valuePaint)
                cy += 58f
            }

            val summaryBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 247, 249) }
            canvas.drawRoundRect(RectF(84f, 902f, 816f, 998f), 24f, 24f, summaryBg)
            canvas.drawText("Remaining Net Baqi", 112f, 944f, labelPaint)
            val baqiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (customer.remainingBalancePkr > 0L) Color.rgb(220, 38, 38) else Color.rgb(13, 148, 136)
                textSize = 36f
                isFakeBoldText = true
            }
            canvas.drawText(InstallmentCalculator.formatPkr(row.runningBalancePkr), 460f, 962f, baqiPaint)

            val file = File(getExportsDir(context), "Parchi_${customer.customerCode}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            if (!bitmap.isRecycled) bitmap.recycle()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveQrCodePng(
        context: Context,
        qrBitmap: ImageBitmap,
        fileNamePrefix: String
    ): Result<File> {
        return try {
            val safePrefix = fileNamePrefix.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "DeviceOwner" }
            val file = File(getExportsDir(context), "QR_${safePrefix}_${System.currentTimeMillis()}.png")
            val androidBmp = qrBitmap.asAndroidBitmap()
            FileOutputStream(file).use { out ->
                androidBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun decodeDocumentBitmapForPdf(rawOrUrl: String, maxEdge: Int): Bitmap? {
        if (rawOrUrl.isBlank()) return null
        val trimmed = rawOrUrl.trim()
        val isHttpUrl = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        if (!isHttpUrl) {
            return ImageCompressor.decodeBase64ToBitmap(rawOrUrl, maxEdge)
        }
        return runCatching {
            val conn = (java.net.URL(rawOrUrl.trim()).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { stream -> BitmapFactory.decodeStream(stream) }
                } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun buildShareFileIntent(context: Context, file: File, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildShareChooserIntent(
        context: Context,
        file: File,
        mimeType: String,
        title: String
    ): Intent {
        val baseIntent = buildShareFileIntent(context, file, mimeType)
        return Intent.createChooser(baseIntent, title).apply {
            clipData = baseIntent.clipData
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

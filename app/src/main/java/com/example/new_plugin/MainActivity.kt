package com.example.new_plugin


import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat.startActivity
import androidx.lifecycle.lifecycleScope
import com.edfapay.payment_gateway.app.core.EdfaPgSdk
import com.edfapay.payment_gateway.app.core.initialize
import com.edfapay.payment_gateway.app.toolbox.EdfaPayDesignType
import com.edfapay.payment_gateway.app.toolbox.EdfaPayLanguage
import com.edfapay.payment_gateway.data.model.ApplePayCardDto
import com.edfapay.payment_gateway.data.model.ApplePayCustomerDto
import com.edfapay.payment_gateway.data.model.ApplePayRequest
import com.edfapay.payment_gateway.data.model.BillingAddressDto
import com.edfapay.payment_gateway.data.model.CardDto
import com.edfapay.payment_gateway.data.model.CustomerDto
import com.edfapay.payment_gateway.data.model.ExternalPaymentAdditionalData
import com.edfapay.payment_gateway.data.model.ExternalPaymentMethod
import com.edfapay.payment_gateway.data.model.ExternalPaymentRequest
import com.edfapay.payment_gateway.data.model.InvoiceDto
import com.edfapay.payment_gateway.data.model.Order
import com.edfapay.payment_gateway.data.model.RecurringRequest
import com.edfapay.payment_gateway.data.model.SaleRequest
import com.edfapay.payment_gateway.data.model.request.Extra
import com.edfapay.payment_gateway.data.model.request.card.EdfaPgCard
import com.edfapay.payment_gateway.data.model.request.order.EdfaPgSaleOrder
import com.edfapay.payment_gateway.data.model.request.payer.EdfaPgPayer
import com.edfapay.payment_gateway.data.model.request.payer.EdfaPgPayerOptions
import com.edfapay.payment_gateway.domain.model.TransactionFilter
import com.example.new_plugin.ui.theme.New_PluginTheme
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val Ink = Color(0xFF14233B)
private val BrandBlue = Color(0xFF3157D5)
private val SoftBlue = Color(0xFFEAF0FF)
private val Mint = Color(0xFFDAF5EA)
private val Canvas = Color(0xFFF5F7FB)
private val Muted = Color(0xFF68758A)

data class HistoryItem(
    val response: String,
    val transactionId: String,
    val recurringToken: String,
    val rrn: String,
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)


        setContent {
            New_PluginTheme(dynamicColor = false) {
                SdkDashboard(
                    configured = isSdkConfigured(),
                    runSdkAction = { action, onResult -> runSdkAction(action, onResult) },
                )
            }
        }
    }

    private fun isSdkConfigured(): Boolean =
        BuildConfig.EDFAPAY_API_KEY.isNotBlank() && BuildConfig.EDFAPAY_BASE_URL.isNotBlank()

    private fun runSdkAction(
        action: suspend () -> String,
        onResult: (String) -> Unit,
    ) {
        lifecycleScope.launch {
            try {
                onResult(action())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: ResponseException) {
                onResult("Request failed (${failure.response.status.value}): ${failure.message}")
            } catch (failure: HttpRequestTimeoutException) {
                onResult("Request timed out: ${failure.message}")
            } catch (failure: IOException) {
                onResult("Network error: ${failure.message}")
            } catch (failure: SerializationException) {
                onResult("Could not read the response: ${failure.message}")
            } catch (failure: Exception) {
                onResult("SDK Error: ${failure.message ?: failure.toString()}")
            }
        }
    }
}

private enum class DashboardPage(val label: String) {
    PAYMENTS("Payments"),
    TRANSACTIONS("Transactions"),
    HISTORY("History"),
}

private enum class PaymentTool(val label: String) {
    HOSTED("Hosted card"),
    EXTERNAL("External"),
    S2S_CARD("Card S2S"),
    APPLE_PAY("Apple Pay"),
    RECURRING("Recurring"),
}

private enum class TransactionSearch(val label: String) {
    PAGE("Page"),
    ID("By ID"),
    ORDER("By order"),
    RRN("By RRN"),
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SdkDashboard(
    configured: Boolean,
    runSdkAction: (suspend () -> String, (String) -> Unit) -> Unit,
) {
    var page by remember { mutableStateOf(DashboardPage.PAYMENTS) }
    var selectedTool by remember { mutableStateOf(PaymentTool.HOSTED) }
    var status by remember { mutableStateOf("Ready when you are.") }
    var busy by remember { mutableStateOf(false) }

    var historyList by remember { mutableStateOf(emptyList<HistoryItem>()) }

    var amount by remember { mutableStateOf("10.00") }
    var currency by remember { mutableStateOf("SAR") }
    var firstName by remember { mutableStateOf("First") }
    var lastName by remember { mutableStateOf("Last") }
    var email by remember { mutableStateOf("customer@example.com") }
    var phone by remember { mutableStateOf("+966500000000") }
    var address by remember { mutableStateOf("Street 1") }
    var country by remember { mutableStateOf("SA") }
    var city by remember { mutableStateOf("Riyadh") }
    var zip by remember { mutableStateOf("12345") }
    var ip by remember { mutableStateOf("203.0.113.10") }
    var description by remember { mutableStateOf("Mobile checkout") }
    var design by remember { mutableStateOf(EdfaPayDesignType.ONE) }
    var language by remember { mutableStateOf(EdfaPayLanguage.en) }
    var authOnly by remember { mutableStateOf(false) }
    var recurringInit by remember { mutableStateOf(false) }
    var recurringCheckout by remember { mutableStateOf(false) }
    var recurringChannel by remember { mutableStateOf("") }
    var extraType by remember { mutableStateOf("") }
    var extraName by remember { mutableStateOf("") }
    var extraValue by remember { mutableStateOf("") }
    var cardNumber by remember { mutableStateOf("") }
    var cardHolder by remember { mutableStateOf("") }
    var expiryMonth by remember { mutableStateOf("") }
    var expiryYear by remember { mutableStateOf("") }
    var cvv by remember { mutableStateOf("") }

    var externalMethod by remember { mutableStateOf(ExternalPaymentMethod.TAMARA) }
    var storeId by remember { mutableStateOf("") }
    var sadadExpiry by remember { mutableStateOf("10080") }
    var appleToken by remember { mutableStateOf("") }
    var recurringTransactionId by remember { mutableStateOf("") }
    var recurringTokenState by remember { mutableStateOf("") }

    var searchMode by remember { mutableStateOf(TransactionSearch.PAGE) }
    var transactionId by remember { mutableStateOf("") }
    var orderId by remember { mutableStateOf("") }
    var rrn by remember { mutableStateOf("") }
    var transactionStatus by remember { mutableStateOf("") }
    var pageNumber by remember { mutableStateOf("0") }
    var pageSize by remember { mutableStateOf("20") }
    var operationAmount by remember { mutableStateOf("10.00") }

    var showHostedCheckout by remember { mutableStateOf(false) }
    var hostedCardPay by remember { mutableStateOf<com.edfapay.payment_gateway.app.core.CardPay?>(null) }
    var showS2sWebView by remember { mutableStateOf(false) }
    var s2sCheckoutUrl by remember { mutableStateOf("") }

    fun addHistory(resp: String) {
        val tid = Regex("(?i)\\b(transactionId|id)\\b[\"']?\\s*[:=]\\s*[\"']?([^, \"'}]+)").find(resp)?.groupValues?.get(2) ?: ""
        val token = Regex("(?i)\\b(recurringToken|token)\\b[\"']?\\s*[:=]\\s*[\"']?([^, \"'}]+)").find(resp)?.groupValues?.get(2) ?: ""
        val rrnVal = Regex("(?i)\\b(rrn|retrievalReferenceNumber)\\b[\"']?\\s*[:=]\\s*[\"']?([^, \"'}]+)").find(resp)?.groupValues?.get(2) ?: ""
        
        historyList = listOf(HistoryItem(resp, tid, token, rrnVal)) + historyList
    }

    Scaffold(
        containerColor = Canvas,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(BrandBlue, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("E", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("EdfaPay", fontWeight = FontWeight.Bold, color = Ink)
                            Text("MERCHANT WORKSPACE", style = MaterialTheme.typography.labelSmall, color = Muted)
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                DashboardPage.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = page == destination,
                        onClick = { page = destination },
                        icon = {
                            Text(
                                when (destination) {
                                    DashboardPage.PAYMENTS -> "◎"
                                    DashboardPage.TRANSACTIONS -> "↗"
                                    DashboardPage.HISTORY -> "📋"
                                },
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { padding ->
        if (showHostedCheckout && hostedCardPay != null) {
            hostedCardPay!!.initialize(onDismiss = {
                showHostedCheckout = false
                hostedCardPay = null
                status = "Hosted checkout closed."
            })
        } else if (showS2sWebView && s2sCheckoutUrl.isNotBlank()) {
            WebView(
                checkoutUrl = s2sCheckoutUrl,
                successUrl = BuildConfig.EDFAPAY_SUCCESS_URL,
                failureUrl = BuildConfig.EDFAPAY_FAILURE_URL,
                onClose = {
                    showS2sWebView = false
                    s2sCheckoutUrl = ""
                    status = "Payment window closed."
                },
                onSuccess = {
                    showS2sWebView = false
                    s2sCheckoutUrl = ""
                    status = "Payment completed successfully."
                    addHistory(status)
                },
                onFailure = {
                    showS2sWebView = false
                    s2sCheckoutUrl = ""
                    status = "Payment failed or cancelled."
                    addHistory(status)
                },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HeaderCard(configured = configured)
                
                when (page) {
                    DashboardPage.PAYMENTS -> {
                        Text("Payment tools", style = MaterialTheme.typography.headlineSmall, color = Ink, fontWeight = FontWeight.Bold)
                        ChipSelector(
                            labels = PaymentTool.entries.map { it.label },
                            selected = selectedTool.label,
                            onSelect = { label -> selectedTool = PaymentTool.entries.first { it.label == label } },
                        )
                        when (selectedTool) {
                            PaymentTool.HOSTED -> HostedCardSection(
                                amount = amount,
                                onAmount = { amount = it },
                                currency = currency,
                                onCurrency = { currency = it.uppercase() },
                                description = description,
                                onDescription = { description = it },
                                firstName = firstName,
                                onFirstName = { firstName = it },
                                lastName = lastName,
                                onLastName = { lastName = it },
                                email = email,
                                onEmail = { email = it },
                                phone = phone,
                                onPhone = { phone = it },
                                address = address,
                                onAddress = { address = it },
                                country = country,
                                onCountry = { country = it.uppercase() },
                                city = city,
                                onCity = { city = it },
                                zip = zip,
                                onZip = { zip = it },
                                ip = ip,
                                onIp = { ip = it },
                                design = design,
                                onDesign = { design = it },
                                language = language,
                                onLanguage = { language = it },
                                authOnly = authOnly,
                                onAuthOnly = { authOnly = it },
                                recurringInit = recurringInit,
                                onRecurringInit = { recurringInit = it },
                                recurringCheckout = recurringCheckout,
                                onRecurringCheckout = { recurringCheckout = it },
                                recurringChannel = recurringChannel,
                                onRecurringChannel = { recurringChannel = it },
                                extraType = extraType,
                                onExtraType = { extraType = it },
                                extraName = extraName,
                                onExtraName = { extraName = it },
                                extraValue = extraValue,
                                onExtraValue = { extraValue = it },
                                cardNumber = cardNumber,
                                onCardNumber = { cardNumber = it },
                                cardHolder = cardHolder,
                                onCardHolder = { cardHolder = it },
                                expiryMonth = expiryMonth,
                                onExpiryMonth = { expiryMonth = it },
                                expiryYear = expiryYear,
                                onExpiryYear = { expiryYear = it },
                                cvv = cvv,
                                onCvv = { cvv = it },
                                enabled = configured && !busy,
                                onCheckout = {
                                    val parsed = amount.toDoubleOrNull()
                                    val errors = validateSharedPayment(
                                        parsed, currency, firstName, lastName, email, phone,
                                        address, country, city, zip, ip,
                                    )
                                    when {
                                        !configured -> status = "Configure EdfaPay before starting checkout."
                                        parsed == null || parsed <= 0.0 -> status = "Enter an amount greater than zero."
                                        errors.isNotEmpty() -> status = errors.joinToString()
                                        else -> {
                                            val extras = listOf(extraType, extraName, extraValue)
                                            if (extras.any(String::isNotBlank) && extras.any(String::isBlank)) {
                                                status = "Complete all three extra fields, or clear all three."
                                            } else if (recurringCheckout && recurringChannel.isBlank()) {
                                                status = "Enter the recurring channel ID."
                                            } else if (cardNumber.isNotBlank() &&
                                                (expiryMonth.toIntOrNull() !in 1..12 ||
                                                    expiryYear.toIntOrNull() == null ||
                                                    cvv.length !in 3..4)
                                            ) {
                                                status = "Check the optional card number, expiry and security code."
                                            } else {
                                                val order = EdfaPgSaleOrder(
                                                    id = UUID.randomUUID().toString(),
                                                    amount = parsed,
                                                    currency = currency,
                                                    description = description.ifBlank { "Mobile checkout" },
                                                )
                                                val payer = EdfaPgPayer(
                                                    firstName = firstName,
                                                    lastName = lastName,
                                                    address = address,
                                                    country = country,
                                                    city = city,
                                                    zip = zip,
                                                    email = email,
                                                    phone = phone,
                                                    ip = ip,
                                                    options = EdfaPgPayerOptions(),
                                                )
                                                val builder = EdfaPgSdk.CardPay()
                                                    .setOrder(order)
                                                    .setPayer(payer)
                                                    .setDesignType(design)
                                                    .setLanguage(language)
                                                    .setAuth(authOnly)
                                                    .setRecurring(
                                                        recurringChannel,
                                                        recurringInit || recurringCheckout,
                                                    )
                                                    .setExtras(
                                                        if (extras.all(String::isNotBlank)) {
                                                            listOf(Extra(extraType, extraName, extraValue))
                                                        } else {
                                                            emptyList()
                                                        },
                                                    )
                                                    .setDebug(BuildConfig.DEBUG)
                                                    .setResultUrls(
                                                        BuildConfig.EDFAPAY_SUCCESS_URL,
                                                        BuildConfig.EDFAPAY_FAILURE_URL,
                                                    )
                                                    .onTransactionSuccess { response ->
                                                        status = "Payment completed: $response"
                                                        addHistory(status)
                                                    }
                                                    .onTransactionFailure { response ->
                                                        status = "Payment did not complete: $response"
                                                        addHistory(status)
                                                    }
                                                if (cardNumber.isNotBlank()) {
                                                    builder.setCard(
                                                        EdfaPgCard(
                                                            number = cardNumber,
                                                            expireMonth = expiryMonth.toInt(),
                                                            expireYear = expiryYear.toInt(),
                                                            cvv = cvv,
                                                        ),
                                                    )
                                                }
                                                hostedCardPay = builder
                                                showHostedCheckout = true
                                                status = "Opening hosted checkout..."
                                            }
                                        }
                                    }
                                },
                            )

                            PaymentTool.EXTERNAL -> ExternalPaymentSection(
                                amount = amount,
                                onAmount = { amount = it },
                                currency = currency,
                                onCurrency = { currency = it.uppercase() },
                                phone = phone,
                                onPhone = { phone = it },
                                email = email,
                                onEmail = { email = it },
                                method = externalMethod,
                                onMethod = { externalMethod = it },
                                storeId = storeId,
                                onStoreId = { storeId = it },
                                sadadExpiry = sadadExpiry,
                                onSadadExpiry = { sadadExpiry = it },
                                enabled = configured && !busy,
                                onStart = {
                                    val parsed = amount.toBigDecimalOrNull()
                                    if (!configured) {
                                        status = "Configure EdfaPay before starting a payment."
                                    } else if (parsed == null || parsed <= java.math.BigDecimal.ZERO) {
                                        status = "Enter a valid amount greater than zero."
                                    } else if (email.isBlank() || phone.isBlank()) {
                                        status = "Email and phone are required for external checkout."
                                    } else {
                                        val amountInMinorUnits = parsed
                                            .movePointRight(2)
                                            .stripTrailingZeros()
                                            .longValueExactOrNull()
                                        if (amountInMinorUnits == null) {
                                            status = "Enter an amount with up to two decimal places."
                                        } else {
                                            busy = true
                                            status = "Creating ${externalMethod.name.lowercase()} checkout..."
                                            runSdkAction(
                                                {
                                                    val request = ExternalPaymentRequest(
                                                        orderId = UUID.randomUUID().toString(),
                                                        paymentMethod = externalMethod,
                                                        amount = amountInMinorUnits,
                                                        currency = currency,
                                                        phoneNumber = phone,
                                                        email = email,
                                                        additionalData = storeId.takeIf(String::isNotBlank)
                                                            ?.let { ExternalPaymentAdditionalData(storeId = it) },
                                                        expiryInMinutes = if (
                                                            externalMethod == ExternalPaymentMethod.SADAD
                                                        ) sadadExpiry.toLongOrNull() else null,
                                                        description = description,
                                                        invoice = InvoiceDto(
                                                            shippingCharges = 0.0,
                                                            extraCharges = 0.0,
                                                            extraDiscount = 0.0,
                                                            total = parsed.toDouble(),
                                                            lineItems = emptyList(),
                                                        ),
                                                    )
                                                    EdfaPgSdk.externalPayment(request).toString()
                                                },
                                                { result -> 
                                                    busy = false; status = result
                                                    addHistory(status)
                                                    val redirectUrl = extractRedirectUrl(result)
                                                    if (!redirectUrl.isNullOrBlank()) {
                                                        s2sCheckoutUrl = redirectUrl
                                                        showS2sWebView = true
                                                    }
                                                },
                                            )
                                        }
                                    }
                                },
                            )

                            PaymentTool.S2S_CARD -> S2sCardSection(
                                amount = amount,
                                onAmount = { amount = it },
                                currency = currency,
                                onCurrency = { currency = it.uppercase() },
                                firstName = firstName,
                                onFirstName = { firstName = it },
                                lastName = lastName,
                                onLastName = { lastName = it },
                                email = email,
                                onEmail = { email = it },
                                phone = phone,
                                onPhone = { phone = it },
                                address = address,
                                onAddress = { address = it },
                                country = country,
                                onCountry = { country = it.uppercase() },
                                city = city,
                                onCity = { city = it },
                                zip = zip,
                                onZip = { zip = it },
                                cardNumber = cardNumber,
                                onCardNumber = { cardNumber = it },
                                cardHolder = cardHolder,
                                onCardHolder = { cardHolder = it },
                                expiryMonth = expiryMonth,
                                onExpiryMonth = { expiryMonth = it },
                                expiryYear = expiryYear,
                                onExpiryYear = { expiryYear = it },
                                cvv = cvv,
                                onCvv = { cvv = it },
                                authOnly = authOnly,
                                onAuthOnly = { authOnly = it },
                                recurringInit = recurringInit,
                                onRecurringInit = { recurringInit = it },
                                enabled = configured && !busy,
                                onSubmit = {
                                    val parsed = amount.toDoubleOrNull()
                                    val errors = validateSharedPayment(
                                        parsed, currency, firstName, lastName, email, phone,
                                        address, country, city, zip, "127.0.0.1",
                                    )
                                    when {
                                        !configured -> status = "Configure EdfaPay before sending a request."
                                        parsed == null || parsed <= 0.0 -> status = "Enter a valid amount."
                                        errors.isNotEmpty() -> status = errors.joinToString()
                                        cardNumber.replace(Regex("\\s+"), "").length < 10 ->
                                            status = "Enter a valid test card number (at least 10 digits)."
                                        expiryMonth.toIntOrNull() !in 1..12 ->
                                            status = "Enter an expiry month from 1 to 12."
                                        expiryYear.toIntOrNull() == null || cvv.length !in 3..4 ->
                                            status = "Check the card expiry year and security code."
                                        else -> {
                                            busy = true
                                            status = "Sending secure server-to-server sale..."
                                            runSdkAction(
                                                {
                                                    val id = UUID.randomUUID().toString()
                                                    val request = SaleRequest(
                                                        orderId = id,
                                                        amount = parsed,
                                                        currency = currency,
                                                        paymentMethod = "card",
                                                        auth = if (authOnly) "Y" else "N",
                                                        recurringInit = if (recurringInit) "Y" else "N",
                                                        customer = CustomerDto(
                                                            name = "$firstName $lastName",
                                                            email = email,
                                                            phone = phone,
                                                            idNumber = "",
                                                            idType = "",
                                                            taxNumber = "",
                                                        ),
                                                        billingAddress = BillingAddressDto(
                                                            country = country,
                                                            state = city,
                                                            city = city,
                                                            address = address,
                                                            zip = zip,
                                                        ),
                                                        invoice = InvoiceDto(
                                                            shippingCharges = 0.0,
                                                            extraCharges = 0.0,
                                                            extraDiscount = 0.0,
                                                            total = parsed,
                                                            lineItems = emptyList(),
                                                        ),
                                                        successUrl = BuildConfig.EDFAPAY_SUCCESS_URL,
                                                        failureUrl = BuildConfig.EDFAPAY_FAILURE_URL,
                                                        hash = operationHash(
                                                            BuildConfig.EDFAPAY_API_KEY,
                                                            email,
                                                            cardNumber,
                                                        ),
                                                        card = CardDto(
                                                            initiateRequestId = id,
                                                            cardNumber = cardNumber,
                                                            cardHolder = cardHolder,
                                                            cardExpiryMonth = expiryMonth.padStart(2, '0'),
                                                            cardExpiryYear = expiryYear,
                                                            cardScheme = "P1",
                                                            cardCvv = cvv,
                                                            token = BuildConfig.EDFAPAY_API_KEY,
                                                        ),
                                                    )
                                                    EdfaPgSdk.sale(request).toString()
                                                },
                                                { result ->
                                                    busy = false; status = result
                                                    addHistory(status)
                                                    val redirectUrl = extractRedirectUrl(result)
                                                    if (!redirectUrl.isNullOrBlank()) {
                                                        s2sCheckoutUrl = redirectUrl
                                                        showS2sWebView = true
                                                    }
                                                },
                                            )
                                        }
                                    }
                                },
                            )

                            PaymentTool.APPLE_PAY -> ApplePaySection(
                                amount = amount,
                                onAmount = { amount = it },
                                currency = currency,
                                onCurrency = { currency = it.uppercase() },
                                firstName = firstName,
                                lastName = lastName,
                                email = email,
                                phone = phone,
                                token = appleToken,
                                onToken = { appleToken = it },
                                enabled = configured && !busy,
                                onSubmit = {
                                    val parsed = amount.toDoubleOrNull()
                                    when {
                                        !configured -> status = "Configure EdfaPay before sending a request."
                                        parsed == null || parsed <= 0.0 -> status = "Enter a valid amount."
                                        appleToken.isBlank() -> status = "Paste the payment token from your Apple Pay integration."
                                        else -> {
                                            busy = true
                                            status = "Submitting Apple Pay token..."
                                            runSdkAction(
                                                {
                                                    EdfaPgSdk.applePay(
                                                        ApplePayRequest(
                                                            orderId = UUID.randomUUID().toString(),
                                                            amount = parsed,
                                                            currency = currency,
                                                            customer = ApplePayCustomerDto(
                                                                name = "$firstName $lastName",
                                                                email = email,
                                                                phone = phone,
                                                            ),
                                                            successUrl = BuildConfig.EDFAPAY_SUCCESS_URL,
                                                            failureUrl = BuildConfig.EDFAPAY_FAILURE_URL,
                                                            card = ApplePayCardDto(token = appleToken),
                                                        ),
                                                    ).toString()
                                                },
                                                { result -> 
                                                    busy = false; status = result
                                                    addHistory(status)
                                                },
                                            )
                                        }
                                    }
                                },
                            )

                            PaymentTool.RECURRING -> RecurringSection(
                                transactionId = recurringTransactionId,
                                onTransactionId = { recurringTransactionId = it },
                                recurringToken = recurringTokenState,
                                onRecurringToken = { recurringTokenState = it },
                                amount = amount,
                                onAmount = { amount = it },
                                currency = currency,
                                onCurrency = { currency = it.uppercase() },
                                enabled = configured && !busy,
                                onSubmit = {
                                    val parsed = amount.toDoubleOrNull()
                                    when {
                                        !configured -> status = "Configure EdfaPay before charging a recurring payment."
                                        parsed == null || parsed <= 0.0 -> status = "Enter a valid amount."
                                        recurringTransactionId.isBlank() && recurringTokenState.isBlank() ->
                                            status = "Provide a transaction ID or a recurring token."
                                        else -> {
                                            busy = true
                                            status = "Submitting recurring charge..."
                                            runSdkAction(
                                                {
                                                    EdfaPgSdk.recurring(
                                                        RecurringRequest(
                                                            transactionId = recurringTransactionId.takeIf(String::isNotBlank),
                                                            recurringToken = recurringTokenState.takeIf(String::isNotBlank),
                                                            amount = amount.toDouble(),
                                                            order = Order(
                                                                number = UUID.randomUUID().toString(),
                                                                amount = parsed,
                                                                currency = currency,
                                                                description = description,
                                                            ),
                                                        ),
                                                    ).toString()
                                                },
                                                { result -> 
                                                    busy = false; status = result
                                                    addHistory(status)
                                                },
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }

                    DashboardPage.TRANSACTIONS -> TransactionSection(
                        configured = configured,
                        busy = busy,
                        runSdkAction = { action ->
                            busy = true
                            status = "Contacting EdfaPay..."
                            runSdkAction(action) { result ->
                                busy = false
                                status = result
                                addHistory(status)
                            }
                        },
                        searchMode = searchMode,
                        onSearchMode = { searchMode = it },
                        transactionId = transactionId,
                        onTransactionId = { transactionId = it },
                        orderId = orderId,
                        onOrderId = { orderId = it },
                        rrn = rrn,
                        onRrn = { rrn = it },
                        transactionStatus = transactionStatus,
                        onTransactionStatus = { transactionStatus = it },
                        pageNumber = pageNumber,
                        onPageNumber = { pageNumber = it },
                        pageSize = pageSize,
                        onPageSize = { pageSize = it },
                        operationAmount = operationAmount,
                        onOperationAmount = { operationAmount = it },
                    )

                    DashboardPage.HISTORY -> HistorySection(
                        history = historyList,
                        onUse = { item ->
                            if (item.transactionId.isNotBlank()) transactionId = item.transactionId
                            if (item.recurringToken.isNotBlank()) recurringTokenState = item.recurringToken
                            if (item.rrn.isNotBlank()) rrn = item.rrn
                            page = DashboardPage.TRANSACTIONS
                            status = "Populated fields from history."
                        }
                    )
                }

                ResultCard(
                    status = status,
                    onOpenUrl = { url ->
                        s2sCheckoutUrl = url
                        showS2sWebView = true
                    },
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun HeaderCard(configured: Boolean) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Ink),
        shape = RoundedCornerShape(26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(Color(0xFF2C4569), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        if (configured) "●  SDK CONNECTED" else "●  SETUP REQUIRED",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (configured) Color(0xFF91E2BA) else Color(0xFFFFC66D),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                "Payments, made\nbeautifully simple.",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "A hands-on workspace for every EdfaPay SDK flow.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFCAD5E6),
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String, color: Color = SoftBlue) {
    Card(
        colors = CardDefaults.cardColors(containerColor = color),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = Ink)
            Text(body, style = MaterialTheme.typography.bodySmall, color = Ink)
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
            HorizontalDivider(color = Color(0xFFE9EDF4))
            content()
        }
    }
}

@Composable
private fun ChipSelector(
    labels: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.chunked(3).forEach { rowLabels ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                rowLabels.forEach { label ->
                    FilterChip(
                        selected = selected == label,
                        onClick = { onSelect(label) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboardType: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        shape = RoundedCornerShape(15.dp),
    )
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Ink, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
    ) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HostedCardSection(
    amount: String, onAmount: (String) -> Unit,
    currency: String, onCurrency: (String) -> Unit,
    description: String, onDescription: (String) -> Unit,
    firstName: String, onFirstName: (String) -> Unit,
    lastName: String, onLastName: (String) -> Unit,
    email: String, onEmail: (String) -> Unit,
    phone: String, onPhone: (String) -> Unit,
    address: String, onAddress: (String) -> Unit,
    country: String, onCountry: (String) -> Unit,
    city: String, onCity: (String) -> Unit,
    zip: String, onZip: (String) -> Unit,
    ip: String, onIp: (String) -> Unit,
    design: EdfaPayDesignType, onDesign: (EdfaPayDesignType) -> Unit,
    language: EdfaPayLanguage, onLanguage: (EdfaPayLanguage) -> Unit,
    authOnly: Boolean, onAuthOnly: (Boolean) -> Unit,
    recurringInit: Boolean, onRecurringInit: (Boolean) -> Unit,
    recurringCheckout: Boolean, onRecurringCheckout: (Boolean) -> Unit,
    recurringChannel: String, onRecurringChannel: (String) -> Unit,
    extraType: String, onExtraType: (String) -> Unit,
    extraName: String, onExtraName: (String) -> Unit,
    extraValue: String, onExtraValue: (String) -> Unit,
    cardNumber: String, onCardNumber: (String) -> Unit,
    cardHolder: String, onCardHolder: (String) -> Unit,
    expiryMonth: String, onExpiryMonth: (String) -> Unit,
    expiryYear: String, onExpiryYear: (String) -> Unit,
    cvv: String, onCvv: (String) -> Unit,
    enabled: Boolean,
    onCheckout: () -> Unit,
) {
    SectionCard("Hosted checkout", "Configure the bundled card UI and its payer details.") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(amount, onAmount, "Amount", Modifier.weight(1f), KeyboardType.Decimal)
            Field(currency, onCurrency, "Currency", Modifier.weight(1f))
        }
        Field(description, onDescription, "Order description")
        Text("CHECKOUT DESIGN", style = MaterialTheme.typography.labelSmall, color = Muted, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            EdfaPayDesignType.entries.forEach { option ->
                FilterChip(
                    selected = design == option,
                    onClick = { onDesign(option) },
                    label = { Text(option.name) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = language == EdfaPayLanguage.en, onClick = { onLanguage(EdfaPayLanguage.en) }, label = { Text("English") })
            FilterChip(selected = language == EdfaPayLanguage.ar, onClick = { onLanguage(EdfaPayLanguage.ar) }, label = { Text("العربية") })
        }
        Text("PAYER DETAILS", style = MaterialTheme.typography.labelSmall, color = Muted, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(firstName, onFirstName, "First name", Modifier.weight(1f))
            Field(lastName, onLastName, "Last name", Modifier.weight(1f))
        }
        Field(email, onEmail, "Email", keyboardType = KeyboardType.Email)
        Field(phone, onPhone, "Phone", keyboardType = KeyboardType.Phone)
        Field(address, onAddress, "Address")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(country, onCountry, "Country code", Modifier.weight(1f))
            Field(city, onCity, "City", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(zip, onZip, "Postal code", Modifier.weight(1f))
            Field(ip, onIp, "Payer IP", Modifier.weight(1f))
        }
        Text("PAYMENT OPTIONS", style = MaterialTheme.typography.labelSmall, color = Muted, fontWeight = FontWeight.Bold)
        ToggleLine("Authorize only", authOnly, onAuthOnly)
        ToggleLine("Initialize recurring (S2S)", recurringInit, onRecurringInit)
        ToggleLine("Recurring checkout", recurringCheckout, onRecurringCheckout)
        if (recurringCheckout) Field(recurringChannel, onRecurringChannel, "Recurring channel ID")
        Text("OPTIONAL EXTRA DATA", style = MaterialTheme.typography.labelSmall, color = Muted, fontWeight = FontWeight.Bold)
        Field(extraType, onExtraType, "Extra type")
        Field(extraName, onExtraName, "Extra name")
        Field(extraValue, onExtraValue, "Extra value")
        InfoCard(
            "Card data is optional",
            "Leave blank to collect card details in the SDK checkout. Use only approved test values if pre-populating card data.",
            color = SoftBlue,
        )
        Field(cardNumber, onCardNumber, "Optional card number", keyboardType = KeyboardType.Number)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(expiryMonth, onExpiryMonth, "MM", Modifier.weight(1f), KeyboardType.Number)
            Field(expiryYear, onExpiryYear, "YYYY", Modifier.weight(1f), KeyboardType.Number)
            Field(cvv, onCvv, "CVV", Modifier.weight(1f), KeyboardType.Number, secret = true)
        }
        Field(cardHolder, onCardHolder, "Cardholder name")
        ActionButton("Open secure checkout", enabled, onCheckout)
    }
}

@Composable
private fun ExternalPaymentSection(
    amount: String, onAmount: (String) -> Unit,
    currency: String, onCurrency: (String) -> Unit,
    phone: String, onPhone: (String) -> Unit,
    email: String, onEmail: (String) -> Unit,
    method: ExternalPaymentMethod, onMethod: (ExternalPaymentMethod) -> Unit,
    storeId: String, onStoreId: (String) -> Unit,
    sadadExpiry: String, onSadadExpiry: (String) -> Unit,
    enabled: Boolean,
    onStart: () -> Unit,
) {
    SectionCard("External payment", "Start a provider checkout and receive the session or redirect payload.") {
        ChipSelector(
            labels = ExternalPaymentMethod.entries.map { it.name },
            selected = method.name,
            onSelect = { label -> onMethod(ExternalPaymentMethod.valueOf(label)) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(amount, onAmount, "Amount", Modifier.weight(1f), KeyboardType.Decimal)
            Field(currency, onCurrency, "Currency", Modifier.weight(1f))
        }
        Field(phone, onPhone, "Customer phone", keyboardType = KeyboardType.Phone)
        Field(email, onEmail, "Customer email", keyboardType = KeyboardType.Email)
        if (method == ExternalPaymentMethod.CHECKOUT) {
            Field(storeId, onStoreId, "Store ID (optional)")
        }
        if (method == ExternalPaymentMethod.SADAD) {
            Field(sadadExpiry, onSadadExpiry, "Bill expiry (minutes)", keyboardType = KeyboardType.Number)
        }
        InfoCard(
            "Amount conversion",
            "The SDK external-payment request takes minor units. This screen converts the entered amount to two decimal places.",
        )
        ActionButton("Create ${method.name.lowercase()} checkout", enabled, onStart)
    }
}

@Composable
private fun S2sCardSection(
    amount: String, onAmount: (String) -> Unit,
    currency: String, onCurrency: (String) -> Unit,
    firstName: String, onFirstName: (String) -> Unit,
    lastName: String, onLastName: (String) -> Unit,
    email: String, onEmail: (String) -> Unit,
    phone: String, onPhone: (String) -> Unit,
    address: String, onAddress: (String) -> Unit,
    country: String, onCountry: (String) -> Unit,
    city: String, onCity: (String) -> Unit,
    zip: String, onZip: (String) -> Unit,
    cardNumber: String, onCardNumber: (String) -> Unit,
    cardHolder: String, onCardHolder: (String) -> Unit,
    expiryMonth: String, onExpiryMonth: (String) -> Unit,
    expiryYear: String, onExpiryYear: (String) -> Unit,
    cvv: String, onCvv: (String) -> Unit,
    authOnly: Boolean, onAuthOnly: (Boolean) -> Unit,
    recurringInit: Boolean, onRecurringInit: (Boolean) -> Unit,
    enabled: Boolean,
    onSubmit: () -> Unit,
) {
    SectionCard("Direct card sale", "Use only in a controlled sandbox or a PCI-compliant server-side integration.") {
        InfoCard(
            "Sensitive card flow",
            "Card data is sent directly to the configured EdfaPay endpoint. Do not use this client-side sample in production; never embed live merchant credentials in a mobile app.",
            color = Color(0xFFFFF1DB),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(amount, onAmount, "Amount", Modifier.weight(1f), KeyboardType.Decimal)
            Field(currency, onCurrency, "Currency", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(firstName, onFirstName, "First name", Modifier.weight(1f))
            Field(lastName, onLastName, "Last name", Modifier.weight(1f))
        }
        Field(email, onEmail, "Email", keyboardType = KeyboardType.Email)
        Field(phone, onPhone, "Phone", keyboardType = KeyboardType.Phone)
        Field(address, onAddress, "Billing address")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(country, onCountry, "Country", Modifier.weight(1f))
            Field(city, onCity, "City / state", Modifier.weight(1f))
            Field(zip, onZip, "ZIP", Modifier.weight(1f))
        }
        Field(cardNumber, onCardNumber, "Card number", keyboardType = KeyboardType.Number)
        Field(cardHolder, onCardHolder, "Cardholder name")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(expiryMonth, onExpiryMonth, "Expiry MM", Modifier.weight(1f), KeyboardType.Number)
            Field(expiryYear, onExpiryYear, "Expiry YYYY", Modifier.weight(1f), KeyboardType.Number)
            Field(cvv, onCvv, "CVV", Modifier.weight(1f), KeyboardType.Number, secret = true)
        }
        ToggleLine("Authorize only", authOnly, onAuthOnly)
        ToggleLine("Initialize recurring", recurringInit, onRecurringInit)
        ActionButton("Submit direct sale", enabled, onSubmit)
    }
}

@Composable
private fun ApplePaySection(
    amount: String,
    onAmount: (String) -> Unit,
    currency: String,
    onCurrency: (String) -> Unit,
    firstName: String,
    lastName: String,
    email: String,
    phone: String,
    token: String,
    onToken: (String) -> Unit,
    enabled: Boolean,
    onSubmit: () -> Unit,
) {
    SectionCard("Apple Pay", "Submit the payment token returned by an approved Apple Pay integration.") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(amount, onAmount, "Amount", Modifier.weight(1f), KeyboardType.Decimal)
            Field(currency, onCurrency, "Currency", Modifier.weight(1f))
        }
        Field(token, onToken, "Apple Pay payment token", singleLine = false, secret = true)
        InfoCard(
            "Token only",
            "This screen does not create an Apple Pay sheet or tokenize a card. Connect Apple Pay on-device first, then pass its payment token here.",
        )
        ActionButton("Submit Apple Pay payment", enabled, onSubmit)
    }
}

@Composable
private fun RecurringSection(
    transactionId: String,
    onTransactionId: (String) -> Unit,
    recurringToken: String,
    onRecurringToken: (String) -> Unit,
    amount: String,
    onAmount: (String) -> Unit,
    currency: String,
    onCurrency: (String) -> Unit,
    enabled: Boolean,
    onSubmit: () -> Unit,
) {
    SectionCard("Recurring charge", "Provide the original transaction ID or a stored recurring token.") {
        Field(transactionId, onTransactionId, "Original transaction ID (optional)")
        Field(recurringToken, onRecurringToken, "Recurring token (optional)", secret = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(amount, onAmount, "Amount", Modifier.weight(1f), KeyboardType.Decimal)
            Field(currency, onCurrency, "Currency", Modifier.weight(1f))
        }
        ActionButton("Charge recurring payment", enabled, onSubmit)
    }
}

@Composable
private fun TransactionSection(
    configured: Boolean,
    busy: Boolean,
    runSdkAction: (suspend () -> String) -> Unit,
    searchMode: TransactionSearch,
    onSearchMode: (TransactionSearch) -> Unit,
    transactionId: String,
    onTransactionId: (String) -> Unit,
    orderId: String,
    onOrderId: (String) -> Unit,
    rrn: String,
    onRrn: (String) -> Unit,
    transactionStatus: String,
    onTransactionStatus: (String) -> Unit,
    pageNumber: String,
    onPageNumber: (String) -> Unit,
    pageSize: String,
    onPageSize: (String) -> Unit,
    operationAmount: String,
    onOperationAmount: (String) -> Unit,
) {
    SectionCard("Transaction explorer", "Search a page or use a precise transaction, order, or RRN lookup.") {
        ChipSelector(
            labels = TransactionSearch.entries.map { it.label },
            selected = searchMode.label,
            onSelect = { label -> onSearchMode(TransactionSearch.entries.first { it.label == label }) },
        )
        when (searchMode) {
            TransactionSearch.PAGE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(pageNumber, onPageNumber, "Page (0-based)", Modifier.weight(1f), KeyboardType.Number)
                    Field(pageSize, onPageSize, "Page size", Modifier.weight(1f), KeyboardType.Number)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(transactionStatus, onTransactionStatus, "Status filter", Modifier.weight(1f))
                    Field(rrn, onRrn, "RRN filter", Modifier.weight(1f))
                }
            }
            TransactionSearch.ID -> Field(transactionId, onTransactionId, "Transaction UUID")
            TransactionSearch.ORDER -> Field(orderId, onOrderId, "Merchant order ID")
            TransactionSearch.RRN -> Field(rrn, onRrn, "Retrieval reference number")
        }
        ActionButton(
            "Search transactions",
            configured && !busy,
            onClick = {
                when (searchMode) {
                    TransactionSearch.PAGE -> {
                        val page = pageNumber.toIntOrNull()
                        val size = pageSize.toIntOrNull()
                        if (page == null || page < 0 || size == null || size !in 1..100) {
                            return@ActionButton
                        }
                        runSdkAction {
                            val result = EdfaPgSdk.getTransactions(
                                TransactionFilter(
                                    pageNumber = page,
                                    pageSize = size,
                                    rrn = rrn.takeIf(String::isNotBlank),
                                    status = transactionStatus.takeIf(String::isNotBlank),
                                    id = transactionId.takeIf(String::isNotBlank),
                                    orderId = orderId.takeIf(String::isNotBlank),
                                ),
                            )
                            if (result == null) {
                                "No transaction data returned."
                            } else {
                                "Page ${result.number + 1} of ${result.totalPages} · ${result.totalElements} total\n\n" +
                                    result.content.joinToString("\n\n") { it.toString() }
                            }
                        }
                    }
                    TransactionSearch.ID -> {
                        if (transactionId.isBlank()) return@ActionButton
                        runSdkAction {
                            EdfaPgSdk.getTransactionById(transactionId)?.toString()
                                ?: "No transaction matched that ID."
                        }
                    }
                    TransactionSearch.ORDER -> {
                        if (orderId.isBlank()) return@ActionButton
                        runSdkAction {
                            EdfaPgSdk.getTransactionByOrderId(orderId)?.toString()
                                ?: "No transaction matched that order ID."
                        }
                    }
                    TransactionSearch.RRN -> {
                        if (rrn.isBlank()) return@ActionButton
                        runSdkAction {
                            EdfaPgSdk.getTransactionByRrn(rrn)?.toString()
                                ?: "No transaction matched that RRN."
                        }
                    }
                }
            },
        )
    }

    SectionCard("Transaction actions", "These actions affect live funds. Confirm the ID and amount before submitting.") {
        Field(transactionId, onTransactionId, "Transaction UUID")
        Field(operationAmount, onOperationAmount, "Capture / refund amount", keyboardType = KeyboardType.Decimal)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                "Void",
                configured && !busy && transactionId.isNotBlank(),
                onClick = { runSdkAction { EdfaPgSdk.void(transactionId).toString() } },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                "Transaction details",
                configured && !busy && transactionId.isNotBlank(),
                onClick = {
                    runSdkAction {
                        EdfaPgSdk.getTransactionById(transactionId)?.toString()
                            ?: "No transaction matched that ID."
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                "Capture",
                configured && !busy && transactionId.isNotBlank() && operationAmount.toDoubleOrNull()?.let { it > 0.0 } == true,
                onClick = {
                    val parsed = operationAmount.toDoubleOrNull() ?: return@ActionButton
                    runSdkAction { EdfaPgSdk.capture(transactionId, parsed).toString() }
                },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                "Refund",
                configured && !busy && transactionId.isNotBlank() && operationAmount.toDoubleOrNull()?.let { it > 0.0 } == true,
                onClick = {
                    val parsed = operationAmount.toDoubleOrNull() ?: return@ActionButton
                    runSdkAction { EdfaPgSdk.refund(transactionId, parsed).toString() }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HistorySection(
    history: List<HistoryItem>,
    onUse: (HistoryItem) -> Unit
) {
    SectionCard("Response history", "Recent transaction logs.") {
        if (history.isEmpty()) {
            Text("No history yet.", color = Muted, style = MaterialTheme.typography.bodyMedium)
        } else {
            history.forEach { item ->
                HistoryCard(item, onUse)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun HistoryCard(item: HistoryItem, onUse: (HistoryItem) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Transaction Entry",
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()).format(Date(item.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = Muted
                    )
                }
                Text(
                    if (expanded) "▲" else "▼",
                    color = BrandBlue,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            
            if (expanded) {
                HorizontalDivider(color = Canvas, modifier = Modifier.padding(vertical = 4.dp))
                
                HistoryCopyField("Transaction ID", item.transactionId, clipboardManager, context)
                HistoryCopyField("RRN", item.rrn, clipboardManager, context)

                if (item.recurringToken.isNotBlank()) {
                    HistoryCopyField("Recurring Token", item.recurringToken, clipboardManager, context)
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    "Full Response:",
                    style = MaterialTheme.typography.labelSmall,
                    color = Muted,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    item.response,
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    modifier = Modifier
                        .background(Canvas, RoundedCornerShape(8.dp))
                        .padding(8.dp)
                        .fillMaxWidth()
                )
                
                Spacer(Modifier.height(8.dp))
                
                Button(
                    onClick = { onUse(item) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                ) {
                    Text("Populate IDs for Actions", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    item.response.take(100).replace("\n", " ") + "...",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 1
                )
                if (item.transactionId.isNotBlank() || item.rrn.isNotBlank() || item.recurringToken.isNotBlank()) {
                    Text("Tap to see details and copy IDs", style = MaterialTheme.typography.labelSmall, color = BrandBlue, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HistoryCopyField(
    label: String, 
    value: String, 
    clipboard: androidx.compose.ui.platform.ClipboardManager?, 
    context: android.content.Context
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Muted, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Canvas, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                value.ifBlank { "Not found" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (value.isBlank()) Muted else Ink,
                modifier = Modifier.weight(1f)
            )
            if (value.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clickable { 
                            clipboard?.setText(AnnotatedString(value))
                            Toast.makeText(context, "$label copied!", Toast.LENGTH_SHORT).show()


                        }
                        .background(SoftBlue, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        "COPY",
                        color = BrandBlue,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultCard(
    status: String,
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val redirectUrl = extractRedirectUrl(status)
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            if (status.startsWith("Request failed") || status.startsWith("Network error") || status.startsWith("SDK Error"))
                                Color(0xFFE35B63)
                            else BrandBlue,
                            CircleShape,
                        ),
                )
                Spacer(Modifier.width(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Activity", style = MaterialTheme.typography.labelLarge, color = Muted, fontWeight = FontWeight.Bold)
                    Text(status, style = MaterialTheme.typography.bodySmall, color = Ink)
                }
            }

            if (!redirectUrl.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onOpenUrl != null) {
                        Button(
                            onClick = { onOpenUrl(redirectUrl) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open in App")
                        }
                    }
                    Button(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(redirectUrl)))
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Open in Browser")
                    }
                }
            }
        }
    }
}

private fun extractRedirectUrl(response: String): String? {
    val trimmed = response.trim()
    if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        return trimmed
    }
    val jsonKeyRegex = Regex("(?i)\"(?:redirect_url|redirectUrl|url|action_url|payment_url|checkout_url|3ds_url)\"\\s*:\\s*\"(https?://[^\"]+)\"")
    val jsonMatch = jsonKeyRegex.find(response)
    if (jsonMatch != null) {
        return jsonMatch.groupValues[1].replace("\\/", "/")
    }
    val genericUrlRegex = Regex("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=]+")
    return genericUrlRegex.find(response)?.value
}

private fun validateSharedPayment(
    amount: Double?,
    currency: String,
    firstName: String,
    lastName: String,
    email: String,
    phone: String,
    address: String,
    country: String,
    city: String,
    zip: String,
    ip: String,
): List<String> {
    val problems = mutableListOf<String>()
    if (amount == null || amount <= 0.0) problems += "Enter an amount greater than zero."
    if (!currency.matches(Regex("^[A-Z]{3}$"))) problems += "Currency must be a 3-letter code."
    if (firstName.isBlank() || lastName.isBlank()) problems += "Enter the payer's first and last name."
    if (!email.matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))) {
        problems += "Enter a valid email address."
    }
    if (phone.isBlank() || address.isBlank() || city.isBlank() || zip.isBlank()) {
        problems += "Complete the phone and address fields."
    }
    if (country.length != 2) problems += "Country must be a 2-letter code."
    if (!ip.matches(Regex("^((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$"))) {
        problems += "Enter a valid payer IP address."
    }
    return problems
}

private fun operationHash(apiKey: String, email: String, cardNumber: String): String {
    val normalizedCard = cardNumber.replace(Regex("\\s+"), "")
    require(normalizedCard.length >= 10) { "Card number must contain at least 10 digits." }
    val cardPart = normalizedCard.take(6) + normalizedCard.takeLast(4)
    val source = (email.trim().reversed() + apiKey + cardPart.reversed()).uppercase()
    return MessageDigest.getInstance("MD5")
        .digest(source.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
}



private fun java.math.BigDecimal.longValueExactOrNull(): Long? =
    try {
        longValueExact()
    } catch (_: ArithmeticException) {
        null
    }


# EdfaPay Android integration

This app demonstrates EdfaPay card checkout, Tamara and Tabby external checkout,
transaction operations, and a separately deployable Ktor webhook receiver.

```kotlin
implementation("com.edfapay.sdk:pg-android:1.0.0-beta.2")
```

## EdfaPay webhooks

The `webhook-server` module adds `POST /webhooks/edfapay`. It verifies the raw
request body using EdfaPay's `X-EdfaPay-Signature` HMAC-SHA256 header, rejects
unsigned or invalid requests, and stores a minimal transaction record in SQLite.
Exact redeliveries are acknowledged idempotently. Raw request bodies and
signature values are not stored, and intermediate `Pending`, `Redirect`, or
`3DS` events cannot overwrite a final transaction status.

Configure a webhook URL and secret in the EdfaPay merchant dashboard. Set that
same secret only on the backend:

```powershell
$env:EDFAPAY_WEBHOOK_SECRET = "your-dashboard-webhook-secret"
$env:EDFAPAY_WEBHOOK_DATABASE = "data/edfapay-webhooks.sqlite"
.\gradlew.bat :webhook-server:run
```

The server listens on `0.0.0.0:8080` by default. EdfaPay requires a publicly
reachable HTTPS URL; deploy behind a TLS-terminating reverse proxy or HTTPS
platform, then configure `https://your-host/webhooks/edfapay` in the dashboard.
Never put the webhook secret in the Android app. The server requires signature
verification and will reject callbacks until the secret is configured in
EdfaPay.

Webhook updates may be intermediate or repeated. Treat callbacks as transaction
updates, not client-side proof of payment; apply server-side order and fulfillment
rules before releasing goods or services.

## Android SDK configuration

Provide these Gradle properties or environment variables before running the app:

| Name | Purpose |
| --- | --- |
| `EDFAPAY_API_KEY` | EdfaPay API key |
| `EDFAPAY_BASE_URL` | Environment-specific payment API base URL |
| `EDFAPAY_SUCCESS_URL` | Optional; defaults to EdfaPay's documented success URL |
| `EDFAPAY_FAILURE_URL` | Optional; defaults to EdfaPay's documented failure URL |

For local development, use user-level Gradle properties or environment variables
rather than committing credentials. Replace sample payer data with values
appropriate for your merchant/backend integration, and confirm supported payment
options with EdfaPay before accepting live payments.

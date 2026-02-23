# 🌊 Finora x Wave: Automated Transaction Integration Plan

**Status:** Draft
**Goal:** Automate transaction logging by intercepting and parsing Wave Android notifications.
**Level:** 4 (Invisible Logger)

---

## 1. Technical Architecture

To legally and securely intercept notifications from the Wave app (`com.wave.personal`), we will use the Android `NotificationListenerService`.

### Components
1.  **`WaveListenerService`**: A background service that extends `NotificationListenerService`.
    *   **Filter:** Ignores all apps except `com.wave.personal`.
    *   **Extractor:** Reads `android.title` and `android.text` from the `StatusBarNotification`.
    *   **Privacy:** Does **not** read content if the phone is locked (Android restriction "Contenu masqué").
2.  **`WaveParser`**: A regex engine that converts raw text into a `DraftTransaction` object.
3.  **`TransactionSuggestionManager`**: A repository that holds "detected but not saved" transactions.
4.  **`NotificationPermissionActivity`**: A UI guide to send the user to Android Settings to enable the listener.

### Permission Flow
1.  User taps "Connect Wave" in Settings.
2.  App checks `NotificationManagerCompat.getEnabledListenerPackages()`.
3.  If missing, App opens `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`.
4.  User toggles "Finora".
5.  Service starts automatically.

---

## 2. The Regex Engine (The Brain)

We will implement a flexible `TemplateMatcher` to handle the provided Wave formats and future ones.

### Core Templates
*Data extracted from user request.*

| Type | Pattern (Simplified) | Extracted Fields |
| :--- | :--- | :--- |
| **PAYMENT** | `Paiement de {amount} à {merchant} réussi` | Amount (Expense), Merchant |
| **RECEIPT** | `Vous avez reçu {amount} de {sender}` | Amount (Income), Sender (Merchant) |
| **TRANSFER** | `Transfert réussi! Vous avez envoyé {amount} A {recipient}` | Amount (Expense), Recipient |
| **REIMBURSE** | `Remboursement réussi! Votre paiement de {amount} ... retourné` | Amount (Income), "Remboursement" |

### Regex Implementation Strategy
We will use named groups in Kotlin Regex for robustness.

```kotlin
// Example: Payment
val PAYMENT_REGEX = Regex("""Paiement de (?<amount>[\d\s]+)F? à (?<merchant>.+) réussi""", RegexOption.IGNORE_CASE)

// Example: Receipt
val RECEIPT_REGEX = Regex("""Vous avez reçu (?<amount>[\d\s]+)F? de (?<sender>.+)""", RegexOption.IGNORE_CASE)
```

**Normalization:**
*   `amount`: Remove spaces, "F", "FCFA". Parse as Double.
*   `merchant`: Trim whitespace.

---

## 3. The "Smart" UX Flow

We do **not** auto-save to the database (too risky). We suggest.

**Scenario:** You pay 5000F at "Burger King" via Wave.

1.  **Detection:** `WaveListenerService` catches the notification.
2.  **Parsing:** `WaveParser` extracts `5000` and `Burger King`.
3.  **Notification:** Finora posts its *own* notification:
    *   **Title:** "Transaction Wave détectée"
    *   **Content:** "Ajouter 5000 F (Burger King) ?"
    *   **Actions:** [Ajouter] [Modifier] [Ignorer]
4.  **Action - Ajouter:**
    *   Saves to DB immediately.
    *   Uses "Smart Categorization" (Level 3) to guess "Alimentation".
5.  **Action - Modifier:**
    *   Opens the `AddTransactionSheet` pre-filled with Amount and Merchant.

---

## 4. Implementation Steps

### Phase 1: The Ear (Service)
*   [ ] Add `BIND_NOTIFICATION_LISTENER_SERVICE` to `AndroidManifest.xml`.
*   [ ] Create `WaveListenerService.kt`.
*   [ ] Implement permission check utility.

### Phase 2: The Brain (Parser)
*   [ ] Create `WaveParser.kt`.
*   [ ] Write Unit Tests for all 4 provided templates (Critical: handle spaces in numbers like `5 000`).
*   [ ] Implement `cleanAmount` and `cleanMerchant` helpers.

### Phase 3: The Interaction (UX)
*   [ ] Create `TransactionSuggestionRepository`.
*   [ ] Implement the "Finora Notification" logic.
*   [ ] Add "Connect Wave" button in `SettingsScreen`.

### Phase 4: Intelligence Integration
*   [ ] Connect to `SmartCategorizer` (from Intelligence Roadmap) to guess the category before asking the user.

---

## 5. Security & Privacy Assurance
*   **Local Only:** Notification text is processed in RAM and discarded. It is never saved to disk unless the user confirms.
*   **Sandboxed:** The Listener Service runs in a constrained lifecycle.
*   **Transparent:** The user must explicitly grant the "Special App Access" permission.

---

## 6. Future Proofing
*   **Configurable Templates:** Store regex patterns in a local JSON file (Remote Config style) so we can update them without a full app update if Wave changes their text.

---

## 7. Wave Senegal Regex Specifications (Verified)

**Source:** User provided JSON.
**Format Notes:**
*   Amounts always end in 'F' (e.g., `5000F`).
*   Balances use `.` as thousand separators (e.g., `10.000F`).
*   Phone numbers are 9 digits.

### Templates Table

| Event | Regex Pattern | Extracted Fields |
| :--- | :--- | :--- |
| **REIMBURSEMENT** | `Remboursement réussi! Votre paiement de (?<amount>\d+F) vers (?<recipient>.*) vous a été retourné. Nouveau solde: (?<balance>[\d.]+F).` | amount, recipient, balance |
| **TRANSFER_OUT** | `Transfert réussi! Vous avez envoyé (?<amount>\d+F) A (?<recipient>.*) \((?<phone>\d+)\) (?<date>\d{2}/\d{2}/\d{4}) à (?<time>\d{2}h\d{2}) Frais: (?<fee>\d+F) Nouveau solde: (?<balance>[\d.]+F)` | amount, recipient, phone, fee, balance |
| **TRANSFER_IN** | `Transfert reçu! Vous avez reçu (?<amount>\d+F) de (?<sender>.*) \((?<phone>\d+)\). Nouveau solde: (?<balance>[\d.]+F).` | amount, sender, phone, balance |
| **MERCHANT_PAYMENT** | `Paiement réussi! Paiement de (?<amount>\d+F) à (?<merchant>.*) effectué. Nouveau solde: (?<balance>[\d.]+F).` | amount, merchant, balance |
| **CASH_IN** | `Dépôt réussi! Dépôt de (?<amount>\d+F) effectué chez (?<agent>.*). Nouveau solde: (?<balance>[\d.]+F).` | amount, agent, balance |
| **CASH_OUT** | `Retrait réussi! Retrait de (?<amount>\d+F) effectué chez (?<agent>.*). Frais: (?<fee>\d+F). Nouveau solde: (?<balance>[\d.]+F).` | amount, agent, fee, balance |

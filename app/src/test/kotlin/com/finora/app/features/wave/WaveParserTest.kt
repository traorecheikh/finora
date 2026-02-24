package com.finora.app.features.wave

import com.finora.app.domain.model.TransactionType
import org.junit.Assert.*
import org.junit.Test

class WaveParserTest {

    @Test
    fun `cleanAmount strips dots and F suffix`() {
        assertEquals(5000L, WaveParser.cleanAmount("5000F"))
        assertEquals(10000L, WaveParser.cleanAmount("10.000F"))
        assertEquals(1684L, WaveParser.cleanAmount("1,684F"))
        assertEquals(150000L, WaveParser.cleanAmount("150.000F"))
        assertEquals(5000L, WaveParser.cleanAmount("5000"))
        assertEquals(1500000L, WaveParser.cleanAmount("1.500.000F"))
    }

    @Test
    fun `parse merchant payment`() {
        val text = "Paiement réussi! Paiement de 5000F à Burger King effectué. Nouveau solde: 10.000F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.EXPENSE, result!!.type)
        assertEquals(5000L, result.amount)
        assertEquals("Burger King", result.counterparty)
        assertNull(result.fee)
        assertEquals(10000L, result.waveBalance)
    }

    @Test
    fun `parse merchant payment from vous avez paye format with accent`() {
        val text = "Paiement Réussi! Vous avez payé 500F à SunuBRT le 23/02/2026 à 13h07 Nouveau solde: 1.200F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.EXPENSE, result!!.type)
        assertEquals(500L, result.amount)
        assertEquals("SunuBRT", result.counterparty)
        assertNull(result.fee)
        assertEquals(1200L, result.waveBalance)
    }

    @Test
    fun `parse merchant payment from vous avez paye format without accents`() {
        val text = "Paiement Reussi! Vous avez paye 500F a SunuBRT le 23/02/2026 a 13h07 Nouveau solde: 1.200F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.EXPENSE, result!!.type)
        assertEquals(500L, result.amount)
        assertEquals("SunuBRT", result.counterparty)
        assertNull(result.fee)
        assertEquals(1200L, result.waveBalance)
    }

    @Test
    fun `parse transfer out`() {
        val text = "Transfert réussi! Vous avez envoyé 10000F A Mamadou Diallo (771234567) 23/02/2026 à 14h30 Frais: 50F Nouveau solde: 45.000F"
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.EXPENSE, result!!.type)
        assertEquals(10000L, result.amount)
        assertTrue(result.counterparty.contains("Mamadou Diallo"))
        assertTrue(result.counterparty.contains("771234567"))
        assertEquals(50L, result.fee)
        assertEquals(45000L, result.waveBalance)
    }

    @Test
    fun `parse transfer in`() {
        val text = "Transfert reçu! Vous avez reçu 25000F de Fatou Sow (776543210). Nouveau solde: 75.000F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.INCOME, result!!.type)
        assertEquals(25000L, result.amount)
        assertTrue(result.counterparty.contains("Fatou Sow"))
        assertTrue(result.counterparty.contains("776543210"))
        assertNull(result.fee)
        assertEquals(75000L, result.waveBalance)
    }

    @Test
    fun `parse reimbursement`() {
        val text = "Remboursement réussi! Votre paiement de 3000F vers Chez Awa vous a été retourné. Nouveau solde: 53.000F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.INCOME, result!!.type)
        assertEquals(3000L, result.amount)
        assertTrue(result.counterparty.contains("Remboursement"))
        assertTrue(result.counterparty.contains("Chez Awa"))
        assertEquals(53000L, result.waveBalance)
    }

    @Test
    fun `parse cash in (depot)`() {
        val text = "Dépôt réussi! Dépôt de 50000F effectué chez Agent Moussa. Nouveau solde: 100.000F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.INCOME, result!!.type)
        assertEquals(50000L, result.amount)
        assertTrue(result.counterparty.contains("Agent Moussa"))
        assertNull(result.fee)
        assertEquals(100000L, result.waveBalance)
    }

    @Test
    fun `parse cash out (retrait)`() {
        val text = "Retrait réussi! Retrait de 20000F effectué chez Agent Ibrahima. Frais: 200F. Nouveau solde: 30.000F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.EXPENSE, result!!.type)
        assertEquals(20000L, result.amount)
        assertTrue(result.counterparty.contains("Agent Ibrahima"))
        assertEquals(200L, result.fee)
        assertEquals(30000L, result.waveBalance)
    }

    @Test
    fun `parse returns null for unrecognized text`() {
        assertNull(WaveParser.parse("Bonjour, votre compte Wave est actif."))
        assertNull(WaveParser.parse(""))
        assertNull(WaveParser.parse("Random notification text"))
    }

    @Test
    fun `parse handles large amounts with dot separators`() {
        val text = "Paiement réussi! Paiement de 1.500.000F à Senelec effectué. Nouveau solde: 2.500.000F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(1500000L, result!!.amount)
        assertEquals(2500000L, result.waveBalance)
    }

    @Test
    fun `parse transfer out with comma balance and multiline format`() {
        val text = """
            Transfert réussi!
            Vous avez envoyé 5F
            A Houleymatou Diallo (782775579)
            22/02/2026 à 20h35
            Frais: 5F
            Nouveau solde: 1,684F
        """.trimIndent()

        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.EXPENSE, result!!.type)
        assertEquals(5L, result.amount)
        assertTrue(result.counterparty.contains("Houleymatou Diallo"))
        assertTrue(result.counterparty.contains("782775579"))
        assertEquals(5L, result.fee)
        assertEquals(1684L, result.waveBalance)
    }

    @Test
    fun `parse reimbursement with comma balance`() {
        val text = """
            Remboursement réussi!
            Votre paiement de 10F vers Houleymatou Diallo vous a été retourné.
            Nouveau solde: 1,694F.
        """.trimIndent()

        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.INCOME, result!!.type)
        assertEquals(10L, result.amount)
        assertTrue(result.counterparty.contains("Houleymatou Diallo"))
        assertEquals(1694L, result.waveBalance)
    }

    @Test
    fun `parse transfer out from body only with reference token`() {
        val text = "Vous avez envoyé 100F A Idrissa M Traore (789712639) 23/02/2026 à 13h07 Frais: 5F Nouveau solde: 1.089F Avec WDF T22IZXF6N5YR4IMS3"
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.EXPENSE, result!!.type)
        assertEquals(100L, result.amount)
        assertTrue(result.counterparty.contains("Idrissa M Traore"))
        assertTrue(result.counterparty.contains("789712639"))
        assertEquals(5L, result.fee)
        assertEquals(1089L, result.waveBalance)
    }

    @Test
    fun `parse reimbursement from body only`() {
        val text = "Votre paiement de 105F vers Silly Traore vous a été retourné. Nouveau solde: 1.194F."
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.INCOME, result!!.type)
        assertEquals(105L, result.amount)
        assertTrue(result.counterparty.contains("Silly Traore"))
        assertEquals(1194L, result.waveBalance)
    }

    @Test
    fun `parse transfer out with vers and no phone`() {
        val text = "Transfert réussi! Vous avez envoyé 100F vers Nespa Frais: 5F Nouveau solde: 1.089F"
        val result = WaveParser.parse(text)
        assertNotNull(result)
        assertEquals(TransactionType.EXPENSE, result!!.type)
        assertEquals(100L, result.amount)
        assertEquals("Nespa", result.counterparty)
        assertEquals(5L, result.fee)
        assertEquals(1089L, result.waveBalance)
    }

    @Test
    fun `extract fee from raw text`() {
        val text = "Vous avez envoyé 100F vers Nespa Frais: 5F Nouveau solde: 1.089F"
        assertEquals(5L, WaveParser.extractFee(text))
    }
}

package com.finora.app.stress

import com.finora.app.domain.model.TransactionType
import com.finora.app.features.wave.WaveParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.random.Random

class WaveParserStressTest {

    private data class Tpl(val type: TransactionType, val render: (amt: String, fee: String, bal: String, name: String) -> String)

    private val templates = listOf(
        Tpl(TransactionType.EXPENSE) { a, _, b, n -> "Paiement réussi! Paiement de ${a}F à $n effectué. Nouveau solde: ${b}F" },
        Tpl(TransactionType.EXPENSE) { a, f, b, n -> "Vous avez payé ${a}F à $n le 12/03/2025 Frais: ${f}F Nouveau solde: ${b}F" },
        Tpl(TransactionType.EXPENSE) { a, f, b, n -> "Transfert réussi! Vous avez envoyé ${a}F à $n (771234567) 12/03/2025 à 14h05 Frais: ${f}F Nouveau solde: ${b}F" },
        Tpl(TransactionType.INCOME) { a, _, b, n -> "Transfert reçu! Vous avez reçu ${a}F de $n (781234567). Nouveau solde: ${b}F." },
        Tpl(TransactionType.INCOME) { a, _, b, n -> "Remboursement réussi! Votre paiement de ${a}F vers $n vous a été retourné. Nouveau solde: ${b}F." },
        Tpl(TransactionType.INCOME) { a, _, b, n -> "Dépôt réussi! Dépôt de ${a}F effectué chez $n. Nouveau solde: ${b}F." },
        Tpl(TransactionType.EXPENSE) { a, f, b, n -> "Retrait réussi! Retrait de ${a}F effectué chez $n. Frais: ${f}F. Nouveau solde: ${b}F." },
    )
    private val names = listOf("Auchan Mermoz", "Mamadou Diallo", "Awa Ndiaye 🎉", "Boutique Chez Fatou", "Total Énergies", "SENELEC", "Ousmane O'Neil", "Café 42", "Jumia", "Agent Wave Liberté 6")

    private fun group(v: Long, sep: String): String {
        val s = v.toString(); val sb = StringBuilder()
        s.forEachIndexed { i, c -> if (i > 0 && (s.length - i) % 3 == 0) sb.append(sep); sb.append(c) }
        return sb.toString()
    }
    private val seps = listOf("", ".", " ", " ", " ", ",")

    @Test fun `property - well-formed notifications parse exact amount and correct sign across separators`() {
        val r = Random(2026)
        val failures = mutableListOf<String>()
        var parsed = 0
        repeat(5_000) {
            val tpl = templates[r.nextInt(templates.size)]
            val amount = r.nextLong(1, 50_000_000)
            val sep = seps[r.nextInt(seps.size)]
            val text = tpl.render(group(amount, sep), group(r.nextLong(0, 5000), sep), group(r.nextLong(0, 100_000_000), sep), names[r.nextInt(names.size)])
            val res = try { WaveParser.parse(text) } catch (t: Throwable) { failures += "THREW $t on $text"; return@repeat }
            if (res == null) { failures += "NULL: $text"; return@repeat }
            parsed++
            if (res.amount != amount) failures += "AMOUNT ${res.amount}!=$amount: $text"
            if (res.type != tpl.type) failures += "SIGN ${res.type}!=${tpl.type}: $text"
            // Cash in / cash out only move money between cash and the wallet: flagged so they are not booked.
            val ownMove = text.contains("Dépôt de") || text.contains("Retrait de")
            if (res.isOwnAccountMove != ownMove) failures += "KIND ${res.kind}: $text"
        }
        println("wave property: parsed=$parsed failures=${failures.size}; sample=${failures.take(5)}")
        assertTrue("${failures.size} failures, e.g. ${failures.take(5)}", failures.isEmpty())
    }

    @Test fun `mutation fuzz - never throws, never emits zero or negative amount`() {
        val r = Random(99)
        val junk = listOf("😀", "\u200B", "\u202E", "'; DROP TABLE transactions;--", "<script>", "\u0000", "F", "Frais:", "Nouveau solde:", "(", ")", "  ", "\n", "à", "é", "9999999999999999999999")
        var produced = 0; val bad = mutableListOf<String>()
        repeat(20_000) {
            val tpl = templates[r.nextInt(templates.size)]
            val sb = StringBuilder(tpl.render(group(r.nextLong(1, 10_000_000), "."), "100", "5.000", names[r.nextInt(names.size)]))
            repeat(r.nextInt(1, 4)) {
                when (r.nextInt(4)) {
                    0 -> sb.insert(r.nextInt(sb.length + 1), junk[r.nextInt(junk.size)])
                    1 -> if (sb.isNotEmpty()) sb.deleteCharAt(r.nextInt(sb.length))
                    2 -> if (sb.isNotEmpty()) sb.setCharAt(r.nextInt(sb.length), (r.nextInt(32, 0x2FFF)).toChar())
                    else -> sb.append(junk[r.nextInt(junk.size)])
                }
            }
            val s = sb.toString()
            try {
                val res = WaveParser.parse(s)
                if (res != null) { produced++; if (res.amount <= 0L) bad += "amount=${res.amount} for: $s"; if (res.counterparty.isBlank()) bad += "blank counterparty: $s" }
            } catch (t: Throwable) { bad += "THREW ${t::class.simpleName}: $s" }
        }
        println("mutation fuzz produced=$produced bad=${bad.size} sample=${bad.take(5)}")
        assertTrue("${bad.size} bad results e.g. ${bad.take(5)}", bad.isEmpty())
    }

    @Test fun `amount overflow yields draft with amount 0 instead of null`() {
        val res = WaveParser.parse("Paiement de 99999999999999999999F à Auchan effectué. Nouveau solde: 5.000F")
        assertTrue("overflowing amount produced draft amount=${res?.amount}", res == null || res.amount > 0)
    }

    @Test fun `decimal comma amount is not multiplied by 100`() {
        val res = WaveParser.parse("Paiement de 5 000,00F à Auchan effectué. Nouveau solde: 12 000,00F")
        assertNotNull(res)
        assertEquals("5 000,00F parsed as ${res!!.amount}", 5000L, res.amount)
    }

    @Test fun `failed payment is not recorded as an expense`() {
        val texts = listOf(
            "Échec! Le paiement de 5.000F à Auchan n'a pas été effectué. Nouveau solde: 12.000F",
            "Paiement de 5.000F à Auchan non effectué. Solde insuffisant.",
        )
        val wrong = texts.mapNotNull { t -> WaveParser.parse(t)?.let { "$t -> ${it.type} ${it.amount} '${it.counterparty}'" } }
        assertTrue("failed payments parsed as transactions: $wrong", wrong.isEmpty())
    }

    @Test fun `FCFA suffix and English notifications are recognised`() {
        val texts = listOf(
            "Paiement de 5.000 FCFA à Auchan effectué. Nouveau solde: 12.000 FCFA",
            "You received 25,000F from Awa Ndiaye (781234567). New balance: 75,000F.",
            "You paid 2,500F to Total Energies. Fee: 0F New balance: 10,000F",
        )
        val missed = texts.filter { WaveParser.parse(it) == null }
        println("missed: $missed")
        assertTrue("${missed.size}/${texts.size} realistic variants not parsed: $missed", missed.isEmpty())
    }

    @Test fun `received transfer without phone or with plus-221 phone is recognised`() {
        val texts = listOf(
            "Vous avez reçu 25.000F de Awa Ndiaye. Nouveau solde: 75.000F.",
            "Vous avez reçu 25.000F de Awa Ndiaye (+221781234567). Nouveau solde: 75.000F.",
        )
        val missed = texts.filter { WaveParser.parse(it) == null }
        assertTrue("missed income notifications: $missed", missed.isEmpty())
    }

    @Test fun `transfer to own wallet is flagged as own-account move`() {
        val res = WaveParser.parse("Vous avez envoyé 10.000F à votre compte Wave. Frais: 0F Nouveau solde: 5.000F")
        assertNotNull(res)
        assertTrue("${res?.kind}", res!!.isOwnAccountMove)
    }

    @Test fun `null-ish and empty inputs`() {
        for (s in listOf("", " ", "null", "F", "Frais: F", "\u0000", "Nouveau solde: F")) {
            assertNull(WaveParser.parse(s))
        }
        assertNull(WaveParser.extractFee(""))
    }

    private fun timedParse(s: String, limitMs: Long): Long? {
        val ex = Executors.newSingleThreadExecutor { r -> Thread(r).apply { isDaemon = true } }
        val t0 = System.nanoTime()
        val f = ex.submit<Any?> { WaveParser.parse(s) }
        return try { f.get(limitMs, TimeUnit.MILLISECONDS); (System.nanoTime() - t0) / 1_000_000 } catch (e: TimeoutException) { null } finally { ex.shutdownNow() }
    }

    @Test fun `1MB benign input parses quickly`() {
        val r = Random(1)
        val s = String(CharArray(1_000_000) { "abcdefghij klmnop 0123456789.,".random(r) })
        val ms = timedParse(s, 5_000)
        println("TIMING wave 1MB benign = ${ms}ms")
        assertNotNull("1MB benign input did not finish in 5s", ms)
    }

    @Test fun `scaling - repeated payment prefix without terminator is quadratic`() {
        val unit = "Paiement de 1F à x "
        val out = mutableListOf<String>()
        var last: Long? = 0
        for (size in listOf(10_000, 40_000, 160_000)) {
            val s = unit.repeat(size / unit.length)
            last = timedParse(s, 20_000)
            out += "$size chars -> ${last ?: ">20000"}ms"
            if (last == null) break
        }
        println("TIMING wave repeated-prefix: $out")
        assertTrue("super-linear blowup: $out", last != null && last < 1_000)
    }

    @Test fun `scaling - Frais followed by long run of spaces is quadratic in one match`() {
        val out = mutableListOf<String>()
        var last: Long? = 0
        for (n in listOf(5_000, 20_000, 80_000)) {
            val s = "Vous avez envoyé 1F à X Frais:" + " ".repeat(n) + "x"
            last = timedParse(s, 20_000)
            out += "$n spaces -> ${last ?: ">20000"}ms"
            if (last == null) break
        }
        println("TIMING wave frais-spaces: $out")
        assertTrue("super-linear blowup: $out", last != null && last < 1_000)
    }

    @Test fun `1MB adversarial input finishes within 2s`() {
        val unit = "Vous avez envoyé 1F à x "
        val s = unit.repeat(1_000_000 / unit.length)
        val ms = timedParse(s, 30_000)
        println("TIMING wave 1MB adversarial = ${ms ?: ">30000"}ms")
        assertTrue("1MB adversarial Wave text took ${ms ?: ">30000"}ms", ms != null && ms < 2_000)
    }
}

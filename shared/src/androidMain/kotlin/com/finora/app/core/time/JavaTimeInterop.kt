package com.finora.app.core.time

/** Bridges for Android-only code that still speaks java.time to shared APIs. */
fun java.time.ZoneId.toFinora(): ZoneId = ZoneId.of(id)
fun java.time.LocalDate.toFinora(): LocalDate = LocalDate.of(year, monthValue, dayOfMonth)
fun LocalDate.toJava(): java.time.LocalDate = java.time.LocalDate.of(year, monthValue, dayOfMonth)

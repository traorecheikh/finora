package com.finora.app.core.util

fun Double.formatFcfa(): String = "%,.0f FCFA".format(this)
fun Double.formatAmount(): String = "%,.0f".format(this)

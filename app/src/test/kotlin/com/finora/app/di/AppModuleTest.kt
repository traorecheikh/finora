package com.finora.app.di

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import com.finora.app.FinoraApp
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Starts the real app graph and builds every definition except workers (which need WorkManager). */
@OptIn(org.koin.core.annotation.KoinInternalApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppModuleTest {
    @After fun tearDown() = stopKoin()

    @Test
    fun everyDefinitionResolves() {
        ApplicationProvider.getApplicationContext<FinoraApp>() // FinoraApp.onCreate starts Koin.
        loadKoinModules(module { factory { SavedStateHandle(mapOf("debtId" to 1L, "goalId" to 1L, "transactionId" to 1L)) } })
        val koin = GlobalContext.get()
        val failures = mutableListOf<String>()
        appModule.mappings.values.map { it.beanDefinition }.distinct().forEach { def ->
            if (ListenableWorker::class.java.isAssignableFrom(def.primaryType.java)) return@forEach
            runCatching { koin.get<Any>(def.primaryType, def.qualifier) }
                .onFailure { failures += "${def.primaryType.simpleName}: ${it::class.simpleName} ${it.message}" }
        }
        assertTrue("Unresolvable definitions:\n" + failures.joinToString("\n"), failures.isEmpty())
        assertTrue(appModule.mappings.values.any { ViewModel::class.java.isAssignableFrom(it.beanDefinition.primaryType.java) })
    }
}

package com.example.myapplication.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** Verifies that :domain tests run on the JVM with coroutines available. */
class DomainSmokeTest {

    @Test
    fun runsOnJvmWithCoroutines() = runBlocking {
        delay(1)
        assertEquals("17", System.getProperty("java.specification.version"))
    }
}

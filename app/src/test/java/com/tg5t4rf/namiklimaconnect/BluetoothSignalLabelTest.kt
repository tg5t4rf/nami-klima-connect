package com.tg5t4rf.namiklimaconnect

import org.junit.Assert.assertEquals
import org.junit.Test

class BluetoothSignalLabelTest {
    @Test
    fun labelsStrongSignal() {
        assertEquals("Strong signal", bluetoothSignalLabel(-50))
        assertEquals("Strong signal", bluetoothSignalLabel(-60))
    }

    @Test
    fun labelsMediumSignal() {
        assertEquals("Medium signal", bluetoothSignalLabel(-61))
        assertEquals("Medium signal", bluetoothSignalLabel(-75))
    }

    @Test
    fun labelsWeakAndVeryWeakSignals() {
        assertEquals("Weak signal", bluetoothSignalLabel(-76))
        assertEquals("Weak signal", bluetoothSignalLabel(-90))
        assertEquals("Very weak signal", bluetoothSignalLabel(-91))
    }
}

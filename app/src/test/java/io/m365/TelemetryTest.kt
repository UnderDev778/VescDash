package io.m365

import io.m365.protocol.*
import io.m365.protocol.ScooterRegisterMap as R
import org.junit.Assert.*
import org.junit.Test

class TelemetryTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private val drive =
        hex("55aa222301b000000000000000003d00000050468a080000050074021801000000000000000010fd")
    private val battery = hex("55aa0c250131361e630001000910313169fe")

    @Test
    fun onlyTwoRequests() {
        assertEquals(2, Block.entries.size)
        assertArrayEquals(hex("55aa032001b0200bff"), Block.DRIVE.request())
        assertArrayEquals(hex("55aa032201310a9eff"), Block.BATTERY.request())
        assertFalse(LegacyOnly.accepts(false))
    }

    @Test
    fun splitEverywhere() {
        for (i in drive.indices) {
            val d = FrameDecoder()
            assertTrue(d.push(drive.copyOf(i), Block.DRIVE).isEmpty())
            val m = d.push(drive.copyOfRange(i, drive.size), Block.DRIVE).single()
            assertEquals(61.0, m[R.SOC]!!, 0.0)
            assertEquals(2.186, m[R.ODO]!!, 1e-6)
            assertEquals(28.0, m[R.FRAME]!!, 0.0)
        }
    }

    @Test
    fun validate() {
        for (i in drive.indices) {
            val d = FrameDecoder()
            val bad = drive.clone()
            bad[i] = (bad[i].toInt() xor 1).toByte()
            assertTrue(d.push(bad, Block.DRIVE).isEmpty())
            assertEquals(2, d.push(drive + drive, Block.DRIVE).size)
        }
        val d = FrameDecoder()
        assertTrue(d.push(ByteArray(30000), Block.DRIVE).isEmpty())
        assertTrue(d.push(battery, Block.DRIVE).isEmpty())
        assertTrue(d.push(hex("55aa0423011a340188ff"), Block.DRIVE).isEmpty())
    }

    @Test
    fun bms() {
        val m = FrameDecoder().push(battery, Block.BATTERY).single()
        assertEquals(41.05, m[R.VOLTAGE]!!, 1e-6)
        assertEquals(.01, m[R.CURRENT]!!, 0.0)
        assertEquals(29.0, m[R.CELL]!!, 0.0)
        assertEquals(-1.0, R.CURRENT.decode(listOf(0, 0, 0, 0, 156, 255))!!, 0.0)
    }

    @Test
    fun powerAndSpeed() {
        val p = Processor()
        fun sample(v: Double, i: Double = 2.0, u: Double = 40.0) =
            p.sample(0, Sensors(speed = v, current = i, voltage = u))
        assertEquals(80.0, sample(1.0).power!!, 0.0)
        assertEquals(-80.0, sample(1.0, -2.0).consumption!!, 0.0)
        assertEquals(0.0, sample(.99).consumption!!, 0.0)
        assertEquals(0.0, sample(0.0).consumption!!, 0.0)
        assertEquals(0.0, sample(1.0, u = 0.0).power!!, 0.0)
        assertNull(sample(1.0, Double.MAX_VALUE).power)
        assertNull(sample(Double.NaN).consumption)
        assertNull(sample(1.0).average)
    }

    @Test
    fun integrate() {
        val p = Processor()
        val s = Sensors(36.0, current = -5.0, voltage = 36.0)
        p.sample(0, s)
        val b = p.sample(1000, s)
        assertEquals(.01, b.trip, 1e-8)
        assertEquals(-.05, p.energy, 1e-8)
        assertEquals(-5.0, b.average!!, 1e-8)
        p.sample(3000, s)
        p.sample(2000, s)
        assertNull(p.sample(2100, s, stale = true).sensors.speed)
        p.sample(2300, s)
        assertEquals(.01, p.trip, 1e-8)
        p.reset()
        assertEquals(0.0, p.energy + p.trip, 0.0)
    }

    @Test
    fun units() {
        assertEquals("25:01:01", clock(90061))
        assertEquals(.621371, factor(true), 1e-6)
        assertEquals(1.0, factor(false), 0.0)
    }

    @Test
    fun geometry() {
        fun speed(v: Double) = angle(v, 0.0, 80.0, 45.0, 270.0)
        assertEquals(45.0, speed(-1.0), 0.0)
        assertEquals(315.0, speed(80.0), 0.0)
        assertEquals(315.0, speed(160.0), 0.0)
        assertEquals(180.0, speed(40.0), 0.0)
        assertEquals(-120.0, angle(100.0, 0.0, 100.0, 105.0, -225.0), 0.0)
        assertEquals(270.0, angle(0.0, -50.0, 50.0, 142.0, 256.0), 0.0)
    }

    @Test
    fun ride() {
        assertEquals(Ride.sensors(10.0), Ride.sensors(10.0))
        assertTrue(Ride.sensors(45.0).current!! < 0)
        assertEquals(0.0, Ride.sensors(56.0).speed!!, 0.0)
    }
}

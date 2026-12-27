package com.numa.study.ui

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.numa.study.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class LocalPairTest {
    @Test fun encryptedRoundTrip() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun memory() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val a = memory()
        val b = memory()
        val host = LanSync(context, a, "tablet-test", { android.util.Log.e("PairTest","host",it) }, "test-host")
        val phone = LanSync(context, b, "phone-test", { android.util.Log.e("PairTest","client",it) }, "test-client")
        try {
            host.forget()
            phone.forget()
            assertFalse(host.enabled.value)
            assertFalse(phone.enabled.value)
            a.noteDao().insert(NoteEntity("one","sample","body","demo",1))
            b.activityRecordDao().insert(ActivityRecordEntity("two",null,"app","demo","purpose",2,5,2))
            b.usageIntervalDao().insertAll(listOf(UsageIntervalEntity("phone-test","demo","demo",100,500,600)))
            host.enable(true)
            host.invite()
            val code = withTimeout(12000) { host.qr.first { it != null }!! }
            val bitmap = BarcodeEncoder().encodeBitmap(code, BarcodeFormat.QR_CODE, 640, 640)
            val pixels = IntArray(640*640)
            bitmap.getPixels(pixels,0,640,0,0,640,640)
            val decoded = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(640,640,pixels))))
            phone.enable(true)
            delay(1500)
            phone.scan(decoded.text)
            withTimeout(20000) { host.last.first { it > 0 } }
            assertEquals(1, b.noteDao().observeAll().first().size)
            assertEquals(1, a.activityRecordDao().observeAll().first().size)
            assertEquals(1, a.usageIntervalDao().observeAll().first().size)
            val firstSync = host.last.value
            host.stop()
            phone.stop()
            delay(500)
            phone.start()
            delay(2000)
            host.start()
            withTimeout(30000) { host.last.first { it > firstSync } }
            assertTrue(host.paired.value && phone.paired.value)
            val before = host.last.value
            b.removedDao().add(Removed("note","one"))
            b.noteDao().delete("one")
            phone.trigger()
            withTimeout(20000) { host.last.first { it > before } }
            assertTrue(a.noteDao().observeAll().first().isEmpty())
            assertTrue(b.noteDao().observeAll().first().isEmpty())
            assertEquals(1, a.usageIntervalDao().observeAll().first().size)
            assertEquals(1, a.activityRecordDao().observeAll().first().size)
        } finally {
            phone.forget()
            host.forget()
            a.close()
            b.close()
        }
    }
}

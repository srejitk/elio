package io.github.srejitk.elio.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HrParserTest {
    @Test fun uint8() = assertEquals(156, HrParser.parse(byteArrayOf(0x00, 0x9C.toByte())))

    @Test fun uint16() = assertEquals(156, HrParser.parse(byteArrayOf(0x01, 0x9C.toByte(), 0x00)))

    @Test fun uint16High() = assertEquals(256, HrParser.parse(byteArrayOf(0x01, 0x00, 0x01)))

    @Test fun extraFlagsIgnored() = assertEquals(60, HrParser.parse(byteArrayOf(0x10, 60, 0x01, 0x02)))

    @Test fun emptyNull() = assertNull(HrParser.parse(byteArrayOf()))

    @Test fun flagsOnlyNull() = assertNull(HrParser.parse(byteArrayOf(0x00)))

    @Test fun truncatedUint16Null() = assertNull(HrParser.parse(byteArrayOf(0x01, 0x9C.toByte())))

    @Test fun zeroBpmNull() {
        assertNull(HrParser.parse(byteArrayOf(0x00, 0x00)))
        assertNull(HrParser.parse(byteArrayOf(0x01, 0x00, 0x00)))
    }
}

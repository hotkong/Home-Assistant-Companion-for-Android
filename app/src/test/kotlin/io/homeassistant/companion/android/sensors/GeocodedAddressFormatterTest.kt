package io.homeassistant.companion.android.sensors

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class GeocodedAddressFormatterTest {

    private val hangzhouParts = GeocodedAddressParts(
        country = "中国",
        adminArea = "浙江省",
        locality = "杭州市",
        subLocality = "西湖区",
    )

    @Test
    fun `Given Chinese address ordered largest first when formatting then smallest comes first`() {
        assertEquals(
            "西湖街道灵隐寺, 西湖区, 杭州市, 浙江省, 中国",
            formatGeocodedAddress("浙江省杭州市西湖区西湖街道灵隐寺", hangzhouParts),
        )
    }

    @Test
    fun `Given Chinese address with street detail when formatting then street detail stays first`() {
        assertEquals(
            "西湖街道北山街1号, 西湖区, 杭州市, 浙江省, 中国",
            formatGeocodedAddress("浙江省杭州市西湖区西湖街道北山街1号", hangzhouParts),
        )
    }

    @Test
    fun `Given address including the country when formatting then the country is moved last`() {
        assertEquals(
            "西湖街道灵隐寺, 西湖区, 杭州市, 浙江省, 中国",
            formatGeocodedAddress("中国浙江省杭州市西湖区西湖街道灵隐寺", hangzhouParts),
        )
    }

    @Test
    fun `Given municipality with duplicated city name when formatting then the city is kept once`() {
        assertEquals(
            "南池子大街134号, 东城区, 北京市, 中国",
            formatGeocodedAddress(
                "北京市东城区南池子大街134号",
                GeocodedAddressParts(
                    country = "中国",
                    adminArea = "北京市",
                    locality = "北京市",
                    subLocality = "东城区",
                ),
            ),
        )
    }

    @Test
    fun `Given address ending at city level when formatting then remaining parts are appended`() {
        assertEquals(
            "西湖区, 杭州市, 浙江省, 中国",
            formatGeocodedAddress("浙江省杭州市", hangzhouParts),
        )
    }

    @Test
    fun `Given already separated Chinese address when formatting then it is unchanged`() {
        val line = "西湖街道灵隐寺, 西湖区, 杭州市"
        assertEquals(line, formatGeocodedAddress(line, hangzhouParts))
    }

    @Test
    fun `Given non Chinese address when formatting then it is unchanged`() {
        val line = "1600 Amphitheatre Parkway Mountain View CA"
        assertEquals(
            line,
            formatGeocodedAddress(line, GeocodedAddressParts(country = "United States")),
        )
    }

    @Test
    fun `Given address without matching administrative prefix when formatting then it is unchanged`() {
        assertEquals("某某路1号", formatGeocodedAddress("某某路1号", hangzhouParts))
    }

    @Test
    fun `Given blank address line when formatting then it returns null`() {
        assertNull(formatGeocodedAddress(null, hangzhouParts))
        assertNull(formatGeocodedAddress("   ", hangzhouParts))
    }
}

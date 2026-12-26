package com.enoch02.resources.documents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfSeriesMetadataReaderTest {

    @Test
    fun readsPrismSeriesFromXmpAttributes() {
        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description
                    xmlns:prism="http://prismstandard.org/namespaces/basic/2.0/"
                    prism:seriesTitle="Saga"
                    prism:volume="2"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()

        val metadata = parsePdfXmpSeries(xmp)

        assertEquals("Saga", metadata?.seriesName)
        assertEquals(2, metadata?.seriesVolume)
    }

    @Test
    fun readsPrismSeriesFromXmpElements() {
        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description xmlns:prism="http://prismstandard.org/namespaces/basic/2.0/">
                  <prism:seriesTitle>Element Series</prism:seriesTitle>
                  <prism:volume>5</prism:volume>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()

        val metadata = parsePdfXmpSeries(xmp)

        assertEquals("Element Series", metadata?.seriesName)
        assertEquals(5, metadata?.seriesVolume)
    }

    @Test
    fun fallsBackToCalibreXmpFields() {
        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description
                    xmlns:calibre="http://calibre.kovidgoyal.net/2009/metadata"
                    calibre:series="Calibre Series"
                    calibre:series_index="7"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()

        val metadata = parsePdfXmpSeries(xmp)

        assertEquals("Calibre Series", metadata?.seriesName)
        assertEquals(7, metadata?.seriesVolume)
    }

    @Test
    fun prefersPrismOverCalibre() {
        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description
                    xmlns:prism="http://prismstandard.org/namespaces/basic/2.0/"
                    xmlns:calibre="http://calibre.kovidgoyal.net/2009/metadata"
                    prism:seriesTitle="Prism Series"
                    prism:volume="1"
                    calibre:series="Calibre Series"
                    calibre:series_index="9"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()

        val metadata = parsePdfXmpSeries(xmp)

        assertEquals("Prism Series", metadata?.seriesName)
        assertEquals(1, metadata?.seriesVolume)
    }

    @Test
    fun returnsNullForMissingOrMalformedXmp() {
        assertNull(parsePdfXmpSeries(null))
        assertNull(parsePdfXmpSeries(""))
        assertNull(parsePdfXmpSeries("not xml"))
        assertNull(
            parsePdfXmpSeries(
                """
                <x:xmpmeta xmlns:x="adobe:ns:meta/">
                  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                    <rdf:Description rdf:about=""/>
                  </rdf:RDF>
                </x:xmpmeta>
                """.trimIndent()
            )
        )
    }

    @Test
    fun rejectsDoctypeDeclarations() {
        val xmp = """
            <!DOCTYPE xmpmeta [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description xmlns:prism="http://prismstandard.org/namespaces/basic/2.0/"
                    prism:seriesTitle="&xxe;"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()

        assertNull(parsePdfXmpSeries(xmp))
    }

    @Test
    fun doesNotMixPrismNameWithCalibreVolume() {
        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description
                    xmlns:prism="http://prismstandard.org/namespaces/basic/2.0/"
                    xmlns:calibre="http://calibre.kovidgoyal.net/2009/metadata"
                    prism:seriesTitle="Prism Series"
                    calibre:series="Calibre Series"
                    calibre:series_index="9"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()

        val metadata = parsePdfXmpSeries(xmp)

        assertEquals("Prism Series", metadata?.seriesName)
        assertNull(metadata?.seriesVolume)
    }

    @Test
    fun parsesUtf16XmpBytesWithBomAndNulPadding() {
        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description xmlns:prism="http://prismstandard.org/namespaces/basic/2.0/"
                    prism:seriesTitle="UTF16 PDF Series" prism:volume="3"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
                xmp.toByteArray(Charsets.UTF_16LE) +
                byteArrayOf(0, 0, 0, 0)

        val metadata = parsePdfXmpSeriesBytes(bytes)

        assertEquals("UTF16 PDF Series", metadata?.seriesName)
        assertEquals(3, metadata?.seriesVolume)
    }

    @Test
    fun readsNestedRdfAltSeriesValue() {
        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description xmlns:prism="http://prismstandard.org/namespaces/basic/2.0/">
                  <prism:seriesTitle>
                    <rdf:Alt><rdf:li xml:lang="x-default">Alt Series</rdf:li></rdf:Alt>
                  </prism:seriesTitle>
                  <prism:volume>6</prism:volume>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()

        val metadata = parsePdfXmpSeries(xmp)

        assertEquals("Alt Series", metadata?.seriesName)
        assertEquals(6, metadata?.seriesVolume)
    }
}

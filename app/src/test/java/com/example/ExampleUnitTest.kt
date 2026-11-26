package com.example

import com.example.ui.components.MapProjection
import com.example.util.AiStudioStrings
import com.example.util.AppLanguage
import com.example.util.AppStrings
import com.example.util.AuthSettingsStrings
import com.example.util.CsvQrParser
import com.example.util.GenerateStrings
import com.example.util.HapticFeedbackManager
import com.example.util.HistoryStrings
import com.example.util.NavStrings
import com.example.util.PlayHubStrings
import com.example.util.QRType
import com.example.util.QRUtils
import com.example.util.ScanStrings
import com.example.util.stringsFor
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun appStrings_initializeAndStayWithinDalvikRegisterLimit() {
    val en = stringsFor(AppLanguage.ENGLISH)
    val hi = stringsFor(AppLanguage.HINDI)

    assertFalse(en.isHindi)
    assertTrue(hi.isHindi)
    assertEquals("Copy to Clipboard", en.copyToClipboard)
    assertEquals("Copied to Clipboard!", en.copiedToClipboard)
    assertEquals("System", en.themeSystem)
    assertEquals("Light", en.themeLight)
    assertEquals("Dark", en.themeDark)
    assertEquals("Open on Map", en.actionOpenMap)
    assertEquals("Location", en.typeLocation)
    assertEquals("Bulk CSV", en.createModeBulkCsv)
    assertEquals("Haptic Feedback", en.hapticSectionTitle)
    assertTrue(hi.hapticSectionTitle.isNotBlank())

    val classesToCheck = listOf(
      AppStrings::class.java,
      NavStrings::class.java,
      AuthSettingsStrings::class.java,
      ScanStrings::class.java,
      GenerateStrings::class.java,
      HistoryStrings::class.java,
      AiStudioStrings::class.java,
      PlayHubStrings::class.java
    )
    classesToCheck.forEach { clazz ->
      clazz.constructors.forEach { ctor ->
        assertTrue(
          "${clazz.simpleName} constructor has ${ctor.parameterCount} params, must stay < 200",
          ctor.parameterCount < 200
        )
      }
    }
  }

  @Test
  fun locationQr_formatAndParseRoundTrip() {
    val formatted = QRUtils.formatLocationQR("28.61390", "77.20900", "India Gate")
    assertEquals("geo:28.61390,77.20900?q=28.61390,77.20900(India%20Gate)", formatted)

    val parsedGeo = QRUtils.parseQRContent(formatted)
    assertEquals(QRType.LOCATION, parsedGeo.type)
    assertEquals("28.61390", parsedGeo.extraData["lat"])
    assertEquals("77.20900", parsedGeo.extraData["lng"])
    assertEquals("India Gate", parsedGeo.extraData["label"])

    val parsedMapsUrl = QRUtils.parseQRContent("https://maps.google.com/?q=19.0760,72.8777")
    assertEquals(QRType.LOCATION, parsedMapsUrl.type)
    assertEquals("19.0760", parsedMapsUrl.extraData["lat"])
    assertEquals("72.8777", parsedMapsUrl.extraData["lng"])
  }

  @Test
  fun mapProjection_roundTripsCoordinatesAccurately() {
    val testLat = 28.6139
    val testLon = 77.2090
    val nx = MapProjection.lonToNormX(testLon)
    val ny = MapProjection.latToNormY(testLat)
    val roundLon = MapProjection.normXToLon(nx)
    val roundLat = MapProjection.normYToLat(ny)

    assertEquals(testLat, roundLat, 1e-6)
    assertEquals(testLon, roundLon, 1e-6)
  }

  @Test
  fun csvParser_handlesRfc4180BomQuotesAndMultiColumnMapping() {
    val csv = "\uFEFFlabel,url\r\n" +
      "\"Cafe, Main St\",\"https://example.com/?q=a,b\"\r\n" +
      "\"Quoted \"\"VIP\"\" Pass\",\"WIFI:S:VipNet;T:WPA;P:Secret;;\"\r\n" +
      "\"Multi\nLine\",SimpleNote\r\n"

    val table = CsvQrParser.buildTable(csv)
    assertTrue(table.hasHeader)
    assertEquals(2, table.columnCount)
    assertEquals(listOf("label", "url"), table.headers)
    assertEquals(3, table.rows.size)

    val contentCol = CsvQrParser.suggestContentColumn(table)
    val labelCol = CsvQrParser.suggestLabelColumn(table, contentCol)
    assertEquals(1, contentCol)
    assertEquals(0, labelCol)

    val entries = CsvQrParser.extractEntries(table, contentCol, labelCol)
    assertEquals(3, entries.size)
    assertEquals("Cafe, Main St", entries[0].label)
    assertEquals("https://example.com/?q=a,b", entries[0].content)
    assertEquals("Quoted \"VIP\" Pass", entries[1].label)
    assertEquals("WIFI:S:VipNet;T:WPA;P:Secret;;", entries[1].content)
    assertEquals("Multi\nLine", entries[2].label)
    assertEquals("SimpleNote", entries[2].content)
  }

  @Test
  fun csvParser_handlesSingleColumnUrlsWithoutHeaderAndSampleCsv() {
    val rawUrls = "https://one.example\nhttps://two.example\nhttps://three.example"
    val table = CsvQrParser.buildTable(rawUrls)
    assertFalse(table.hasHeader)
    assertEquals(1, table.columnCount)
    val entries = CsvQrParser.extractEntries(table, 0, null)
    assertEquals(3, entries.size)
    assertEquals("https://two.example", entries[1].content)

    val sampleTable = CsvQrParser.buildTable(CsvQrParser.SAMPLE_CSV)
    assertTrue(sampleTable.hasHeader)
    assertEquals(5, sampleTable.rows.size)
    val sampleContentCol = CsvQrParser.suggestContentColumn(sampleTable)
    val sampleLabelCol = CsvQrParser.suggestLabelColumn(sampleTable, sampleContentCol)
    val sampleEntries = CsvQrParser.extractEntries(sampleTable, sampleContentCol, sampleLabelCol)
    assertEquals(5, sampleEntries.size)
    assertEquals("Company Website", sampleEntries[0].label)
    assertEquals("https://qrmaster.app", sampleEntries[0].content)
  }

  @Test
  fun hapticFeedbackManager_patternsAreWellFormedAndEnabledByDefault() {
    assertTrue(HapticFeedbackManager.hapticEnabled.value)
    assertEquals(
      HapticFeedbackManager.batchDuplicatePattern.size,
      HapticFeedbackManager.batchDuplicateAmplitudes.size
    )
    assertEquals(
      HapticFeedbackManager.bulkCompletePattern.size,
      HapticFeedbackManager.bulkCompleteAmplitudes.size
    )
    assertTrue(HapticFeedbackManager.bulkCompleteAmplitudes.all { it in 0..255 })
  }

  @Test
  fun qrStyleHelpers_contrastAndHexParsingWorkAccurately() {
    val black = 0xFF000000.toInt()
    val white = 0xFFFFFFFF.toInt()
    assertEquals(21.0, QRUtils.calculateContrastRatio(black, white), 0.05)
    assertEquals(1.0, QRUtils.calculateContrastRatio(white, white), 0.01)

    val slate = QRUtils.parseHexColorOrNull("#0F172A")
    assertEquals(0xFF0F172A.toInt(), slate)
    assertEquals(0xFF1E3A8A.toInt(), QRUtils.parseHexColorOrNull("1e3a8a"))
    assertNull(QRUtils.parseHexColorOrNull("#12345"))
    assertNull(QRUtils.parseHexColorOrNull("#GGGGGG"))
  }
}

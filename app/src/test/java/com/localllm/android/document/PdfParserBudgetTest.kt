package com.localllm.android.document

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfParserBudgetTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun parsesOrdinaryPdfAndEnforcesDeclaredPageCount() {
        PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication())
        val file = temp.newFile("blank.pdf")
        PDDocument().use { document ->
            document.addPage(PDPage())
            document.save(file)
            assertEquals(1, BoundedPdf.read(file).second)
            document.pages.cosObject.setInt(COSName.COUNT, BoundedPdf.MAX_PAGES + 1)
            document.save(file)
        }
        assertThrows(BoundedPdf.TooManyPages::class.java) { BoundedPdf.read(file) }
    }
}

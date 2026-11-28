package site.sangyong.zhixu.data.network

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import site.sangyong.zhixu.data.model.ClassifyRequest
import site.sangyong.zhixu.data.model.LoginRequest
import site.sangyong.zhixu.data.model.SaveAnnotationRequest
import site.sangyong.zhixu.data.model.SaveReadingRequest
import site.sangyong.zhixu.ui.speaker.SpeakerState
import site.sangyong.zhixu.ui.speaker.SpeakerStateMachine
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Real end-to-end JVM contract test against an isolated local FastAPI instance of zhixu.app:app.
 * Executed when -Dzhixu.test.url=http://127.0.0.1:<port> is provided.
 */
class LiveBackendContractTest {

    private fun testUrl(): String? = System.getProperty("zhixu.test.url")?.takeIf { it.isNotBlank() }

    private fun buildMinimalPdf(numPages: Int): ByteArray {
        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        fun addObj(id: Int, body: String) {
            offsets.add(sb.length)
            sb.append("$id 0 obj\n$body\nendobj\n")
        }
        addObj(1, "<< /Type /Catalog /Pages 2 0 R >>")
        val kids = (0 until numPages).joinToString(" ") { "${3 + it} 0 R" }
        addObj(2, "<< /Type /Pages /Kids [$kids] /Count $numPages >>")
        for (i in 0 until numPages) {
            addObj(3 + i, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 600 800] >>")
        }
        val xrefPos = sb.length
        sb.append("xref\n0 ${3 + numPages}\n0000000000 65535 f \n")
        for (off in offsets) {
            sb.append("%010d 00000 n \n".format(off))
        }
        sb.append("trailer\n<< /Size ${3 + numPages} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        return sb.toString().toByteArray(Charsets.US_ASCII)
    }

    @Test
    fun mobile_sync_upload_rename_dedup_reading_and_annotations_work_against_live_fastapi() = runTest {
        val url = testUrl()
        assumeFalse("Skipping live FastAPI contract test because -Dzhixu.test.url is not set", url.isNullOrBlank())

        val username = System.getProperty("zhixu.test.user") ?: "owner"
        val password = System.getProperty("zhixu.test.pass") ?: "zhixu-android-test-pass"
        val sid = System.getProperty("zhixu.test.sid").orEmpty()
        assertTrue("Expected desktop-created sid via -Dzhixu.test.sid", sid.isNotBlank())

        val mobileNet = ZhixuNetworkClient(InMemoryAuthStateStore(url!!))

        // 1. Pre-login CSRF + login
        val pre = mobileNet.api.getSession()
        assertFalse(pre.authenticated)
        assertTrue(pre.csrf.isNotBlank())
        mobileNet.authStore.setCsrfTokenSync(pre.csrf)

        val login = mobileNet.api.login(LoginRequest(username, password))
        assertTrue(login.ok)
        mobileNet.authStore.setCsrfTokenSync(login.csrf)

        val authed = mobileNet.api.getSession()
        assertTrue(authed.authenticated)
        assertEquals(username, authed.username)

        // 2. Discover active speaker session created by desktop test setup
        val active = mobileNet.api.getActiveSpeakerSessions().sessions
        assertTrue("Active session should be visible to mobile", active.any { it.id == sid })

        // 3. Read notes, verify 4 slides -> 2 PDF pages mapping (slides 1,2,3 -> p.1, slide 4 -> p.2)
        val notes = mobileNet.api.getSpeakerNotes(sid)
        assertEquals(4, notes.slides.size)
        val pdfSource = notes.sources.first { it.isPdf }
        assertEquals(2, pdfSource.pages)

        var st = SpeakerStateMachine.onNotesLoaded(SpeakerState(), notes, pdfSource.id, { false }, emptySet())
        assertEquals(1, st.documentPage)
        assertEquals(0, st.scrollResetNonce)

        // Check slide 2 & 3 stay on PDF page 1 without resetting scroll
        val s1Id = notes.slides[0].id
        val s2Id = notes.slides[1].id
        val s3Id = notes.slides[2].id
        val s4Id = notes.slides[3].id
        assertEquals(1, pdfSource.mappedPdfPageForSlide(s1Id))
        assertEquals(1, pdfSource.mappedPdfPageForSlide(s2Id))
        assertEquals(1, pdfSource.mappedPdfPageForSlide(s3Id))
        assertEquals(2, pdfSource.mappedPdfPageForSlide(s4Id))

        st = SpeakerStateMachine.onStatusPoll(st, site.sangyong.zhixu.data.model.SpeakerStatusResponse(sid, page = 1, total = 4, live = true))
        assertEquals(1, st.documentPage)
        assertEquals(0, st.scrollResetNonce)

        st = SpeakerStateMachine.onStatusPoll(st, site.sangyong.zhixu.data.model.SpeakerStatusResponse(sid, page = 3, total = 4, live = true))
        assertEquals(2, st.documentPage)
        assertEquals(1, st.scrollResetNonce)

        // Download actual PDF bytes using authenticated cookie jar
        val tmpPdf = File.createTempFile("speaker_live_", ".pdf")
        try {
            mobileNet.downloadToFile(pdfSource.url, tmpPdf)
            val header = tmpPdf.readBytes().take(5).toByteArray().decodeToString()
            assertEquals("%PDF-", header)
        } finally {
            tmpPdf.delete()
        }

        // 4. Upload PDF via /api/literature/upload, rename via /api/literature/classify, and verify duplicate=true on re-upload
        val paperBytes = buildMinimalPdf(3)
        val tmpPaper = File.createTempFile("wechat_share_", ".pdf").apply { writeBytes(paperBytes) }
        try {
            val uploaded = mobileNet.uploadPdfFile(tmpPaper, "HFR-MKGC_2026.pdf", null)
            assertFalse(uploaded.duplicate)
            assertEquals(3, uploaded.pages)

            val customTitle = "HFR-MKGC：多模态知识图谱补全精读版"
            mobileNet.api.classifyLiterature(ClassifyRequest(ids = listOf(uploaded.id), categoryId = null, title = customTitle))

            val reupload = mobileNet.uploadPdfFile(tmpPaper, "HFR-MKGC_2026.pdf", null)
            assertTrue("Expected duplicate=true on identical SHA-256 PDF", reupload.duplicate)
            assertEquals(uploaded.id, reupload.id)

            // 5. Save reading progress (quantized zoom) & verify persistence
            val savedReading = mobileNet.api.saveReadingState(
                uploaded.id,
                SaveReadingRequest(
                    page = 2,
                    scroll = 0.45,
                    zoom = "1.5",
                    bookmarked = true,
                    observed = System.currentTimeMillis() / 1000.0
                )
            )
            assertEquals(2, savedReading.page)
            assertTrue(savedReading.bookmarked)

            // 6. Add, read & delete 3-color highlight annotation on /api/materials/library/papers/{pid}/annotations
            val createdAnn = mobileNet.api.addPaperAnnotation(
                mid = "library",
                pid = uploaded.id,
                request = SaveAnnotationRequest(
                    page = 2,
                    text = "关系门控需要结合长尾实体测试",
                    color = "yellow",
                    quote = "hierarchical two-stage fusion",
                    rects = listOf(listOf(0.1f, 0.2f, 0.5f, 0.03f))
                )
            )
            assertEquals("yellow", createdAnn.color)

            val listAnn = mobileNet.api.getPaperAnnotations(mid = "library", pid = uploaded.id)
            assertEquals(1, listAnn.size)
            assertEquals(createdAnn.id, listAnn.first().id)

            val overview = mobileNet.api.getReadingOverview()
            val foundPaper = overview.papers.first { it.id == uploaded.id }
            assertEquals(customTitle, foundPaper.title)
            assertEquals(2, foundPaper.reading?.page)
            assertEquals(1, foundPaper.noteCount)

            mobileNet.api.deletePaperAnnotation(mid = "library", pid = uploaded.id, aid = createdAnn.id)
            assertTrue(mobileNet.api.getPaperAnnotations(mid = "library", pid = uploaded.id).isEmpty())

            // 7. Verify materials & studio DTO decoding
            val materials = mobileNet.api.getMaterials()
            assertTrue(materials.isEmpty() || materials.isNotEmpty())
            val studio = mobileNet.api.getStudio()
            assertTrue(studio.items.isNotEmpty())
        } finally {
            tmpPaper.delete()
        }
    }
}

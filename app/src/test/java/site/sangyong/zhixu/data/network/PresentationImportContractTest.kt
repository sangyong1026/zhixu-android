package site.sangyong.zhixu.data.network

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import site.sangyong.zhixu.data.model.DraftUploadResponse
import site.sangyong.zhixu.data.model.MaterialDto
import site.sangyong.zhixu.data.model.StudioItemDto
import java.io.File

class PresentationImportContractTest {

    private lateinit var server: MockWebServer
    private lateinit var client: ZhixuNetworkClient
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val store = InMemoryAuthStateStore(server.url("/").toString()).apply {
            setCsrfTokenSync("csrf-token-123")
        }
        client = ZhixuNetworkClient(store)
    }

    @After
    fun tearDown() {
        tempFiles.forEach { runCatching { it.delete() } }
        tempFiles.clear()
        server.shutdown()
    }

    @Test
    fun parses_presentation_urls_and_draft_upload_response() {
        val uploadJson = """
            {
              "task_id": "draft_abc123",
              "meta": {
                "title": "深度图注意力综述",
                "topic": "未分类",
                "date": "2026-12-16",
                "entry": "index.html",
                "cover": "assets/images/page-001.webp"
              },
              "imported": {
                "format": "pptx",
                "pages": 42
              },
              "presentation_url": "/present/draft/draft_abc123"
            }
        """.trimIndent()
        val parsed = client.json.decodeFromString<DraftUploadResponse>(uploadJson)
        assertEquals("draft_abc123", parsed.taskId)
        assertEquals("pptx", parsed.imported?.format)
        assertEquals(42, parsed.imported?.pages)
        assertEquals("/present/draft/draft_abc123", parsed.presentationUrl)
        assertEquals("assets/images/page-001.webp", parsed.meta?.cover)
        assertEquals("深度图注意力综述", parsed.meta?.title)

        val studioJson = """
            {
              "id": "d1",
              "kind": "draft",
              "title": "Demo",
              "presentation_url": "/present/draft/d1",
              "published_presentation_url": "/present/published/m1"
            }
        """.trimIndent()
        val studioItem = client.json.decodeFromString<StudioItemDto>(studioJson)
        assertEquals("/present/draft/d1", studioItem.presentationUrl)
        assertEquals("/present/published/m1", studioItem.publishedPresentationUrl)

        val matJson = """
            {
              "id": "m1",
              "title": "Published Deck",
              "url": "/materials/m1/index.html",
              "presentation_url": "/present/published/m1"
            }
        """.trimIndent()
        val mat = client.json.decodeFromString<MaterialDto>(matJson)
        assertEquals("/present/published/m1", mat.presentationUrl)
    }

    @Test
    fun validates_presentation_file_extensions_and_200mb_limit() {
        assertNull(ZhixuNetworkClient.validatePresentationImportFile("talk.pdf", 1024L))
        assertNull(ZhixuNetworkClient.validatePresentationImportFile("slides.PPT", 4096L))
        assertNull(
            ZhixuNetworkClient.validatePresentationImportFile(
                "deck.pptx",
                ZhixuNetworkClient.PRESENTATION_MAX_UPLOAD_BYTES
            )
        )

        assertNotNull(ZhixuNetworkClient.validatePresentationImportFile("notes.docx", 1024L))
        assertNotNull(ZhixuNetworkClient.validatePresentationImportFile("image.png", 1024L))
        assertNotNull(ZhixuNetworkClient.validatePresentationImportFile("empty.pdf", 0L))
        assertNotNull(
            ZhixuNetworkClient.validatePresentationImportFile(
                "huge.pptx",
                ZhixuNetworkClient.PRESENTATION_MAX_UPLOAD_BYTES + 1L
            )
        )
    }

    @Test
    fun createEmptyDraft_and_uploadDraftFile_follow_backend_contract() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"id":"draft_001","material_id":"mat_001"}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "task_id": "draft_001",
                      "meta": {"title": "Report", "topic": "未分类", "date": "2026-12-16", "entry": "index.html", "cover": "assets/images/page-001.webp"},
                      "imported": {"format": "pdf", "pages": 18},
                      "presentation_url": "/present/draft/draft_001"
                    }
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"task_id":"draft_001","meta":{"title":"Report"}}""")
        )

        val draft = client.createEmptyDraft()
        assertEquals("draft_001", draft.id)
        assertEquals("mat_001", draft.materialId)

        val req1 = server.takeRequest()
        assertEquals("POST", req1.method)
        assertEquals("/api/drafts", req1.path)
        assertEquals("csrf-token-123", req1.getHeader("X-CSRF-Token"))
        assertTrue(req1.getHeader("Origin")?.isNotBlank() == true)
        assertEquals("{}", req1.body.readUtf8())

        val pdfFile = File.createTempFile("deck_", ".pdf").also {
            tempFiles.add(it)
            it.writeBytes(ByteArray(2048) { 0x41 })
        }
        val progressEvents = mutableListOf<Pair<Long, Long>>()
        val importedRes = client.uploadDraftFile(
            draftId = draft.id,
            file = pdfFile,
            displayFileName = "my_talk.pdf",
            mimeType = "application/pdf",
            presentation = true,
            onUploadProgress = { w, t -> progressEvents.add(w to t) }
        )
        assertEquals("pdf", importedRes.imported?.format)
        assertEquals(18, importedRes.imported?.pages)
        assertEquals("/present/draft/draft_001", importedRes.presentationUrl)
        assertTrue(progressEvents.isNotEmpty())
        assertEquals(pdfFile.length(), progressEvents.last().first)
        assertEquals(pdfFile.length(), progressEvents.last().second)

        val req2 = server.takeRequest()
        assertEquals("POST", req2.method)
        assertEquals("/api/drafts/draft_001/upload?presentation=true", req2.path)
        val req2Body = req2.body.readUtf8()
        assertTrue(req2Body.contains("name=\"file\"; filename=\"my_talk.pdf\""))

        val attachFile = File.createTempFile("notes_", ".md").also {
            tempFiles.add(it)
            it.writeText("# Speaker notes")
        }
        val attachRes = client.uploadDraftFile(
            draftId = draft.id,
            file = attachFile,
            displayFileName = "notes.md",
            mimeType = "text/markdown",
            presentation = false
        )
        assertEquals("draft_001", attachRes.taskId)
        assertNull(attachRes.imported)

        val req3 = server.takeRequest()
        assertEquals("POST", req3.method)
        assertEquals("/api/drafts/draft_001/upload?presentation=false", req3.path)
        val req3Body = req3.body.readUtf8()
        assertTrue(req3Body.contains("name=\"file\"; filename=\"notes.md\""))
    }
}

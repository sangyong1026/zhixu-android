package site.sangyong.zhixu

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.sangyong.zhixu.data.cache.CacheCategory
import site.sangyong.zhixu.data.cache.OfflineCacheManager
import java.io.File
import java.nio.file.Files
import site.sangyong.zhixu.data.model.MaterialAttachmentDto
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.model.SpeakerSlide
import site.sangyong.zhixu.data.pdf.PdfBoxTextExtractor
import site.sangyong.zhixu.data.pdf.PdfWordBox
import site.sangyong.zhixu.data.repository.ZhixuRepository
import site.sangyong.zhixu.ui.agent.AgentSessionCoordinator
import site.sangyong.zhixu.ui.library.LibraryViewModel
import site.sangyong.zhixu.ui.paper.ReadingContractUtils
import site.sangyong.zhixu.ui.presentations.PresentationsViewModel

class LibraryAndExportLogicTest {

    @Test
    fun swappedCategoryOrderHandlesValidMovesAndBounds() {
        val ids = listOf("c1", "c2", "c3")
        val moveUp = LibraryViewModel.computeSwappedCategoryOrder(ids, 1, -1)
        assertEquals(ids to listOf("c2", "c1", "c3"), moveUp)

        val moveDown = LibraryViewModel.computeSwappedCategoryOrder(ids, 1, +1)
        assertEquals(ids to listOf("c1", "c3", "c2"), moveDown)

        assertNull(LibraryViewModel.computeSwappedCategoryOrder(ids, 0, -1))
        assertNull(LibraryViewModel.computeSwappedCategoryOrder(ids, 2, +1))
        assertNull(LibraryViewModel.computeSwappedCategoryOrder(ids, -1, 1))
    }

    @Test
    fun annotationsMarkdownGroupsByAscendingPage() {
        val annotations = listOf(
            PaperAnnotationDto(
                id = "a2",
                page = 5,
                text = "第五页对比结论",
                color = "blue",
                quote = "SOTA baseline improves accuracy.",
                rects = listOf(listOf(0.1f, 0.2f, 0.3f, 0.02f)),
                created = 200.0
            ),
            PaperAnnotationDto(
                id = "a1",
                page = 2,
                text = "第二页公式推导备注",
                color = "yellow",
                created = 100.0
            )
        )
        val md = ReadingContractUtils.buildAnnotationsMarkdown("Attention Is All You Need", 12, annotations)
        assertTrue(md.startsWith("# Attention Is All You Need"))
        assertTrue(md.contains("共 12 页 · 2 条批注"))
        val p2Pos = md.indexOf("## 第 2 页")
        val p5Pos = md.indexOf("## 第 5 页")
        assertTrue(p2Pos in 0 until p5Pos)
        assertTrue(md.contains("> SOTA baseline improves accuracy."))
        assertTrue(md.contains("**[划词高亮 · 天青蓝]**"))
        assertTrue(md.contains("**[页笔记 · 琥珀黄]**"))
    }

    @Test
    fun deckNotesMarkdownFormatsSlidesCleanly() {
        val slides = listOf(
            SpeakerSlide(id = "s1", title = "研究动机", notes = "先讲问题定义。"),
            SpeakerSlide(id = "s2", title = "实验消融", notes = "")
        )
        val md = PresentationsViewModel.buildDeckNotesMarkdown("开题汇报", slides)
        assertTrue(md.contains("# 开题汇报 · 讲稿"))
        assertTrue(md.contains("## 1. 研究动机"))
        assertTrue(md.contains("先讲问题定义。"))
        assertTrue(md.contains("## 2. 实验消融"))
        assertTrue(md.contains("_本页暂无讲稿_"))
    }

    @Test
    fun pdfSearchHelpersCountSnippetAndHighlightRects() {
        val text = "Multi-head Self-Attention allows the model to jointly attend to information from different subspaces."
        assertEquals(1, PdfBoxTextExtractor.countCaseInsensitiveMatches(text, "self-attention"))
        val snippet = PdfBoxTextExtractor.extractSearchSnippet(text, "jointly attend", radius = 12)
        assertTrue(snippet.contains("jointly attend"))

        val words = listOf(
            PdfWordBox("Multi-head", 0.10f, 0.20f, 0.24f, 0.22f),
            PdfWordBox("Self-Attention", 0.25f, 0.20f, 0.42f, 0.22f),
            PdfWordBox("方", 0.50f, 0.30f, 0.52f, 0.32f),
            PdfWordBox("法", 0.52f, 0.30f, 0.54f, 0.32f)
        )
        val asciiRects = PdfBoxTextExtractor.findSearchMatchRects(words, "multi-head self-attention")
        assertEquals(1, asciiRects.size)
        assertEquals(0.10f, asciiRects[0][0], 0.001f)
        assertEquals(0.32f, asciiRects[0][2], 0.001f)

        val cjkRects = PdfBoxTextExtractor.findSearchMatchRects(words, "方法")
        assertEquals(1, cjkRects.size)
        assertEquals(0.50f, cjkRects[0][0], 0.001f)
        assertEquals(0.04f, cjkRects[0][2], 0.001f)
    }

    @Test
    fun paperQuotePromptIncludesPageAndQuote() {
        val prompt = AgentSessionCoordinator.buildPaperQuotePrompt(7, "  Scaled Dot-Product Attention  ")
        assertTrue(prompt.contains("第 7 页"))
        assertTrue(prompt.contains("> Scaled Dot-Product Attention"))
    }

    @Test
    fun filterPdfAttachmentsFiltersPapersWhitelistAndDedups() {
        val raw = listOf(
            MaterialAttachmentDto(name = "slides.md", url = "/materials/m1/slides.md"),
            MaterialAttachmentDto(name = "assets/papers/ref1.pdf", url = "/materials/m1/assets/papers/ref1.pdf"),
            MaterialAttachmentDto(name = "2403.09876v2.pdf", url = "/materials/m1/2403.09876v2.pdf"),
            MaterialAttachmentDto(name = "docs/Speaker_Script.PDF", url = "/materials/m1/docs/Speaker_Script.PDF"),
            MaterialAttachmentDto(name = "backup/speaker_script.pdf", url = "/materials/m1/backup/speaker_script.pdf"),
            MaterialAttachmentDto(name = "assets/papers/组会讲稿.pdf", url = "/materials/m1/assets/papers/%E7%BB%84%E4%BC%9A%E8%AE%B2%E7%A8%BF.pdf"),
            MaterialAttachmentDto(name = "汇报材料.pdf", url = "/materials/m1/汇报材料.pdf"),
            MaterialAttachmentDto(name = "notes.docx", url = "/materials/m1/notes.docx")
        )
        val filtered = ZhixuRepository.filterPdfAttachments(
            attachments = raw,
            materialPaperPaths = setOf("2403.09876v2.pdf", "assets/papers/ref1.pdf")
        )
        assertEquals(3, filtered.size)
        assertEquals("docs/Speaker_Script.PDF", filtered[0].name)
        assertEquals("assets/papers/组会讲稿.pdf", filtered[1].name)
        assertEquals("汇报材料.pdf", filtered[2].name)

        assertTrue(ZhixuRepository.isExplicitScriptPdfName("docs/Speaker_Script.PDF"))
        assertTrue(ZhixuRepository.isExplicitScriptPdfName("组会讲稿.pdf"))
        assertFalse(ZhixuRepository.isExplicitScriptPdfName("2403.09876v2.pdf"))
    }

    @Test
    fun computeFileSha256MatchesExpectedDigest() {
        val tmp = File.createTempFile("zhixu_sha_test", ".bin")
        try {
            tmp.writeBytes("zhixu-pdf-content".toByteArray())
            val digest = ZhixuRepository.computeFileSha256(tmp)
            assertEquals(64, digest.length)
            assertEquals(digest, ZhixuRepository.computeFileSha256(tmp))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun offlineCacheManagerListsStatsAndDeletesSafely() = runBlocking {
        val sandbox = Files.createTempDirectory("zhixu_cache_mgr").toFile()
        val filesDir = File(sandbox, "files").apply { mkdirs() }
        val tempDir = File(sandbox, "tmp").apply { mkdirs() }
        val sentinel = File(sandbox, "outside.txt").apply { writeText("keep-me") }
        try {
            val mgr = OfflineCacheManager(filesDir)
            val origin = "https://zhixu.sangyong.site"
            val user = "alice"
            val fullPaperId = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

            val paperFile = mgr.paperFile(origin, user, fullPaperId).apply { writeBytes(ByteArray(320)) }
            val speakerFile = mgr.speakerPdfFile(origin, user, "src1", 2).apply { writeBytes(ByteArray(120)) }
            val exportFile = mgr.exportPreviewPdfFile(origin, user, "deck_1").apply { writeBytes(ByteArray(210)) }
            val onlineTemp = File(File(tempDir, "online_papers").apply { mkdirs() }, "${fullPaperId.take(32)}.pdf")
                .apply { writeBytes(ByteArray(90)) }
            val updateApk = File(File(tempDir, "updates").apply { mkdirs() }, "zhixu-1.1.2-vc19.apk")
                .apply { writeBytes(ByteArray(500)) }

            val stats = mgr.getStorageStats(origin, user, tempDir)
            assertEquals(1, stats.paperCount)
            assertEquals(320L, stats.paperBytes)
            assertEquals(1, stats.speakerCount)
            assertEquals(1, stats.exportCount)
            assertEquals(2, stats.tempCount)
            assertEquals(590L, stats.tempBytes)
            assertEquals(1240L, stats.totalBytes)

            val listed = mgr.listCachedFiles(origin, user, tempDir, mapOf(fullPaperId to "Attention Paper"))
            assertEquals(5, listed.size)
            assertEquals(CacheCategory.OFFLINE_PAPERS, listed.first { it.path == paperFile.absolutePath }.category)
            assertEquals("Attention Paper", listed.first { it.path == paperFile.absolutePath }.displayName)
            assertEquals("Attention Paper", listed.first { it.path == onlineTemp.absolutePath }.displayName)

            val (deleted, freed) = mgr.deleteCachedFiles(
                origin = origin,
                username = user,
                tempDir = tempDir,
                paths = listOf(speakerFile.absolutePath, updateApk.absolutePath, sentinel.absolutePath)
            )
            assertEquals(2, deleted)
            assertEquals(620L, freed)
            assertFalse(speakerFile.exists())
            assertFalse(updateApk.exists())
            assertTrue(paperFile.exists())
            assertTrue(exportFile.exists())
            assertTrue(sentinel.exists())
        } finally {
            sandbox.deleteRecursively()
        }
    }
}

package site.sangyong.zhixu.ui.speaker

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerSlide
import site.sangyong.zhixu.data.model.SpeakerSource
import site.sangyong.zhixu.data.model.SpeakerStatusResponse

class SpeakerStateMachineTest {

    private fun sampleNotes(
        initialPage: Int = 0,
        mapOverrides: Map<String, Int>? = null
    ): SpeakerNotesResponse {
        val slides = listOf(
            SpeakerSlide(id = "s1", title = "01 HFR-MKGC", notes = "Note 1"),
            SpeakerSlide(id = "s2", title = "02 Task", notes = "Note 2"),
            SpeakerSlide(id = "s3", title = "03 Design", notes = "Note 3"),
            SpeakerSlide(id = "s4", title = "04 Architecture", notes = "Note 4"),
            SpeakerSlide(id = "s5", title = "05 Unmapped", notes = "Note 5")
        )
        val rawMap = (mapOverrides ?: mapOf("s1" to 1, "s2" to 1, "s3" to 1, "s4" to 2))
            .mapValues { (_, v) -> JsonPrimitive(v) }
        val pdfSource = SpeakerSource(
            id = "pdf1",
            name = "2026秋季组会_逐页中文讲稿.pdf",
            format = "pdf",
            pages = 12,
            map = rawMap,
            url = "/api/speaker/sid1/files/pdf1"
        )
        val unmappedPdf = SpeakerSource(
            id = "pdf2",
            name = "未关联讲稿.pdf",
            format = "pdf",
            pages = 6,
            map = emptyMap(),
            url = "/api/speaker/sid1/files/pdf2"
        )
        return SpeakerNotesResponse(
            id = "sid1",
            title = "知识图谱补全三篇论文",
            page = initialPage,
            total = slides.size,
            live = true,
            sourcesRevision = 1,
            key = "1:published:abc",
            slides = slides,
            sources = listOf(pdfSource, unmappedPdf),
            defaultSource = "pdf1"
        )
    }

    @Test
    fun slides_1_2_3_share_pdf_page_1_without_resetting_scroll_then_slide_4_switches_to_page_2() {
        val notes = sampleNotes(initialPage = 0)
        var st = SpeakerStateMachine.onNotesLoaded(
            prev = SpeakerState(),
            nextNotes = notes,
            rememberedSourceId = "pdf1",
            rememberedIndependent = { false },
            dismissedIds = emptySet()
        )
        assertEquals(0, st.localSlideIndex)
        assertEquals(1, st.documentPage)
        assertEquals(0, st.scrollResetNonce)
        assertEquals(SyncBadgeMode.LIVE, st.syncBadgeMode)

        // Desktop advances to slide 2 (index 1) -> still PDF page 1
        st = SpeakerStateMachine.onStatusPoll(st, SpeakerStatusResponse(id = "sid1", page = 1, total = 5, live = true))
        assertEquals(1, st.localSlideIndex)
        assertEquals(1, st.documentPage)
        assertEquals(0, st.scrollResetNonce) // MUST NOT reset scroll/zoom!
        assertEquals(1, st.counterPulseNonce)

        // Desktop advances to slide 3 (index 2) -> still PDF page 1
        st = SpeakerStateMachine.onStatusPoll(st, SpeakerStatusResponse(id = "sid1", page = 2, total = 5, live = true))
        assertEquals(2, st.localSlideIndex)
        assertEquals(1, st.documentPage)
        assertEquals(0, st.scrollResetNonce)
        assertEquals(2, st.counterPulseNonce)

        // Desktop advances to slide 4 (index 3) -> PDF page 2 -> MUST reset scroll
        st = SpeakerStateMachine.onStatusPoll(st, SpeakerStatusResponse(id = "sid1", page = 3, total = 5, live = true))
        assertEquals(3, st.localSlideIndex)
        assertEquals(2, st.documentPage)
        assertEquals(1, st.scrollResetNonce)
    }

    @Test
    fun local_paging_detaches_to_free_browse_and_resume_returns_to_desktop_page() {
        val notes = sampleNotes(initialPage = 3)
        var st = SpeakerStateMachine.onNotesLoaded(SpeakerState(), notes, "pdf1", { false }, emptySet())
        assertEquals(3, st.localSlideIndex)
        assertEquals(2, st.documentPage)
        assertFalse(st.showReturnFab)

        // User pages back locally -> enters FREE_BROWSE, shows FAB, desktop stays at index 3
        st = SpeakerStateMachine.onLocalMove(st, -1)
        assertFalse(st.following)
        assertEquals(2, st.localSlideIndex)
        assertEquals(1, st.documentPage)
        assertEquals(3, st.desktopSlideIndex)
        assertEquals(SyncBadgeMode.FREE_BROWSE, st.syncBadgeMode)
        assertTrue(st.showReturnFab)

        // Tap FAB -> resumes desktop slide 4 (index 3, PDF p.2)
        st = SpeakerStateMachine.onResumeFollow(st)
        assertTrue(st.following)
        assertEquals(3, st.localSlideIndex)
        assertEquals(2, st.documentPage)
        assertEquals(SyncBadgeMode.LIVE, st.syncBadgeMode)
        assertFalse(st.showReturnFab)
    }

    @Test
    fun unmapped_source_notice_is_dismissible_while_remaining_readable() {
        val notes = sampleNotes()
        var st = SpeakerStateMachine.onNotesLoaded(SpeakerState(), notes, "pdf2", { false }, emptySet())
        assertTrue(st.isEffectivelyIndependent)
        assertTrue(st.activeNotice is SpeakerNotice.UnmappedSource)
        assertTrue(st.activeNotice!!.dismissible)

        st = SpeakerStateMachine.onDismissUnmappedNotice(st)
        assertNull(st.activeNotice)

        // Still navigable across PDF pages
        st = SpeakerStateMachine.onLocalMove(st, +1)
        assertEquals(2, st.documentPage)
    }

    @Test
    fun network_pause_and_end_preserve_loaded_notes_and_page() {
        val notes = sampleNotes(initialPage = 3)
        var st = SpeakerStateMachine.onNotesLoaded(SpeakerState(), notes, "pdf1", { false }, emptySet())
        st = SpeakerStateMachine.onNetworkPaused(st)
        assertEquals(SyncBadgeMode.PAUSED, st.syncBadgeMode)
        assertEquals(2, st.documentPage)
        assertTrue(st.activeNotice is SpeakerNotice.OfflinePaused)

        st = SpeakerStateMachine.onSessionEnded(st)
        assertEquals(SyncBadgeMode.ENDED, st.syncBadgeMode)
        assertFalse(st.showReturnFab)
        assertTrue(st.activeNotice is SpeakerNotice.Ended)
    }

    @Test
    fun html_and_markdown_sources_follow_anchors_preserve_unmapped_slides_and_support_independent_mode() {
        val slides = listOf(
            SpeakerSlide(id = "s1", title = "Intro", notes = ""),
            SpeakerSlide(id = "s2", title = "Method A", notes = ""),
            SpeakerSlide(id = "s3", title = "Method B", notes = ""),
            SpeakerSlide(id = "s4", title = "Unmapped Slide", notes = "")
        )
        val htmlSource = SpeakerSource(
            id = "html1",
            name = "演讲讲稿.html",
            format = "html",
            map = mapOf(
                "s1" to JsonPrimitive("section-1"),
                "s2" to JsonPrimitive("section-2"),
                "s3" to JsonPrimitive("section-2")
            ),
            url = "/api/speaker/sid1/files/html1"
        )
        val mdSource = SpeakerSource(
            id = "md1",
            name = "notes.md",
            format = "markdown",
            map = emptyMap(),
            url = "/api/speaker/sid1/files/md1"
        )
        val notes = SpeakerNotesResponse(
            id = "sid1",
            title = "HTML 讲稿测试",
            page = 0,
            total = slides.size,
            live = true,
            sourcesRevision = 1,
            key = "1:draft:html",
            slides = slides,
            sources = listOf(htmlSource, mdSource),
            defaultSource = "html1"
        )

        var st = SpeakerStateMachine.onNotesLoaded(SpeakerState(), notes, null, { false }, emptySet())
        assertTrue(st.isHtmlMode)
        assertFalse(st.isUnsupportedFormatMode)
        assertEquals("section-1", st.activeHtmlAnchor)
        assertEquals(1, st.htmlJumpNonce)
        assertEquals(SyncBadgeMode.LIVE, st.syncBadgeMode)

        // Slide 2 jumps to section-2
        st = SpeakerStateMachine.onStatusPoll(st, SpeakerStatusResponse(id = "sid1", page = 1, total = 4, live = true))
        assertEquals("section-2", st.activeHtmlAnchor)
        assertEquals(2, st.htmlJumpNonce)

        // Slide 3 maps to same anchor section-2 -> no duplicate jump, pulses counter
        st = SpeakerStateMachine.onStatusPoll(st, SpeakerStatusResponse(id = "sid1", page = 2, total = 4, live = true))
        assertEquals("section-2", st.activeHtmlAnchor)
        assertEquals(2, st.htmlJumpNonce)
        assertEquals(1, st.counterPulseNonce)

        // Slide 4 unmapped -> keeps current HTML position, shows unmapped slide notice
        st = SpeakerStateMachine.onStatusPoll(st, SpeakerStatusResponse(id = "sid1", page = 3, total = 4, live = true))
        assertEquals("section-2", st.activeHtmlAnchor)
        assertTrue(st.isEffectivelyIndependent)
        assertTrue(st.activeNotice is SpeakerNotice.UnmappedSlide)

        // Switching to unmapped markdown source stays readable in independent mode
        st = SpeakerStateMachine.onSelectSource(st, "md1", rememberedIndependent = false)
        assertTrue(st.isHtmlMode)
        assertTrue(st.isEffectivelyIndependent)
        assertTrue(st.activeNotice is SpeakerNotice.UnmappedSource)
        assertTrue(st.activeNotice!!.dismissible)
    }

    @Test
    fun vertical_pdf_scroll_detaches_to_free_browse_without_resetting_scroll_and_resumes_cleanly() {
        val notes = sampleNotes(initialPage = 0)
        var st = SpeakerStateMachine.onNotesLoaded(SpeakerState(), notes, "pdf1", { false }, emptySet())
        assertEquals(1, st.documentPage)
        assertTrue(st.following)
        assertEquals(0, st.scrollResetNonce)

        // Scrolling on same mapped PDF page keeps following=true and scrollResetNonce=0
        st = SpeakerStateMachine.onPdfPageScrolled(st, page1Based = 1, totalPdfPages = 12)
        assertTrue(st.following)
        assertEquals(0, st.scrollResetNonce)

        // User scrolls vertically to PDF page 3 -> updates documentPage, detaches to FREE_BROWSE, NO scrollResetNonce bump
        st = SpeakerStateMachine.onPdfPageScrolled(st, page1Based = 3, totalPdfPages = 12)
        assertEquals(3, st.documentPage)
        assertEquals("pdf:pdf1:3", st.displayedPageKey)
        assertFalse(st.following)
        assertEquals(SyncBadgeMode.FREE_BROWSE, st.syncBadgeMode)
        assertTrue(st.showReturnFab)
        assertEquals(0, st.scrollResetNonce)

        // Tapping Return FAB resumes desktop slide 1 (PDF page 1) and bumps scrollResetNonce so LazyColumn jumps back
        st = SpeakerStateMachine.onResumeFollow(st)
        assertTrue(st.following)
        assertEquals(1, st.documentPage)
        assertEquals(1, st.scrollResetNonce)
        assertFalse(st.showReturnFab)

        // Independent / unmapped PDF vertical scrolling updates page cleanly without scrollResetNonce bump
        var ind = SpeakerStateMachine.onNotesLoaded(SpeakerState(), notes, "pdf2", { false }, emptySet())
        assertEquals(1, ind.documentPage)
        ind = SpeakerStateMachine.onPdfPageScrolled(ind, page1Based = 4, totalPdfPages = 6)
        assertEquals(4, ind.documentPage)
        assertEquals("pdf:pdf2:4", ind.displayedPageKey)
        assertEquals(0, ind.scrollResetNonce)
    }
}

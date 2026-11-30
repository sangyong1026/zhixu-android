package site.sangyong.zhixu.ui.speaker

import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerSlide
import site.sangyong.zhixu.data.model.SpeakerSource
import site.sangyong.zhixu.data.model.SpeakerStatusResponse

enum class SyncBadgeMode {
    LIVE, PAUSED, FREE_BROWSE, INDEPENDENT, ENDED
}

sealed class SpeakerNotice(val text: String, val dismissible: Boolean) {
    data object Ended : SpeakerNotice("电脑已结束演示 · 手机保留当前讲稿，可随时返回", false)
    data object OfflinePaused : SpeakerNotice("电脑连接中断，已保留离线缓存内容与当前阅读位置", false)
    data class UnmappedSource(val isPdf: Boolean = true) : SpeakerNotice(
        if (isPdf) "未关联页码 · 仍可继续独立阅读此 PDF" else "未关联页码 · 仍可自由滚动阅读整份讲稿",
        true
    )
    data class UnmappedSlide(val slideNumber1Based: Int, val isPdf: Boolean = true) : SpeakerNotice(
        if (isPdf) "第 $slideNumber1Based 页未关联 PDF 页码 · 已保留当前位置供继续阅读"
        else "第 $slideNumber1Based 页未关联讲稿章节 · 已保留当前阅读位置",
        false
    )
}

data class SpeakerState(
    val notes: SpeakerNotesResponse? = null,
    val selectedSourceId: String = "",
    val desktopSlideIndex: Int = 0,
    val localSlideIndex: Int = 0,
    val documentPage: Int = 1,
    val following: Boolean = true,
    val independentReading: Boolean = false,
    val online: Boolean = true,
    val live: Boolean = true,
    val ended: Boolean = false,
    val displayedPageKey: String = "",
    val scrollResetNonce: Int = 0,
    val counterPulseNonce: Int = 0,
    val dismissedNoticeSourceIds: Set<String> = emptySet(),
    val localPdfPath: String? = null,
    val pdfLoadError: String? = null,
    val localHtmlPath: String? = null,
    val htmlLoadError: String? = null,
    val activeHtmlAnchor: String? = null,
    val htmlJumpNonce: Int = 0,
    val isLoadingNotes: Boolean = false
) {
    val slides: List<SpeakerSlide> get() = notes?.slides.orEmpty()
    val totalSlides: Int get() = slides.size.coerceAtLeast(notes?.total ?: 0)
    val selectedSource: SpeakerSource? get() = notes?.sources?.find { it.id == selectedSourceId }
    val currentSlide: SpeakerSlide? get() = slides.getOrNull(localSlideIndex)
    val nextSlide: SpeakerSlide? get() = slides.getOrNull(localSlideIndex + 1)

    val isPdfMode: Boolean get() = selectedSource?.isPdf == true
    val isHtmlMode: Boolean get() = selectedSource?.isHtmlDocument == true
    val isBuiltinMode: Boolean get() = selectedSource == null
    val isUnsupportedFormatMode: Boolean get() = selectedSource != null && !selectedSource!!.isSupportedFormat

    val hasAnyMapping: Boolean get() = selectedSource?.hasAnyMapping ?: true

    val currentMappedPdfPage: Int?
        get() {
            val src = selectedSource ?: return null
            if (!src.isPdf) return null
            val slide = currentSlide ?: return null
            return src.mappedPdfPageForSlide(slide.id)
        }

    val currentMappedAnchor: String?
        get() {
            val src = selectedSource ?: return null
            if (!src.isHtmlDocument) return null
            val slide = currentSlide ?: return null
            return src.mappedAnchorForSlide(slide.id)
        }

    val isEffectivelyIndependent: Boolean
        get() {
            val src = selectedSource ?: return false
            if (independentReading || !src.hasAnyMapping) return true
            if (src.isPdf && currentMappedPdfPage == null) return true
            if (src.isHtmlDocument && currentMappedAnchor == null) return true
            return false
        }

    val syncBadgeMode: SyncBadgeMode
        get() = when {
            ended -> SyncBadgeMode.ENDED
            !online || !live -> SyncBadgeMode.PAUSED
            isEffectivelyIndependent -> SyncBadgeMode.INDEPENDENT
            !following -> SyncBadgeMode.FREE_BROWSE
            else -> SyncBadgeMode.LIVE
        }

    val showReturnFab: Boolean
        get() = hasAnyMapping &&
            (!following || independentReading) &&
            live && online && !ended &&
            notes != null

    val activeNotice: SpeakerNotice?
        get() {
            val src = selectedSource
            return when {
                ended -> SpeakerNotice.Ended
                !online || !live -> SpeakerNotice.OfflinePaused
                src != null && !src.hasAnyMapping ->
                    if (src.id in dismissedNoticeSourceIds) null else SpeakerNotice.UnmappedSource(isPdf = src.isPdf)
                src != null && src.isPdf && !independentReading && currentMappedPdfPage == null ->
                    SpeakerNotice.UnmappedSlide(localSlideIndex + 1, isPdf = true)
                src != null && src.isHtmlDocument && !independentReading && currentMappedAnchor == null ->
                    SpeakerNotice.UnmappedSlide(localSlideIndex + 1, isPdf = false)
                else -> null
            }
        }
}

object SpeakerStateMachine {

    fun onNotesLoaded(
        prev: SpeakerState,
        nextNotes: SpeakerNotesResponse,
        rememberedSourceId: String?,
        rememberedIndependent: (sourceId: String) -> Boolean,
        dismissedIds: Set<String>
    ): SpeakerState {
        val isInitial = prev.notes == null
        var chosenSourceId = if (isInitial) {
            rememberedSourceId ?: nextNotes.defaultSource
        } else {
            prev.selectedSourceId
        }
        val sourceExists = chosenSourceId.isEmpty() || nextNotes.sources.any { it.id == chosenSourceId }
        var independent = prev.independentReading
        var following = prev.following

        if (!sourceExists) {
            chosenSourceId = ""
            independent = false
            following = true
        } else if (isInitial) {
            val src = nextNotes.sources.find { it.id == chosenSourceId }
            independent = src != null && rememberedIndependent(chosenSourceId)
            following = !independent && (src?.hasAnyMapping ?: true)
        }

        val slideCount = nextNotes.slides.size
        val safeDesktopPage = if (slideCount > 0) nextNotes.page.coerceIn(0, slideCount - 1) else 0
        val nextLocal = if (following || isInitial) safeDesktopPage else prev.localSlideIndex.coerceIn(0, (slideCount - 1).coerceAtLeast(0))

        val src = nextNotes.sources.find { it.id == chosenSourceId }
        var nextDocPage = prev.documentPage
        var nextAnchor = if (src != null && src.isHtmlDocument) prev.activeHtmlAnchor else null
        if (src != null && !independent && src.hasAnyMapping) {
            val slideId = nextNotes.slides.getOrNull(nextLocal)?.id
            if (src.isPdf) {
                val mapped = slideId?.let { src.mappedPdfPageForSlide(it) }
                if (mapped != null) nextDocPage = mapped
            } else if (src.isHtmlDocument) {
                val mapped = slideId?.let { src.mappedAnchorForSlide(it) }
                if (mapped != null) nextAnchor = mapped
            }
        }
        if (src != null && src.isPdf) {
            nextDocPage = nextDocPage.coerceIn(1, (src.pages ?: 1).coerceAtLeast(1))
        }

        val nextKey = computePageKey(src, nextNotes.slides.getOrNull(nextLocal)?.id, nextDocPage, nextAnchor)
        val shouldReset = prev.displayedPageKey.isNotEmpty() && prev.displayedPageKey != nextKey
        val anchorChanged = src?.isHtmlDocument == true && !independent && nextAnchor != null &&
            (isInitial || nextAnchor != prev.activeHtmlAnchor)

        return prev.copy(
            notes = nextNotes,
            selectedSourceId = chosenSourceId,
            desktopSlideIndex = safeDesktopPage,
            localSlideIndex = nextLocal,
            documentPage = nextDocPage,
            following = following,
            independentReading = independent,
            live = nextNotes.live,
            online = true,
            ended = false,
            displayedPageKey = nextKey,
            scrollResetNonce = if (shouldReset) prev.scrollResetNonce + 1 else prev.scrollResetNonce,
            activeHtmlAnchor = nextAnchor,
            htmlJumpNonce = if (anchorChanged) prev.htmlJumpNonce + 1 else prev.htmlJumpNonce,
            dismissedNoticeSourceIds = prev.dismissedNoticeSourceIds + dismissedIds,
            isLoadingNotes = false
        )
    }

    fun onStatusPoll(prev: SpeakerState, status: SpeakerStatusResponse): SpeakerState {
        val notes = prev.notes ?: return prev
        val slideCount = notes.slides.size
        val safeDesktop = if (slideCount > 0) status.page.coerceIn(0, slideCount - 1) else 0
        val shouldFollow = prev.following && !prev.independentReading && status.live
        val nextLocal = if (shouldFollow) safeDesktop else prev.localSlideIndex

        val src = notes.sources.find { it.id == prev.selectedSourceId }
        var nextDocPage = prev.documentPage
        var nextAnchor = prev.activeHtmlAnchor
        if (shouldFollow && src != null && src.hasAnyMapping) {
            val slideId = notes.slides.getOrNull(nextLocal)?.id
            if (src.isPdf) {
                val mapped = slideId?.let { src.mappedPdfPageForSlide(it) }
                if (mapped != null) {
                    nextDocPage = mapped.coerceIn(1, (src.pages ?: 1).coerceAtLeast(1))
                }
            } else if (src.isHtmlDocument) {
                val mapped = slideId?.let { src.mappedAnchorForSlide(it) }
                if (mapped != null) {
                    nextAnchor = mapped
                }
            }
        }

        val nextKey = computePageKey(src, notes.slides.getOrNull(nextLocal)?.id, nextDocPage, nextAnchor)
        val keyChanged = prev.displayedPageKey.isNotEmpty() && prev.displayedPageKey != nextKey
        val slideChangedOnSameTarget = !keyChanged && nextLocal != prev.localSlideIndex
        val anchorChanged = src?.isHtmlDocument == true && shouldFollow && nextAnchor != null && nextAnchor != prev.activeHtmlAnchor

        return prev.copy(
            desktopSlideIndex = safeDesktop,
            localSlideIndex = nextLocal,
            documentPage = nextDocPage,
            live = status.live,
            online = true,
            displayedPageKey = nextKey,
            scrollResetNonce = if (keyChanged) prev.scrollResetNonce + 1 else prev.scrollResetNonce,
            counterPulseNonce = if (slideChangedOnSameTarget) prev.counterPulseNonce + 1 else prev.counterPulseNonce,
            activeHtmlAnchor = nextAnchor,
            htmlJumpNonce = if (anchorChanged) prev.htmlJumpNonce + 1 else prev.htmlJumpNonce
        )
    }

    fun onLocalMove(prev: SpeakerState, delta: Int): SpeakerState {
        val notes = prev.notes ?: return prev
        val src = prev.selectedSource
        val isIndependentPdf = src != null && src.isPdf && prev.isEffectivelyIndependent

        var nextLocal = prev.localSlideIndex
        var nextDocPage = prev.documentPage
        var nextAnchor = prev.activeHtmlAnchor
        var nextFollowing = prev.following

        if (isIndependentPdf) {
            val maxPages = (src?.pages ?: 1).coerceAtLeast(1)
            nextDocPage = (prev.documentPage + delta).coerceIn(1, maxPages)
        } else {
            nextFollowing = false
            val maxSlide = (notes.slides.size - 1).coerceAtLeast(0)
            nextLocal = (prev.localSlideIndex + delta).coerceIn(0, maxSlide)
            if (src != null && src.hasAnyMapping) {
                val slideId = notes.slides.getOrNull(nextLocal)?.id
                if (src.isPdf) {
                    val mapped = slideId?.let { src.mappedPdfPageForSlide(it) }
                    if (mapped != null) {
                        nextDocPage = mapped.coerceIn(1, (src.pages ?: 1).coerceAtLeast(1))
                    }
                } else if (src.isHtmlDocument) {
                    val mapped = slideId?.let { src.mappedAnchorForSlide(it) }
                    if (mapped != null) {
                        nextAnchor = mapped
                    }
                }
            }
        }

        val nextKey = computePageKey(src, notes.slides.getOrNull(nextLocal)?.id, nextDocPage, nextAnchor)
        val keyChanged = prev.displayedPageKey.isNotEmpty() && prev.displayedPageKey != nextKey
        val anchorChanged = src?.isHtmlDocument == true && nextAnchor != null && nextAnchor != prev.activeHtmlAnchor
        return prev.copy(
            localSlideIndex = nextLocal,
            documentPage = nextDocPage,
            following = nextFollowing,
            displayedPageKey = nextKey,
            scrollResetNonce = if (keyChanged) prev.scrollResetNonce + 1 else prev.scrollResetNonce,
            activeHtmlAnchor = nextAnchor,
            htmlJumpNonce = if (anchorChanged) prev.htmlJumpNonce + 1 else prev.htmlJumpNonce
        )
    }

    fun onSelectSource(prev: SpeakerState, sourceId: String, rememberedIndependent: Boolean): SpeakerState {
        val notes = prev.notes ?: return prev
        val src = notes.sources.find { it.id == sourceId }
        val chosenId = src?.id ?: ""
        val independent = src != null && (rememberedIndependent || !src.hasAnyMapping)
        val following = !independent && (src?.hasAnyMapping ?: true)
        val nextLocal = prev.desktopSlideIndex
        var nextDocPage = 1
        var nextAnchor: String? = null
        if (src != null && !independent && src.hasAnyMapping) {
            val slideId = notes.slides.getOrNull(nextLocal)?.id
            if (src.isPdf) {
                nextDocPage = slideId?.let { src.mappedPdfPageForSlide(it) } ?: 1
            } else if (src.isHtmlDocument) {
                nextAnchor = slideId?.let { src.mappedAnchorForSlide(it) }
            }
        }
        val nextKey = computePageKey(src, notes.slides.getOrNull(nextLocal)?.id, nextDocPage, nextAnchor)
        return prev.copy(
            selectedSourceId = chosenId,
            independentReading = independent,
            following = following,
            localSlideIndex = nextLocal,
            documentPage = nextDocPage,
            displayedPageKey = nextKey,
            scrollResetNonce = prev.scrollResetNonce + 1,
            localPdfPath = null,
            pdfLoadError = null,
            localHtmlPath = null,
            htmlLoadError = null,
            activeHtmlAnchor = nextAnchor,
            htmlJumpNonce = if (nextAnchor != null) prev.htmlJumpNonce + 1 else prev.htmlJumpNonce
        )
    }

    fun onToggleIndependent(prev: SpeakerState): SpeakerState {
        val nextInd = !prev.independentReading
        val nextFollowing = !nextInd
        val notes = prev.notes ?: return prev.copy(independentReading = nextInd, following = nextFollowing)
        val nextLocal = if (nextFollowing) prev.desktopSlideIndex else prev.localSlideIndex
        val src = prev.selectedSource
        var nextDoc = prev.documentPage
        var nextAnchor = if (nextInd) null else prev.activeHtmlAnchor
        if (nextFollowing && src != null && src.hasAnyMapping) {
            val slideId = notes.slides.getOrNull(nextLocal)?.id
            if (src.isPdf) {
                val mapped = slideId?.let { src.mappedPdfPageForSlide(it) }
                if (mapped != null) nextDoc = mapped.coerceIn(1, (src.pages ?: 1).coerceAtLeast(1))
            } else if (src.isHtmlDocument) {
                nextAnchor = slideId?.let { src.mappedAnchorForSlide(it) }
            }
        }
        val nextKey = computePageKey(src, notes.slides.getOrNull(nextLocal)?.id, nextDoc, nextAnchor)
        val keyChanged = prev.displayedPageKey.isNotEmpty() && prev.displayedPageKey != nextKey
        val shouldJump = src?.isHtmlDocument == true && nextFollowing && nextAnchor != null
        return prev.copy(
            independentReading = nextInd,
            following = nextFollowing,
            localSlideIndex = nextLocal,
            documentPage = nextDoc,
            displayedPageKey = nextKey,
            scrollResetNonce = if (keyChanged) prev.scrollResetNonce + 1 else prev.scrollResetNonce,
            activeHtmlAnchor = nextAnchor,
            htmlJumpNonce = if (shouldJump) prev.htmlJumpNonce + 1 else prev.htmlJumpNonce
        )
    }

    fun onResumeFollow(prev: SpeakerState): SpeakerState {
        val notes = prev.notes ?: return prev
        val nextLocal = prev.desktopSlideIndex
        val src = prev.selectedSource
        var nextDoc = prev.documentPage
        var nextAnchor = prev.activeHtmlAnchor
        if (src != null && src.hasAnyMapping) {
            val slideId = notes.slides.getOrNull(nextLocal)?.id
            if (src.isPdf) {
                val mapped = slideId?.let { src.mappedPdfPageForSlide(it) }
                if (mapped != null) nextDoc = mapped.coerceIn(1, (src.pages ?: 1).coerceAtLeast(1))
            } else if (src.isHtmlDocument) {
                val mapped = slideId?.let { src.mappedAnchorForSlide(it) }
                if (mapped != null) nextAnchor = mapped
            }
        }
        val nextKey = computePageKey(src, notes.slides.getOrNull(nextLocal)?.id, nextDoc, nextAnchor)
        val keyChanged = prev.displayedPageKey.isNotEmpty() && prev.displayedPageKey != nextKey
        val shouldJump = src?.isHtmlDocument == true && nextAnchor != null
        return prev.copy(
            independentReading = false,
            following = true,
            localSlideIndex = nextLocal,
            documentPage = nextDoc,
            displayedPageKey = nextKey,
            scrollResetNonce = if (keyChanged) prev.scrollResetNonce + 1 else prev.scrollResetNonce,
            activeHtmlAnchor = nextAnchor,
            htmlJumpNonce = if (shouldJump) prev.htmlJumpNonce + 1 else prev.htmlJumpNonce
        )
    }

    fun onDismissUnmappedNotice(prev: SpeakerState): SpeakerState =
        prev.copy(dismissedNoticeSourceIds = prev.dismissedNoticeSourceIds + prev.selectedSourceId)

    fun onPdfPageScrolled(prev: SpeakerState, page1Based: Int, totalPdfPages: Int? = null): SpeakerState {
        val src = prev.selectedSource ?: return prev
        if (!src.isPdf) return prev
        val maxPages = (totalPdfPages ?: src.pages ?: 1).coerceAtLeast(1)
        val clamped = page1Based.coerceIn(1, maxPages)
        if (clamped == prev.documentPage) return prev

        val notes = prev.notes
        val slideId = notes?.slides?.getOrNull(prev.localSlideIndex)?.id
        val mappedPage = if (!prev.independentReading && src.hasAnyMapping && slideId != null) {
            src.mappedPdfPageForSlide(slideId)?.coerceIn(1, maxPages)
        } else {
            null
        }
        val nextFollowing = if (!prev.isEffectivelyIndependent && prev.following && mappedPage != null && clamped != mappedPage) {
            false
        } else {
            prev.following
        }
        val nextKey = computePageKey(src, slideId, clamped, prev.activeHtmlAnchor)
        return prev.copy(
            documentPage = clamped,
            following = nextFollowing,
            displayedPageKey = nextKey
        )
    }

    fun onNetworkPaused(prev: SpeakerState): SpeakerState =
        prev.copy(online = false)

    fun onSessionEnded(prev: SpeakerState): SpeakerState =
        prev.copy(ended = true, live = false)

    private fun computePageKey(src: SpeakerSource?, slideId: String?, docPage: Int, anchorId: String? = null): String = when {
        src == null -> "slide:${slideId.orEmpty()}"
        src.isPdf -> "pdf:${src.id}:$docPage"
        src.isHtmlDocument -> "doc:${src.id}:${anchorId.orEmpty()}"
        else -> "doc:${src.id}:${slideId.orEmpty()}"
    }
}

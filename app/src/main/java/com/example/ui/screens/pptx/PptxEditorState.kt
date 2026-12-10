package com.example.ui.screens.pptx

import android.graphics.Color as AndroidColor
import com.example.model.AnimationEffect
import com.example.model.AnimationTrigger
import com.example.model.PptxSlide
import com.example.model.PresentationDocument
import com.example.model.SlideBulletKind
import com.example.model.SlideComment
import com.example.model.SlideFill
import com.example.model.SlideLayoutType
import com.example.model.SlideObjectAnimation
import com.example.model.SlideParagraph
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTableCell
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideTransitionSpec
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import com.example.service.PptxPresentationTemplates
import java.util.UUID

enum class PptxSaveStatus(val label: String) {
    SAVED("Saved"),
    UNSAVED("Unsaved"),
    SAVING("Saving..."),
    DRAFT_RECOVERED("Recovered"),
    ERROR("Save failed")
}

enum class PptxEditorTab(val title: String, val isContextual: Boolean = false) {
    HOME("Home"),
    INSERT("Insert"),
    DRAW("Draw"),
    DESIGN("Design"),
    TRANSITIONS("Transitions"),
    ANIMATIONS("Animations"),
    SLIDESHOW("Slide Show"),
    REVIEW("Review"),
    VIEW("View"),
    SHAPE("Shape", isContextual = true),
    PICTURE("Picture", isContextual = true),
    TABLE("Table", isContextual = true)
}

enum class PptxDrawTool(val label: String) {
    NONE("Select"),
    PEN("Pen"),
    PENCIL("Pencil"),
    HIGHLIGHTER("Highlighter"),
    ERASER("Eraser")
}

class PptxUndoController(private val maxHistory: Int = 40) {
    private val undoStack = ArrayDeque<PresentationDocument>()
    private val redoStack = ArrayDeque<PresentationDocument>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun recordBeforeMutation(previous: PresentationDocument) {
        if (undoStack.lastOrNull() == previous) return
        undoStack.addLast(previous)
        while (undoStack.size > maxHistory) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(current: PresentationDocument): PresentationDocument? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: PresentationDocument): PresentationDocument? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}

object PptxElementMutator {

    fun updateSlideAt(
        doc: PresentationDocument,
        slideIndex: Int,
        markStructureDirty: Boolean = false,
        transform: (PptxSlide) -> PptxSlide
    ): PresentationDocument {
        if (slideIndex !in doc.slides.indices) return doc
        val updatedList = doc.slides.toMutableList()
        val mutated = PptxPresentationTemplates.recomputeSlideSummary(transform(updatedList[slideIndex]))
        updatedList[slideIndex] = mutated
        return doc.copy(
            slides = updatedList,
            dirtySlideIds = doc.dirtySlideIds + mutated.id,
            structureModified = doc.structureModified || markStructureDirty
        )
    }

    fun addElementToSlide(
        doc: PresentationDocument,
        slideIndex: Int,
        element: SlideVisualElement
    ): PresentationDocument = updateSlideAt(doc, slideIndex) { slide ->
        slide.copy(elements = slide.elements + element)
    }

    fun replaceElementOnSlide(
        doc: PresentationDocument,
        slideIndex: Int,
        elementId: String,
        transform: (SlideVisualElement) -> SlideVisualElement
    ): PresentationDocument = updateSlideAt(doc, slideIndex) { slide ->
        slide.copy(
            elements = slide.elements.map { el -> if (el.id == elementId) transform(el) else el }
        )
    }

    fun deleteElementFromSlide(
        doc: PresentationDocument,
        slideIndex: Int,
        elementId: String
    ): PresentationDocument = updateSlideAt(doc, slideIndex) { slide ->
        slide.copy(elements = slide.elements.filterNot { it.id == elementId })
    }

    fun cloneElementWithOffset(element: SlideVisualElement): SlideVisualElement {
        val dx = if (element.xFrac + element.wFrac < 0.94f) 0.03f else -0.03f
        val dy = if (element.yFrac + element.hFrac < 0.94f) 0.03f else -0.03f
        val newId = UUID.randomUUID().toString()
        return when (element) {
            is SlideVisualElement.ShapeElement -> element.copy(
                id = newId,
                xFrac = (element.xFrac + dx).coerceIn(0f, 0.95f),
                yFrac = (element.yFrac + dy).coerceIn(0f, 0.95f)
            )
            is SlideVisualElement.PictureElement -> element.copy(
                id = newId,
                xFrac = (element.xFrac + dx).coerceIn(0f, 0.95f),
                yFrac = (element.yFrac + dy).coerceIn(0f, 0.95f)
            )
            is SlideVisualElement.TableElement -> element.copy(
                id = newId,
                xFrac = (element.xFrac + dx).coerceIn(0f, 0.95f),
                yFrac = (element.yFrac + dy).coerceIn(0f, 0.95f)
            )
        }
    }

    fun moveElementZOrder(
        doc: PresentationDocument,
        slideIndex: Int,
        elementId: String,
        toFront: Boolean
    ): PresentationDocument = updateSlideAt(doc, slideIndex) { slide ->
        val idx = slide.elements.indexOfFirst { it.id == elementId }
        if (idx < 0) return@updateSlideAt slide
        val list = slide.elements.toMutableList()
        val picked = list.removeAt(idx)
        if (toFront) list.add(picked) else list.add(0, picked)
        slide.copy(elements = list)
    }

    fun createNewTextBox(doc: PresentationDocument): SlideVisualElement.ShapeElement {
        return SlideVisualElement.ShapeElement(
            id = UUID.randomUUID().toString(),
            xFrac = 0.14f,
            yFrac = 0.28f,
            wFrac = 0.62f,
            hFrac = 0.16f,
            kind = SlideShapeKind.RECTANGLE,
            fill = null,
            stroke = null,
            textBody = SlideTextBody(
                paragraphs = listOf(
                    SlideParagraph(
                        runs = listOf(
                            SlideTextRun(
                                text = "Double-tap to edit text",
                                fontSizePt = 20f,
                                colorArgb = doc.theme.bodyColorArgb,
                                fontFamily = doc.theme.bodyFontFamily
                            )
                        ),
                        align = SlideTextAlign.LEFT
                    )
                ),
                verticalAlign = SlideVerticalAlign.TOP
            )
        )
    }

    fun createNewShape(kind: SlideShapeKind, doc: PresentationDocument): SlideVisualElement.ShapeElement {
        return SlideVisualElement.ShapeElement(
            id = UUID.randomUUID().toString(),
            xFrac = 0.30f,
            yFrac = 0.28f,
            wFrac = if (kind == SlideShapeKind.LINE) 0.40f else 0.32f,
            hFrac = if (kind == SlideShapeKind.LINE) 0.01f else 0.26f,
            kind = kind,
            fill = if (kind == SlideShapeKind.LINE) null else SlideFill.Solid(doc.theme.primaryColorArgb),
            stroke = SlideStroke(
                colorArgb = if (kind == SlideShapeKind.LINE) doc.theme.accentColorArgb else AndroidColor.WHITE,
                widthPt = if (kind == SlideShapeKind.LINE) 3f else 1.5f
            ),
            textBody = if (kind == SlideShapeKind.LINE) null else SlideTextBody(
                paragraphs = listOf(
                    SlideParagraph(
                        runs = listOf(
                            SlideTextRun(
                                text = "",
                                fontSizePt = 16f,
                                colorArgb = AndroidColor.WHITE,
                                fontFamily = doc.theme.bodyFontFamily
                            )
                        ),
                        align = SlideTextAlign.CENTER
                    )
                ),
                verticalAlign = SlideVerticalAlign.MIDDLE
            )
        )
    }

    fun updateShapeText(
        shape: SlideVisualElement.ShapeElement,
        rawText: String
    ): SlideVisualElement.ShapeElement {
        val oldBody = shape.textBody ?: SlideTextBody(emptyList())
        val templateParagraph = oldBody.paragraphs.firstOrNull()
        val templateRun = templateParagraph?.runs?.firstOrNull()
        val lines = rawText.split('\n')
        val newParagraphs = lines.mapIndexed { idx, line ->
            val existingP = oldBody.paragraphs.getOrNull(idx)
            val baseRun = existingP?.runs?.firstOrNull() ?: templateRun ?: SlideTextRun(text = "")
            val bulletKind = existingP?.bulletKind ?: templateParagraph?.bulletKind ?: SlideBulletKind.NONE
            val bullet = existingP?.bullet ?: templateParagraph?.bullet
            SlideParagraph(
                runs = listOf(baseRun.copy(text = line)),
                align = existingP?.align ?: templateParagraph?.align ?: SlideTextAlign.LEFT,
                bullet = if (bulletKind == SlideBulletKind.BULLET) (bullet ?: "•") else null,
                bulletKind = bulletKind,
                bulletNumberStart = if (bulletKind == SlideBulletKind.NUMBERED) idx + 1 else 1,
                bulletColorArgb = existingP?.bulletColorArgb ?: templateParagraph?.bulletColorArgb,
                spaceBeforePt = existingP?.spaceBeforePt ?: templateParagraph?.spaceBeforePt ?: 0f,
                spaceAfterPt = existingP?.spaceAfterPt ?: templateParagraph?.spaceAfterPt ?: 4f,
                lineSpacingMult = existingP?.lineSpacingMult ?: templateParagraph?.lineSpacingMult ?: 1.15f
            )
        }
        return shape.copy(textBody = oldBody.copy(paragraphs = newParagraphs))
    }

    fun mutateShapeTextStyle(
        shape: SlideVisualElement.ShapeElement,
        runTransform: (SlideTextRun) -> SlideTextRun = { it },
        paraTransform: (SlideParagraph) -> SlideParagraph = { it },
        bodyTransform: (SlideTextBody) -> SlideTextBody = { it }
    ): SlideVisualElement.ShapeElement {
        val current = shape.textBody ?: SlideTextBody(
            paragraphs = listOf(SlideParagraph(runs = listOf(SlideTextRun(text = ""))))
        )
        val mutatedBody = bodyTransform(
            current.copy(
                paragraphs = current.paragraphs.mapIndexed { idx, p ->
                    val mutatedP = paraTransform(p)
                    mutatedP.copy(
                        bulletNumberStart = if (mutatedP.bulletKind == SlideBulletKind.NUMBERED) idx + 1 else 1,
                        runs = mutatedP.runs.map(runTransform)
                    )
                }
            )
        )
        return shape.copy(textBody = mutatedBody)
    }

    fun updateTableCellText(
        table: SlideVisualElement.TableElement,
        rowIdx: Int,
        colIdx: Int,
        newText: String
    ): SlideVisualElement.TableElement {
        if (rowIdx !in table.rows.indices) return table
        val newRows = table.rows.mapIndexed { r, row ->
            if (r != rowIdx) row
            else row.mapIndexed { c, cell ->
                if (c != colIdx) cell
                else {
                    val templateRun = cell.paragraphs.firstOrNull()?.runs?.firstOrNull()
                        ?: SlideTextRun(text = "", fontSizePt = 13f)
                    val align = cell.paragraphs.firstOrNull()?.align ?: SlideTextAlign.LEFT
                    cell.copy(
                        paragraphs = newText.split('\n').map { line ->
                            SlideParagraph(runs = listOf(templateRun.copy(text = line)), align = align)
                        }
                    )
                }
            }
        }
        return table.copy(rows = newRows)
    }

    fun updateTableCellFill(
        table: SlideVisualElement.TableElement,
        rowIdx: Int,
        colIdx: Int,
        colorArgb: Int?
    ): SlideVisualElement.TableElement {
        val newRows = table.rows.mapIndexed { r, row ->
            if (r != rowIdx) row
            else row.mapIndexed { c, cell ->
                if (c != colIdx) cell else cell.copy(fillColorArgb = colorArgb)
            }
        }
        return table.copy(rows = newRows)
    }

    fun addTableRow(table: SlideVisualElement.TableElement): SlideVisualElement.TableElement {
        if (table.rows.size >= 12) return table
        val colCount = table.rows.firstOrNull()?.size?.coerceAtLeast(1) ?: 3
        val templateRow = table.rows.lastOrNull()
        val newRow = List(colCount) { c ->
            val ref = templateRow?.getOrNull(c)
            SlideTableCell(
                paragraphs = listOf(
                    SlideParagraph(
                        runs = listOf(
                            SlideTextRun(
                                text = "",
                                fontSizePt = ref?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.fontSizePt ?: 13f,
                                colorArgb = ref?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.colorArgb ?: AndroidColor.DKGRAY
                            )
                        )
                    )
                ),
                fillColorArgb = null,
                borderColorArgb = ref?.borderColorArgb ?: 0xFFD0D5DD.toInt()
            )
        }
        val rows = table.rows + listOf(newRow)
        return table.copy(
            rows = rows,
            hFrac = (table.hFrac + 0.06f).coerceAtMost(0.8f),
            rowHeightsFrac = List(rows.size) { 1f / rows.size }
        )
    }

    fun removeLastTableRow(table: SlideVisualElement.TableElement): SlideVisualElement.TableElement {
        if (table.rows.size <= 1) return table
        val rows = table.rows.dropLast(1)
        return table.copy(
            rows = rows,
            hFrac = (table.hFrac - 0.06f).coerceAtLeast(0.12f),
            rowHeightsFrac = List(rows.size) { 1f / rows.size }
        )
    }

    fun addTableColumn(table: SlideVisualElement.TableElement): SlideVisualElement.TableElement {
        val colCount = table.rows.firstOrNull()?.size ?: return table
        if (colCount >= 10) return table
        val rows = table.rows.mapIndexed { r, row ->
            val ref = row.lastOrNull()
            row + SlideTableCell(
                paragraphs = listOf(
                    SlideParagraph(
                        runs = listOf(
                            SlideTextRun(
                                text = if (r == 0) "Col ${colCount + 1}" else "",
                                fontSizePt = ref?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.fontSizePt ?: 13f,
                                colorArgb = ref?.paragraphs?.firstOrNull()?.runs?.firstOrNull()?.colorArgb ?: AndroidColor.DKGRAY,
                                bold = r == 0
                            )
                        )
                    )
                ),
                fillColorArgb = if (r == 0) ref?.fillColorArgb else null,
                borderColorArgb = ref?.borderColorArgb ?: 0xFFD0D5DD.toInt()
            )
        }
        return table.copy(
            rows = rows,
            colWidthsFrac = List(colCount + 1) { 1f / (colCount + 1) }
        )
    }

    fun removeLastTableColumn(table: SlideVisualElement.TableElement): SlideVisualElement.TableElement {
        val colCount = table.rows.firstOrNull()?.size ?: return table
        if (colCount <= 1) return table
        val rows = table.rows.map { it.dropLast(1) }
        return table.copy(
            rows = rows,
            colWidthsFrac = List(colCount - 1) { 1f / (colCount - 1) }
        )
    }

    fun addSlide(
        doc: PresentationDocument,
        afterIndex: Int,
        layoutType: SlideLayoutType
    ): Pair<PresentationDocument, Int> {
        val insertIdx = (afterIndex + 1).coerceIn(0, doc.slides.size)
        val created = PptxPresentationTemplates.createSlideFromLayout(
            index = insertIdx + 1,
            layoutType = layoutType,
            theme = doc.theme,
            slideWidthPt = doc.slideWidthPt,
            slideHeightPt = doc.slideHeightPt
        )
        val updated = doc.slides.toMutableList()
        updated.add(insertIdx, created)
        val reindexed = updated.mapIndexed { i, s -> s.copy(index = i + 1) }
        return doc.copy(
            slides = reindexed,
            dirtySlideIds = doc.dirtySlideIds + created.id,
            structureModified = true
        ) to insertIdx
    }

    fun duplicateSlides(doc: PresentationDocument, indices: Set<Int>): Pair<PresentationDocument, Int> {
        if (indices.isEmpty()) return doc to 0
        val sorted = indices.filter { it in doc.slides.indices }.sorted()
        if (sorted.isEmpty()) return doc to 0
        val out = doc.slides.toMutableList()
        val insertedIds = mutableSetOf<String>()
        var offset = 0
        var lastInsertedIdx = sorted.first()
        for (origIdx in sorted) {
            val src = out[origIdx + offset]
            val clone = src.copy(
                id = UUID.randomUUID().toString(),
                elements = src.elements.map { el ->
                    when (el) {
                        is SlideVisualElement.ShapeElement -> el.copy(id = UUID.randomUUID().toString())
                        is SlideVisualElement.PictureElement -> el.copy(id = UUID.randomUUID().toString())
                        is SlideVisualElement.TableElement -> el.copy(id = UUID.randomUUID().toString())
                    }
                },
                sourceSlidePath = null
            )
            val insertAt = origIdx + offset + 1
            out.add(insertAt, clone)
            insertedIds.add(clone.id)
            lastInsertedIdx = insertAt
            offset++
        }
        val reindexed = out.mapIndexed { i, s -> s.copy(index = i + 1) }
        return doc.copy(
            slides = reindexed,
            dirtySlideIds = doc.dirtySlideIds + insertedIds,
            structureModified = true
        ) to lastInsertedIdx
    }

    fun deleteSlides(doc: PresentationDocument, indices: Set<Int>): Pair<PresentationDocument, Int> {
        if (doc.slides.size <= 1) return doc to 0
        val remaining = doc.slides.filterIndexed { idx, _ -> idx !in indices }
        val safeList = if (remaining.isEmpty()) listOf(doc.slides.first()) else remaining
        val reindexed = safeList.mapIndexed { i, s -> s.copy(index = i + 1) }
        val nextIdx = (indices.minOrNull() ?: 0).coerceIn(0, reindexed.lastIndex)
        return doc.copy(slides = reindexed, structureModified = true) to nextIdx
    }

    fun moveSlide(doc: PresentationDocument, fromIdx: Int, toIdx: Int): PresentationDocument {
        if (fromIdx !in doc.slides.indices || toIdx !in doc.slides.indices || fromIdx == toIdx) return doc
        val list = doc.slides.toMutableList()
        val moved = list.removeAt(fromIdx)
        list.add(toIdx, moved)
        val reindexed = list.mapIndexed { i, s -> s.copy(index = i + 1) }
        return doc.copy(slides = reindexed, structureModified = true)
    }

    fun toggleSlideHidden(doc: PresentationDocument, indices: Set<Int>): PresentationDocument {
        val list = doc.slides.mapIndexed { i, s ->
            if (i in indices) s.copy(isHidden = !s.isHidden) else s
        }
        val touchedIds = indices.mapNotNull { doc.slides.getOrNull(it)?.id }
        return doc.copy(slides = list, dirtySlideIds = doc.dirtySlideIds + touchedIds)
    }

    fun applyTransition(
        doc: PresentationDocument,
        slideIndex: Int,
        transition: SlideTransitionSpec,
        applyToAll: Boolean
    ): PresentationDocument {
        return if (applyToAll) {
            val list = doc.slides.map { it.copy(transition = transition) }
            doc.copy(slides = list, dirtySlideIds = doc.dirtySlideIds + list.map { it.id })
        } else {
            updateSlideAt(doc, slideIndex) { it.copy(transition = transition) }
        }
    }

    fun setElementAnimation(
        doc: PresentationDocument,
        slideIndex: Int,
        elementId: String,
        effect: AnimationEffect?,
        trigger: AnimationTrigger = AnimationTrigger.ON_CLICK
    ): PresentationDocument = replaceElementOnSlide(doc, slideIndex, elementId) { el ->
        val nextAnims = if (effect == null) emptyList() else listOf(
            SlideObjectAnimation(
                category = effect.category,
                effect = effect,
                trigger = trigger,
                durationSec = 0.55f,
                orderIndex = 1
            )
        )
        when (el) {
            is SlideVisualElement.ShapeElement -> el.copy(animations = nextAnims)
            is SlideVisualElement.PictureElement -> el.copy(animations = nextAnims)
            is SlideVisualElement.TableElement -> el.copy(animations = nextAnims)
        }
    }

    fun addComment(
        doc: PresentationDocument,
        slideIndex: Int,
        text: String
    ): PresentationDocument = updateSlideAt(doc, slideIndex) { slide ->
        val clean = text.trim()
        if (clean.isEmpty()) return@updateSlideAt slide
        val newComment = SlideComment(
            author = "Paperly User",
            initials = "PU",
            text = clean,
            createdAtIso = java.time.Instant.now().toString()
        )
        slide.copy(comments = slide.comments + newComment)
    }

    fun deleteComment(
        doc: PresentationDocument,
        slideIndex: Int,
        commentId: String
    ): PresentationDocument = updateSlideAt(doc, slideIndex) { slide ->
        slide.copy(comments = slide.comments.filterNot { it.id == commentId })
    }

    fun extractEditableText(shape: SlideVisualElement.ShapeElement): String {
        return shape.textBody?.paragraphs?.joinToString("\n") { p ->
            p.runs.joinToString("") { it.text }
        }.orEmpty()
    }
}

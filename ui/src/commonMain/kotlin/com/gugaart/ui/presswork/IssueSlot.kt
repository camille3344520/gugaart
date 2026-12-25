package com.gugaart.ui.presswork

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.dp
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.theme.GugaColors







fun Modifier.issueSlot(cover: IssueCover?, focused: Boolean = false): Modifier =
    if (cover == null) this else this then IssueSlotElement(cover, focused)





fun Modifier.issueOverprint(cover: IssueCover?): Modifier = if (cover == null) this else this then IssueOverprintElement(cover)

private data class IssueOverprintElement(val cover: IssueCover) : ModifierNodeElement<IssueOverprintNode>() {
    override fun create() = IssueOverprintNode(cover)

    override fun update(node: IssueOverprintNode) {
        node.cover = cover
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "issueOverprint"
    }
}

internal class IssueOverprintNode(var cover: IssueCover) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
    val work: String get() = RemoteRef.plain(cover.id)
    private var owner: IssueLayer? = null
    var coords: LayoutCoordinates? = null
        private set
    var holder: IssueLayer? by mutableStateOf(null)

    override fun onAttach() {
        owner = currentValueOf(LocalIssueLayer)?.also { it.overprints += this }
    }

    override fun onDetach() {
        owner?.overprints?.remove(this)
        owner = null
        coords = null
        holder = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        coords = coordinates
    }

    override fun ContentDrawScope.draw() {
        val over = holder?.over
        if (over == null || size.minDimension <= 0f) {
            drawContent()
            return
        }
        val scope = this
        over.record { scope.drawContent() }
    }
}

private data class IssueSlotElement(val cover: IssueCover, val focused: Boolean) : ModifierNodeElement<IssueSlotNode>() {
    override fun create() = IssueSlotNode(cover, focused)

    override fun update(node: IssueSlotNode) {
        node.cover = cover
        node.focused = focused
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "issueSlot"
    }
}

internal class IssueSlotNode(var cover: IssueCover, var focused: Boolean) :
    Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
    val work: String get() = RemoteRef.plain(cover.id)


    var owner: IssueLayer? = null
        private set
    var coords: LayoutCoordinates? = null
        private set


    var holder: IssueLayer? by mutableStateOf(null)

    override fun onAttach() {
        owner = currentValueOf(LocalIssueLayer)?.also { it.slots += this }
    }

    override fun onDetach() {
        owner?.slots?.remove(this)
        owner = null
        coords = null
        holder = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        coords = coordinates
    }

    override fun ContentDrawScope.draw() {
        val h = holder
        val plate = h?.plate
        if (plate == null || size.minDimension <= 0f) {
            drawContent()
            return
        }
        val scope = this

        plate.record { scope.drawContent() }
        if (h.seedWanted) h.seed?.let {
            it.record { scope.drawContent() }
            h.seedWanted = false
        }
        h.plateSize = size

        val hair = 1.dp.toPx()
        drawRect(EMPTY_LINE, Offset(hair / 2, hair / 2), Size(size.width - hair, size.height - hair), style = Stroke(hair))
    }

    private companion object {
        val EMPTY_LINE = GugaColors().line
    }
}

package com.paperconnekt.app.legacygraph.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paperconnekt.app.resources.Res
import com.paperconnekt.app.resources.both
import com.paperconnekt.app.resources.citations
import com.paperconnekt.app.resources.citing_papers
import com.paperconnekt.app.resources.disqualified
import com.paperconnekt.app.resources.other_papers
import com.paperconnekt.app.resources.prior_references
import com.paperconnekt.app.resources.references
import com.paperconnekt.app.resources.seed_paper
import org.jetbrains.compose.resources.stringResource

internal object GraphCanvasTheme {
    val colorScheme @Composable get() = MaterialTheme.colorScheme
    val typography @Composable get() = MaterialTheme.typography
    val shapes @Composable get() = MaterialTheme.shapes
}

@Composable
internal fun graphLegendLabels() = GraphLegendLabels(
    seedPaper = stringResource(Res.string.seed_paper),
    priorReferences = stringResource(Res.string.prior_references),
    citingPapers = stringResource(Res.string.citing_papers),
    disqualified = stringResource(Res.string.disqualified),
    references = stringResource(Res.string.references),
    citations = stringResource(Res.string.citations),
    both = stringResource(Res.string.both),
    otherPapers = stringResource(Res.string.other_papers),
)

@Composable
internal fun GraphCanvasSurface(
    modifier: Modifier = Modifier,
    shape: Shape,
    color: Color,
    tonalElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    content: @Composable () -> Unit,
) {
    Surface(modifier = modifier, shape = shape, color = color, tonalElevation = tonalElevation, border = border) {
        content()
    }
}

@Composable
internal fun GraphCanvasText(text: String, style: TextStyle) {
    Text(text, style = style)
}

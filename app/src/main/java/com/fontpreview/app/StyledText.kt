package com.fontpreview.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Colores disponibles en las paletas de texto, fondo y contorno. */
val COLOR_PALETTE: List<Color> = listOf(
    Color(0xFFFFFFFF), // blanco
    Color(0xFF000000), // negro
    Color(0xFF9E9E9E), // gris
    Color(0xFFE53935), // rojo
    Color(0xFFFB8C00), // naranja
    Color(0xFFFDD835), // amarillo
    Color(0xFF43A047), // verde
    Color(0xFF00897B), // verde azulado
    Color(0xFF00ACC1), // celeste
    Color(0xFF1E88E5), // azul
    Color(0xFF3949AB), // índigo
    Color(0xFF8E24AA), // morado
    Color(0xFFD81B60), // rosa
    Color(0xFF6D4C41)  // café
)

/**
 * Texto con el estilo de la tipografía elegida.
 * Si hay color de contorno, dibuja copias desplazadas en un círculo debajo del texto principal.
 */
@Composable
fun StyledPreviewText(
    text: String,
    fontFamily: FontFamily,
    fontSizeSp: Float,
    letterSpacingSp: Float,
    lineHeightFactor: Float,
    textColor: Color,
    outlineColor: Color?,
    outlineWidthDp: Float
) {
    val style = TextStyle(
        fontFamily = fontFamily,
        fontSize = fontSizeSp.sp,
        letterSpacing = letterSpacingSp.sp,
        lineHeight = (fontSizeSp * lineHeightFactor).sp
    )

    if (outlineColor == null || outlineWidthDp <= 0f) {
        Text(text = text, style = style, color = textColor)
    } else {
        Box(modifier = Modifier.padding(outlineWidthDp.dp)) {
            val steps = 16
            for (i in 0 until steps) {
                val angle = 2.0 * PI * i / steps
                val dx = (cos(angle) * outlineWidthDp).toFloat()
                val dy = (sin(angle) * outlineWidthDp).toFloat()
                Text(
                    text = text,
                    style = style,
                    color = outlineColor,
                    modifier = Modifier.offset(dx.dp, dy.dp)
                )
            }
            Text(text = text, style = style, color = textColor)
        }
    }
}

/** Círculo de color seleccionable. Con color = null muestra una etiqueta (por ejemplo "Auto" o "Sin"). */
@Composable
fun ColorSwatch(color: Color?, label: String, selected: Boolean, onClick: () -> Unit) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .then(if (color != null) Modifier.background(color) else Modifier)
            .border(if (selected) 3.dp else 1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (color == null) {
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Fila compacta: etiqueta + slider + valor. */
@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(92.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            modifier = Modifier.weight(1f)
        )
        Text(
            valueText,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.width(54.dp)
        )
    }
}

package com.univid.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.univid.app.data.AppSettings

// Black or dark grey, as chosen in Settings
val Background get() = if (AppSettings.trueBlack) Color.Black else Color(0xFF18191B)
val BarColor = Color(0xFF343537)
val Purple = Color(0xFF623CEA)
private val Shape15 = RoundedCornerShape(15.dp)

fun Modifier.glassCard() = clip(Shape15)
    .background(Brush.linearGradient(listOf(Color(0x0DFFFFFF), Color(0x267C4DFF))))
    .border(1.dp, Color(0x26FFFFFF), Shape15)

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(55.dp)
            .shadow(16.dp, Shape15, spotColor = Purple, ambientColor = Purple)
            .clip(Shape15)
            .background(Brush.linearGradient(listOf(Purple, Color(0xFF5229CC))))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 20.sp) }
}
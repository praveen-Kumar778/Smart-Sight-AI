package com.portal.smartsightai.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.portal.smartsightai.ai.DetectedObject
import kotlinx.coroutines.delay

@Composable
fun AIAnalysisOverlay(
    analysis: String,
    modifier: Modifier = Modifier
) {
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(analysis) {
        isVisible = true
        delay(3000)
        isVisible = false
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically()
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Black.copy(alpha = 0.8f)
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "🤖 AI Analysis",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = analysis,
                    color = Color.White,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun DetectionOverlay(
    objects: List<DetectedObject>
) {
    Box(modifier = Modifier.fillMaxSize()) {
        objects.forEach { obj ->
            Box(
                modifier = Modifier
                    .offset(
                        x = obj.boundingBox.left.dp,
                        y = obj.boundingBox.top.dp
                    )
                    .size(
                        width = obj.boundingBox.width().dp,
                        height = obj.boundingBox.height().dp
                    )
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Red.copy(alpha = 0.5f))
                        )
                    )
            ) {
                Text(
                    text = "${obj.label} (${(obj.confidence * 100).toInt()}.%)",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(4.dp)
                )
            }
        }
    }
}
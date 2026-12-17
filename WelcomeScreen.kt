package com.globalsouq.app

import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun WelcomeScreen(language: String, onNavigate: (Screen) -> Unit, onLanguage: (String) -> Unit) {
    var logoVisible by remember { mutableStateOf(false) }
    val logoScale by animateFloatAsState(
        targetValue = if (logoVisible) 1f else 0.84f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 170f),
        label = "welcome-logo-scale"
    )
    LaunchedEffect(Unit) { logoVisible = true }
    // Slow breathing copper halo behind the brand mark.
    val glowPulse by rememberInfiniteTransition(label = "welcome-glow").animateFloat(
        initialValue = 0.13f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "welcome-glow-alpha"
    )
    val circle = androidx.compose.foundation.shape.CircleShape
    val slides = listOf(
        Triple(SouqIcons.Store, uiText(language, "تسوّق من متاجر موثوقة", "Shop from trusted stores", "لە فرۆشگای متمانەپێکراو بکڕە"), uiText(language, "اكتشف منتجات من تجار حول العالم بأسعار واضحة.", "Discover products from sellers around the world.", "بەرهەم لە فرۆشیارانی هەموو جیهان بدۆزەرەوە.")),
        Triple(SouqIcons.Chat, uiText(language, "تواصل مباشرة مع التاجر", "Chat directly with sellers", "راستەوخۆ لەگەڵ فرۆشیار قسە بکە"), uiText(language, "اسأل عن أي تفصيل قبل أن تشتري.", "Ask anything before you buy.", "پێش کڕین هەر پرسیارێک بکە.")),
        Triple(SouqIcons.Reels, uiText(language, "شاهد وشارك", "Watch and share", "ببینە و هاوبەش بکە"), uiText(language, "فيديوهات قصيرة ومجتمع نشط حول ما تحب.", "Short videos and a lively community around what you love.", "ڤیدیۆی کورت و کۆمەڵگایەکی چالاک."))
    )
    val pagerState = rememberPagerState(pageCount = { slides.size })
    LaunchedEffect(pagerState.currentPage) {
        delay(3800)
        pagerState.animateScrollToPage((pagerState.currentPage + 1) % slides.size)
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF05241F), SouqPalette.PetrolDeep, SouqPalette.Petrol, SouqPalette.PetrolSoft)))) {
        // Decorative field: copper discs, thin rings and a diagonal sheen.
        Box(Modifier.align(Alignment.TopEnd).offset(x = 70.dp, y = (-50).dp).size(240.dp).background(SouqPalette.Copper.copy(alpha = 0.20f), circle))
        Box(Modifier.align(Alignment.BottomStart).offset(x = (-60).dp, y = 60.dp).size(200.dp).background(Color.White.copy(alpha = 0.06f), circle))
        Box(Modifier.align(Alignment.TopStart).offset(x = (-36).dp, y = 150.dp).size(84.dp).border(2.dp, SouqPalette.Copper.copy(alpha = 0.30f), circle))
        Box(Modifier.align(Alignment.BottomEnd).offset(x = 30.dp, y = (-130).dp).size(56.dp).border(2.dp, Color.White.copy(alpha = 0.25f), circle))
        Box(
            Modifier.matchParentSize().graphicsLayer { rotationZ = -18f }
                .background(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.05f), Color.Transparent)))
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                listOf("ar" to "العربية", "en" to "EN", "ku" to "کوردی").forEach { (code, label) ->
                    Box(
                        Modifier.padding(start = 6.dp).clip(RoundedCornerShape(50))
                            .background(if (language == code) SouqPalette.Copper else Color.White.copy(alpha = 0.10f))
                            .border(1.dp, if (language == code) Color.Transparent else Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                            .clickable { onLanguage(code) }.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) { Text(label, color = if (language == code) SouqPalette.PetrolDeep else Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(238.dp).background(SouqPalette.Copper.copy(alpha = glowPulse), circle))
                Box(Modifier.size(208.dp).border(1.5.dp, SouqPalette.Copper.copy(alpha = 0.45f), circle))
                SouqBrandMark(
                    modifier = Modifier
                        .size(190.dp)
                        .graphicsLayer(scaleX = logoScale, scaleY = logoScale, alpha = logoScale),
                    animated = true
                )
            }
            Spacer(Modifier.height(6.dp))
            Text("GLOBAL SOUQ", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = 1.15.sp)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(64.dp).height(3.dp).background(SouqPalette.Copper, RoundedCornerShape(8.dp)))
            androidx.compose.foundation.pager.HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth().weight(1f)) { page ->
                val (slideIcon, slideTitle, slideText) = slides[page]
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(104.dp).background(Color.White.copy(alpha = 0.10f), circle)
                            .border(1.dp, Color.White.copy(alpha = 0.18f), circle),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(76.dp).background(Brush.linearGradient(listOf(SouqPalette.Copper, Color(0xFFF2CC7B))), circle), contentAlignment = Alignment.Center) {
                            Icon(slideIcon, contentDescription = null, tint = SouqPalette.PetrolDeep, modifier = Modifier.size(38.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(slideTitle, style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(slideText, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.8f), lineHeight = 26.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(slides.size) { index ->
                    val selected = pagerState.currentPage == index
                    Box(Modifier.padding(horizontal = 3.dp).height(8.dp).width(if (selected) 26.dp else 8.dp).background(if (selected) SouqPalette.Copper else Color.White.copy(alpha = 0.35f), RoundedCornerShape(50)))
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "GLOBAL SOUQ  ·  v${BuildConfig.VERSION_NAME}",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Gold gradient CTA with a light band along its top edge.
                Box(
                    Modifier.fillMaxWidth().height(56.dp)
                        .graphicsLayer { shadowElevation = 18f; shape = RoundedCornerShape(18.dp); clip = true }
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(SouqPalette.Copper, Color(0xFFF2CC7B))))
                        .clickable { onNavigate(Screen.LOGIN) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(24.dp).align(Alignment.TopCenter)
                            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent)))
                    )
                    Text(uiText(language, "تسجيل الدخول", "Sign in", "چوونەژوورەوە"), color = SouqPalette.PetrolDeep, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                }
                OutlinedButton(
                    onClick = { onNavigate(Screen.REGISTER) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text(uiText(language, "إنشاء حساب جديد", "Create account", "هەژمار دروست بکە"), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

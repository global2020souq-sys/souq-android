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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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

/**
 * Welcome screen — the night-violet brand look:
 * a deep starlit gradient, the glowing brand mark, the name, the tagline
 * "عالم جديد بين يديك", a three-slide pager with dots, one violet CTA
 * ("ابدأ الآن") and a quiet "تخطي" link, like the approved design.
 */
@Composable
internal fun WelcomeScreen(language: String, onNavigate: (Screen) -> Unit, onLanguage: (String) -> Unit) {
    var logoVisible by remember { mutableStateOf(false) }
    val logoScale by animateFloatAsState(
        targetValue = if (logoVisible) 1f else 0.84f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 170f),
        label = "welcome-logo-scale"
    )
    LaunchedEffect(Unit) { logoVisible = true }
    // Slow breathing violet halo behind the brand mark.
    val glowPulse by rememberInfiniteTransition(label = "welcome-glow").animateFloat(
        initialValue = 0.13f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "welcome-glow-alpha"
    )
    val circle = androidx.compose.foundation.shape.CircleShape
    val taglineTitle = uiText(language, "عالم جديد بين يديك", "A new world in your hands", "جیهانێکی نوێ لە دەستدا")
    val taglineChips = listOf(
        uiText(language, "اكتشف", "Discover", "دۆزینەوە"),
        uiText(language, "تواصل", "Connect", "پەیوەندی"),
        uiText(language, "استمع", "Enjoy", "بەهرەوەرگرتن")
    )
    val slides = listOf(
        Triple(SouqIcons.Store, uiText(language, "تسوّق من متاجر موثوقة", "Shop from trusted stores", "لە فرۆشگای متمانەپێکراو بکڕە"), uiText(language, "اكتشف منتجات من تجار حول العالم بأسعار واضحة.", "Discover products from sellers around the world.", "بەرهەم لە فرۆشیارانی هەموو جیهان بدۆزەرەوە.")),
        Triple(SouqIcons.Chat, uiText(language, "تواصل مباشرة مع التاجر", "Chat directly with sellers", "راستەوخۆ لەگەڵ فرۆشیار قسە بکە"), uiText(language, "اسأل عن أي تفصيل قبل أن تشتري.", "Ask anything before you buy.", "پێش کڕین هەر پرسیارێک بکە.")),
        Triple(SouqIcons.Search, uiText(language, "كل ما تبحث عنه", "Everything you need", "هەموو ئەوەی دەتەوێت"), uiText(language, "قطع صيانة، جوالات، لابتوبات وأكثر.", "Repair parts, phones, laptops and more.", "پارچەی چاککردنەوە، مۆبایل، لابتۆپ و زیاتر."))
    )
    val pagerState = rememberPagerState(pageCount = { slides.size })
    LaunchedEffect(pagerState.currentPage) {
        delay(3800)
        pagerState.animateScrollToPage((pagerState.currentPage + 1) % slides.size)
    }
    // Night-violet gradient: near-black at the top easing into deep violet, like the approved art.
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D0718), Color(0xFF160D33), Color(0xFF241B54), Color(0xFF3B2A75))))) {
        // Starfield: small quiet lights scattered near the top.
        listOf(
            Triple(0.12f, 0.10f, 2.6f), Triple(0.30f, 0.06f, 1.8f), Triple(0.52f, 0.13f, 2.2f),
            Triple(0.72f, 0.07f, 1.6f), Triple(0.88f, 0.15f, 2.8f), Triple(0.20f, 0.20f, 1.5f),
            Triple(0.65f, 0.22f, 1.9f), Triple(0.42f, 0.26f, 1.4f), Triple(0.82f, 0.30f, 1.7f)
        ).forEach { (xFraction, yFraction, starSize) ->
            Box(
                Modifier.offset(x = (xFraction * 390).dp, y = (yFraction * 800).dp)
                    .size(starSize.dp).background(Color.White.copy(alpha = 0.55f), circle)
            )
        }
        // Decorative field: violet discs, thin rings and a diagonal sheen.
        Box(Modifier.align(Alignment.TopEnd).offset(x = 70.dp, y = (-50).dp).size(240.dp).background(SouqPalette.Copper.copy(alpha = 0.16f), circle))
        Box(Modifier.align(Alignment.BottomStart).offset(x = (-60).dp, y = 60.dp).size(200.dp).background(Color.White.copy(alpha = 0.05f), circle))
        Box(Modifier.align(Alignment.TopStart).offset(x = (-36).dp, y = 150.dp).size(84.dp).border(2.dp, SouqPalette.Copper.copy(alpha = 0.28f), circle))
        Box(Modifier.align(Alignment.BottomEnd).offset(x = 30.dp, y = (-130).dp).size(56.dp).border(2.dp, Color.White.copy(alpha = 0.22f), circle))
        Box(
            Modifier.matchParentSize().graphicsLayer { rotationZ = -18f }
                .background(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.04f), Color.Transparent)))
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                SouqLanguages.all.map { it.code to it.label }.forEach { (code, label) ->
                    Box(
                        Modifier.padding(start = 6.dp).clip(RoundedCornerShape(50))
                            .background(if (language == code) SouqPalette.Copper else Color.White.copy(alpha = 0.10f))
                            .border(1.dp, if (language == code) Color.Transparent else Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                            .clickable { onLanguage(code) }.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) { Text(label, color = if (language == code) SouqPalette.PetrolDeep else Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(226.dp).background(SouqPalette.Copper.copy(alpha = glowPulse), circle))
                Box(Modifier.size(196.dp).border(1.5.dp, SouqPalette.Copper.copy(alpha = 0.45f), circle))
                SouqBrandMark(
                    modifier = Modifier
                        .size(178.dp)
                        .graphicsLayer(scaleX = logoScale, scaleY = logoScale, alpha = logoScale),
                    animated = true
                )
            }
            Spacer(Modifier.height(4.dp))
            Text("GLOBAL SOUQ", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = 1.15.sp)
            Spacer(Modifier.height(10.dp))
            Text(taglineTitle, style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                taglineChips.forEachIndexed { index, chip ->
                    if (index > 0) Box(Modifier.size(4.dp).background(SouqPalette.Copper, circle))
                    Text(chip, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                }
            }
            androidx.compose.foundation.pager.HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth().weight(1f)) { page ->
                val (slideIcon, slideTitle, slideText) = slides[page]
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(96.dp).background(Color.White.copy(alpha = 0.10f), circle)
                            .border(1.dp, Color.White.copy(alpha = 0.18f), circle),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(70.dp).background(Brush.linearGradient(listOf(Color(0xFFA78BFA), SouqPalette.Copper, Color(0xFF6D28D9))), circle), contentAlignment = Alignment.Center) {
                            Icon(slideIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(slideTitle, style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text(slideText, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f), lineHeight = 24.sp, textAlign = TextAlign.Center)
                }
            }
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(slides.size) { index ->
                    val selected = pagerState.currentPage == index
                    Box(Modifier.padding(horizontal = 3.dp).height(8.dp).width(if (selected) 26.dp else 8.dp).background(if (selected) SouqPalette.Copper else Color.White.copy(alpha = 0.35f), RoundedCornerShape(50)))
                }
            }
            Spacer(Modifier.height(18.dp))
            // Violet gradient CTA with a light band along its top edge.
            Box(
                Modifier.fillMaxWidth().height(56.dp)
                    .graphicsLayer { shadowElevation = 18f; shape = RoundedCornerShape(28.dp); clip = true }
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFA78BFA), SouqPalette.Copper, Color(0xFF6D28D9))))
                    .clickable { onNavigate(Screen.LOGIN) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.fillMaxWidth().height(24.dp).align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent)))
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(uiText(language, "ابدأ الآن", "Get started", "ئێستا دەستپێبکە"), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { onNavigate(Screen.REGISTER) }) {
                Text(
                    uiText(language, "تخطي", "Skip", "پەڕاندن"),
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "GLOBAL SOUQ  ·  v${BuildConfig.VERSION_NAME}",
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

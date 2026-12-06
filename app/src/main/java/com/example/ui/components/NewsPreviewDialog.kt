package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.rememberTactileHaptics

@Composable
fun NewsPreviewDialog(
    headline: MarketHeadline,
    symbolLabel: String,
    language: AppLanguage,
    onFetchRichExcerpt: suspend (MarketHeadline) -> String,
    onOpenFullArticle: (String) -> Unit,
    onDismiss: () -> Unit,
    onResolveDirectUrl: (suspend (MarketHeadline) -> String)? = null,
    onAnalyzeInResearch: ((MarketHeadline) -> Unit)? = null
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    var quotedExcerpt by remember(headline.id) { mutableStateOf(headline.excerpt) }
    var directArticleUrl by remember(headline.id) { mutableStateOf(headline.url) }
    var isFetchingQuote by remember(headline.id) { mutableStateOf(headline.url.startsWith("http")) }

    LaunchedEffect(headline.id) {
        if (headline.url.startsWith("http")) {
            isFetchingQuote = true
            if (onResolveDirectUrl != null && headline.url.contains("news.google.com", ignoreCase = true)) {
                val resolved = runCatching { onResolveDirectUrl(headline) }.getOrNull()
                if (!resolved.isNullOrBlank() && com.example.data.isDirectArticleUrl(resolved)) {
                    directArticleUrl = resolved
                }
            }
            val rich = runCatching { onFetchRichExcerpt(headline.copy(url = directArticleUrl)) }.getOrNull()
            if (!rich.isNullOrBlank() && rich.length > quotedExcerpt.length) {
                quotedExcerpt = rich
            }
            isFetchingQuote = false
        }
    }

    val (pillBg, pillInk, sentimentText) = when (headline.sentiment) {
        NewsSentiment.BULLISH -> Triple(tpColors.greenSoft, tpColors.greenText, "Bullish")
        NewsSentiment.BEARISH -> Triple(tpColors.redSoft, tpColors.redText, "Bearish")
        NewsSentiment.NEUTRAL -> Triple(tpColors.blueSoft, tpColors.blueOnSoft, if (isId) "Netral" else "Neutral")
    }
    val pillLabel = if (symbolLabel.isNotBlank()) "$sentimentText • $symbolLabel" else sentimentText
    val sourceName = headline.source.ifBlank { if (isId) "Sumber Berita" else "News Source" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Ios3DCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .testTag("news_preview_dialog"),
            cornerRadius = ConcentricTokens.SheetRadius,
            elevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = pillInk
                            )
                        )
                    }

                    LiquidGlassChromeSurface(
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("news_preview_close_icon"),
                        shape = CircleShape,
                        cornerRadius = 24.dp,
                        elevation = 6.dp,
                        onClick = {
                            haptics.tap()
                            onDismiss()
                        }
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = if (isId) "Tutup" else "Close",
                                tint = tpColors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        NewsThumbnailImage(
                            imageUrl = headline.imageUrl,
                            relatedSymbol = headline.relatedSymbol.ifBlank { symbolLabel },
                            topic = headline.topic,
                            width = 64.dp,
                            height = 64.dp,
                            cornerRadius = 15.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headline.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary,
                                    lineHeight = 23.sp
                                )
                            )

                            Spacer(Modifier.height(6.dp))

                            val meta = listOfNotNull(
                                sourceName.takeIf { it.isNotBlank() },
                                headline.publishedTimeLabel.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = tpColors.textMuted
                                    )
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    if (headline.priceImpactNote.isNotBlank()) {
                        Ios3DSubTile(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = ConcentricTokens.TileRadius,
                            containerColor = tpColors.blueSoft.copy(alpha = 0.5f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (isId) "Konteks Pergerakan Harga:" else "Price Movement Context:",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueAccent
                                    )
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = headline.priceImpactNote,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = tpColors.textPrimary,
                                        lineHeight = 20.sp
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FormatQuote,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isId) "Kutipan Preview Berita" else "Article Excerpt Preview",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textMuted
                            )
                        )
                        if (isFetchingQuote) {
                            Spacer(Modifier.width(4.dp))
                            AppleShimmerPill(
                                width = 44.dp,
                                height = 10.dp
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    val displayQuote = quotedExcerpt.ifBlank {
                        if (isId) {
                            "Cuplikan artikel lengkap tersedia langsung pada tautan sumber berita $sourceName di bawah ini."
                        } else {
                            "Read the full article directly on $sourceName using the link below."
                        }
                    }

                    if (isFetchingQuote && quotedExcerpt.isBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppleSkeletonBlock(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp),
                                cornerRadius = 7.dp
                            )
                            AppleSkeletonBlock(
                                modifier = Modifier
                                    .fillMaxWidth(0.88f)
                                    .height(14.dp),
                                cornerRadius = 7.dp
                            )
                            AppleSkeletonBlock(
                                modifier = Modifier
                                    .fillMaxWidth(0.64f)
                                    .height(14.dp),
                                cornerRadius = 7.dp
                            )
                        }
                    } else {
                        Text(
                            text = displayQuote,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = tpColors.textSecondary,
                                lineHeight = 22.sp
                            )
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (onAnalyzeInResearch != null) {
                    Button(
                        onClick = {
                            haptics.tap()
                            val enriched = headline.copy(
                                url = directArticleUrl,
                                excerpt = quotedExcerpt.ifBlank { headline.excerpt }
                            )
                            onDismiss()
                            onAnalyzeInResearch(enriched)
                        },
                        shape = RoundedCornerShape(ConcentricTokens.TileRadius),
                        colors = ButtonDefaults.buttonColors(containerColor = tpColors.blueAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("news_analyze_in_research_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isId) "Ringkas & Analisis di Riset AI" else "Summarize & Analyze in Research",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                if (directArticleUrl.startsWith("http")) {
                    Ios3DSubTile(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("news_open_article_button"),
                        cornerRadius = ConcentricTokens.TileRadius,
                        onClick = {
                            haptics.tap()
                            onOpenFullArticle(directArticleUrl)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isId) "Buka Artikel Lengkap di $sourceName" else "Read Full Article on $sourceName",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueAccent
                                ),
                                maxLines = 2
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            haptics.tap()
                            onDismiss()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tpColors.blueAccent),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("news_preview_dismiss_button")
                    ) {
                        Text(
                            text = if (isId) "Tutup" else "Close",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui.components

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ChartTimeframe
import com.example.data.ResolvedAsset
import com.example.domain.Candle
import com.example.domain.TechnicalAnalysisResult
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseColors
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.rememberTactileHaptics
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 2-Stage Anti-Scroll-Jump Chart Section with pure AMOLED Dark Mode support
 * (including dark TradingView embed & high-contrast spring-physics NativeTechnicalGaugeCard).
 */
@Composable
fun AssetChartSection(
    asset: ResolvedAsset,
    candles: List<Candle>,
    lastPrice: Double?,
    changePercent: Double?,
    selectedTimeframe: ChartTimeframe,
    isLoadingChart: Boolean,
    isTradingViewExpanded: Boolean,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onSetTradingViewExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    analysis: TechnicalAnalysisResult? = null,
    fillMaxHeight: Boolean = false,
    isCandlestickStyle: Boolean = true,
    onToggleChartStyle: ((Boolean) -> Unit)? = null,
    onRefreshSchedule: (() -> Unit)? = null,
    priceScale: Int = 100,
    chartDrawings: List<com.example.data.ChartDrawingObject> = emptyList(),
    onSaveChartDrawing: ((com.example.data.ChartDrawingType, Long, Double, Long, Double) -> Unit)? = null,
    onClearChartDrawings: (() -> Unit)? = null
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors

    if (!isTradingViewExpanded) {
        CandlestickChartErrorBoundary(
            asset = asset,
            candles = candles,
            lastPrice = lastPrice,
            changePercent = changePercent,
            selectedTimeframe = selectedTimeframe,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            language = language,
            onRetryResetChart = { onSelectTimeframe(selectedTimeframe) },
            onSwitchSafeLineMode = onToggleChartStyle?.let { toggle -> { toggle(false) } },
            fillMaxHeight = fillMaxHeight,
            priceScale = priceScale,
            modifier = modifier
        ) {
            NativeCandlestickChart(
                asset = asset,
                candles = candles,
                lastPrice = lastPrice,
                changePercent = changePercent,
                selectedTimeframe = selectedTimeframe,
                isLoading = isLoadingChart,
                currency = currency,
                usdToIdrRate = usdToIdrRate,
                language = language,
                onSelectTimeframe = onSelectTimeframe,
                onExpandTradingView = {
                    haptics.bounceImpact()
                    onSetTradingViewExpanded(true)
                },
                modifier = if (fillMaxHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                fillMaxHeight = fillMaxHeight,
                isCandlestickStyle = isCandlestickStyle,
                onToggleChartStyle = onToggleChartStyle,
                onRefreshSchedule = onRefreshSchedule,
                priceScale = priceScale,
                chartDrawings = chartDrawings,
                onSaveChartDrawing = onSaveChartDrawing,
                onClearChartDrawings = onClearChartDrawings
            )
        }
    } else if (fillMaxHeight) {
        Ios3DCard(
            modifier = modifier.fillMaxSize(),
            cornerRadius = ConcentricTokens.CardRadius,
            elevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 10.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "TradingView Live",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = asset.tvSymbol,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    LiquidGlassChromeSurface(
                        modifier = Modifier.testTag("collapse_tradingview_button"),
                        shape = RoundedCornerShape(50),
                        cornerRadius = 50.dp,
                        elevation = 6.dp,
                        tintColor = tpColors.blueAccent,
                        onClick = {
                            haptics.bounceImpact()
                            onSetTradingViewExpanded(false)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloseFullscreen,
                                contentDescription = null,
                                tint = tpColors.blueOnSoft,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (language == AppLanguage.ID) "Ringkas" else "Compact",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueOnSoft,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                TradingViewDirectEmbedWebView(
                    embedUrl = buildTradingViewEmbedUrl(asset.tvSymbol, selectedTimeframe, language, tpColors.isDark),
                    isDark = tpColors.isDark,
                    language = language,
                    onFallbackCompact = {
                        haptics.tap()
                        onSetTradingViewExpanded(false)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                )
            }
        }
    } else {
        // Stage 2 Expanded View: Clean full-width TradingView Live Chart ONLY (Gauge lives inside Technical tab)
        Ios3DCard(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = ConcentricTokens.HeroRadius,
            elevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TradingView Live",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = asset.tvSymbol,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    LiquidGlassChromeSurface(
                        modifier = Modifier.testTag("collapse_tradingview_button"),
                        shape = RoundedCornerShape(50),
                        cornerRadius = 50.dp,
                        elevation = 6.dp,
                        tintColor = tpColors.blueAccent,
                        onClick = {
                            haptics.bounceImpact()
                            onSetTradingViewExpanded(false)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloseFullscreen,
                                contentDescription = null,
                                tint = tpColors.blueOnSoft,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (language == AppLanguage.ID) "Ringkas" else "Compact",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueOnSoft,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                TradingViewDirectEmbedWebView(
                    embedUrl = buildTradingViewEmbedUrl(asset.tvSymbol, selectedTimeframe, language, tpColors.isDark),
                    isDark = tpColors.isDark,
                    language = language,
                    onFallbackCompact = {
                        haptics.tap()
                        onSetTradingViewExpanded(false)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(430.dp)
                        .padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TradingViewDirectEmbedWebView(
    embedUrl: String,
    isDark: Boolean,
    language: AppLanguage,
    onFallbackCompact: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    var isLoading by remember(embedUrl) { mutableStateOf(true) }
    var hasLoadError by remember(embedUrl) { mutableStateOf(false) }
    val isId = language == AppLanguage.ID

    Box(
        modifier = modifier.background(if (isDark) Color.Black else Color(0xFFF8F9FC)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                try {
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(if (isDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                        isFocusable = true
                        isFocusableInTouchMode = false
                        isHorizontalScrollBarEnabled = false
                        isVerticalScrollBarEnabled = false
                        overScrollMode = android.view.View.OVER_SCROLL_NEVER

                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        // Match exact composable container CSS width (avoids 980px desktop zoom/clipping)
                        settings.loadWithOverviewMode = false
                        settings.useWideViewPort = false
                        settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase()
                                return scheme != "https"
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                view?.evaluateJavascript(
                                    "(function(){try{document.documentElement.style.width='100%';document.documentElement.style.height='100%';document.body.style.width='100%';document.body.style.height='100%';document.body.style.margin='0';document.body.style.padding='0';document.body.style.overflow='hidden';window.dispatchEvent(new Event('resize'));}catch(e){}})();",
                                    null
                                )
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    hasLoadError = true
                                }
                            }
                        }

                        tag = embedUrl
                        loadUrl(embedUrl)
                    }
                } catch (_: Throwable) {
                    isLoading = false
                    hasLoadError = true
                    android.view.View(context)
                }
            },
            update = { view ->
                val webView = view as? WebView ?: return@AndroidView
                webView.setBackgroundColor(if (isDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                if (webView.tag != embedUrl) {
                    webView.tag = embedUrl
                    isLoading = true
                    hasLoadError = false
                    webView.loadUrl(embedUrl)
                }
            },
            onRelease = { view ->
                (view as? WebView)?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    clearHistory()
                    removeAllViews()
                    destroy()
                }
            }
        )

        if (isLoading && !hasLoadError) {
            AppleChartSkeletonBox(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                cornerRadius = ConcentricTokens.WellRadius
            )
        }

        if (hasLoadError) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = if (isId) {
                        "Grafik TradingView memerlukan koneksi internet aktif."
                    } else {
                        "TradingView chart requires an active internet connection."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted)
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(tpColors.blueSoft)
                        .clickable { onFallbackCompact() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isId) "Gunakan Grafik Native" else "Use Native Chart",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueOnSoft
                        )
                    )
                }
            }
        }
    }
}

private fun resolveEmbeddableTvSymbol(rawTvSymbol: String): String {
    val clean = rawTvSymbol.trim().replace("\"", "").replace("'", "").uppercase()
    return when (clean) {
        "NASDAQ:NDX", "TVC:NDX", "NDX", "NASDAQ:IXIC", "TVC:IXIC", "IXIC" -> "FOREXCOM:NSXUSD"
        "SP:SPX", "TVC:SPX", "SPX" -> "FOREXCOM:SPX500"
        "DJ:DJI", "TVC:DJI", "DJI" -> "FOREXCOM:DJI"
        "COMEX:GC1!", "GC1!" -> "OANDA:XAUUSD"
        "NYMEX:CL1!", "CL1!" -> "TVC:USOIL"
        "COMEX:HG1!", "HG1!" -> "OANDA:XCUUSD"
        "NYMEX:NG1!", "NG1!" -> "OANDA:NATGASUSD"
        else -> rawTvSymbol.trim().replace("\"", "").replace("'", "")
    }
}

private fun buildTradingViewEmbedUrl(
    tvSymbol: String,
    timeframe: ChartTimeframe,
    language: AppLanguage,
    isDark: Boolean
): String {
    val embeddableSym = resolveEmbeddableTvSymbol(tvSymbol)
    val encodedSym = URLEncoder.encode(embeddableSym, "UTF-8")
    val locale = if (language == AppLanguage.ID) "id_ID" else "en"
    val themeParam = if (isDark) "dark" else "light"
    val toolbarBg = if (isDark) "0c0c0e" else "f4f6fa"
    val tvInterval = when (timeframe) {
        ChartTimeframe.D1 -> "15"
        ChartTimeframe.W1 -> "60"
        ChartTimeframe.M1 -> "D"
        ChartTimeframe.M6 -> "D"
        ChartTimeframe.Y1 -> "W"
        ChartTimeframe.ALL -> "M"
    }
    return "https://s.tradingview.com/widgetembed/?frameElementId=tv_live_chart" +
        "&symbol=$encodedSym" +
        "&interval=$tvInterval" +
        "&autosize=1" +
        "&width=100%25" +
        "&height=100%25" +
        "&hidesidetoolbar=1" +
        "&symboledit=0" +
        "&saveimage=0" +
        "&toolbarbg=$toolbarBg" +
        "&studies=%5B%5D" +
        "&theme=$themeParam" +
        "&style=1" +
        "&timezone=Asia%2FJakarta" +
        "&withdateranges=1" +
        "&studies_overrides=%7B%7D" +
        "&overrides=%7B%7D" +
        "&enabled_features=%5B%5D" +
        "&disabled_features=%5B%5D" +
        "&locale=$locale"
}

private data class TechnicalGaugeSummary(
    val sellCount: Int,
    val neutralCount: Int,
    val buyCount: Int,
    val targetScore: Int,
    val normalizedPosition: Float,
    val verdictId: String,
    val verdictEn: String,
    val verdictColor: Color,
    val verdictBg: Color
) {
    val totalSignals: Int get() = (sellCount + neutralCount + buyCount).coerceAtLeast(1)
}

private fun computeGaugeSummary(
    analysis: TechnicalAnalysisResult,
    tpColors: TradePulseColors
): TechnicalGaugeSummary {
    val ind = analysis.indicators
    val price = analysis.lastPrice
    var buy = 0
    var sell = 0
    var neutral = 0

    // A. Moving Averages & Trend Structure (7 signals)
    if (price > ind.ema9 * 1.001) buy++ else if (price < ind.ema9 * 0.999) sell++ else neutral++
    if (price > ind.ema20 * 1.002) buy++ else if (price < ind.ema20 * 0.998) sell++ else neutral++
    if (price > ind.ema50 * 1.003) buy++ else if (price < ind.ema50 * 0.997) sell++ else neutral++
    if (price > ind.sma125 * 1.004) buy++ else if (price < ind.sma125 * 0.996) sell++ else neutral++
    if (price > ind.sma200 * 1.005) buy++ else if (price < ind.sma200 * 0.995) sell++ else neutral++
    if (ind.ema20 > ind.ema50 * 1.002) buy++ else if (ind.ema20 < ind.ema50 * 0.998) sell++ else neutral++
    when {
        ind.goldenCross -> buy++
        ind.deathCross -> sell++
        else -> neutral++
    }

    // B. Volume & Institutional Flow (3 signals: VWAP, OBV, MFI-14)
    if (price > ind.vwap * 1.0015) buy++ else if (price < ind.vwap * 0.9985) sell++ else neutral++
    if (ind.obvRising) buy++ else sell++
    when {
        ind.mfi14 in 53.0..78.0 || ind.mfi14 < 24.0 -> buy++
        ind.mfi14 > 82.0 || ind.mfi14 in 24.0..46.0 -> sell++
        else -> neutral++
    }

    // C. Momentum & Oscillators (6 signals: RSI+Divergence, MACD, Stochastic, CCI-20, Williams %R, ADX +DI/-DI)
    when {
        ind.bullishDivergence -> buy++
        ind.bearishDivergence -> sell++
        ind.rsi14 in 48.0..68.0 || ind.rsi14 < 30.0 -> buy++
        ind.rsi14 > 75.0 || ind.rsi14 < 42.0 -> sell++
        else -> neutral++
    }
    when {
        ind.macdLine > ind.macdSignal && ind.macdHistogram >= 0.0 -> buy++
        ind.macdLine < ind.macdSignal && ind.macdHistogram < 0.0 -> sell++
        ind.macdHistogram > 0.0 -> buy++
        ind.macdHistogram < 0.0 -> sell++
        else -> neutral++
    }
    when {
        ind.stochK > ind.stochD && ind.stochK < 82.0 -> buy++
        ind.stochK < ind.stochD && ind.stochK > 18.0 -> sell++
        else -> neutral++
    }
    when {
        ind.cci20 in 35.0..180.0 || ind.cci20 < -130.0 -> buy++
        ind.cci20 in -130.0..-35.0 || ind.cci20 > 180.0 -> sell++
        else -> neutral++
    }
    when {
        ind.williamsR14 in -48.0..-15.0 || ind.williamsR14 < -85.0 -> buy++
        ind.williamsR14 in -85.0..-52.0 || ind.williamsR14 > -10.0 -> sell++
        else -> neutral++
    }
    when {
        ind.plusDI > ind.minusDI * 1.06 && ind.adx14 >= 18.0 -> buy++
        ind.minusDI > ind.plusDI * 1.06 && ind.adx14 >= 18.0 -> sell++
        else -> neutral++
    }

    // D. Volatility & Pattern Structure (2 signals: Bollinger %B + Candlestick/Chart Pattern Bias)
    when {
        ind.validBreakout || (price > ind.bbMiddle * 1.002 && ind.bbPercentB <= 0.92) -> buy++
        price < ind.bbMiddle * 0.998 && ind.bbPercentB >= 0.08 -> sell++
        else -> neutral++
    }
    when (ind.patternBias) {
        com.example.domain.PatternBias.BULLISH -> buy++
        com.example.domain.PatternBias.BEARISH -> sell++
        com.example.domain.PatternBias.NEUTRAL -> neutral++
    }

    val total = (buy + sell + neutral).coerceAtLeast(1)
    // 1. 18-Indicator Vote Score (0..100)
    val voteScore = (((buy - sell).toDouble() / total.toDouble() + 1.0) * 50.0).coerceIn(5.0, 95.0)

    // 2. Continuous Oscillator & Trend Magnitude Score (0..100)
    val safeAtr = ind.atr14.takeIf { it.isFinite() && it > 0.0 } ?: (price * 0.012).coerceAtLeast(1e-4)
    val rsiScore = when {
        ind.rsi14 > 76.0 -> (68.0 - (ind.rsi14 - 76.0) * 1.1).coerceIn(38.0, 68.0)
        ind.rsi14 < 26.0 -> (42.0 + (26.0 - ind.rsi14) * 0.9).coerceIn(42.0, 62.0)
        else -> (50.0 + (ind.rsi14 - 50.0) * 0.95).coerceIn(15.0, 85.0)
    }
    val bbSpan = (ind.bbUpper - ind.bbLower).takeIf { it.isFinite() && it > 1e-6 } ?: (safeAtr * 2.5)
    val bbScore = (((price - ind.bbLower) / bbSpan) * 100.0).coerceIn(12.0, 88.0)
    val macdNorm = (ind.macdHistogram / safeAtr).coerceIn(-1.5, 1.5)
    val macdScore = (50.0 + macdNorm * 22.0).coerceIn(12.0, 88.0)
    val adxBoost = (1.0 + (ind.adx14.coerceIn(10.0, 50.0) - 20.0) / 60.0).coerceIn(0.8, 1.4)
    val emaSpreadNorm = ((ind.ema20 - ind.ema50) / safeAtr).coerceIn(-2.0, 2.0)
    val trendScore = (50.0 + emaSpreadNorm * 14.0 * adxBoost).coerceIn(10.0, 90.0)
    val flowScore = (0.55 * ind.mfi14.coerceIn(15.0, 85.0) + 0.45 * (50.0 + (ind.cci20 / 4.5)).coerceIn(15.0, 85.0))
    val continuousTechScore = (0.24 * rsiScore + 0.16 * bbScore + 0.22 * macdScore + 0.22 * trendScore + 0.16 * flowScore)

    // 3. 5-Pillar Engine + Asset Fear/Greed + 6-Stage Candlestick Closed-Loop Projection (0..100)
    val closedLoopForecastPct = analysis.candlestickForecast?.bullishProbabilityPct?.toDouble()
        ?: analysis.totalScore.toDouble()
    val trapPenalty = if (analysis.candlestickForecast?.trapAlert?.isTrapWarning == true) -4.5 else 0.0
    val engineComposite = (
        0.42 * analysis.totalScore.toDouble() +
            0.28 * analysis.assetFearAndGreed.score.toDouble() +
            0.30 * closedLoopForecastPct +
            trapPenalty
        ).coerceIn(8.0, 92.0)

    val compositeScore = (0.38 * voteScore + 0.27 * continuousTechScore + 0.35 * engineComposite)
        .let { kotlin.math.round(it).toInt().coerceIn(5, 95) }
    val pos = (compositeScore / 100f).coerceIn(0.05f, 0.95f)

    return when {
        compositeScore >= 72 -> TechnicalGaugeSummary(
            sell, neutral, buy, compositeScore, pos,
            "Beli Kuat", "Strong Buy", tpColors.greenText, tpColors.greenSoft
        )
        compositeScore >= 56 -> TechnicalGaugeSummary(
            sell, neutral, buy, compositeScore, pos,
            "Beli", "Buy", tpColors.greenText, tpColors.greenSoft
        )
        compositeScore >= 44 -> TechnicalGaugeSummary(
            sell, neutral, buy, compositeScore, pos,
            "Netral", "Neutral", tpColors.amberText, tpColors.amberSoft
        )
        compositeScore >= 28 -> TechnicalGaugeSummary(
            sell, neutral, buy, compositeScore, pos,
            "Jual", "Sell", tpColors.redText, tpColors.redSoft
        )
        else -> TechnicalGaugeSummary(
            sell, neutral, buy, compositeScore, pos,
            "Jual Kuat", "Strong Sell", tpColors.redText, tpColors.redSoft
        )
    }
}

@Composable
fun NativeTechnicalGaugeCard(
    asset: ResolvedAsset,
    analysis: TechnicalAnalysisResult?,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val summary = remember(analysis, tpColors) {
        analysis?.let { computeGaugeSummary(it, tpColors) }
    }

    val prefersReducedMotion = rememberPrefersReducedMotion()
    val needleAnim = remember(asset.tvSymbol) {
        Animatable(
            if (prefersReducedMotion) (summary?.normalizedPosition ?: 0.50f) else 0.02f
        )
    }
    val verdictScale = remember(asset.tvSymbol) { Animatable(1f) }
    val dialScale = remember(asset.tvSymbol) { Animatable(1f) }
    var bounceTrigger by remember { mutableIntStateOf(0) }
    var lastHandledBounce by remember { mutableIntStateOf(0) }

    LaunchedEffect(summary?.normalizedPosition, bounceTrigger, prefersReducedMotion) {
        val target = summary?.normalizedPosition ?: return@LaunchedEffect
        val isUserTapBounce = bounceTrigger != lastHandledBounce
        lastHandledBounce = bounceTrigger

        if (prefersReducedMotion) {
            needleAnim.snapTo(target)
        } else if (isUserTapBounce) {
            val swingTarget = (if (target >= 0.5f) target - 0.18f else target + 0.18f)
                .coerceIn(0.04f, 0.96f)
            needleAnim.animateTo(
                targetValue = swingTarget,
                animationSpec = tween(durationMillis = 120)
            )
            needleAnim.animateTo(
                targetValue = target,
                initialVelocity = if (target >= 0.5f) 0.95f else -0.95f,
                animationSpec = spring(
                    dampingRatio = 0.45f,
                    stiffness = 145f
                )
            )
        } else {
            val delta = kotlin.math.abs(target - needleAnim.value)
            if (delta >= 0.005f) {
                needleAnim.animateTo(
                    targetValue = target,
                    initialVelocity = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = 95f
                    )
                )
            } else {
                needleAnim.snapTo(target)
            }
        }
    }

    LaunchedEffect(summary?.verdictEn, bounceTrigger, prefersReducedMotion) {
        if (summary == null) return@LaunchedEffect
        if (prefersReducedMotion) {
            verdictScale.snapTo(1f)
            dialScale.snapTo(1f)
        } else {
            verdictScale.snapTo(0.94f)
            dialScale.snapTo(0.94f)
            verdictScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = 300f
                )
            )
            dialScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.52f,
                    stiffness = 240f
                )
            )
        }
    }

    val animFraction = needleAnim.value.coerceIn(0.02f, 0.98f)
    val score100 = if (summary == null) {
        (animFraction * 100f).let { kotlin.math.round(it).toInt().coerceIn(0, 100) }
    } else if (kotlin.math.abs(animFraction - summary.normalizedPosition) < 0.012f) {
        summary.targetScore
    } else {
        kotlin.math.round(animFraction * 100f).toInt().coerceIn(0, 100)
    }
    val zoneInk = summary?.verdictColor ?: tpColors.blueAccent
    val zoneBg = summary?.verdictBg ?: tpColors.blueSoft

    AppleInsetGroupedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("technical_gauge_card")
            .clickable {
                haptics.bounceImpact()
                bounceTrigger++
            },
        ambientTint = summary?.verdictColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TechnicalCardLayoutTokens.CardOuterPadding),
            verticalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.CardSectionGap)
        ) {
            // Header synchronized with CandlestickForecastCard proportions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(TechnicalCardLayoutTokens.HeaderIconSize)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(zoneBg),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleGaugeIcon(
                            tint = zoneInk,
                            modifier = Modifier.size(TechnicalCardLayoutTokens.HeaderIconInnerSize)
                        )
                    }
                    Spacer(Modifier.width(TechnicalCardLayoutTokens.HeaderIconGap))
                    Column {
                        Text(
                            text = if (isId) "Gauge Teknikal Real-Time" else "Real-Time Technical Gauge",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "Indeks Momentum & 18 Sinyal Teknikal (${asset.symbol})"
                            } else {
                                "Momentum Index & 18 Technical Signals (${asset.symbol})"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontSize = 11.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (summary == null) {
                AppleSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                    cornerRadius = ConcentricTokens.TileRadius
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    repeat(3) {
                        AppleSkeletonBlock(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                            cornerRadius = ConcentricTokens.WellRadius
                        )
                    }
                }
            } else {
                val ind = analysis?.indicators
                val interpretationText = remember(summary.verdictEn, summary.buyCount, summary.sellCount, ind?.rsi14, isId) {
                    val rsiLabel = ind?.rsi14?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "--"
                    if (isId) {
                        when {
                            summary.normalizedPosition >= 0.72f ->
                                "Sinyal teknikal sangat kuat (${summary.buyCount} Beli vs ${summary.sellCount} Jual, RSI $rsiLabel) — tren naik mendominasi, cocok untuk akumulasi bertahap."
                            summary.normalizedPosition >= 0.56f ->
                                "Momentum teknikal positif (${summary.buyCount} Beli vs ${summary.sellCount} Jual, RSI $rsiLabel) — peluang beli terukur di dekat area support."
                            summary.normalizedPosition >= 0.44f ->
                                "Sinyal teknikal berimbang (${summary.buyCount} Beli, ${summary.neutralCount} Netral, ${summary.sellCount} Jual, RSI $rsiLabel) — tunggu konfirmasi breakout."
                            summary.normalizedPosition >= 0.28f ->
                                "Tekanan jual mulai dominan (${summary.sellCount} Jual vs ${summary.buyCount} Beli, RSI $rsiLabel) — perketat stop-loss dan jaga ukuran posisi."
                            else ->
                                "Tekanan jual sangat kuat (${summary.sellCount} Jual vs ${summary.buyCount} Beli, RSI $rsiLabel) — hindari tangkap pisau jatuh sebelum ada pantulan terkonfirmasi."
                        }
                    } else {
                        when {
                            summary.normalizedPosition >= 0.72f ->
                                "Strong bullish technical alignment (${summary.buyCount} Buy vs ${summary.sellCount} Sell, RSI $rsiLabel) — uptrend dominates, favoring gradual accumulation."
                            summary.normalizedPosition >= 0.56f ->
                                "Constructive technical momentum (${summary.buyCount} Buy vs ${summary.sellCount} Sell, RSI $rsiLabel) — measured entries favored near support."
                            summary.normalizedPosition >= 0.44f ->
                                "Balanced technical signals (${summary.buyCount} Buy, ${summary.neutralCount} Neutral, ${summary.sellCount} Sell, RSI $rsiLabel) — await breakout confirmation."
                            summary.normalizedPosition >= 0.28f ->
                                "Selling pressure dominates (${summary.sellCount} Sell vs ${summary.buyCount} Buy, RSI $rsiLabel) — tighten stops and manage position sizing."
                            else ->
                                "Heavy technical breakdown (${summary.sellCount} Sell vs ${summary.buyCount} Buy, RSI $rsiLabel) — prioritize capital protection until reversal confirms."
                        }
                    }
                }

                // Apple Health / Weather AQI Hero Meter (synchronized shell & padding with Candlestick Forecast)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TechnicalCardLayoutTokens.HeroTileCornerRadius))
                        .background(tpColors.subtleSurface)
                ) {
                    // Ambient zone mist glow (zero offscreen GPU blur pass)
                    Canvas(
                        modifier = Modifier.matchParentSize()
                    ) {
                        drawCircle(
                            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to zoneInk.copy(alpha = if (tpColors.isDark) 0.20f else 0.13f),
                                    0.55f to zoneInk.copy(alpha = if (tpColors.isDark) 0.06f else 0.04f),
                                    1.0f to Color.Transparent
                                ),
                                center = Offset(size.width * 0.80f, size.height * 0.28f),
                                radius = size.minDimension * 0.85f
                            ),
                            center = Offset(size.width * 0.80f, size.height * 0.28f),
                            radius = size.minDimension * 0.85f
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = TechnicalCardLayoutTokens.HeroTilePaddingH,
                                vertical = TechnicalCardLayoutTokens.HeroTilePaddingV
                            ),
                        verticalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.HeroInnerGap)
                    ) {
                        // Top Split Row: Big Score + Verdict Pill (Left) | 240° Apple Ring Dial (Right)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isId) {
                                        "SKOR KONSENSUS ${summary.totalSignals} INDIKATOR"
                                    } else {
                                        "${summary.totalSignals}-INDICATOR CONSENSUS SCORE"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        color = tpColors.textMuted
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Text(
                                        text = "$score100",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 40.sp,
                                            lineHeight = 42.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = zoneInk,
                                            letterSpacing = (-1.0).sp
                                        ),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "/100",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tpColors.textMuted
                                        ),
                                        modifier = Modifier.padding(bottom = 5.dp, start = 3.dp),
                                        maxLines = 1
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = verdictScale.value
                                            scaleY = verdictScale.value
                                        }
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(summary.verdictBg)
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (isId) summary.verdictId else summary.verdictEn,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = adaptive.constrainedBadgeSp(12f).sp,
                                            fontWeight = FontWeight.Bold,
                                            color = summary.verdictColor
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            // Precision 240° Apple Ring Dial
                            val trackColor = if (tpColors.isDark) Color(0xFF202533) else Color(0xFFE3E6F0)
                            val spectrumColors = listOf(
                                AppleRed,
                                Color(0xFFFF9500),
                                Color(0xFFFFCC00),
                                Color(0xFF52D87C),
                                AppleGreen
                            )
                            Canvas(
                                modifier = Modifier
                                    .size(TechnicalCardLayoutTokens.GaugeDialSize)
                                    .aspectRatio(1f)
                                    .graphicsLayer {
                                        scaleX = dialScale.value
                                        scaleY = dialScale.value
                                    }
                            ) {
                                val strokeW = 10.dp.toPx()
                                val pad = strokeW / 2f + 3.dp.toPx()
                                val arcDim = (size.minDimension - pad * 2f).coerceAtLeast(24f)
                                val topLeft = Offset((size.width - arcDim) / 2f, (size.height - arcDim) / 2f)
                                val arcSize = Size(arcDim, arcDim)
                                val startDeg = 150f
                                val totalSweep = 240f

                                // Track groove
                                drawArc(
                                    color = trackColor,
                                    startAngle = startDeg,
                                    sweepAngle = totalSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                )

                                // Multi-segment smooth color spectrum
                                val gap = 4.5f
                                val segSweep = (totalSweep - gap * 4f) / 5f
                                spectrumColors.forEachIndexed { idx, col ->
                                    val sAngle = startDeg + idx * (segSweep + gap)
                                    drawArc(
                                        color = col.copy(alpha = 0.30f),
                                        startAngle = sAngle,
                                        sweepAngle = segSweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                    )
                                }

                                // Active sweep fill in bright zone color
                                drawArc(
                                    color = zoneInk,
                                    startAngle = startDeg,
                                    sweepAngle = (totalSweep * animFraction).coerceAtLeast(4f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                )

                                // Glowing live thumb dot on ring
                                val angleDeg = startDeg + totalSweep * animFraction
                                val angleRad = angleDeg * PI / 180.0
                                val r = arcDim / 2f
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dotPt = Offset(
                                    x = cx + (r * cos(angleRad)).toFloat(),
                                    y = cy + (r * sin(angleRad)).toFloat()
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = strokeW * 0.62f,
                                    center = dotPt
                                )
                                drawCircle(
                                    color = zoneInk,
                                    radius = strokeW * 0.36f,
                                    center = dotPt
                                )
                            }
                        }

                        // Fixed-cadence 2-line Technical Interpretation Banner for consistent card height
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (tpColors.isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.72f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = interpretationText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tpColors.textPrimary
                                ),
                                minLines = 2,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Full-Width Apple Weather AQI–style Spectrum Linear Track
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            androidx.compose.foundation.layout.BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(18.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                val trackWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
                                    maxWidth.toPx()
                                }
                                val thumbSizePx = with(androidx.compose.ui.platform.LocalDensity.current) {
                                    16.dp.toPx()
                                }
                                val thumbX = ((trackWidthPx - thumbSizePx) * animFraction)
                                    .let { kotlin.math.round(it).toInt().coerceAtLeast(0) }

                                // Gradient Spectrum Pill
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(
                                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                                colors = listOf(
                                                    AppleRed,
                                                    Color(0xFFFF9500),
                                                    Color(0xFFFFCC00),
                                                    Color(0xFF69D887),
                                                    AppleGreen
                                                )
                                            )
                                        )
                                )

                                // Crisp Elevated Bead Indicator
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(thumbX, 0) }
                                        .size(16.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(zoneInk)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isId) "0 • Jual Kuat" else "0 • Strong Sell",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tpColors.redText
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = if (isId) "Beli Kuat • 100" else "Strong Buy • 100",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tpColors.greenText
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 3-Column Signal Breakdown (Jual | Netral | Beli) synchronized with Candlestick 3-column strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.BottomStripGap)
                ) {
                    GaugeCountTile(
                        label = if (isId) "Jual" else "Sell",
                        count = summary.sellCount,
                        totalCount = summary.totalSignals,
                        accentColor = tpColors.redText,
                        bgColor = tpColors.redSoft,
                        modifier = Modifier.weight(1f)
                    )
                    GaugeCountTile(
                        label = if (isId) "Netral" else "Neutral",
                        count = summary.neutralCount,
                        totalCount = summary.totalSignals,
                        accentColor = tpColors.amberText,
                        bgColor = tpColors.amberSoft,
                        modifier = Modifier.weight(1f)
                    )
                    GaugeCountTile(
                        label = if (isId) "Beli" else "Buy",
                        count = summary.buyCount,
                        totalCount = summary.totalSignals,
                        accentColor = tpColors.greenText,
                        bgColor = tpColors.greenSoft,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Balanced Footer Anchor Strip (mirrors Candlestick Forecast's bottom utility row height)
                val rsiTxt = ind?.rsi14?.let { String.format(java.util.Locale.US, "RSI %.1f", it) } ?: "RSI --"
                val macdTxt = ind?.macdHistogram?.let {
                    String.format(java.util.Locale.US, "MACD %+.2f", it)
                } ?: "MACD --"
                val adxTxt = ind?.adx14?.let { String.format(java.util.Locale.US, "ADX %.0f", it) } ?: "ADX --"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TechnicalCardLayoutTokens.FooterRowMinHeight)
                        .clip(RoundedCornerShape(TechnicalCardLayoutTokens.FooterCornerRadius))
                        .background(tpColors.subtleSurface.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("technical_gauge_footer_strip"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$rsiTxt · $macdTxt · $adxTxt",
                        style = TabularMonoTextStyle.copy(
                            color = tpColors.textSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isId) "Ketuk jarum" else "Tap to test",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = tpColors.blueAccent,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun GaugeCountTile(
    label: String,
    count: Int,
    totalCount: Int,
    accentColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    Column(
        modifier = modifier
            .heightIn(min = TechnicalCardLayoutTokens.BottomTileMinHeight)
            .clip(RoundedCornerShape(TechnicalCardLayoutTokens.BottomTileCornerRadius))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                    color = tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = count.toString(),
                style = TabularMonoTextStyle.copy(
                    fontSize = adaptive.constrainedBadgeSp(13.5f).sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                ),
                maxLines = 1
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(accentColor)
            )
            Text(
                text = "$count/$totalCount",
                style = TabularMonoTextStyle.copy(
                    fontSize = adaptive.constrainedBadgeSp(10f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                ),
                maxLines = 1
            )
        }
    }
}

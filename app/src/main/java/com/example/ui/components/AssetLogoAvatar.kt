package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OilBarrel
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import com.example.data.AssetCategory
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.ui.theme.TradePulseTheme
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object AssetLogoImageLoaderProvider {
    private const val PREFS_NAME = "tp_logo_url_registry"
    private const val KEY_RESOLVED_MAP = "resolved_urls_json"
    private const val KEY_FAILED_SET = "failed_urls_json"

    @Volatile
    private var cachedLoader: ImageLoader? = null

    @Volatile
    private var registryInitialized = false

    /** Process + Disk-persisted URL registry so TradingView logos are queried at most ONCE per symbol. */
    val resolvedSymbolUrlCache = ConcurrentHashMap<String, String>()
    val failedUrls = ConcurrentHashMap.newKeySet<String>()

    fun ensureRegistryLoaded(context: Context) {
        if (registryInitialized) return
        synchronized(this) {
            if (registryInitialized) return
            runCatching {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val resolvedRaw = prefs.getString(KEY_RESOLVED_MAP, null)
                if (!resolvedRaw.isNullOrBlank()) {
                    val obj = JSONObject(resolvedRaw)
                    obj.keys().forEach { key ->
                        val url = obj.optString(key)
                        if (url.startsWith("http")) resolvedSymbolUrlCache[key] = url
                    }
                }
                val failedRaw = prefs.getString(KEY_FAILED_SET, null)
                if (!failedRaw.isNullOrBlank()) {
                    val arr = JSONArray(failedRaw)
                    for (i in 0 until arr.length()) {
                        val url = arr.optString(i)
                        if (url.isNotBlank()) failedUrls.add(url)
                    }
                }
            }
            registryInitialized = true
        }
    }

    fun recordResolvedUrl(context: Context, tvSymbol: String, url: String) {
        val prev = resolvedSymbolUrlCache.put(tvSymbol, url)
        if (prev == url) return
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val json = JSONObject()
            resolvedSymbolUrlCache.entries.forEach { (k, v) -> json.put(k, v) }
            prefs.edit().putString(KEY_RESOLVED_MAP, json.toString()).apply()
        }
    }

    fun recordFailedUrl(context: Context, tvSymbol: String?, url: String) {
        val added = failedUrls.add(url)
        var clearedResolved = false
        if (!tvSymbol.isNullOrBlank() && resolvedSymbolUrlCache[tvSymbol] == url) {
            resolvedSymbolUrlCache.remove(tvSymbol)
            clearedResolved = true
        }
        if (!added && !clearedResolved) return
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val edit = prefs.edit()
            if (added) {
                val arr = JSONArray()
                failedUrls.take(300).forEach { arr.put(it) }
                edit.putString(KEY_FAILED_SET, arr.toString())
            }
            if (clearedResolved) {
                val json = JSONObject()
                resolvedSymbolUrlCache.entries.forEach { (k, v) -> json.put(k, v) }
                edit.putString(KEY_RESOLVED_MAP, json.toString())
            }
            edit.apply()
        }
    }

    private fun buildClient(cacheDir: File): OkHttpClient {
        val httpCacheDir = File(cacheDir, "tp_logo_http_cache")
        return OkHttpClient.Builder()
            .cache(Cache(httpCacheDir, 24L * 1024 * 1024))
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    )
                    .header(
                        "Accept",
                        "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8"
                    )
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    fun get(context: Context): ImageLoader {
        return cachedLoader ?: synchronized(this) {
            cachedLoader ?: run {
                val appCtx = context.applicationContext
                ImageLoader.Builder(appCtx)
                    .okHttpClient(buildClient(appCtx.cacheDir))
                    .memoryCache {
                        MemoryCache.Builder(appCtx)
                            .maxSizePercent(0.25)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(File(appCtx.cacheDir, "tp_logo_disk_cache"))
                            .maxSizeBytes(48L * 1024 * 1024)
                            .build()
                    }
                    .components {
                        add(SvgDecoder.Factory())
                    }
                    .respectCacheHeaders(false)
                    .crossfade(false)
                    .build()
            }.also { cachedLoader = it }
        }
    }
}

/**
 * Validates and upgrades remote image URLs so http:// or protocol-relative feeds load reliably
 * without triggering cleartext blocks or blank image slots.
 */
fun sanitizeRemoteImageUrl(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isBlank()) return null
    val normalized = when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
        trimmed.startsWith("//") -> "https:$trimmed"
        else -> return null
    }
    return if (normalized.length > 10 && normalized.indexOf('.', 8) > 8) normalized else null
}

/**
 * Pre-warms TradingView HD SVG logos once per app session into shared Memory + Disk cache
 * using the exact same cache keys & target size as [AssetLogoAvatar], preventing scroll/tab flicker.
 */
object AssetLogoPrewarmer {
    private val hasStarted = AtomicBoolean(false)

    suspend fun prewarm(context: Context, assets: List<ResolvedAsset>) {
        if (!hasStarted.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        withContext(Dispatchers.IO) {
            AssetLogoImageLoaderProvider.ensureRegistryLoaded(appCtx)
            val imageLoader = AssetLogoImageLoaderProvider.get(appCtx)
            assets.distinctBy { it.tvSymbol }.forEach { asset ->
                val resolvedCached = AssetLogoImageLoaderProvider.resolvedSymbolUrlCache[asset.tvSymbol]
                val orderedUrls = SymbolResolver.resolveLogoUrls(asset)
                    .mapNotNull { sanitizeRemoteImageUrl(it) }
                    .distinct()
                val (tvFirst, others) = orderedUrls.partition { it.contains("s3-symbol-logo.tradingview.com") }
                val candidates = tvFirst + others
                val activeUrl = if (resolvedCached != null && !AssetLogoImageLoaderProvider.failedUrls.contains(resolvedCached)) {
                    resolvedCached
                } else {
                    candidates.firstOrNull { !AssetLogoImageLoaderProvider.failedUrls.contains(it) }
                } ?: return@forEach

                val isSvg = activeUrl.endsWith(".svg", ignoreCase = true)
                val request = ImageRequest.Builder(appCtx)
                    .data(activeUrl)
                    .memoryCacheKey(activeUrl)
                    .diskCacheKey(activeUrl)
                    .size(CoilSize(128, 128))
                    .allowHardware(!isSvg)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .listener(
                        onSuccess = { _, _ ->
                            AssetLogoImageLoaderProvider.recordResolvedUrl(appCtx, asset.tvSymbol, activeUrl)
                        },
                        onError = { _, _ ->
                            AssetLogoImageLoaderProvider.recordFailedUrl(appCtx, asset.tvSymbol, activeUrl)
                        }
                    )
                    .build()
                imageLoader.enqueue(request)
            }
        }
    }
}

/**
 * Full-bleed iOS-style circular HD company & asset logo avatar.
 * - Queries TradingView logo CDN **at most ONCE** per asset using persistent Memory + Disk cache,
 *   fixed 128px target size across all avatar sizes, shared cache keys, and SharedPreferences URL
 *   persistence (eliminates scroll & tab-switch reloading).
 * - Checks MemoryCache synchronously on composition so pre-warmed TradingView logos render without frame flicker.
 */
@Composable
fun AssetLogoAvatar(
    asset: ResolvedAsset,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tpColors = TradePulseTheme.colors
    val imageLoader = remember(context) { AssetLogoImageLoaderProvider.get(context) }
    val orderedUrls = remember(asset.tvSymbol, asset.tvLogoId, asset.category) {
        val cleaned = SymbolResolver.resolveLogoUrls(asset)
            .mapNotNull { sanitizeRemoteImageUrl(it) }
            .distinct()
        val (tvFirst, others) = cleaned.partition { it.contains("s3-symbol-logo.tradingview.com") }
        tvFirst + others
    }
    var resolutionGeneration by remember(asset.tvSymbol, asset.tvLogoId) { mutableIntStateOf(0) }
    val sym = asset.symbol.uppercase()

    val resolvedCachedUrl = AssetLogoImageLoaderProvider.resolvedSymbolUrlCache[asset.tvSymbol]
    val activeUrl = remember(orderedUrls, resolutionGeneration, resolvedCachedUrl) {
        if (resolvedCachedUrl != null && !AssetLogoImageLoaderProvider.failedUrls.contains(resolvedCachedUrl)) {
            resolvedCachedUrl
        } else {
            orderedUrls.firstOrNull { !AssetLogoImageLoaderProvider.failedUrls.contains(it) }
        }
    }

    if (activeUrl == null) {
        BespokeFallbackEmblem(asset = asset, sym = sym, size = size, modifier = modifier)
        return
    }

    val isSvg = activeUrl.endsWith(".svg", ignoreCase = true)
    val isFullBleed = isSvg ||
        activeUrl.contains("s3-symbol-logo.tradingview.com") ||
        activeUrl.contains("assets.parqet.com") ||
        activeUrl.contains("assets.coincap.io") ||
        activeUrl.contains("cryptocurrency-icons")

    val circleBackdrop = if (isFullBleed) tpColors.logoBackdrop else Color.White

    val hasMemoryHit = remember(activeUrl, imageLoader) {
        imageLoader.memoryCache?.get(MemoryCache.Key(activeUrl)) != null
    }

    val request = remember(activeUrl) {
        ImageRequest.Builder(context.applicationContext)
            .data(activeUrl)
            .memoryCacheKey(activeUrl)
            .diskCacheKey(activeUrl)
            .size(CoilSize(128, 128))
            .allowHardware(!isSvg)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    val painter = rememberAsyncImagePainter(
        model = request,
        imageLoader = imageLoader,
        onSuccess = {
            AssetLogoImageLoaderProvider.recordResolvedUrl(context, asset.tvSymbol, activeUrl)
        },
        onError = {
            AssetLogoImageLoaderProvider.recordFailedUrl(context, asset.tvSymbol, activeUrl)
            resolutionGeneration += 1
        }
    )

    val isLoaded = hasMemoryHit || painter.state is AsyncImagePainter.State.Success

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(circleBackdrop)
            .border(
                width = 0.65.dp,
                color = if (tpColors.isDark) Color.White.copy(alpha = 0.16f) else Color(0xFFCBD5E1).copy(alpha = 0.72f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!isLoaded) {
            BespokeFallbackEmblem(asset = asset, sym = sym, size = size)
        }
        Image(
            painter = painter,
            contentDescription = "${asset.displayName} logo",
            contentScale = if (isFullBleed) ContentScale.Crop else ContentScale.Fit,
            modifier = if (isFullBleed) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(if (size >= 32.dp) 5.dp else 2.dp)
            }
        )
    }
}

/**
 * Editorial squircle thumbnail for news & market briefings:
 * - Queries each thumbnail URL at most ONCE with unified Memory + Disk cache keys.
 * - Falls back seamlessly to asset logo or clean topic tile while loading/on failure.
 */
@Composable
fun NewsThumbnailImage(
    imageUrl: String,
    relatedSymbol: String,
    topic: NewsTopic,
    width: Dp = 56.dp,
    height: Dp = 56.dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tpColors = TradePulseTheme.colors
    val imageLoader = remember(context) { AssetLogoImageLoaderProvider.get(context) }
    val resolvedAsset = remember(relatedSymbol) {
        if (relatedSymbol.isNotBlank()) {
            SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull {
                it.symbol.equals(relatedSymbol.trim(), ignoreCase = true)
            } ?: SymbolResolver.resolveAssetSymbol(relatedSymbol.trim())
        } else null
    }
    val sanitizedArticleThumb = remember(imageUrl) { sanitizeRemoteImageUrl(imageUrl) }

    var thumbFailureTick by remember(sanitizedArticleThumb) { mutableIntStateOf(0) }
    val shape = RoundedCornerShape(cornerRadius)
    val isKnownFailed = sanitizedArticleThumb == null ||
        AssetLogoImageLoaderProvider.failedUrls.contains(sanitizedArticleThumb) ||
        thumbFailureTick > 0

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(shape)
            .border(
                width = 0.75.dp,
                color = if (tpColors.isDark) Color.White.copy(alpha = 0.16f) else Color(0xFFCBD5E1),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isKnownFailed) {
            if (resolvedAsset != null) {
                NewsAssetLogoFallbackTile(
                    asset = resolvedAsset,
                    topic = topic,
                    logoSize = (if (width < height) width else height) * 0.72f,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                NewsTopicFallbackTile(
                    topic = topic,
                    symbolLabel = relatedSymbol,
                    modifier = Modifier.fillMaxSize()
                )
            }
            return@Box
        }

        val thumbUrl = sanitizedArticleThumb ?: return@Box
        val isSvg = thumbUrl.endsWith(".svg", ignoreCase = true)
        val request = remember(thumbUrl) {
            ImageRequest.Builder(context.applicationContext)
                .data(thumbUrl)
                .memoryCacheKey(thumbUrl)
                .diskCacheKey(thumbUrl)
                .size(CoilSize(256, 256))
                .allowHardware(!isSvg)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .build()
        }

        val painter = rememberAsyncImagePainter(
            model = request,
            imageLoader = imageLoader,
            onError = {
                AssetLogoImageLoaderProvider.recordFailedUrl(context, null, thumbUrl)
                thumbFailureTick += 1
            }
        )
        val hasMemoryHit = remember(thumbUrl, imageLoader) {
            imageLoader.memoryCache?.get(MemoryCache.Key(thumbUrl)) != null
        }

        if (!hasMemoryHit && painter.state !is AsyncImagePainter.State.Success) {
            if (resolvedAsset != null) {
                NewsAssetLogoFallbackTile(
                    asset = resolvedAsset,
                    topic = topic,
                    logoSize = (if (width < height) width else height) * 0.72f,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                NewsTopicFallbackTile(
                    topic = topic,
                    symbolLabel = relatedSymbol,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Image(
            painter = painter,
            contentDescription = if (relatedSymbol.isNotBlank()) "$relatedSymbol news image" else "Market news image",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun NewsAssetLogoFallbackTile(
    asset: ResolvedAsset,
    topic: NewsTopic,
    logoSize: Dp,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val gradientColors = when (topic) {
        NewsTopic.TECH_TRENDS -> if (tpColors.isDark) listOf(Color(0xFF1F2748), Color(0xFF12182C)) else listOf(Color(0xFFEFF4FF), Color(0xFFDCE6FA))
        NewsTopic.GLOBAL_ECONOMICS -> if (tpColors.isDark) listOf(Color(0xFF132C3E), Color(0xFF0D1D2B)) else listOf(Color(0xFFE8F6FE), Color(0xFFD0EBFA))
        NewsTopic.COMMODITIES_GOLD -> if (tpColors.isDark) listOf(Color(0xFF312410), Color(0xFF1C1408)) else listOf(Color(0xFFFEF6E4), Color(0xFFFDE6B8))
        NewsTopic.CRYPTO_DIGITAL -> if (tpColors.isDark) listOf(Color(0xFF2B213A), Color(0xFF171124)) else listOf(Color(0xFFF4EFFD), Color(0xFFE5DAFA))
        NewsTopic.MARKET_ANALYSIS, NewsTopic.ALL -> if (tpColors.isDark) listOf(Color(0xFF1A2538), Color(0xFF101724)) else listOf(Color(0xFFF1F5F9), Color(0xFFE2E8F0))
    }
    Box(
        modifier = modifier.background(Brush.linearGradient(gradientColors)),
        contentAlignment = Alignment.Center
    ) {
        AssetLogoAvatar(
            asset = asset,
            size = logoSize.coerceIn(28.dp, 46.dp)
        )
    }
}

@Composable
private fun NewsTopicFallbackTile(
    topic: NewsTopic,
    symbolLabel: String,
    modifier: Modifier = Modifier
) {
    val (colors, icon) = when (topic) {
        NewsTopic.TECH_TRENDS -> listOf(Color(0xFF6366F1), Color(0xFF4338CA)) to Icons.Rounded.Memory
        NewsTopic.GLOBAL_ECONOMICS -> listOf(Color(0xFF007AFF), Color(0xFF0055D4)) to Icons.Rounded.Language
        NewsTopic.COMMODITIES_GOLD -> listOf(Color(0xFFFBBF24), Color(0xFFD97706)) to Icons.Rounded.Diamond
        NewsTopic.CRYPTO_DIGITAL -> listOf(Color(0xFFF59E0B), Color(0xFFB45309)) to Icons.Rounded.CurrencyBitcoin
        NewsTopic.MARKET_ANALYSIS, NewsTopic.ALL -> listOf(Color(0xFF0A84FF), Color(0xFF0051C3)) to Icons.Rounded.AutoGraph
    }
    Box(
        modifier = modifier.background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(26.dp)
        )
        if (symbolLabel.isNotBlank()) {
            Text(
                text = symbolLabel.take(5),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White.copy(alpha = 0.90f)
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
            )
        }
    }
}

@Composable
private fun BespokeFallbackEmblem(
    asset: ResolvedAsset,
    sym: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    when {
        sym == "BMRI" -> BankMandiriCircleLogo(size = size, modifier = modifier)
        sym == "XAUUSD" || sym == "GOLD" -> GoldBullionCircle(size = size, modifier = modifier)
        sym == "XAGUSD" || sym == "SILVER" -> SilverBullionCircle(size = size, modifier = modifier)
        sym == "OIL" || sym == "BRENT" -> CommodityCircleBadge(
            size = size,
            colors = listOf(Color(0xFF334155), Color(0xFF0F172A)),
            icon = Icons.Rounded.OilBarrel,
            tint = Color(0xFFFDE68A),
            modifier = modifier
        )
        sym == "NATGAS" -> CommodityCircleBadge(
            size = size,
            colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7)),
            icon = Icons.Rounded.LocalFireDepartment,
            tint = Color.White,
            modifier = modifier
        )
        sym == "COPPER" -> CommodityCircleBadge(
            size = size,
            colors = listOf(Color(0xFFD97706), Color(0xFF92400E)),
            icon = Icons.Rounded.Public,
            tint = Color(0xFFFEF3C7),
            modifier = modifier
        )
        asset.category == AssetCategory.FOREX -> CommodityCircleBadge(
            size = size,
            colors = listOf(Color(0xFF6BFFAA), Color(0xFF22E57C)),
            icon = Icons.Rounded.CurrencyExchange,
            tint = Color(0xFF032B17),
            modifier = modifier
        )
        asset.category == AssetCategory.INDEX -> CommodityCircleBadge(
            size = size,
            colors = listOf(Color(0xFF7B8BFF), Color(0xFF5856D6)),
            icon = Icons.Rounded.ShowChart,
            tint = Color.White,
            modifier = modifier
        )
        else -> MonogramCircleFallback(asset = asset, size = size, modifier = modifier)
    }
}

@Composable
private fun BankMandiriCircleLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF007AFF), Color(0xFF0058D6), Color(0xFF003D99))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height

            val ribbon = Path().apply {
                moveTo(w * 0.17f, h * 0.42f)
                cubicTo(
                    w * 0.34f, h * 0.25f,
                    w * 0.56f, h * 0.23f,
                    w * 0.83f, h * 0.33f
                )
                cubicTo(
                    w * 0.65f, h * 0.35f,
                    w * 0.44f, h * 0.40f,
                    w * 0.22f, h * 0.49f
                )
                close()
            }
            drawPath(
                path = ribbon,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFFD54F), Color(0xFFFFB300), Color(0xFFF59E0B)),
                    start = Offset(w * 0.17f, h * 0.45f),
                    end = Offset(w * 0.84f, h * 0.28f)
                )
            )

            val accentWave = Path().apply {
                moveTo(w * 0.46f, h * 0.30f)
                cubicTo(
                    w * 0.62f, h * 0.22f,
                    w * 0.74f, h * 0.23f,
                    w * 0.85f, h * 0.27f
                )
                cubicTo(
                    w * 0.74f, h * 0.28f,
                    w * 0.60f, h * 0.30f,
                    w * 0.48f, h * 0.34f
                )
                close()
            }
            drawPath(
                path = accentWave,
                color = Color(0xFFFFE082).copy(alpha = 0.85f)
            )
        }

        Text(
            text = "mandiri",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = when {
                    size <= 26.dp -> 5.5.sp
                    size <= 34.dp -> 7.2.sp
                    else -> 8.6.sp
                },
                letterSpacing = (-0.3).sp,
                color = Color.White
            ),
            maxLines = 1,
            modifier = Modifier.padding(top = size * 0.26f)
        )
    }
}

@Composable
private fun GoldBullionCircle(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFFFE082), Color(0xFFF59E0B), Color(0xFFB45309))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            drawRoundRect(
                color = Color.White.copy(alpha = 0.25f),
                topLeft = Offset(w * 0.14f, h * 0.10f),
                size = Size(w * 0.72f, h * 0.22f),
                cornerRadius = CornerRadius(w * 0.14f, h * 0.14f)
            )
            val bar = Path().apply {
                moveTo(w * 0.27f, h * 0.40f)
                lineTo(w * 0.73f, h * 0.40f)
                lineTo(w * 0.82f, h * 0.70f)
                lineTo(w * 0.18f, h * 0.70f)
                close()
            }
            drawPath(
                path = bar,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFBEB), Color(0xFFFCD34D))
                )
            )
        }
    }
}

@Composable
private fun SilverBullionCircle(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFF1F5F9), Color(0xFF94A3B8), Color(0xFF475569))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val bar = Path().apply {
                moveTo(w * 0.27f, h * 0.40f)
                lineTo(w * 0.73f, h * 0.40f)
                lineTo(w * 0.82f, h * 0.70f)
                lineTo(w * 0.18f, h * 0.70f)
                close()
            }
            drawPath(
                path = bar,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White, Color(0xFFCBD5E1))
                )
            )
        }
    }
}

@Composable
private fun CommodityCircleBadge(
    size: Dp,
    colors: List<Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.58f)
        )
    }
}

@Composable
private fun MonogramCircleFallback(
    asset: ResolvedAsset,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val gradientColors = when (asset.category) {
        AssetCategory.US_STOCK -> listOf(Color(0xFF0A84FF), Color(0xFF0055D4))
        AssetCategory.IDX_STOCK -> listOf(Color(0xFF6BFFAA), Color(0xFF28E87A))
        AssetCategory.CRYPTO -> listOf(Color(0xFFFBBF24), Color(0xFFD97706))
        AssetCategory.INDEX -> listOf(Color(0xFF818CF8), Color(0xFF5856D6))
        AssetCategory.FUTURES -> listOf(Color(0xFFFBBF24), Color(0xFFB45309))
        AssetCategory.FOREX -> listOf(Color(0xFF007AFF), Color(0xFF0055D4))
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(gradientColors))
            .border(
                width = 0.8.dp,
                color = Color.White.copy(alpha = 0.28f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = asset.symbol.take(4),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp,
                fontSize = when {
                    size < 24.dp -> 6.5.sp
                    asset.symbol.length >= 4 -> 8.8.sp
                    else -> 10.5.sp
                },
                color = Color.White
            ),
            maxLines = 1
        )
    }
}

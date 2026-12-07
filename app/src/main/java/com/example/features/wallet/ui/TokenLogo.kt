package com.example.features.wallet.ui

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate950

private object TokenLogoImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: ImageLoader.Builder(context.applicationContext)
                .respectCacheHeaders(false)
                .crossfade(true)
                .build()
                .also { instance = it }
        }
    }
}

/**
 * Renders an official token logo with offline drawable fallback and Coil memory+disk caching.
 * Preserves aspect ratio using ContentScale.Fit inside a rounded-square container to prevent cropping.
 */
@Composable
fun TokenLogo(
    asset: WalletTokenConfig,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    TokenLogoByResource(
        name = asset.name,
        symbol = asset.symbol,
        logoResId = asset.logoResId,
        logoUrl = asset.logoUrl,
        isHighlighted = asset.symbol.equals("JAP", ignoreCase = true),
        modifier = modifier,
        size = size
    )
}

@Composable
fun TokenLogoBySymbol(
    symbol: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val (resId, url) = remember(symbol) { WalletAssetRegistry.logoConfigForSymbol(symbol) }
    TokenLogoByResource(
        name = symbol,
        symbol = symbol,
        logoResId = resId,
        logoUrl = url,
        isHighlighted = symbol.equals("JAP", ignoreCase = true),
        modifier = modifier,
        size = size
    )
}

@Composable
fun TokenLogoByResource(
    name: String,
    symbol: String,
    @DrawableRes logoResId: Int,
    logoUrl: String? = null,
    isHighlighted: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(12.dp)
    val borderColor = if (isHighlighted) Gold500.copy(alpha = 0.55f) else Slate700
    val fallbackPainter = painterResource(id = logoResId)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Slate950)
            .border(BorderStroke(1.dp, borderColor), shape)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            val imageLoader = remember(context) { TokenLogoImageLoader.get(context) }
            val request = remember(context, logoUrl) {
                ImageRequest.Builder(context)
                    .data(logoUrl)
                    .memoryCacheKey("token_logo_$logoUrl")
                    .diskCacheKey("token_logo_$logoUrl")
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = "$name ($symbol) official logo",
                placeholder = fallbackPainter,
                error = fallbackPainter,
                fallback = fallbackPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
            )
        } else {
            Image(
                painter = fallbackPainter,
                contentDescription = "$name ($symbol) official logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
            )
        }
    }
}

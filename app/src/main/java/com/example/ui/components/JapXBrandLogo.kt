package com.example.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R

const val JAPX_OFFICIAL_LOGO_URL =
    "https://www.image2url.com/r2/default/images/1782652196178-24284c21-de3a-45b3-8564-be4c97c15989.png"

@Composable
fun JapXBrandLogo(
    modifier: Modifier = Modifier,
    contentDescription: String = "JapX Official Logo"
) {
    val bundledLogo = painterResource(id = R.drawable.img_japx_logo_1796457679486)
    AsyncImage(
        model = JAPX_OFFICIAL_LOGO_URL,
        contentDescription = contentDescription,
        placeholder = bundledLogo,
        error = bundledLogo,
        fallback = bundledLogo,
        modifier = modifier.clip(RoundedCornerShape(8.dp)),
        contentScale = ContentScale.Fit
    )
}

package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.TerminalSurfaceElevated
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object CustomBrandingManager {
    private const val PREFS_NAME = "tsundere_btc_custom_branding"
    private const val KEY_ICON_B64 = "custom_icon_base64"
    private const val KEY_MASCOT_B64 = "custom_mascot_base64"

    private var initialized = false

    private val _customIconBitmap = MutableStateFlow<Bitmap?>(null)
    val customIconBitmap: StateFlow<Bitmap?> = _customIconBitmap.asStateFlow()

    private val _customMascotBitmap = MutableStateFlow<Bitmap?>(null)
    val customMascotBitmap: StateFlow<Bitmap?> = _customMascotBitmap.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getString(KEY_ICON_B64, null)?.let { b64 ->
            _customIconBitmap.value = decodeBase64ToBitmap(b64)
        }
        prefs.getString(KEY_MASCOT_B64, null)?.let { b64 ->
            _customMascotBitmap.value = decodeBase64ToBitmap(b64)
        }
    }

    fun saveCustomIconFromUri(context: Context, uri: Uri): Boolean {
        val bitmap = decodeAndResizeUri(context, uri, 384) ?: return false
        val b64 = encodeBitmapToBase64(bitmap) ?: return false
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ICON_B64, b64)
            .apply()
        _customIconBitmap.value = bitmap
        return true
    }

    fun saveCustomMascotFromUri(context: Context, uri: Uri): Boolean {
        val bitmap = decodeAndResizeUri(context, uri, 512) ?: return false
        val b64 = encodeBitmapToBase64(bitmap) ?: return false
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MASCOT_B64, b64)
            .apply()
        _customMascotBitmap.value = bitmap
        return true
    }

    fun resetCustomIcon(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ICON_B64)
            .apply()
        _customIconBitmap.value = null
    }

    fun resetCustomMascot(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_MASCOT_B64)
            .apply()
        _customMascotBitmap.value = null
    }

    fun getNotificationIconBitmap(context: Context): Bitmap? {
        ensureInitialized(context)
        _customIconBitmap.value?.let { return it }
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.tsundere_icon)
        }.getOrNull()
    }

    private fun decodeAndResizeUri(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
            val width = decoded.width.coerceAtLeast(1)
            val height = decoded.height.coerceAtLeast(1)
            if (width <= maxDim && height <= maxDim) {
                decoded
            } else {
                val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
                val targetW = (width * ratio).toInt().coerceAtLeast(1)
                val targetH = (height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            }
        }.getOrNull()
    }

    private fun encodeBitmapToBase64(bitmap: Bitmap): String? {
        return runCatching {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun decodeBase64ToBitmap(b64: String): Bitmap? {
        return runCatching {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}

@Composable
fun TsundereIconAvatar(
    size: Dp,
    shape: Shape = CircleShape,
    borderWidth: Dp = 1.2.dp,
    contentDescription: String? = "Tsundere BTC",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        CustomBrandingManager.ensureInitialized(context)
    }
    val customBitmap by CustomBrandingManager.customIconBitmap.collectAsState()

    val avatarModifier = modifier
        .size(size)
        .clip(shape)
        .background(TerminalSurfaceElevated)
        .border(borderWidth, BybitAmber, shape)

    val bmp = customBitmap
    if (bmp != null) {
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = avatarModifier
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.tsundere_icon),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = avatarModifier
        )
    }
}

@Composable
fun TsundereMascotAvatar(
    size: Dp,
    shape: Shape = RoundedCornerShape(12.dp),
    borderWidth: Dp = 1.2.dp,
    contentDescription: String? = "Tsundere BTC Маскот",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        CustomBrandingManager.ensureInitialized(context)
    }
    val customBitmap by CustomBrandingManager.customMascotBitmap.collectAsState()

    val avatarModifier = modifier
        .size(size)
        .clip(shape)
        .background(TerminalSurfaceElevated)
        .border(borderWidth, BybitAmber.copy(alpha = 0.85f), shape)

    val bmp = customBitmap
    if (bmp != null) {
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = avatarModifier
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.tsundere_mascot),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = avatarModifier
        )
    }
}

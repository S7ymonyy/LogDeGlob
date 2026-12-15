package pl.getdatrip.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.Blob
import kotlinx.coroutines.*
import pl.getdatrip.SocialState
import pl.getdatrip.decodeProfilePhoto
import pl.getdatrip.ui.theme.GetDaTripDesign

// Only fetch the profile being viewed. A leaderboard or friend list never
// downloads dozens of banners, even on a fast connection.
@Composable
internal fun rememberBanner(social: SocialState, uid: String): Blob? {
    val db = social.database
    val viewer = social.profile?.uid
    var value by remember(db, viewer, uid) { mutableStateOf<Blob?>(null) }
    DisposableEffect(db, viewer, uid) {
        val registration = if (viewer == null) null else db?.collection("banners")?.document(uid)
            ?.addSnapshotListener { snap, error ->
                value = if (error == null) snap?.getBlob("image") else null
            }
        onDispose { registration?.remove() }
    }
    return value
}

@Composable
internal fun ProfileCover(banner: Blob?, modifier: Modifier = Modifier) {
    val accent = GetDaTripDesign.colors.accent
    val art by produceState<ImageBitmap?>(null, banner) {
        value = null
        if (banner != null) value = withContext(Dispatchers.Default) {
            runCatching { decodeProfilePhoto(banner, banner = true)?.asImageBitmap() }.getOrNull()
        }
    }
    val shape = modifier.fillMaxWidth().aspectRatio(3f).clip(RoundedCornerShape(17.dp))
    val image = art
    if (image != null) {
        Image(image, word("Baner profilu","Profile banner"), shape, contentScale = ContentScale.Crop)
        return
    }
    // A small travel illustration, tinted from the chosen accent.
    val sky = lerp(Color(0xFF5C64BF), accent, .35f)
    val navy = lerp(Color(0xFF141936), sky, .19f)
    Canvas(shape.background(Brush.verticalGradient(listOf(sky, Color(0xFFF9B2A6), Color(0xFFFFDA9F))))) {
        val w = size.width
        val h = size.height
        drawCircle(Color(0x30FFE7B7), .38f*h, Offset(.73f*w, .49f*h))
        drawCircle(Color(0xFFFFECB9), .24f*h, Offset(.73f*w, .49f*h))
        fun ridge(ink: Color, vararg points: Float) {
            val path = Path().apply {
                moveTo(0f,h)
                for (i in points.indices step 2) lineTo(w*points[i],h*points[i+1])
                lineTo(w,h)
                close()
            }
            drawPath(path, ink)
        }
        ridge(lerp(sky, Color(0xFFE7BACF), .40f), 0f,.6f,.10f,.42f,.17f,.49f,.31f,.16f,.45f,.52f,.51f,.42f,.69f,.74f,.91f,.38f,1f,.49f)
        ridge(lerp(sky, navy, .34f), 0f,.43f,.12f,.58f,.19f,.32f,.31f,.63f,.41f,.42f,.58f,.73f,.71f,.63f,.80f,.76f,.95f,.48f,1f,.55f)
        ridge(navy, 0f,.68f,.12f,.60f,.29f,.83f,.4f,.72f,.54f,.85f,.68f,.90f,.83f,.74f,.94f,.7f,1f,.49f)
        val flight = Path().apply {
            moveTo(.04f*w,.32f*h)
            cubicTo(.19f*w,-.16f*h,.35f*w,.94f*h,.60f*w,.25f*h)
        }
        drawPath(flight, Color.White.copy(.86f), style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = 1.4.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),4.dp.toPx()))))
        drawCircle(Color.White,3.dp.toPx(),Offset(.60f*w,.25f*h))
    }
}

package it.marcocalbucci.pitlane.ui.attachments

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.attachments.FullPhoto
import it.marcocalbucci.pitlane.attachments.FullPhotoLoader

/** A stored photo on the whole screen, with pinch, double tap and drag. */
@Composable
fun PhotoViewerDialog(
    title: String,
    fileName: String,
    loader: FullPhotoLoader,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .semantics { heading() },
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    // A new file starts from the loading state, never from the previous picture.
                    key(fileName) {
                        PhotoContent(title = title, fileName = fileName, loader = loader)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoContent(title: String, fileName: String, loader: FullPhotoLoader) {
    val photo by produceState<FullPhoto?>(initialValue = null) {
        value = loader.load(fileName)
    }
    when (val current = photo) {
        null -> {
            val loading = stringResource(R.string.photo_viewer_loading)
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.semantics { contentDescription = loading },
            )
        }

        is FullPhoto.Ready -> ZoomablePhoto(current, title)
        FullPhoto.Missing -> Message(stringResource(R.string.photo_viewer_missing))
        FullPhoto.Unreadable -> Message(stringResource(R.string.photo_viewer_unreadable))
    }
}

@Composable
private fun ZoomablePhoto(photo: FullPhoto.Ready, description: String) {
    val image = remember(photo) { photo.bitmap.asImageBitmap() }
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    // A new area (rotation, split screen) starts from the whole picture.
    var zoom by remember(areaSize) { mutableStateOf(ZoomState()) }
    val area = ZoomSize(areaSize.width.toFloat(), areaSize.height.toFloat())
    val picture = ZoomSize(image.width.toFloat(), image.height.toFloat())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { areaSize = it }
            // On the area, not on the picture: the coordinates do not follow the zoom.
            .pointerInput(areaSize, image) {
                detectTapGestures(
                    onDoubleTap = { tap -> zoom = ZoomMath.doubleTap(zoom, tap.x, tap.y, area, picture) },
                )
            }
            .pointerInput(areaSize, image) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    zoom = ZoomMath.transform(
                        state = zoom,
                        centroidX = centroid.x,
                        centroidY = centroid.y,
                        panX = pan.x,
                        panY = pan.y,
                        zoom = gestureZoom,
                        container = area,
                        image = picture,
                    )
                }
            },
    ) {
        Image(
            bitmap = image,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.offsetX
                    translationY = zoom.offsetY
                },
        )
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(24.dp),
    )
}

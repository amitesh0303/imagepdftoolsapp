@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amitesh.imagepdftools.ui

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.amitesh.imagepdftools.ui.screens.image.AdjustImageScreen
import com.amitesh.imagepdftools.ui.screens.image.BorderImageScreen
import com.amitesh.imagepdftools.ui.screens.image.CollageScreen
import com.amitesh.imagepdftools.ui.screens.image.CompressImageScreen
import com.amitesh.imagepdftools.ui.screens.image.ConvertImageScreen
import com.amitesh.imagepdftools.ui.screens.image.CropRotateScreen
import com.amitesh.imagepdftools.ui.screens.image.ImageInfoScreen
import com.amitesh.imagepdftools.ui.screens.image.ImagesToPdfScreen
import com.amitesh.imagepdftools.ui.screens.image.ResizeImageScreen
import com.amitesh.imagepdftools.ui.screens.image.SplitImageScreen
import com.amitesh.imagepdftools.ui.screens.image.WatermarkImageScreen
import com.amitesh.imagepdftools.ui.screens.pdf.CompressPdfScreen
import com.amitesh.imagepdftools.ui.screens.pdf.ExtractTextScreen
import com.amitesh.imagepdftools.ui.screens.pdf.MergePdfScreen
import com.amitesh.imagepdftools.ui.screens.pdf.OrganizePdfScreen
import com.amitesh.imagepdftools.ui.screens.pdf.PageNumbersScreen
import com.amitesh.imagepdftools.ui.screens.pdf.PdfInfoScreen
import com.amitesh.imagepdftools.ui.screens.pdf.PdfToImagesScreen
import com.amitesh.imagepdftools.ui.screens.pdf.PdfViewerScreen
import com.amitesh.imagepdftools.ui.screens.pdf.ProtectPdfScreen
import com.amitesh.imagepdftools.ui.screens.pdf.RotatePdfScreen
import com.amitesh.imagepdftools.ui.screens.pdf.SplitPdfScreen
import com.amitesh.imagepdftools.ui.screens.pdf.WatermarkPdfScreen
import com.amitesh.imagepdftools.ui.screens.util.CodeGenerateScreen
import com.amitesh.imagepdftools.ui.screens.util.CodeScanScreen
import com.amitesh.imagepdftools.ui.screens.util.TextToPdfScreen

/** Holds files shared into the app until the user picks a tool for them. */
class PendingInputs {
    var uris by mutableStateOf<List<Uri>>(emptyList())

    fun take(): List<Uri> {
        val current = uris
        uris = emptyList()
        return current
    }
}

@Composable
fun AppRoot(
    incomingUris: List<Uri>,
    onIncomingConsumed: () -> Unit,
) {
    val nav = rememberNavController()
    val pending = remember { PendingInputs() }
    var chooserUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    LaunchedEffect(incomingUris) {
        if (incomingUris.isNotEmpty()) {
            chooserUris = incomingUris
            onIncomingConsumed()
        }
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        AppNavHost(nav = nav, pending = pending)
    }

    if (chooserUris.isNotEmpty()) {
        SharedFileToolChooser(
            uris = chooserUris,
            onDismiss = { chooserUris = emptyList() },
            onPick = { tool ->
                pending.uris = chooserUris
                chooserUris = emptyList()
                nav.navigate(tool.route)
            },
        )
    }
}

@Composable
private fun AppNavHost(nav: NavHostController, pending: PendingInputs) {
    val open: (Tool) -> Unit = { nav.navigate(it.route) }
    val back: () -> Unit = { nav.popBackStack() }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) { HomeScreen(onOpenTool = open) }

        // ---------------------------------------------------------- image
        toolRoute(Routes.IMAGE_COMPRESS, pending) { vm -> CompressImageScreen(vm, back) }
        toolRoute(Routes.IMAGE_RESIZE, pending) { vm -> ResizeImageScreen(vm, back) }
        toolRoute(Routes.IMAGE_CONVERT, pending) { vm -> ConvertImageScreen(vm, back) }
        toolRoute(Routes.IMAGE_CROP, pending) { vm -> CropRotateScreen(vm, back) }
        toolRoute(Routes.IMAGE_ADJUST, pending) { vm -> AdjustImageScreen(vm, back) }
        toolRoute(Routes.IMAGE_WATERMARK, pending) { vm -> WatermarkImageScreen(vm, back) }
        toolRoute(Routes.IMAGE_BORDER, pending) { vm -> BorderImageScreen(vm, back) }
        toolRoute(Routes.IMAGE_COLLAGE, pending) { vm -> CollageScreen(vm, back) }
        toolRoute(Routes.IMAGE_SPLIT, pending) { vm -> SplitImageScreen(vm, back) }
        toolRoute(Routes.IMAGE_INFO, pending) { vm -> ImageInfoScreen(vm, back) }
        toolRoute(Routes.IMAGE_TO_PDF, pending) { vm -> ImagesToPdfScreen(vm, back) }

        // ------------------------------------------------------------ pdf
        toolRoute(Routes.PDF_TO_IMAGES, pending) { vm -> PdfToImagesScreen(vm, back) }
        toolRoute(Routes.PDF_MERGE, pending) { vm -> MergePdfScreen(vm, back) }
        toolRoute(Routes.PDF_SPLIT, pending) { vm -> SplitPdfScreen(vm, back) }
        toolRoute(Routes.PDF_COMPRESS, pending) { vm -> CompressPdfScreen(vm, back) }
        toolRoute(Routes.PDF_ROTATE, pending) { vm -> RotatePdfScreen(vm, back) }
        toolRoute(Routes.PDF_ORGANIZE, pending) { vm -> OrganizePdfScreen(vm, back) }
        toolRoute(Routes.PDF_EXTRACT_TEXT, pending) { vm -> ExtractTextScreen(vm, back) }
        toolRoute(Routes.PDF_WATERMARK, pending) { vm -> WatermarkPdfScreen(vm, back) }
        toolRoute(Routes.PDF_PAGE_NUMBERS, pending) { vm -> PageNumbersScreen(vm, back) }
        toolRoute(Routes.PDF_PROTECT, pending) { vm -> ProtectPdfScreen(vm, back) }
        toolRoute(Routes.PDF_VIEWER, pending) { vm -> PdfViewerScreen(vm, back) }
        toolRoute(Routes.PDF_INFO, pending) { vm -> PdfInfoScreen(vm, back) }

        // -------------------------------------------------------- utility
        toolRoute(Routes.TEXT_TO_PDF, pending) { vm -> TextToPdfScreen(vm, back) }
        toolRoute(Routes.CODE_GENERATE, pending) { vm -> CodeGenerateScreen(vm, back) }
        toolRoute(Routes.CODE_SCAN, pending) { vm -> CodeScanScreen(vm, back) }
    }
}

/**
 * Registers a tool destination with its own [ToolViewModel] and wires up any files
 * that were shared into the app.
 */
private fun androidx.navigation.NavGraphBuilder.toolRoute(
    route: String,
    pending: PendingInputs,
    content: @Composable (ToolViewModel) -> Unit,
) {
    composable(route) {
        val vm: ToolViewModel = viewModel()
        LaunchedEffect(Unit) {
            val handed = pending.take()
            if (handed.isNotEmpty()) vm.setUris(handed)
        }
        content(vm)
    }
}

@Composable
private fun SharedFileToolChooser(
    uris: List<Uri>,
    onDismiss: () -> Unit,
    onPick: (Tool) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val looksLikePdf = uris.any { it.toString().contains("pdf", ignoreCase = true) }
    val candidates = remember(uris, looksLikePdf) {
        if (looksLikePdf) Tools.acceptingPdfs() + Tools.acceptingImages() else Tools.acceptingImages() + Tools.acceptingPdfs()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(
                if (uris.size == 1) "Use this file with" else "Use these ${uris.size} files with",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Pick a tool and the shared file(s) will already be loaded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(candidates, key = { it.route }) { tool ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(tool) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Icon(
                                tool.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(7.dp).size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tool.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                tool.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

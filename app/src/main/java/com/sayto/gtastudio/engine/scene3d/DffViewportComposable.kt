package com.sayto.gtastudio.engine.scene3d

import android.opengl.GLSurfaceView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.engine.renderware.dff.DffModel

@Composable
fun DffViewportComposable(
    model: DffModel?,
    selectedGeometryIndex: Int,
    modifier: Modifier = Modifier,
    emptyTitle: String? = null,
    emptyDescription: String? = null
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var options by remember { mutableStateOf(ViewportOptions()) }
    val cameraController = remember { CameraController() }
    var cameraState by remember { mutableStateOf(cameraController.state) }

    val glSupported = remember { Scene3dCapabilityChecker.isOpenGlEsSupported(context) }

    var sceneData by remember { mutableStateOf<SceneRenderData?>(null) }
    var isBuildingScene by remember { mutableStateOf(false) }

    LaunchedEffect(
        model,
        options.showMaterials,
        options.highlightSelectedGeometry,
        selectedGeometryIndex
    ) {
        if (model == null || !model.compatibility.isSupportedForRendering) {
            sceneData = null
            isBuildingScene = false
            return@LaunchedEffect
        }
        isBuildingScene = true
        try {
            sceneData = SceneMeshBuilder.buildSceneAsync(
                model = model,
                showMaterials = options.showMaterials,
                selectedGeometryIndex = selectedGeometryIndex,
                highlightSelectedGeometry = options.highlightSelectedGeometry
            )
        } finally {
            isBuildingScene = false
        }
    }

    LaunchedEffect(model?.modelName, model?.totalVertexCount) {
        if (model != null && model.totalTriangleCount > 0) {
            cameraController.fitToGtaBounds(model.combinedBoundingBox)
            cameraState = cameraController.state
        }
    }

    val renderer = remember { DffGlRenderer() }
    var glSurfaceView by remember { mutableStateOf<GLSurfaceView?>(null) }

    LaunchedEffect(sceneData) {
        renderer.updateScene(sceneData)
        glSurfaceView?.requestRender()
    }
    LaunchedEffect(cameraState) {
        renderer.updateCamera(cameraState)
        glSurfaceView?.requestRender()
    }
    LaunchedEffect(options) {
        renderer.updateOptions(options)
        glSurfaceView?.requestRender()
    }

    DisposableEffect(lifecycleOwner, glSurfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView?.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(renderer) {
        onDispose {
            val view = glSurfaceView
            if (view != null) {
                view.queueEvent { renderer.release() }
                view.onPause()
            } else {
                renderer.resetStateWithoutGlContext()
            }
            glSurfaceView = null
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .testTag("viewport_3d_surface"),
            shape = MaterialTheme.shapes.medium,
            color = SaytoColors.DeepCharcoal,
            border = BorderStroke(1.dp, SaytoColors.AccentBlueBorder.copy(alpha = 0.45f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    !glSupported -> {
                        ViewportMessageOverlay(
                            icon = Icons.Default.WarningAmber,
                            title = strings.engineStatusUnsupported,
                            description = strings.diagOpenGlUnsupported
                        )
                    }
                    model == null -> {
                        ViewportMessageOverlay(
                            icon = Icons.Default.ViewInAr,
                            title = emptyTitle ?: strings.noModelLoadedTitle,
                            description = emptyDescription ?: strings.noModelLoadedDesc
                        )
                    }
                    !model.compatibility.isSupportedForRendering -> {
                        ViewportMessageOverlay(
                            icon = Icons.Default.WarningAmber,
                            title = if (model.compatibility.hasNativeGeometry) {
                                strings.nativeGeometryUnsupportedTitle
                            } else {
                                strings.noRenderableGeometryTitle
                            },
                            description = model.compatibility.warnings.firstOrNull()
                                ?: strings.viewportPlaceholderDesc
                        )
                    }
                    isBuildingScene && sceneData == null -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = SaytoColors.CyanBlue,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    sceneData != null && sceneData?.totalTriangleCount == 0 -> {
                        ViewportMessageOverlay(
                            icon = Icons.Default.WarningAmber,
                            title = strings.noRenderableGeometryTitle,
                            description = model.compatibility.warnings.firstOrNull()
                                ?: strings.viewportPlaceholderDesc
                        )
                    }
                    else -> {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        if (zoom != 1f && kotlin.math.abs(zoom - 1f) > 0.005f) {
                                            cameraController.zoom(zoom)
                                            cameraController.pan(pan.x * 0.5f, pan.y * 0.5f)
                                        } else {
                                            cameraController.orbit(
                                                deltaYawDeg = -pan.x * 0.35f,
                                                deltaPitchDeg = pan.y * 0.35f
                                            )
                                        }
                                        cameraState = cameraController.state
                                    }
                                },
                            factory = { ctx ->
                                GLSurfaceView(ctx).apply {
                                    setEGLContextClientVersion(2)
                                    preserveEGLContextOnPause = true
                                    setRenderer(renderer)
                                    renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                                    glSurfaceView = this
                                    renderer.updateScene(sceneData)
                                    renderer.updateCamera(cameraState)
                                    renderer.updateOptions(options)
                                    requestRender()
                                }
                            },
                            update = { view ->
                                glSurfaceView = view
                                view.requestRender()
                            }
                        )

                        // Top-left stats badge
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp),
                            shape = MaterialTheme.shapes.small,
                            color = SaytoColors.DarkNavy.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
                        ) {
                            val decimatedSuffix = if (sceneData?.isDecimatedForPreview == true) " (LOD)" else ""
                            Text(
                                text = "${model.totalVertexCount}V • ${model.totalTriangleCount}T • ${model.geometries.size}G$decimatedSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = SaytoColors.CyanBlue,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        // Camera action strip in bottom-end corner
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp),
                            shape = MaterialTheme.shapes.small,
                            color = SaytoColors.DarkNavy.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        cameraController.zoom(1.22f)
                                        cameraState = cameraController.state
                                    },
                                    modifier = Modifier.testTag("viewport_zoom_in")
                                ) {
                                    Icon(
                                        Icons.Default.ZoomIn,
                                        contentDescription = strings.viewportZoomIn,
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        cameraController.zoom(0.82f)
                                        cameraState = cameraController.state
                                    },
                                    modifier = Modifier.testTag("viewport_zoom_out")
                                ) {
                                    Icon(
                                        Icons.Default.ZoomOut,
                                        contentDescription = strings.viewportZoomOut,
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        cameraController.centerOnGtaBounds(model.combinedBoundingBox)
                                        cameraState = cameraController.state
                                    },
                                    modifier = Modifier.testTag("viewport_center_camera")
                                ) {
                                    Icon(
                                        Icons.Default.CenterFocusStrong,
                                        contentDescription = strings.viewportCenterCamera,
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        cameraController.fitToGtaBounds(model.combinedBoundingBox)
                                        cameraState = cameraController.state
                                    },
                                    modifier = Modifier.testTag("viewport_fit_camera")
                                ) {
                                    Icon(
                                        Icons.Default.FilterCenterFocus,
                                        contentDescription = strings.viewportFitBounds,
                                        tint = SaytoColors.CyanBlue
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        cameraController.reset()
                                        cameraState = cameraController.state
                                    },
                                    modifier = Modifier.testTag("viewport_reset_camera")
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = strings.viewportResetCamera,
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Viewport rendering mode toggles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ViewportToggleChip(
                selected = options.showWireframe,
                label = strings.viewportWireframe,
                icon = Icons.Default.ViewInAr,
                testTag = "viewport_toggle_wireframe",
                onClick = { options = options.copy(showWireframe = !options.showWireframe) }
            )
            ViewportToggleChip(
                selected = options.showMaterials,
                label = strings.viewportMaterials,
                icon = Icons.Default.Palette,
                testTag = "viewport_toggle_materials",
                onClick = { options = options.copy(showMaterials = !options.showMaterials) }
            )
            ViewportToggleChip(
                selected = options.enableLighting,
                label = strings.viewportLighting,
                icon = Icons.Default.LightMode,
                testTag = "viewport_toggle_lighting",
                onClick = { options = options.copy(enableLighting = !options.enableLighting) }
            )
            ViewportToggleChip(
                selected = options.showGrid,
                label = strings.viewportGrid,
                icon = Icons.Default.GridOn,
                testTag = "viewport_toggle_grid",
                onClick = { options = options.copy(showGrid = !options.showGrid) }
            )
            ViewportToggleChip(
                selected = options.showAxes,
                label = strings.viewportAxes,
                icon = Icons.Default.CenterFocusStrong,
                testTag = "viewport_toggle_axes",
                onClick = { options = options.copy(showAxes = !options.showAxes) }
            )
        }
    }
}

@Composable
private fun ViewportToggleChip(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = SaytoColors.ElectricBlueMuted,
            selectedLabelColor = SaytoColors.CyanBlue,
            selectedLeadingIconColor = SaytoColors.CyanBlue
        ),
        modifier = Modifier.testTag(testTag)
    )
}

@Composable
private fun ViewportMessageOverlay(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SaytoColors.ElectricBlue,
                modifier = Modifier.size(38.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

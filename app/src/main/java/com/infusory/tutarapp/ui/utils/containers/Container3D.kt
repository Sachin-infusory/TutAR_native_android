// Container3D.kt - Fixed to inherit from ContainerBase
package com.infusory.tutarapp.ui.containers

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Choreographer
import android.view.SurfaceView
import android.widget.TextView
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.google.android.filament.View
import com.google.android.filament.android.UiHelper
import com.google.android.filament.utils.AutomationEngine
import com.google.android.filament.utils.KTX1Loader
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import com.infusory.tutarapp.ui.utils.containers.ControlButton
import com.infusory.tutarapp.ui.utils.containers.ButtonPosition
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Container3D @JvmOverloads constructor(
    context: Context,
    private val modelIndex: Int = 0,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ContainerBase(context, ContainerType.MODEL_3D, attrs, defStyleAttr) {

    companion object {
        init {
            Utils.init()
        }

        // Model file names - update these with your actual model files
        private val modelFiles = arrayOf(
            "Eagle.glb",
            "skeleton.glb",
            "skeleton.glb", // Replace with different models
            "Eagle.glb"     // Replace with different models
        )
    }

    // Filament components
    private var surfaceView: SurfaceView? = null
    private var uiHelper: UiHelper? = null
    private var modelViewer: ModelViewer? = null
    private val viewerContent = AutomationEngine.ViewerContent()
    private var frameCallback: FrameCallback? = null
    private var choreographer: Choreographer? = null

    // Animation state
    private var currentAnimationIndex = 0
    private var animationStartTime = System.nanoTime()
    private var currentAnimationDuration = 0f

    // Container state
    private var isInitialized = false
    private var isRenderingActive = false

    init {
        setup3DContainer()
    }

    private fun setup3DContainer() {
        val buttons = listOf(
            ControlButton(
                iconRes = android.R.drawable.ic_menu_close_clear_cancel,
                onClick = { onRemoveRequest?.invoke() },
                position = ButtonPosition.TOP_START
            ),
            ControlButton(
                iconRes = android.R.drawable.ic_menu_gallery,
                onClick = { showModelInfo() },
                position = ButtonPosition.TOP_CENTER
            ),
            ControlButton(
                iconRes = android.R.drawable.ic_menu_rotate,
                onClick = { showAnimationControls() },
                position = ButtonPosition.TOP_END
            ),
            ControlButton(
                iconRes = android.R.drawable.ic_menu_more,
                onClick = { show3DMenu() },
                position = ButtonPosition.BOTTOM_CENTER
            )
        )

        addControlButtons(buttons)
    }

    override fun initializeContent() {
        if (!isInitialized) {
            create3DView()
            isInitialized = true
        }
    }

    private fun create3DView() {
        try {
            // Create surface view for rendering
            surfaceView = SurfaceView(context).apply {
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            // Initialize UI helper
            uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply {
                isOpaque = false
            }

            // Initialize model viewer
            modelViewer = ModelViewer(surfaceView = surfaceView!!, uiHelper = uiHelper!!)

            // Set touch listener
            surfaceView?.setOnTouchListener { _, event ->
                modelViewer?.onTouchEvent(event)
                true
            }

            // Configure viewer for performance
            configureViewer()

            // Load model and setup lighting
            loadModel()
            createIndirectLight()

            // Set the content
            setContent(surfaceView!!)

            // Start rendering
            startRendering()

        } catch (e: Exception) {
            // Fallback to placeholder if Filament initialization fails
            setContent(createFallbackView())
            android.util.Log.e("Container3D", "Failed to initialize 3D view", e)
        }
    }

    private fun configureViewer() {
        modelViewer?.view?.apply {
            // Use opaque blend mode for better performance
            blendMode = View.BlendMode.OPAQUE

            // Optimize render quality for performance
            renderQuality = renderQuality.apply {
                hdrColorBuffer = View.QualityLevel.LOW
            }

            // Disable dynamic resolution for consistent performance
            dynamicResolutionOptions = dynamicResolutionOptions.apply {
                enabled = false
                quality = View.QualityLevel.LOW
            }

            // Disable MSAA for better performance
            multiSampleAntiAliasingOptions = multiSampleAntiAliasingOptions.apply {
                enabled = false
            }

            // Disable anti-aliasing for maximum performance
            antiAliasing = View.AntiAliasing.NONE

            // Disable expensive effects for performance
            ambientOcclusionOptions = ambientOcclusionOptions.apply {
                enabled = false
            }

            bloomOptions = bloomOptions.apply {
                enabled = false
            }

            screenSpaceReflectionsOptions = screenSpaceReflectionsOptions.apply {
                enabled = false
            }

            temporalAntiAliasingOptions = temporalAntiAliasingOptions.apply {
                enabled = false
            }

            fogOptions = fogOptions.apply {
                enabled = false
            }

            depthOfFieldOptions = depthOfFieldOptions.apply {
                enabled = false
            }

            vignetteOptions = vignetteOptions.apply {
                enabled = false
            }
        }
    }

    private fun loadModel() {
        val modelFile = modelFiles[modelIndex % modelFiles.size]

        try {
            val buffer = context.assets.open(modelFile).use { input ->
                val bytes = ByteArray(input.available())
                input.read(bytes)
                ByteBuffer.allocateDirect(bytes.size).apply {
                    order(ByteOrder.nativeOrder())
                    put(bytes)
                    rewind()
                }
            }

            modelViewer?.apply {
                loadModelGlb(buffer)
                transformToUnitCube()

                // Clear and setup scene
                val scene = this.scene
                val asset = this.asset

                asset?.let {
                    // Remove all entities first
                    it.entities.forEach { entity -> scene.removeEntity(entity) }

                    // Add back the main entity
                    if (it.entities.isNotEmpty()) {
                        scene.addEntity(it.entities[0])
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("Container3D", "Failed to load model: $modelFile", e)
        }
    }

    private fun createIndirectLight() {
        try {
            val ibl = "default_env_ibl.ktx"
            val buffer = readCompressedAsset(ibl)

            modelViewer?.let { viewer ->
                val indirectLight = KTX1Loader.createIndirectLight(viewer.engine, buffer)
                indirectLight.intensity = 30_000.0f

                viewer.scene.indirectLight = indirectLight
                viewerContent.indirectLight = indirectLight
            }
        } catch (e: Exception) {
            android.util.Log.e("Container3D", "Failed to create indirect light", e)
        }
    }

    private fun readCompressedAsset(assetName: String): ByteBuffer {
        val input = context.assets.open(assetName)
        val bytes = ByteArray(input.available())
        input.read(bytes)
        return ByteBuffer.wrap(bytes)
    }

    private fun startRendering() {
        if (!isRenderingActive) {
            choreographer = Choreographer.getInstance()
            frameCallback = FrameCallback()
            choreographer?.postFrameCallback(frameCallback)
            isRenderingActive = true
        }
    }

    private fun stopRendering() {
        frameCallback?.let { callback ->
            choreographer?.removeFrameCallback(callback)
        }
        frameCallback = null
        isRenderingActive = false
    }

    private inner class FrameCallback : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (isInitialized && isRenderingActive) {
                choreographer?.postFrameCallback(this)
                modelViewer?.render(frameTimeNanos)
                handleAnimation(frameTimeNanos)
            }
        }

        private fun handleAnimation(frameTimeNanos: Long) {
            modelViewer?.animator?.apply {
                if (animationCount > 0) {
                    val elapsedTimeSeconds = (frameTimeNanos - animationStartTime).toDouble() / 1000000000

                    if (currentAnimationDuration == 0f) {
                        currentAnimationDuration = getAnimationDuration(currentAnimationIndex)
                    }

                    if (elapsedTimeSeconds >= currentAnimationDuration) {
                        // Move to next animation
                        currentAnimationIndex = (currentAnimationIndex + 1) % animationCount
                        animationStartTime = frameTimeNanos
                        currentAnimationDuration = getAnimationDuration(currentAnimationIndex)
                        applyAnimation(currentAnimationIndex, 0f)
                    } else {
                        applyAnimation(currentAnimationIndex, elapsedTimeSeconds.toFloat())
                    }

                    updateBoneMatrices()
                }
            }
        }
    }

    private fun createFallbackView(): android.view.View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16))
            setBackgroundColor(Color.parseColor("#263238"))

            addView(TextView(context).apply {
                text = "🎲"
                textSize = 48f
                gravity = android.view.Gravity.CENTER
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            })

            addView(TextView(context).apply {
                text = "3D Model Container\n(Model ${modelIndex + 1})\nFilament not available"
                textSize = 12f
                gravity = android.view.Gravity.CENTER
                setTextColor(Color.LTGRAY)
                setPadding(0, dpToPx(8), 0, 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
        }
    }

    private fun showModelInfo() {
        val modelFile = modelFiles[modelIndex % modelFiles.size]
        val info = """
            Container: ${modelIndex + 1}
            Model: $modelFile
            Animations: ${modelViewer?.animator?.animationCount ?: 0}
            Entities: ${modelViewer?.asset?.entities?.size ?: 0}
        """.trimIndent()

        AlertDialog.Builder(context)
            .setTitle("3D Model Information")
            .setMessage(info)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showAnimationControls() {
        val animator = modelViewer?.animator
        if (animator == null || animator.animationCount == 0) {
            android.widget.Toast.makeText(context, "No animations available", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        val animationNames = (0 until animator.animationCount).map { index ->
            "${index + 1}. ${animator.getAnimationName(index)}"
        }.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle("Select Animation")
            .setSingleChoiceItems(animationNames, currentAnimationIndex) { dialog, which ->
                switchToAnimation(which)
                android.widget.Toast.makeText(context, "Switched to: ${animationNames[which]}", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun show3DMenu() {
        val options = arrayOf(
            "Reset View",
            "Performance Stats",
            "Model Details",
            "Toggle Rendering"
        )

        AlertDialog.Builder(context)
            .setTitle("3D Model Options")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> resetView()
                    1 -> showPerformanceStats()
                    2 -> showModelDetails()
                    3 -> toggleRendering()
                }
            }
            .show()
    }

    private fun resetView() {
        modelViewer?.transformToUnitCube()
        android.widget.Toast.makeText(context, "View reset", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun showPerformanceStats() {
        val fps = if (isRenderingActive) "~60 FPS (optimized)" else "Paused"
        android.widget.Toast.makeText(context, "Performance: $fps", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun showModelDetails() {
        val modelFile = modelFiles[modelIndex % modelFiles.size]
        val details = """
            Model File: $modelFile
            Current Animation: ${getCurrentAnimationInfo()}
            Rendering: ${if (isRenderingActive) "Active" else "Paused"}
        """.trimIndent()

        AlertDialog.Builder(context)
            .setTitle("Model Details")
            .setMessage(details)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun toggleRendering() {
        if (isRenderingActive) {
            stopRendering()
            android.widget.Toast.makeText(context, "Rendering paused", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            startRendering()
            android.widget.Toast.makeText(context, "Rendering resumed", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // Public methods for external control
    fun switchToAnimation(animationIndex: Int) {
        modelViewer?.animator?.apply {
            if (animationIndex >= 0 && animationIndex < animationCount) {
                currentAnimationIndex = animationIndex
                animationStartTime = System.nanoTime()
                currentAnimationDuration = getAnimationDuration(animationIndex)
            }
        }
    }

    fun getCurrentAnimationInfo(): String {
        return modelViewer?.animator?.let { animator ->
            if (animator.animationCount > 0) {
                "${animator.getAnimationName(currentAnimationIndex)} (${currentAnimationIndex + 1}/${animator.animationCount})"
            } else {
                "No animations"
            }
        } ?: "No animator"
    }

    fun pauseRendering() {
        stopRendering()
    }

    fun resumeRendering() {
        startRendering()
    }

    // Lifecycle management
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (isInitialized && !isRenderingActive) {
            startRendering()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopRendering()
        uiHelper?.detach()
    }

    // Override ContainerBase methods
    override fun getDefaultWidth(): Int = dpToPx(350)
    override fun getDefaultHeight(): Int = dpToPx(350)

    override fun getCustomSaveData(): Map<String, Any> {
        val baseData = super.getCustomSaveData().toMutableMap()
        baseData.putAll(mapOf(
            "modelIndex" to modelIndex,
            "currentAnimationIndex" to currentAnimationIndex,
            "isRenderingActive" to isRenderingActive
        ))
        return baseData
    }

    override fun loadCustomSaveData(data: Map<String, Any>) {
        super.loadCustomSaveData(data)

        data["currentAnimationIndex"]?.let {
            if (it is Int) currentAnimationIndex = it
        }
        data["isRenderingActive"]?.let {
            if (it is Boolean && it && !isRenderingActive) {
                startRendering()
            }
        }
    }
}
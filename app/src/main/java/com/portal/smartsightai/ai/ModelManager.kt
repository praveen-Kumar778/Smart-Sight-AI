package com.portal.smartsightai.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
// import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import javax.inject.Inject
import javax.inject.Singleton

data class DetectionResult(
    val objects: List<DetectedObject>,
    val labels: List<ImageLabel>,
    val text: String,
    val aiAnalysis: AIAnalysis,
    val timestamp: Long = System.currentTimeMillis()
)

data class DetectedObject(
    val label: String,
    val confidence: Float,
    val boundingBox: Rect
)

data class ImageLabel(
    val text: String,
    val confidence: Float
)

data class AIAnalysis(
    val sceneType: String,
    val sentiment: String,
    val recommendations: List<String>,
    val timestamp: Long = System.currentTimeMillis()
)
@Singleton
class ModelManager @Inject constructor(private val context: Context) {

    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableClassification()
            .enableMultipleObjects()
            .build()
    )

    private val imageLabeler =
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.7f).build())

    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private var tfliteInterpreter: Interpreter? = null

    private val _isModelReady = MutableStateFlow(false)
    val isModelReady: StateFlow<Boolean> = _isModelReady

    init {
        loadCustomModel()
    }

    private fun loadCustomModel() {
        try {
            val model = loadModelFile(context, "custom_model.tflite")
            tfliteInterpreter = Interpreter(model)
            _isModelReady.value = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun analyzeImage(bitmap: Bitmap): DetectionResult {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val currentTimestamp = System.currentTimeMillis()
        val objectsResult = detectObjects(inputImage)
        val labelsResult = labelImage(inputImage)
        val textResult = recognizeText(inputImage)
        val aiAnalysis = performAIAnalysis(bitmap, objectsResult, labelsResult)

        return DetectionResult(
            objects = objectsResult,
            labels = labelsResult,
            text = textResult,
            aiAnalysis = aiAnalysis.copy(timestamp = currentTimestamp),
            timestamp = currentTimestamp
        )
    }

    private suspend fun detectObjects(image: InputImage): List<DetectedObject> {
        return try {
            val results = objectDetector.process(image).await()
            results.map { result ->
                val label = result.labels.firstOrNull()
                DetectedObject(
                    label = label?.text ?: "Object",
                    confidence = label?.confidence ?: 0f,
                    boundingBox = result.boundingBox ?: Rect()
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
    private suspend fun labelImage(image: InputImage): List<ImageLabel> {
        return try {
            val results = imageLabeler.process(image).await()
            results.map { label ->
                ImageLabel(
                    text = label.text,
                    confidence = label.confidence
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun recognizeText(image: InputImage): String {
        return try {
            val result = textRecognizer.process(image).await()
            result.text
        } catch (e: Exception) {
            ""
        }
    }

    private suspend fun performAIAnalysis(
        bitmap: Bitmap,
        objects: List<DetectedObject>,
        labels: List<ImageLabel>
    ): AIAnalysis {

        val inputData = preprocessImageForModel(bitmap)
        val outputData = Array(1) { FloatArray(10) }

        tfliteInterpreter?.run(inputData, outputData)
        val sceneType = classifyScene(objects, labels)
        val sentiment = analyzeSentiment(labels)
        val recommendations = generateRecommendations(sceneType, objects)

        return AIAnalysis(
            sceneType = sceneType,
            sentiment = sentiment,
            recommendations = recommendations,
            timestamp = System.currentTimeMillis()
        )
    }

    private fun preprocessImageForModel(bitmap: Bitmap): ByteBuffer {
        val modelInputSize = 224
        val scaledBitmap =
            android.graphics.Bitmap.createScaledBitmap(bitmap, modelInputSize, modelInputSize, true)

        val inputBuffer = ByteBuffer.allocateDirect(4 * modelInputSize * modelInputSize * 3)

        inputBuffer.order(ByteOrder.nativeOrder())

        val pixels = IntArray(modelInputSize * modelInputSize)
        scaledBitmap.getPixels(pixels, 0, modelInputSize, 0, 0, modelInputSize, modelInputSize)

        for (pixel in pixels) {
            val r = (pixel shr 16 and 0xFF) / 255.0f
            val g = (pixel shr 8 and 0xFF) / 255.0f
            val b = (pixel and 0xFF) / 255.0f

            inputBuffer.putFloat(r)
            inputBuffer.putFloat(g)
            inputBuffer.putFloat(b)
        }
        return inputBuffer
    }

    private fun classifyScene(objects: List<DetectedObject>, labels: List<ImageLabel>): String {
        return when {
            objects.any { it.label.contains("person") } -> "portrait"
            objects.any { it.label.contains("car") || it.label.contains("vehicle") } -> "traffic"

            labels.any { it.text.contains("food") } -> "food"
            labels.any { it.text.contains("nature") } -> "nature"
            else -> "general"
        }
    }

    private fun analyzeSentiment(labels: List<ImageLabel>): String {
        val positiveWords = listOf("beautiful", "happy", "love", "good", "great")
        val negativeWords = listOf("sad","bad","ugly","dangerous","warning")

        val labelTexts = labels.joinToString(" ") {it.text.lowercase()}

        return when {
            positiveWords.any {labelTexts.contains(it)} -> "positive"
            negativeWords.any { labelTexts.contains(it) } -> "negative"
            else -> "neutral"
        }
    }

    private fun generateRecommendations(sceneType: String,objects: List<DetectedObject>) : List<String> {
        return when (sceneType) {
            "portrait" -> listOf(
                "Good lighting detected",
                "Try portrait mode for better results",
                "Consider adjusting composition"
            )
            "food" -> listOf(
                "Use natural lighting for food photos",
                "Try top-down angle for dishes",
                "Add props for better presentation"
            )
            "nature" -> listOf(
                "Great nature shot!",
                "Try golden hour for best lighting",
                "Include leading lines in composition"
            )
            else -> listOf(
                "Try different angles",
                "Ensure good lighting",
                "Focus on main subject"
            )
        }
    }

    fun close(){
        tfliteInterpreter?.close()
        objectDetector.close()
        imageLabeler.close()
        textRecognizer.close()
    }

    fun loadModelFile(context: Context, modelName: String): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(modelName)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength

        return fileChannel.map(
            FileChannel.MapMode.READ_ONLY,
            startOffset,
            declaredLength
        )
    }
}

package com.example.skindiagnosis

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

object ModelProcessor {

    private const val TAG = "ModelProcessor"
    private const val MODEL_PATH = "android_model.tflite"
    private const val INPUT_SIZE = 299 // Xception 模型输入尺寸
    private const val NUM_CLASSES = 7  // 分类数量

    // 皮肤疾病类别 (与训练时顺序一致)
    private val DISEASE_CLASSES = arrayOf(
        "色素痣",        // melanocytic nevi
        "黑色素瘤",      // melanoma
        "良性角化病",    // benign keratosis
        "基底细胞癌",    // basal cell carcinoma
        "光化性角化病",  // actinic keratosis
        "血管病变",       // vascular lesion
        "识别失败"
    )

    // 诊断建议
    private val DIAGNOSIS_ADVICE = mapOf(
        "色素痣" to "常见良性皮肤病变，建议定期观察变化情况",
        "黑色素瘤" to "⚠️ 高风险病变！建议立即就医进行专业检查",
        "良性角化病" to "通常为良性，但建议皮肤科随访检查",
        "基底细胞癌" to "建议尽早就医进行专业诊断和治疗",
        "光化性角化病" to "癌前病变，建议尽早就医并注意防晒",
        "血管病变" to "多为良性，如变化明显建议就医评估",
        "识别失败" to "请上传正确人体皮肤照片或者拍摄人体皮肤照片"
    )

    private var interpreter: Interpreter? = null
    private var isInitialized = false

    /**
     * 初始化 TFLite 模型
     */
    @Synchronized
    fun initialize(context: Context) {
        if (isInitialized) return

        try {
            val modelBuffer = loadModelFile(context)

            // 配置解释器选项 - 仅使用CPU
            val options = Interpreter.Options().apply {
                setNumThreads(4) // 设置线程数
            }

            // 创建解释器
            interpreter = Interpreter(modelBuffer, options)
            isInitialized = true
            Log.i(TAG, "✅ 模型初始化成功 (CPU模式)")

            // 验证模型
            verifyModelCompatibility()

        } catch (e: Exception) {
            Log.e(TAG, "❌ 模型初始化失败: ${e.message}", e)
            throw RuntimeException("模型加载失败: ${e.message}")
        }
    }

    /**
     * 处理图像并返回诊断结果
     */
    fun processImage(context: Context, bitmap: Bitmap): String {
        if (!isInitialized) {
            initialize(context)
        }

        if (interpreter == null) {
            return "诊断失败: 模型未初始化"
        }

        return try {
            // 1. 预处理图像
            val inputTensor = preprocessImage(bitmap)

            // 2. 创建输出缓冲区
            val outputBuffer = TensorBuffer.createFixedSize(
                intArrayOf(NUM_CLASSES),
                org.tensorflow.lite.DataType.FLOAT32
            )

            // 3. 执行推理
            val startTime = System.currentTimeMillis()
            interpreter?.run(inputTensor.buffer, outputBuffer.buffer.rewind())
            val inferenceTime = System.currentTimeMillis() - startTime

            // 4. 处理结果
            processResults(outputBuffer.floatArray, inferenceTime)

        } catch (e: Exception) {
            Log.e(TAG, "❌ 图像处理失败: ${e.message}", e)
            "诊断失败: ${e.message ?: "未知错误"}"
        }
    }

    /**
     * 预处理图像 (与Python端一致)
     */
    private fun preprocessImage(bitmap: Bitmap): TensorImage {
        // 调整大小到299x299
        val resizedBitmap = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)

        // 转换为TensorImage
        val tensorImage = TensorImage(org.tensorflow.lite.DataType.FLOAT32)
        tensorImage.load(resizedBitmap)

        // 应用Xception预处理 (归一化到[-1, 1])
        return applyXceptionPreprocessing(tensorImage)
    }

    /**
     * 应用Xception预处理: x = x / 127.5 - 1.0
     */
    private fun applyXceptionPreprocessing(input: TensorImage): TensorImage {
        // 1. 获取输入的 TensorBuffer（包含数据和形状）
        val inputBuffer = input.tensorBuffer

        // 2. 创建输出 TensorBuffer（复用输入的形状和数据类型）
        val outputBuffer = TensorBuffer.createFixedSize(
            inputBuffer.shape,
            inputBuffer.dataType
        )

        // 3. 获取浮点数组进行预处理
        val floatArray = inputBuffer.floatArray
        for (i in floatArray.indices) {
            floatArray[i] = floatArray[i] / 127.5f - 1.0f
        }

        // 4. 将处理后的数据加载到输出 Buffer
        outputBuffer.loadArray(floatArray)

        // 5. 将输出 Buffer 包装为 TensorImage 返回
        return TensorImage(input.dataType).apply {
            load(outputBuffer)
        }
    }

    /**
     * 处理模型输出结果
     */
    private fun processResults(probabilities: FloatArray, inferenceTime: Long): String {
        // 找出最高概率的类别
        var maxIndex = 0
        var maxProb = probabilities[0]

        for (i in 1 until probabilities.size) {
            if (probabilities[i] > maxProb) {
                maxProb = probabilities[i]
                maxIndex = i
            }
        }

        // 获取疾病名称和建议
        val diseaseName = if (maxIndex < DISEASE_CLASSES.size) DISEASE_CLASSES[maxIndex] else "未知疾病"
        val advice = DIAGNOSIS_ADVICE[diseaseName] ?: "建议尽早就医进行专业诊断"
        val confidence = maxProb * 100

        // 生成结果文本
        return """
        诊断结果: $diseaseName
        置信度: ${"%.1f".format(confidence)}%
        
        医学建议: $advice
        
        处理时间: ${inferenceTime}ms
        (此结果仅供参考，不能替代专业医疗诊断)
        """.trimIndent()
    }

    /**
     * 验证模型兼容性
     */
    private fun verifyModelCompatibility() {
        if (interpreter == null) return

        val inputShape = interpreter!!.getInputTensor(0).shape()
        val outputShape = interpreter!!.getOutputTensor(0).shape()

        Log.i(TAG, "输入张量形状: ${inputShape.contentToString()}")
        Log.i(TAG, "输出张量形状: ${outputShape.contentToString()}")
    }

    /**
     * 加载模型文件
     */
    private fun loadModelFile(context: Context): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(MODEL_PATH)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength

        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    /**
     * 释放资源
     */
    fun close() {
        interpreter?.close()
        interpreter = null
        isInitialized = false
        Log.i(TAG, "模型资源已释放")
    }
}

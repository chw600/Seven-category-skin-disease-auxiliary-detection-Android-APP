package com.example.skindiagnosis

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat.startActivity
import com.example.skindiagnosis.databinding.ActivityMainBinding
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var selectedImage: Bitmap? = null

    private val galleryLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { loadImageFromUri(it) }
    }

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            selectedImage = bitmap
            binding.previewImage.setImageBitmap(bitmap)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnGallery.setOnClickListener {
            galleryLauncher.launch("image/*")
        }

        binding.btnCamera.setOnClickListener {
            if (CameraUtils.hasCameraPermission(this)) {
                cameraLauncher.launch(null)
            } else {
                CameraUtils.requestCameraPermission(this)
            }
        }

        binding.previewImage.setOnClickListener {
            selectedImage?.let {
                startDiagnosis(it)
            } ?: run {
                Toast.makeText(this, "请先选择或拍摄图片", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadImageFromUri(uri: Uri) {
        try {
            contentResolver.openInputStream(uri)?.use { inputStream ->
                selectedImage = MediaStore.Images.Media.getBitmap(contentResolver, uri)
                binding.previewImage.setImageBitmap(selectedImage)
            }
        } catch (e: IOException) {
            e.printStackTrace()
            Toast.makeText(this, "加载图片失败", Toast.LENGTH_SHORT).show()
        }
    }

    // 处理诊断结果
    private fun startDiagnosis(bitmap: Bitmap) {
        Thread {
            try {
                val result = ModelProcessor.processImage(this, bitmap)
                runOnUiThread {
                    navigateToResult(result, bitmap)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "诊断失败: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    // 在 MainActivity 类内新增此方法
    private fun saveBitmapToCache(bitmap: Bitmap): Uri {
        val fileName = "temp_diagnosis_image.jpg"
        val file = File(cacheDir, fileName)

        // 将 Bitmap 写入文件
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }

        return Uri.fromFile(file)
    }

    // 修改原有的 navigateToResult 方法
    private fun navigateToResult(diagnosis: String, bitmap: Bitmap) {
        // 1. 保存图片并获取 Uri
        val imageUri = saveBitmapToCache(bitmap)

        // 2. 传递 诊断结果 和 图片Uri
        val intent = Intent(this, ResultActivity::class.java).apply {
            putExtra(ResultActivity.EXTRA_DIAGNOSIS, diagnosis)
//            putExtra(ResultActivity.EXTRA_IMAGE, bitmap)
            putExtra(ResultActivity.EXTRA_IMAGE_URI, imageUri.toString()) // 注意这里传的是 String
        }
        startActivity(intent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                cameraLauncher.launch(null)
            } else {
                Toast.makeText(this, "需要相机权限才能拍照", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

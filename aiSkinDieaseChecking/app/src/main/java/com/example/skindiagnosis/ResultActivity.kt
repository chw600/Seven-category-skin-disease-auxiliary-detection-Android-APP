package com.example.skindiagnosis

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.appcompat.app.AppCompatActivity
import com.example.skindiagnosis.databinding.ActivityResultBinding
import java.io.File
import java.io.IOException

class ResultActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_DIAGNOSIS = "diagnosis_result"
        const val EXTRA_IMAGE = "diagnosis_image"
        const val EXTRA_IMAGE_URI = "extra_image_uri" // 新增的 Key
    }

    private lateinit var binding: ActivityResultBinding

    // 显示结果
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityResultBinding.inflate(layoutInflater)
        setContentView(binding.root)

        intent?.let { intent ->
            val diagnosis = intent.getStringExtra(EXTRA_DIAGNOSIS) ?: "无结果"
            val image = intent.getParcelableExtra<Bitmap>(EXTRA_IMAGE)
            val imageUriString = intent.getStringExtra(EXTRA_IMAGE_URI)

            binding.diagnosisText.text = diagnosis
//            image?.let { binding.resultImage.setImageBitmap(it) }
            // 2. 加载图片
            imageUriString?.let {
                val uri = Uri.parse(it)
                try {
                    // 使用 contentResolver 加载 Uri
                    val bitmap = MediaStore.Images.Media.getBitmap(contentResolver, uri)
                     binding.resultImage.setImageBitmap(bitmap) // 显示图片
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }

            binding.btnBack.setOnClickListener { finish() }
        }
    }

    // (可选) 在页面销毁时清理临时文件，避免占用空间
    override fun onDestroy() {
        super.onDestroy()
        intent.getStringExtra(EXTRA_IMAGE_URI)?.let { uriStr ->
            val file = File(Uri.parse(uriStr).path ?: return)
            if (file.exists()) {
                file.delete()
            }
        }
    }

}

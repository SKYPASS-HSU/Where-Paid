package com.wherepaid.app.feature.report.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * 공유 카드 이미지를 다른 앱에 넘긴다.
 * 이미지는 앱 캐시의 `share/` 폴더에 한 장만 두고 매번 덮어쓴다 (매니페스트의 FileProvider).
 */
object StoryShare {
    private const val INSTAGRAM = "com.instagram.android"
    private const val FILE_NAME = "wherepaid-report-card.png"

    /**
     * 인스타그램 공유 화면으로 바로 보낸다 (스토리를 고르는 화면).
     * 인스타그램의 "스토리 바로 올리기" 인텐트는 페이스북 앱 ID가 있어야 해서 쓰지 않는다.
     * 인스타그램이 없으면 false: 화면은 [shareToOtherApps]로 넘어간다.
     */
    fun shareToInstagram(context: Context, bitmap: Bitmap): Boolean {
        val intent = sendIntent(context, bitmap).setPackage(INSTAGRAM)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun shareToOtherApps(context: Context, bitmap: Bitmap) {
        context.startActivity(Intent.createChooser(sendIntent(context, bitmap), "리포트 카드 공유"))
    }

    private fun sendIntent(context: Context, bitmap: Bitmap): Intent {
        val uri = save(context, bitmap)
        return Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(null, uri) }
            .addFlags(if (context is android.app.Activity) 0 else Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun save(context: Context, bitmap: Bitmap): Uri {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, FILE_NAME)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(context, "${context.packageName}.reportshare", file)
    }
}

package vn.projectb.keyboard.media

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * androidx.core.content.FileProvider 1.15.0 kiểm tra tiền tố bằng dấu '/' cứng trong belongsToRoot
 * và cache đường dẫn theo authority trong sCache, nên chạy Robolectric trên Windows luôn trượt
 * hoặc lệch temp dir giữa các test. Shadow này vẫn đọc provider + media_paths.xml thật từ manifest.
 */
@Implements(FileProvider::class)
class ShadowFileProvider {
    companion object {
        @JvmStatic
        @Implementation
        fun getUriForFile(context: Context, authority: String, file: File): Uri {
            val info = context.packageManager.resolveContentProvider(authority, PackageManager.GET_META_DATA)
                ?: throw IllegalArgumentException("Couldn't find meta-data for provider with authority $authority")
            val parser = info.loadXmlMetaData(context.packageManager, "android.support.FILE_PROVIDER_PATHS")
                ?: throw IllegalArgumentException("Missing android.support.FILE_PROVIDER_PATHS meta-data")

            val roots = mutableListOf<Pair<String, File>>()
            parser.use { xml ->
                while (xml.next() != XmlResourceParser.END_DOCUMENT) {
                    if (xml.eventType != XmlResourceParser.START_TAG) continue
                    val name = xml.getAttributeValue(null, "name") ?: continue
                    val path = xml.getAttributeValue(null, "path") ?: ""
                    val base = when (xml.name) {
                        "files-path" -> context.filesDir
                        "cache-path" -> context.cacheDir
                        else -> null
                    } ?: continue
                    roots += name to File(base, path).canonicalFile
                }
            }

            val target = file.canonicalFile
            val targetPath = target.toPath()
            val match = roots
                .filter { targetPath.startsWith(it.second.toPath()) }
                .maxByOrNull { it.second.path.length }
                ?: throw IllegalArgumentException("Failed to find configured root that contains $target")

            val relative = match.second.toPath().relativize(targetPath).toString().replace(File.separatorChar, '/')
            val encodedPath = "${Uri.encode(match.first)}/${Uri.encode(relative, "/")}"
            return Uri.Builder().scheme("content").authority(authority).encodedPath(encodedPath).build()
        }
    }
}

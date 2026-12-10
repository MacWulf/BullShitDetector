package bsd.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

class PhotoStore(private val context: Context) {
    private val directory get() = File(context.filesDir,"photos").apply { mkdirs() }
    fun newCapture(): Pair<String,Uri> {
        val id=UUID.randomUUID().toString()+".jpg"
        val file=File(directory,id).apply { createNewFile() }
        return id to FileProvider.getUriForFile(context,context.packageName+".photos",file)
    }
    fun valid(id: String): Boolean = file(id)?.let { it.isFile && it.length() in 1..MAX_SIZE } ?: false
    fun preview(id:String):Bitmap = decode(id,640)

    private fun decode(id:String,maxEdge:Int):Bitmap {
        val image=file(id) ?: error("invalid_photo")
        require(valid(id))
        // The platform decoder applies EXIF rotation and reflection to the pixels, not just the preview.
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(image)) { decoder, info, _ ->
            val (width,height)=info.size.let { it.width to it.height }
            require(width>0 && height>0 && width.toLong()*height<=100_000_000L)
            val largest=maxOf(width,height)
            if(largest>maxEdge) decoder.setTargetSize(
                (width.toLong()*maxEdge/largest).toInt().coerceAtLeast(1),
                (height.toLong()*maxEdge/largest).toInt().coerceAtLeast(1))
            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    fun dataUrl(id:String):String {
        val bitmap=decode(id,2048)
        try {
            val bytes=java.io.ByteArrayOutputStream()
            require(bitmap.compress(Bitmap.CompressFormat.JPEG,85,bytes))
            require(bytes.size()<=MAX_SIZE)
            return "data:image/jpeg;base64,"+java.util.Base64.getEncoder().encodeToString(bytes.toByteArray())
        } finally {bitmap.recycle()}
    }
    fun delete(id: String) { file(id)?.delete() }
    private fun file(id: String): File? =
        if (id.matches(Regex("[a-f0-9-]{36}\\.jpg"))) File(directory,id) else null
    fun import(uri: Uri): String {
        val id=UUID.randomUUID().toString()+".jpg"
        val output=File(directory,id)
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input)
                output.outputStream().use { out ->
                    val buffer=ByteArray(8192); var total=0L
                    while(true) {
                        val n=input.read(buffer); if(n<0) break
                        total+=n; require(total<=MAX_SIZE); out.write(buffer,0,n)
                    }
                    require(total>0)
                }
            }
            return id
        } catch(e: Exception) { output.delete(); throw e }
    }
    companion object { const val MAX_SIZE=15L*1024*1024 }
}

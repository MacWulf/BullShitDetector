package bsd.app.data

import android.content.Context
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

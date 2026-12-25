package androidx.media3.extractor.metadata.id3

class TextInformationFrame(val id: String, val description: String?, val values: List<String>)

class BinaryFrame(val id: String, val data: ByteArray)

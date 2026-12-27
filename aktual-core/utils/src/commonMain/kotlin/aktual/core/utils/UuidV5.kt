package aktual.core.utils

import kotlin.uuid.Uuid
import okio.Buffer

// RFC 9562 section 5.5. The same namespace and name always give the same UUID
fun uuidV5(namespace: Uuid, name: String): Uuid {
  val hash = Buffer().write(namespace.toByteArray()).writeUtf8(name).sha1().toByteArray()
  val bytes = hash.copyOf(Uuid.SIZE_BYTES)
  bytes[VERSION_BYTE] = bytes[VERSION_BYTE].withTopBits(VERSION, count = 4)
  bytes[VARIANT_BYTE] = bytes[VARIANT_BYTE].withTopBits(VARIANT, count = 2)
  return Uuid.fromByteArray(bytes)
}

private fun Byte.withTopBits(bits: Int, count: Int): Byte {
  val rest = Byte.SIZE_BITS - count
  return (bits shl rest or (toInt() and (1 shl rest) - 1)).toByte()
}

private const val VERSION = 5
private const val VARIANT = 2
private const val VERSION_BYTE = 6
private const val VARIANT_BYTE = 8

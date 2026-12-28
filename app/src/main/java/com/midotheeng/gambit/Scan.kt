package com.midotheeng.gambit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

/** A position read from a photo, plus whose move it is. */
class ScanResult(val board: IntArray, val whiteToMove: Boolean?)

/** A scanned position kept as a puzzle you can come back to. */
class ScannedPuzzle(val id: Long, val fen: String, var solved: Boolean = false)

/**
 * Turns a photo of a chess diagram or a real board into a position, using the user's own Gemini key
 * (one request per scan). The result always goes to an editable board, because no reader is perfect.
 */
object Scan {
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).build()
    private const val MODEL = "gemini-flash-latest"

    val saved = mutableListOf<ScannedPuzzle>()
    private var file: File? = null

    fun init(dir: File) {
        if (file != null) return
        file = File(dir, "scanned.json")
        runCatching {
            val a = JSONArray(file!!.readText())
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                saved += ScannedPuzzle(o.getLong("id"), o.getString("fen"), o.optBoolean("ok"))
            }
        }
    }

    fun save() {
        val a = JSONArray()
        saved.forEach { a.put(JSONObject().put("id", it.id).put("fen", it.fen).put("ok", it.solved)) }
        runCatching { file?.writeText(a.toString()) }
        Store.bump()
    }

    fun keep(fen: String): ScannedPuzzle {
        saved.firstOrNull { it.fen == fen }?.let { return it }
        val p = ScannedPuzzle(System.currentTimeMillis(), fen)
        saved.add(0, p)
        save()
        return p
    }

    fun remove(p: ScannedPuzzle) { saved.remove(p); save() }

    /** Loads the photo upright and small enough to send quickly (and cheaply). */
    fun loadImage(ctx: Context, uri: Uri, maxSide: Int = 1280): Bitmap {
        val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        val rotation = runCatching {
            when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (rotation != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
        val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        if (scale < 1f) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
        return bmp
    }

    private val PROMPT = """
        You are reading a chess position from a photo. It may be a printed book diagram or a real board.
        Work out which square every piece stands on. Use the board's coordinate labels if they are printed.
        If there are no labels, assume White plays up the board from the bottom of the picture, unless the
        pieces clearly show the board is the other way round.
        Book diagrams often show whose move it is (e.g. "White to move", a small triangle, or a dot next to the board).
        Reply with JSON only: {"ranks": [8 strings], "to_move": "w" | "b" | "?"}
        "ranks" lists rank 8 first and rank 1 last. Each string has exactly 8 characters for files a to h:
        K Q R B N P for White pieces, k q r b n p for Black pieces, and . for an empty square.
    """.trimIndent()

    private var reader: com.midotheeng.gambit.chess.SquareReader? = null

    /**
     * Reads the board on the device, no key and no internet: [corners] are the board's four corners in the
     * photo (top-left, top-right, bottom-right, bottom-left), White assumed at the bottom.
     */
    fun readOffline(ctx: Context, bmp: Bitmap, corners: FloatArray): IntArray {
        val r = reader ?: ctx.assets.open("squares.bin").use { com.midotheeng.gambit.chess.SquareReader(it) }.also { reader = it }
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return r.readBoard(px, bmp.width, bmp.height, corners)
    }

    /** Finds the board's four corners in the photo, or null. */
    fun findBoard(bmp: Bitmap): FloatArray? {
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return com.midotheeng.gambit.chess.SquareReader.detect(px, bmp.width, bmp.height)
    }

    /** Sends the photo to Gemini and returns the board it read (index 0 = a1 … 63 = h8). */
    fun read(bmp: Bitmap): ScanResult {
        val key = Store.geminiKey
        if (key.isBlank()) throw RuntimeException(t("حط مفتاح Gemini الأول.", "Add your Gemini key first."))
        val jpeg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
                .put(JSONObject().put("text", PROMPT))
                .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))))
            )))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0))
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent?key=$key")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val text = http.newCall(req).execute().use { r ->
            val s = r.body?.string() ?: ""
            if (!r.isSuccessful) {
                val msg = runCatching { JSONObject(s).getJSONObject("error").optString("message") }.getOrNull().orEmpty()
                throw RuntimeException(when (r.code) {
                    400, 403 -> t("المفتاح مش شغال: ", "The key isn't working: ") + msg
                    429 -> t("خلصت حصة Gemini دلوقتي. جرّب بعد شوية.", "Gemini quota used up for now. Try again later.")
                    else -> "Gemini ${r.code} $msg"
                })
            }
            JSONObject(s).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        }
        val o = JSONObject(text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```"))
        val ranks = o.getJSONArray("ranks")
        val board = IntArray(64)
        for (i in 0 until minOf(8, ranks.length())) {
            val row = ranks.getString(i).replace(" ", "")
            val rank = 7 - i
            for (f in 0 until minOf(8, row.length)) {
                val ch = row[f]
                val tp = "pnbrqk".indexOf(ch.lowercaseChar()) + 1
                if (tp > 0) board[rank * 8 + f] = if (ch.isUpperCase()) tp else -tp
            }
        }
        val to = o.optString("to_move")
        return ScanResult(board, when (to) { "w" -> true; "b" -> false; else -> null })
    }

    /** Builds a FEN from an edited board; castling only where king and rook still stand at home. */
    fun fen(board: IntArray, whiteToMove: Boolean): String {
        val sb = StringBuilder()
        for (r in 7 downTo 0) {
            var empty = 0
            for (f in 0..7) {
                val p = board[r * 8 + f]
                if (p == 0) { empty++; continue }
                if (empty > 0) { sb.append(empty); empty = 0 }
                val c = "pnbrqk"[kotlin.math.abs(p) - 1]
                sb.append(if (p > 0) c.uppercaseChar() else c)
            }
            if (empty > 0) sb.append(empty)
            if (r > 0) sb.append('/')
        }
        var castle = ""
        if (board[4] == 6 && board[7] == 4) castle += "K"
        if (board[4] == 6 && board[0] == 4) castle += "Q"
        if (board[60] == -6 && board[63] == -4) castle += "k"
        if (board[60] == -6 && board[56] == -4) castle += "q"
        return "$sb ${if (whiteToMove) "w" else "b"} ${castle.ifEmpty { "-" }} - 0 1"
    }

    /** null if the position can be played, otherwise what's wrong with it. */
    fun problem(board: IntArray, whiteToMove: Boolean): String? {
        if (board.count { it == 6 } != 1 || board.count { it == -6 } != 1)
            return t("لازم يبقى فيه ملك أبيض واحد وملك أسود واحد.", "There must be exactly one white king and one black king.")
        if ((0..7).any { board[it] == 1 || board[it] == -1 } || (56..63).any { board[it] == 1 || board[it] == -1 })
            return t("مينفعش عسكري في الصف الأول أو الأخير.", "Pawns can't stand on the first or last rank.")
        val p = runCatching { com.midotheeng.gambit.chess.Position.fromFen(fen(board, whiteToMove)) }.getOrNull()
            ?: return t("الوضع ده مش مظبوط.", "That position isn't valid.")
        val other = if (whiteToMove) -1 else 1
        val k = p.kingSquare(other)
        if (k >= 0 && p.attacked(k, if (whiteToMove) 1 else -1))
            return t("الملك اللي مش عليه الدور في كش. غالبًا الدور غلط.", "The side not to move is in check, so the side to move is probably wrong.")
        if (p.legalMoves().isEmpty()) return t("مفيش نقلات في الوضع ده (مات أو تعادل).", "No moves in this position (mate or stalemate).")
        return null
    }
}

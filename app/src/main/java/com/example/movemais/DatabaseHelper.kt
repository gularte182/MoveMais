
package com.example.movemais

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteConstraintException
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class Usuario(
    val id: Long,
    val nome: String,
    val email: String
)

data class Atividade(
    val id: Long,
    val usuarioId: Long,
    val tipo: String,
    val distanciaKm: Double,
    val tempoSegundos: Int,
    val calorias: Int,
    val data: Long
)

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "movemais.db", null, 1) {

    companion object {
        private const val ITERATIONS = 120_000
        private const val KEY_LENGTH = 256
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {

        db.execSQL("""
            CREATE TABLE usuarios (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nome TEXT NOT NULL,
                email TEXT NOT NULL COLLATE NOCASE UNIQUE,
                senha_hash TEXT NOT NULL,
                senha_salt TEXT NOT NULL
            )
        """)

        db.execSQL("""
            CREATE TABLE atividades (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                usuario_id INTEGER NOT NULL,
                tipo TEXT NOT NULL,
                distancia_km REAL NOT NULL,
                tempo_segundos INTEGER NOT NULL,
                calorias INTEGER NOT NULL,
                data INTEGER NOT NULL,
                FOREIGN KEY(usuario_id)
                    REFERENCES usuarios(id)
                    ON DELETE CASCADE
            )
        """)
    }

    override fun onUpgrade(
        db: SQLiteDatabase,
        oldVersion: Int,
        newVersion: Int
    ) {
        // Migrações serão adicionadas quando a estrutura mudar.
    }

    private fun gerarHash(
        senha: String,
        salt: ByteArray
    ): ByteArray {
        val spec = PBEKeySpec(
            senha.toCharArray(),
            salt,
            ITERATIONS,
            KEY_LENGTH
        )

        return try {
            SecretKeyFactory
                .getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun cadastrarUsuario(
        nome: String,
        email: String,
        senha: String
    ): Boolean {

        if (nome.isBlank() || email.isBlank() || senha.isBlank()) {
            return false
        }

        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)

        val hash = gerarHash(senha, salt)

        val valores = ContentValues().apply {
            put("nome", nome.trim())
            put("email", email.trim())
            put("senha_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            put("senha_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
        }

        return try {
            writableDatabase.insertOrThrow(
                "usuarios",
                null,
                valores
            ) > 0
        } catch (_: SQLiteConstraintException) {
            false
        }
    }

    fun fazerLogin(
        email: String,
        senha: String
    ): Usuario? {

        val cursor = readableDatabase.query(
            "usuarios",
            arrayOf("id", "nome", "email", "senha_hash", "senha_salt"),
            "email = ?",
            arrayOf(email.trim()),
            null,
            null,
            null
        )

        cursor.use {
            if (!it.moveToFirst()) return null

            val id = it.getLong(0)
            val nome = it.getString(1)
            val emailSalvo = it.getString(2)
            val hashSalvo = Base64.decode(it.getString(3), Base64.NO_WRAP)
            val salt = Base64.decode(it.getString(4), Base64.NO_WRAP)

            val hashDigitado = gerarHash(senha, salt)

            return if (MessageDigest.isEqual(hashSalvo, hashDigitado)) {
                Usuario(id, nome, emailSalvo)
            } else {
                null
            }
        }
    }

    fun salvarAtividade(
        usuarioId: Long,
        tipo: String,
        distanciaKm: Double,
        tempoSegundos: Int,
        calorias: Int
    ): Long {

        val valores = ContentValues().apply {
            put("usuario_id", usuarioId)
            put("tipo", tipo)
            put("distancia_km", distanciaKm)
            put("tempo_segundos", tempoSegundos)
            put("calorias", calorias)
            put("data", System.currentTimeMillis())
        }

        return writableDatabase.insert(
            "atividades",
            null,
            valores
        )
    }

    fun buscarAtividades(usuarioId: Long): List<Atividade> {

        val lista = mutableListOf<Atividade>()

        val cursor = readableDatabase.query(
            "atividades",
            arrayOf(
                "id",
                "usuario_id",
                "tipo",
                "distancia_km",
                "tempo_segundos",
                "calorias",
                "data"
            ),
            "usuario_id = ?",
            arrayOf(usuarioId.toString()),
            null,
            null,
            "data DESC"
        )

        cursor.use {
            while (it.moveToNext()) {
                lista.add(
                    Atividade(
                        id = it.getLong(0),
                        usuarioId = it.getLong(1),
                        tipo = it.getString(2),
                        distanciaKm = it.getDouble(3),
                        tempoSegundos = it.getInt(4),
                        calorias = it.getInt(5),
                        data = it.getLong(6)
                    )
                )
            }
        }

        return lista
    }
}

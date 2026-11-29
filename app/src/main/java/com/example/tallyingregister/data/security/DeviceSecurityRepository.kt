package com.example.tallyingregister.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.tallyingregister.data.preferences.registerPreferencesDataStore
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class PinRecoveryQuestion(val id: String, val prompt: String)

val PIN_RECOVERY_QUESTIONS = listOf(
    PinRecoveryQuestion("first_school", "What was the name of your first school?"),
    PinRecoveryQuestion("childhood_friend", "What was the first name of a childhood friend?"),
    PinRecoveryQuestion("first_job", "What was your first job?"),
    PinRecoveryQuestion("favorite_teacher", "What was the surname of a favorite teacher?"),
    PinRecoveryQuestion("birth_town", "In what town were you born?"),
    PinRecoveryQuestion("first_pet", "What was the name of your first pet?")
)

class DeviceSecurityRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.registerPreferencesDataStore

    suspend fun hasPin(): Boolean = dataStore.data.first()[Keys.SALT] != null

    suspend fun recoveryQuestions(): List<PinRecoveryQuestion> = withContext(Dispatchers.IO) {
        val ids = dataStore.data.first()[Keys.QUESTION_IDS]
            ?.split('|')
            .orEmpty()
        ids.mapNotNull { id -> PIN_RECOVERY_QUESTIONS.firstOrNull { it.id == id } }
    }

    suspend fun setPin(
        pin: CharArray,
        questionIds: List<String>? = null,
        answers: List<String>? = null
    ): String? = withContext(Dispatchers.IO) {
        require(pin.size in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all(Char::isDigit)) {
            "PIN must contain 6 to 12 digits."
        }
        val initialSetup = dataStore.data.first()[Keys.SALT] == null
        val ids = questionIds
        val recoveryAnswers = answers
        val recoveryCode = if (initialSetup) {
            require(ids != null && recoveryAnswers != null) {
                "Choose and answer three PIN recovery questions."
            }
            require(ids.size == QUESTION_COUNT && ids.distinct().size == QUESTION_COUNT) {
                "Choose three different recovery questions."
            }
            require(ids.all { id -> PIN_RECOVERY_QUESTIONS.any { it.id == id } }) {
                "Choose valid recovery questions."
            }
            require(recoveryAnswers.size == QUESTION_COUNT &&
                recoveryAnswers.all { it.trim().length >= MIN_ANSWER_LENGTH }) {
                "Each recovery answer must contain at least $MIN_ANSWER_LENGTH characters."
            }
            generateRecoveryCode()
        } else null

        val (pinSalt, pinIv, encryptedPinVerifier) = protectVerifier(pin, SecureRandom())
        val recoveryValues = if (initialSetup) {
            val questionSalt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
            val normalizedAnswers = recoveryAnswers!!.map(::normalizeAnswer)
            val combinedAnswers = ids!!.zip(normalizedAnswers)
                .joinToString("\n") { (id, answer) -> "$id:$answer" }
                .toCharArray()
            val encryptedAnswers = protectVerifier(
                derivePinVerifier(combinedAnswers, questionSalt),
                questionSalt
            )
            combinedAnswers.fill('\u0000')
            val codeSalt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
            val codeVerifier = derivePinVerifier(normalizeCode(recoveryCode!!).toCharArray(), codeSalt)
            val encryptedCode = protectVerifier(codeVerifier, codeSalt)
            codeVerifier.fill(0)
            listOf(
                Base64.encodeToString(questionSalt, Base64.NO_WRAP),
                Base64.encodeToString(encryptedAnswers.second, Base64.NO_WRAP),
                Base64.encodeToString(encryptedAnswers.third, Base64.NO_WRAP),
                ids.joinToString("|"),
                Base64.encodeToString(codeSalt, Base64.NO_WRAP),
                Base64.encodeToString(encryptedCode.second, Base64.NO_WRAP),
                Base64.encodeToString(encryptedCode.third, Base64.NO_WRAP)
            )
        } else null
        dataStore.edit {
            it[Keys.SALT] = Base64.encodeToString(pinSalt, Base64.NO_WRAP)
            it[Keys.IV] = Base64.encodeToString(pinIv, Base64.NO_WRAP)
            it[Keys.VERIFIER] = Base64.encodeToString(encryptedPinVerifier, Base64.NO_WRAP)
            recoveryValues?.let { values ->
                it[Keys.QUESTION_SALT] = values[0]
                it[Keys.QUESTION_IV] = values[1]
                it[Keys.QUESTION_VERIFIER] = values[2]
                it[Keys.QUESTION_IDS] = values[3]
                it[Keys.CODE_SALT] = values[4]
                it[Keys.CODE_IV] = values[5]
                it[Keys.CODE_VERIFIER] = values[6]
            }
        }
        pin.fill('\u0000')
        recoveryCode
    }

    suspend fun verifyPin(pin: CharArray): Boolean = withContext(Dispatchers.IO) {
        try {
            verifyStoredVerifier(pin, Keys.SALT, Keys.IV, Keys.VERIFIER)
        } catch (_: Exception) {
            false
        } finally {
            pin.fill('\u0000')
        }
    }

    suspend fun recoverPinWithQuestions(
        answers: List<String>,
        pin: CharArray,
        confirmation: CharArray
    ): String? = withContext(Dispatchers.IO) {
        validateNewPin(pin, confirmation)
        val stored = dataStore.data.first()
        val ids = stored[Keys.QUESTION_IDS]?.split('|').orEmpty()
        require(ids.size == QUESTION_COUNT && answers.size == QUESTION_COUNT) {
            "PIN recovery questions are not configured."
        }
        val candidate = ids.zip(answers.map(::normalizeAnswer))
            .joinToString("\n") { (id, answer) -> "$id:$answer" }
            .toCharArray()
        val valid = try {
            verifyStoredVerifier(
                candidate,
                Keys.QUESTION_SALT,
                Keys.QUESTION_IV,
                Keys.QUESTION_VERIFIER
            )
        } finally {
            candidate.fill('\u0000')
        }
        require(valid) { "Those recovery answers do not match." }
        resetPinAndRotateRecoveryCode(pin)
    }

    suspend fun recoverPinWithCode(
        recoveryCode: CharArray,
        pin: CharArray,
        confirmation: CharArray
    ): String? = withContext(Dispatchers.IO) {
        validateNewPin(pin, confirmation)
        val valid = try {
            verifyStoredVerifier(
                normalizeCode(String(recoveryCode)).toCharArray(),
                Keys.CODE_SALT,
                Keys.CODE_IV,
                Keys.CODE_VERIFIER
            )
        } finally {
            recoveryCode.fill('\u0000')
        }
        require(valid) { "The recovery code is invalid or has already been used." }
        resetPinAndRotateRecoveryCode(pin)
    }

    private suspend fun resetPinAndRotateRecoveryCode(pin: CharArray): String {
        val code = generateRecoveryCode()
        val (salt, iv, verifier) = protectVerifier(pin, SecureRandom())
        val codeSalt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val codeVerifier = derivePinVerifier(normalizeCode(code).toCharArray(), codeSalt)
        val encryptedCode = protectVerifier(codeVerifier, codeSalt)
        codeVerifier.fill(0)
        dataStore.edit {
            it[Keys.SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            it[Keys.IV] = Base64.encodeToString(iv, Base64.NO_WRAP)
            it[Keys.VERIFIER] = Base64.encodeToString(verifier, Base64.NO_WRAP)
            it[Keys.CODE_SALT] = Base64.encodeToString(codeSalt, Base64.NO_WRAP)
            it[Keys.CODE_IV] = Base64.encodeToString(encryptedCode.second, Base64.NO_WRAP)
            it[Keys.CODE_VERIFIER] = Base64.encodeToString(encryptedCode.third, Base64.NO_WRAP)
        }
        pin.fill('\u0000')
        return code
    }

    suspend fun clearPin(pin: CharArray): Boolean {
        if (!verifyPin(pin)) return false
        dataStore.edit {
            it.remove(Keys.SALT)
            it.remove(Keys.IV)
            it.remove(Keys.VERIFIER)
            it.remove(Keys.QUESTION_SALT)
            it.remove(Keys.QUESTION_IV)
            it.remove(Keys.QUESTION_VERIFIER)
            it.remove(Keys.QUESTION_IDS)
            it.remove(Keys.CODE_SALT)
            it.remove(Keys.CODE_IV)
            it.remove(Keys.CODE_VERIFIER)
        }
        withContext(Dispatchers.IO) {
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            if (keyStore.containsAlias(PIN_KEY_ALIAS)) keyStore.deleteEntry(PIN_KEY_ALIAS)
        }
        return true
    }

    private fun validateNewPin(pin: CharArray, confirmation: CharArray) {
        require(pin.size in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all(Char::isDigit)) {
            "PIN must contain 6 to 12 digits."
        }
        require(MessageDigest.isEqual(pin.concatToString().toByteArray(), confirmation.concatToString().toByteArray())) {
            "PIN entries do not match."
        }
        confirmation.fill('\u0000')
    }

    private suspend fun verifyStoredVerifier(
        candidate: CharArray,
        saltKey: androidx.datastore.preferences.core.Preferences.Key<String>,
        ivKey: androidx.datastore.preferences.core.Preferences.Key<String>,
        verifierKey: androidx.datastore.preferences.core.Preferences.Key<String>
    ): Boolean {
        return try {
            val stored = dataStore.data.first()
            val salt = stored[saltKey]?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
            val iv = stored[ivKey]?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
            val encrypted = stored[verifierKey]?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val expected = cipher.doFinal(encrypted)
            val actual = derivePinVerifier(candidate, salt)
            try {
                MessageDigest.isEqual(expected, actual)
            } finally {
                expected.fill(0)
                actual.fill(0)
            }
        } finally {
            candidate.fill('\u0000')
        }
    }

    private fun protectVerifier(
        value: CharArray,
        random: SecureRandom
    ): Triple<ByteArray, ByteArray, ByteArray> {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val verifier = derivePinVerifier(value, salt)
        value.fill('\u0000')
        return protectVerifier(verifier, salt)
    }

    private fun protectVerifier(
        verifier: ByteArray,
        salt: ByteArray
    ): Triple<ByteArray, ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(verifier)
        verifier.fill(0)
        return Triple(salt, cipher.iv, encrypted)
    }

    private fun normalizeAnswer(answer: String): String =
        answer.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            .also {
                require(it.length >= MIN_ANSWER_LENGTH) {
                    "Each recovery answer must contain at least $MIN_ANSWER_LENGTH characters."
                }
            }

    private fun normalizeCode(code: String): String =
        code.uppercase(Locale.ROOT).filter(Char::isLetterOrDigit)

    private fun generateRecoveryCode(): String {
        val random = SecureRandom()
        val chars = CharArray(RECOVERY_CODE_LENGTH) {
            RECOVERY_CODE_ALPHABET[random.nextInt(RECOVERY_CODE_ALPHABET.length)]
        }
        val raw = chars.concatToString()
        chars.fill('\u0000')
        return raw.chunked(4).joinToString("-")
    }

    private fun derivePinVerifier(pin: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin, salt, PBKDF2_ITERATIONS, VERIFIER_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(PIN_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    PIN_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generateKey()
        }
    }

    private object Keys {
        val SALT = stringPreferencesKey("pin_salt")
        val IV = stringPreferencesKey("pin_iv")
        val VERIFIER = stringPreferencesKey("pin_verifier")
        val QUESTION_SALT = stringPreferencesKey("pin_question_salt")
        val QUESTION_IV = stringPreferencesKey("pin_question_iv")
        val QUESTION_VERIFIER = stringPreferencesKey("pin_question_verifier")
        val QUESTION_IDS = stringPreferencesKey("pin_question_ids")
        val CODE_SALT = stringPreferencesKey("pin_recovery_code_salt")
        val CODE_IV = stringPreferencesKey("pin_recovery_code_iv")
        val CODE_VERIFIER = stringPreferencesKey("pin_recovery_code_verifier")
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val PIN_KEY_ALIAS = "tally-register-pin-v1"
        const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        const val PBKDF2_ITERATIONS = 240_000
        const val VERIFIER_BITS = 256
        const val SALT_BYTES = 16
        const val MIN_PIN_LENGTH = 6
        const val MAX_PIN_LENGTH = 12
        const val QUESTION_COUNT = 3
        const val MIN_ANSWER_LENGTH = 3
        const val RECOVERY_CODE_LENGTH = 20
        const val RECOVERY_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }
}

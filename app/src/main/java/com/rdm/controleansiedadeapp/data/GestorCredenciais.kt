package com.rdm.controleansiedadeapp.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Gestor singleton para o armazenamento seguro e cifrado de credenciais do utilizador.
 * Utiliza a biblioteca Jetpack Security para implementar o padrão EncryptedSharedPreferences,
 * que protege os dados contra acesso não autorizado em dispositivos com e sem root.
 */
object GestorCredenciais {

    private const val NOME_FICHEIRO_PREFERENCIAS = "preferencias_secretas_utilizador"
    private const val CHAVE_EMAIL = "email_utilizador"
    private const val CHAVE_SENHA = "senha_utilizador"

    /**
     * Constrói e retorna uma instância de EncryptedSharedPreferences.
     * A MasterKey é gerada e armazenada de forma segura no Android Keystore System.
     *
     * @param context O contexto da aplicação.
     * @return Uma instância segura de SharedPreferences.
     */
    private fun obterPreferenciasCifradas(context: Context): EncryptedSharedPreferences {
        // 1. Cria ou obtém a chave mestra do Android Keystore.
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        // 2. Cria a instância de SharedPreferences, associando-a à chave mestra
        //    e definindo os esquemas de cifra para chaves e valores.
        return EncryptedSharedPreferences.create(
            context,
            NOME_FICHEIRO_PREFERENCIAS,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        ) as EncryptedSharedPreferences
    }

    /**
     * Guarda o email e a senha do utilizador de forma segura.
     *
     * @param context O contexto da aplicação.
     * @param email O email a ser guardado.
     * @param senha A senha a ser guardada.
     */
    fun guardarCredenciais(context: Context, email: String, senha: String) {
        val sharedPreferences = obterPreferenciasCifradas(context)
        with(sharedPreferences.edit()) {
            putString(CHAVE_EMAIL, email)
            putString(CHAVE_SENHA, senha)
            apply() // apply() é assíncrono e mais eficiente que commit().
        }
    }

    /**
     * Lê o email e a senha guardados de forma segura.
     *
     * @param context O contexto da aplicação.
     * @return Um objeto Pair<String, String> contendo o email e a senha se existirem,
     * caso contrário, retorna null.
     */
    fun lerCredenciais(context: Context): Pair<String, String>? {
        val sharedPreferences = obterPreferenciasCifradas(context)
        val email = sharedPreferences.getString(CHAVE_EMAIL, null)
        val senha = sharedPreferences.getString(CHAVE_SENHA, null)

        return if (email != null && senha != null) {
            Pair(email, senha)
        } else {
            null
        }
    }

    /**
     * Apaga as credenciais guardadas. Útil durante o logout.
     *
     * @param context O contexto da aplicação.
     */
    fun apagarCredenciais(context: Context) {
        val sharedPreferences = obterPreferenciasCifradas(context)
        with(sharedPreferences.edit()) {
            clear()
            apply()
        }
    }
}


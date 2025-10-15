package com.rdm.controleansiedadeapp.data

import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.firestore.ktx.toObject
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Repositório de Dados.
 * Isola a lógica de acesso a dados (Firestore) do resto da aplicação.
 * Responsável por ler e escrever todos os dados do utilizador.
 */
class RepositorioDados {

    private val firestore = Firebase.firestore

    /**
     * NOVO: Obtém o perfil de um utilizador a partir do Firestore.
     * Esta função é crucial para o fluxo de onboarding, para determinar se o utilizador
     * precisa de preencher os seus dados de perfil.
     *
     * @param idUtilizador O ID único do utilizador a ser procurado.
     * @return O objeto [PerfilUtilizador] se o documento for encontrado e deserializado com sucesso;
     * caso contrário, retorna null.
     */
    suspend fun obterPerfilUtilizador(idUtilizador: String): PerfilUtilizador? = withContext(Dispatchers.IO) {
        try {
            // Acede à coleção 'users', obtém o documento específico e aguarda o resultado.
            // A função toObject<PerfilUtilizador>() utiliza reflexão para mapear os campos
            // do documento Firestore para as propriedades da data class.
            firestore.collection("users").document(idUtilizador).get().await().toObject<PerfilUtilizador>()
        } catch (e: Exception) {
            // Em caso de qualquer erro (ex: falta de rede, documento não existe),
            // retorna null para indicar que o perfil não foi obtido.
            null
        }
    }

    /**
     * Cria ou atualiza o documento de perfil para um utilizador.
     * Utiliza .set() para garantir que o documento inteiro seja substituído, o que é ideal
     * para a criação inicial do perfil.
     *
     * @param idUtilizador O ID do documento a ser criado, correspondente ao UID do utilizador.
     * @param perfil O objeto de dados [PerfilUtilizador] a ser guardado.
     * @return Um [Result] indicando o sucesso ou a falha da operação.
     */
    suspend fun criarPerfilUtilizador(idUtilizador: String, perfil: PerfilUtilizador): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            firestore.collection("users").document(idUtilizador).set(perfil).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Regista um novo evento de ansiedade numa sub-coleção dentro do documento do utilizador.
     *
     * @param idUtilizador O ID do utilizador que está a registar o evento.
     * @param evento O objeto [EventoAnsiedade] a ser guardado.
     * @return Um [Result] indicando o sucesso ou a falha da operação.
     */
    suspend fun registarEventoAnsiedade(idUtilizador: String, evento: EventoAnsiedade): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            firestore.collection("users").document(idUtilizador).collection("eventos_ansiedade").add(evento).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}


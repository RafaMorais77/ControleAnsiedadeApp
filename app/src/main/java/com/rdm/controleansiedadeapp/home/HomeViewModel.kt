package com.rdm.controleansiedadeapp.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase
import com.rdm.controleansiedadeapp.data.EventoAnsiedade
import com.rdm.controleansiedadeapp.data.RepositorioDados
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Representa os possíveis estados da UI da HomeScreen, particularmente
 * para o processo de registo de um novo evento.
 */
sealed class HomeUiState {
    object Idle : HomeUiState()      // Estado inicial ou após uma operação ser concluída.
    object Loading : HomeUiState()   // A indicar que uma operação está em andamento (ex: a guardar dados).
    data class Success(val message: String) : HomeUiState() // Operação concluída com sucesso.
    data class Error(val message: String) : HomeUiState()   // Ocorreu um erro na operação.
}

/**
 * ViewModel para a HomeScreen.
 *
 * Responsabilidades:
 * - Manter o estado da UI (`HomeUiState`).
 * - Interagir com a camada de dados (`RepositorioDados`) para executar ações.
 * - Obter o ID do utilizador autenticado.
 */
class HomeViewModel : ViewModel() {

    // Instâncias das nossas dependências.
    private val repositorio = RepositorioDados()
    private val auth = Firebase.auth

    // StateFlow para gerir o estado da UI de forma reativa.
    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Idle)
    val uiState = _uiState.asStateFlow()

    /**
     * Tenta registar um novo evento de ansiedade no Firestore.
     *
     * @param intensidade O nível de intensidade do evento (ex: 1 a 10).
     * @param gatilhos Uma string de gatilhos separados por vírgula.
     * @param notas Observações adicionais do utilizador.
     */
    fun registarEvento(intensidade: Int, gatilhos: String, notas: String) {
        viewModelScope.launch {
            // 1. Obter o ID do utilizador atual. Se for nulo, a operação falha.
            val idUtilizador = auth.currentUser?.uid
            if (idUtilizador == null) {
                _uiState.value = HomeUiState.Error("Utilizador não autenticado. A operação falhou.")
                return@launch
            }

            // 2. Mudar o estado da UI para Loading.
            _uiState.value = HomeUiState.Loading

            // 3. Preparar o objeto de dados.
            val evento = EventoAnsiedade(
                intensidade = intensidade,
                // Converte a string de gatilhos numa lista, removendo espaços em branco.
                gatilhos = gatilhos.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                notas = notas
            )

            // 4. Chamar o repositório para guardar os dados.
            val resultado = repositorio.registarEventoAnsiedade(idUtilizador, evento)

            // 5. Atualizar a UI com base no resultado da operação.
            resultado.onSuccess {
                _uiState.value = HomeUiState.Success("Evento de ansiedade registado com sucesso!")
            }
            resultado.onFailure { exception ->
                _uiState.value = HomeUiState.Error(exception.message ?: "Ocorreu um erro desconhecido.")
            }
        }
    }

    /**
     * Retorna o estado da UI para Idle. Deve ser chamado pela UI após exibir
     * uma mensagem de sucesso ou erro.
     */
    fun resetUiState() {
        _uiState.value = HomeUiState.Idle
    }
}

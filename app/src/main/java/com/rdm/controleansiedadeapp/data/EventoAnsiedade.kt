package com.rdm.controleansiedadeapp.data


import com.google.firebase.Timestamp
import com.google.firebase.firestore.ServerTimestamp

/**
 * Representa um único evento de ansiedade registado pelo utilizador.
 *
 * As propriedades foram nomeadas em português para manter a consistência do código.
 *
 * @property timestamp Data e hora em que o evento ocorreu. Preenchido automaticamente pelo servidor.
 * @property intensidade Nível de intensidade da crise, numa escala definida (ex: 0-10).
 * @property gatilhos Lista de gatilhos identificados pelo utilizador para este evento.
 * @property notas Observações textuais do utilizador sobre o evento.
 */
data class EventoAnsiedade(
    @ServerTimestamp
    val timestamp: Timestamp? = null,
    val intensidade: Int = 0,
    val gatilhos: List<String> = emptyList(),
    val notas: String = ""
)

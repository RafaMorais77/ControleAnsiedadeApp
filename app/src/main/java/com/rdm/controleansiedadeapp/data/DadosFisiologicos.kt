package com.rdm.controleansiedadeapp.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.ServerTimestamp

/**
 * Representa uma única amostra de dados fisiológicos recolhida do wearable.
 *
 * As propriedades foram nomeadas em português para manter a consistência do código.
 *
 * @property timestamp Data e hora da medição, preenchida pelo servidor Firestore.
 * @property frequenciaCardiaca Frequência cardíaca em batimentos por minuto (bpm).
 * @property vfcRmssd Variabilidade da frequência cardíaca (RMSSD), uma métrica chave
 * para avaliar o stress do sistema nervoso autónomo. 'vfc' é a sigla para
 * Variabilidade da Frequência Cardíaca.
 */
data class DadosFisiologicos(
    @ServerTimestamp
    val timestamp: Timestamp? = null,
    val frequenciaCardiaca: Int = 0,
    val vfcRmssd: Double = 0.0
)

package com.rdm.controleansiedadeapp.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.ServerTimestamp

data class PerfilUtilizador(
    val nomeCompleto: String = "",
    val dataNascimento: Timestamp? = null,
    val sexo: String = "",
    val alturaCm: Int = 0,
    val pesoKg: Double = 0.0,
    val email: String = "",
    @ServerTimestamp
    val criadoEm: Timestamp? = null,
    val perfilCompleto: Boolean = false
)


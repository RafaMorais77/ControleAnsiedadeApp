package com.rdm.controleansiedadeapp

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase
import com.rdm.controleansiedadeapp.data.GestorCredenciais
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AuthViewModel : ViewModel() {

    private val auth: FirebaseAuth = Firebase.auth
    private val _currentUser = MutableStateFlow(auth.currentUser)
    val currentUser = _currentUser.asStateFlow()
    private val _authState = MutableStateFlow<AuthenticationState>(AuthenticationState.Idle)
    val authState = _authState.asStateFlow()
    private val _biometricoDisponivel = MutableStateFlow(false)
    val biometricoDisponivel = _biometricoDisponivel.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        _currentUser.value = firebaseAuth.currentUser
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    override fun onCleared() {
        super.onCleared()
        auth.removeAuthStateListener(authStateListener)
    }

    /**
     * Cria a conta e envia um e-mail de verificação.
     */
    fun signUp(email: String, senha: String) {
        viewModelScope.launch {
            _authState.value = AuthenticationState.Loading
            try {
                val authResult = auth.createUserWithEmailAndPassword(email, senha).await()
                authResult.user?.sendEmailVerification()?.await()
                auth.signOut()
                _authState.value = AuthenticationState.VerificationEmailSent
            } catch (e: Exception) {
                _authState.value = AuthenticationState.Error(e.message ?: "Erro desconhecido no registo.")
            }
        }
    }

    /**
     * Verifica se o e-mail do utilizador foi verificado antes de permitir o login.
     */
    fun signIn(email: String, senha: String, context: Context) {
        viewModelScope.launch {
            _authState.value = AuthenticationState.Loading
            try {
                val authResult = auth.signInWithEmailAndPassword(email, senha).await()
                if (authResult.user?.isEmailVerified == true) {
                    GestorCredenciais.guardarCredenciais(context, email, senha)
                    verificarCredenciaisSalvas(context)
                    _authState.value = AuthenticationState.Success("Login bem-sucedido!")
                } else {
                    auth.signOut()
                    _authState.value = AuthenticationState.Error("Por favor, verifique o seu e-mail antes de entrar.")
                }
            } catch (e: Exception) {
                _authState.value = AuthenticationState.Error(e.message ?: "Credenciais inválidas.")
            }
        }
    }

    /**
     * Tenta autenticar o utilizador no Firebase utilizando um ID Token do Google.
     */
    fun signInWithGoogle(idToken: String, context: Context) {
        viewModelScope.launch {
            _authState.value = AuthenticationState.Loading
            try {
                val credential = GoogleAuthProvider.getCredential(idToken, null)
                auth.signInWithCredential(credential).await()
                GestorCredenciais.apagarCredenciais(context)
                verificarCredenciaisSalvas(context)
                _authState.value = AuthenticationState.Success("Login com Google bem-sucedido!")
            } catch (e: Exception) {
                _authState.value = AuthenticationState.Error(e.message ?: "Erro no login com Google.")
            }
        }
    }


    fun signOut() {
        auth.signOut()
    }

    fun verificarCredenciaisSalvas(context: Context) {
        val credenciais = GestorCredenciais.lerCredenciais(context)
        _biometricoDisponivel.value = credenciais != null
    }

    fun resetAuthState() {
        _authState.value = AuthenticationState.Idle
    }
}

sealed class AuthenticationState {
    object Idle : AuthenticationState()
    object Loading : AuthenticationState()
    object VerificationEmailSent : AuthenticationState()
    data class Success(val message: String) : AuthenticationState()
    data class Error(val message: String) : AuthenticationState()
}
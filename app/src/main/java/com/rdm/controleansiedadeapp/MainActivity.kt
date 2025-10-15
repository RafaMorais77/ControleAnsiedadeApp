package com.rdm.controleansiedadeapp

import android.app.Activity
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.firebase.Timestamp
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase
import com.rdm.controleansiedadeapp.data.GestorCredenciais
import com.rdm.controleansiedadeapp.data.PerfilUtilizador
import com.rdm.controleansiedadeapp.data.RepositorioDados
import com.rdm.controleansiedadeapp.home.HomeViewModel
import com.rdm.controleansiedadeapp.ui.theme.ControleAnsiedadeAppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

private const val MESSAGE_PATH = "/sacab_message_path"

class MainActivity : FragmentActivity(), MessageClient.OnMessageReceivedListener {
    private val authViewModel: AuthViewModel by viewModels()
    private lateinit var messageClient: MessageClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        messageClient = Wearable.getMessageClient(this)

        // Mantém a configuração para layout edge-to-edge, que é uma boa prática
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            ControleAnsiedadeAppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(authViewModel = authViewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        messageClient.addListener(this)
    }

    override fun onPause() {
        super.onPause()
        messageClient.removeListener(this)
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == MESSAGE_PATH) {
            val message = String(messageEvent.data)
            runOnUiThread {
                android.widget.Toast.makeText(
                    this,
                    "Relógio: $message",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}

class OnboardingViewModel : ViewModel() {
    private val repositorio = RepositorioDados()
    private val _onboardingState = MutableStateFlow<OnboardingState>(OnboardingState.Idle)
    val onboardingState = _onboardingState.asStateFlow()

    fun guardarPerfil(perfil: PerfilUtilizador) {
        viewModelScope.launch {
            _onboardingState.value = OnboardingState.Loading
            val userId = Firebase.auth.currentUser?.uid ?: run {
                _onboardingState.value = OnboardingState.Error("Utilizador não autenticado.")
                return@launch
            }
            val email = Firebase.auth.currentUser?.email ?: ""
            val result = repositorio.criarPerfilUtilizador(userId, perfil.copy(email = email))
            if (result.isSuccess) {
                _onboardingState.value = OnboardingState.Success
            } else {
                _onboardingState.value = OnboardingState.Error(
                    result.exceptionOrNull()?.message ?: "Erro desconhecido"
                )
            }
        }
    }

    fun resetState() {
        _onboardingState.value = OnboardingState.Idle
    }
}

sealed class OnboardingState {
    object Idle : OnboardingState()
    object Loading : OnboardingState()
    object Success : OnboardingState()
    data class Error(val message: String) : OnboardingState()
}

@Composable
fun AppNavigation(authViewModel: AuthViewModel) {
    val navController = rememberNavController()
    val currentUser by authViewModel.currentUser.collectAsState(initial = null)
    val repositorio = remember { RepositorioDados() }

    LaunchedEffect(currentUser) {
        if (currentUser != null && currentUser!!.isEmailVerified) {
            val perfil = repositorio.obterPerfilUtilizador(currentUser!!.uid)
            if (perfil == null || !perfil.perfilCompleto) {
                navController.navigate("onboarding") { popUpTo(0) }
            } else {
                navController.navigate("home") { popUpTo(0) }
            }
        } else {
            val currentRoute = navController.currentBackStackEntry?.destination?.route
            if (currentRoute != "auth" && currentRoute != "register" &&
                !currentRoute.orEmpty().startsWith("emailVerification")) {
                navController.navigate("auth") { popUpTo(0) }
            }
        }
    }

    NavHost(navController = navController, startDestination = "auth") {
        composable("auth") {
            AuthenticationScreen(viewModel = authViewModel, navController = navController)
        }
        composable("register") {
            RegistrationScreen(viewModel = authViewModel, navController = navController)
        }
        composable("onboarding") {
            val onboardingViewModel: OnboardingViewModel = viewModel()
            OnboardingScreen(viewModel = onboardingViewModel)
        }
        composable("home") {
            val homeViewModel: HomeViewModel = viewModel()
            HomeScreen(authViewModel = authViewModel, homeViewModel = homeViewModel)
        }
        composable(
            "emailVerification/{email}",
            arguments = listOf(navArgument("email") { type = NavType.StringType })
        ) { backStackEntry ->
            EmailVerificationScreen(
                navController = navController,
                email = backStackEntry.arguments?.getString("email")
            )
        }
    }
}

private fun eEmailValido(email: String): Boolean =
    android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()

private fun eSenhaValida(senha: String): Boolean = senha.length >= 6

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AuthenticationScreen(viewModel: AuthViewModel, navController: NavController) {
    var email by remember { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    var senhaVisivel by remember { mutableStateOf(false) }
    val isEmailValid = remember(email) { eEmailValido(email) }
    val isSenhaValid = remember(senha) { eSenhaValida(senha) }
    val authState by viewModel.authState.collectAsState()
    val biometricoDisponivel by viewModel.biometricoDisponivel.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val executor = ContextCompat.getMainExecutor(context)
    val activity = LocalContext.current as FragmentActivity

    val biometricPrompt = remember {
        BiometricPrompt(activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val credenciais = GestorCredenciais.lerCredenciais(context)
                    credenciais?.let { viewModel.signIn(it.first, it.second, context) }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED) {
                        scope.launch {
                            snackbarHostState.showSnackbar("Erro de autenticação: $errString")
                        }
                    }
                }
            })
    }

    val promptInfo = remember {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("Login Biométrico")
            .setSubtitle("Use a sua impressão digital para fazer login")
            .setNegativeButtonText("Cancelar")
            .build()
    }

    val googleSignInClient = remember {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        GoogleSignIn.getClient(context, gso)
    }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)!!
                viewModel.signInWithGoogle(account.idToken!!, context)
            } catch (e: ApiException) {
                scope.launch { snackbarHostState.showSnackbar("Falha no login com Google.") }
            }
        }
    }

    LaunchedEffect(key1 = Unit) {
        viewModel.verificarCredenciaisSalvas(context)
    }

    LaunchedEffect(authState) {
        when (val state = authState) {
            is AuthenticationState.Success, is AuthenticationState.Error -> {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        (state as? AuthenticationState.Success)?.message
                            ?: (state as? AuthenticationState.Error)?.message ?: ""
                    )
                }
                viewModel.resetAuthState()
            }
            else -> Unit
        }
    }

    val isLoading = authState is AuthenticationState.Loading

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .safeDrawingPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .verticalScroll(rememberScrollState())
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    "Bem-vindo",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Aceda à sua conta para continuar",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 32.dp)
                )

                OutlinedButton(
                    onClick = { googleSignInLauncher.launch(googleSignInClient.signInIntent) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading
                ) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Continuar com Google")
                }

                Row(
                    modifier = Modifier.padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Divider(modifier = Modifier.weight(1f))
                    Text(
                        "ou",
                        modifier = Modifier.padding(horizontal = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Divider(modifier = Modifier.weight(1f))
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("E-mail") },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    enabled = !isLoading,
                    isError = email.isNotEmpty() && !isEmailValid,
                    trailingIcon = {
                        if (email.isNotEmpty()) {
                            Icon(
                                imageVector = if (isEmailValid) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = "Estado da validação do e-mail",
                                tint = if (isEmailValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = senha,
                    onValueChange = { senha = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Senha") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    visualTransformation = if (senhaVisivel) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    enabled = !isLoading,
                    isError = senha.isNotEmpty() && !isSenhaValid,
                    supportingText = {
                        Text(
                            text = "Mínimo 6 caracteres",
                            color = if (senha.isEmpty() || isSenhaValid)
                                MaterialTheme.colorScheme.onSurfaceVariant
                            else
                                MaterialTheme.colorScheme.error
                        )
                    },
                    // <-- MUDANÇA PRINCIPAL AQUI: Ícones combinados
                    trailingIcon = {
                        Row {
                            // O ícone de biometria aparece aqui se disponível
                            if (biometricoDisponivel) {
                                IconButton(onClick = { biometricPrompt.authenticate(promptInfo) }) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = "Login com Impressão Digital"
                                    )
                                }
                            }
                            // O ícone de visibilidade da senha continua aqui
                            val image = if (senhaVisivel) Icons.Default.VisibilityOff else Icons.Default.Visibility
                            IconButton(onClick = { senhaVisivel = !senhaVisivel }) {
                                Icon(image, contentDescription = "Alternar visibilidade da senha")
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))

                val areCredentialsValid = isEmailValid && isSenhaValid
                Button(
                    onClick = { viewModel.signIn(email, senha, context) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading && areCredentialsValid
                ) {
                    Text("Entrar")
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = { navController.navigate("register") },
                    enabled = !isLoading
                ) {
                    Text("Criar conta")
                }

                if (isLoading) {
                    Spacer(modifier = Modifier.height(16.dp))
                    CircularProgressIndicator()
                }

                Spacer(modifier = Modifier.height(120.dp))
            }

            // <-- MUDANÇA: O antigo botão de biometria flutuante foi completamente removido daqui.
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationScreen(viewModel: AuthViewModel, navController: NavController) {
    var email by remember { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    var senhaConfirmacao by remember { mutableStateOf("") }
    var senhaVisivel by remember { mutableStateOf(false) }
    var confirmacaoVisivel by remember { mutableStateOf(false) }

    val isEmailValid = remember(email) { eEmailValido(email) }
    val isSenhaValid = remember(senha) { eSenhaValida(senha) }
    val isConfirmacaoSenhaValid = remember(senha, senhaConfirmacao) { senha == senhaConfirmacao }

    val authState by viewModel.authState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val isLoading = authState is AuthenticationState.Loading

    LaunchedEffect(authState) {
        when (val state = authState) {
            is AuthenticationState.VerificationEmailSent -> {
                navController.navigate("emailVerification/$email") {
                    popUpTo("auth")
                }
                viewModel.resetAuthState()
            }
            is AuthenticationState.Error -> {
                scope.launch { snackbarHostState.showSnackbar(state.message) }
                viewModel.resetAuthState()
            }
            else -> Unit
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "Criar Conta",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Introduza os seus dados para começar",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 32.dp)
            )

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("E-mail") },
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                enabled = !isLoading,
                isError = email.isNotEmpty() && !isEmailValid
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = senha,
                onValueChange = { senha = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Senha") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                visualTransformation = if (senhaVisivel) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                enabled = !isLoading,
                isError = senha.isNotEmpty() && !isSenhaValid,
                supportingText = { Text(text = "Mínimo 6 caracteres") },
                trailingIcon = {
                    val image = if (senhaVisivel) Icons.Default.VisibilityOff else Icons.Default.Visibility
                    IconButton(onClick = { senhaVisivel = !senhaVisivel }) {
                        Icon(image, contentDescription = "Alternar visibilidade da senha")
                    }
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = senhaConfirmacao,
                onValueChange = { senhaConfirmacao = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Confirmar Senha") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                visualTransformation = if (confirmacaoVisivel) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                enabled = !isLoading,
                isError = senhaConfirmacao.isNotEmpty() && !isConfirmacaoSenhaValid,
                supportingText = {
                    if (senhaConfirmacao.isNotEmpty() && !isConfirmacaoSenhaValid)
                        Text("As senhas não coincidem")
                },
                trailingIcon = {
                    val image = if (confirmacaoVisivel) Icons.Default.VisibilityOff else Icons.Default.Visibility
                    IconButton(onClick = { confirmacaoVisivel = !confirmacaoVisivel }) {
                        Icon(image, contentDescription = "Alternar visibilidade da confirmação")
                    }
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            val areCredentialsValid = isEmailValid && isSenhaValid && isConfirmacaoSenhaValid
            Button(
                onClick = { viewModel.signUp(email, senha) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading && areCredentialsValid
            ) {
                Text("Registar")
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(
                onClick = { navController.popBackStack() },
                enabled = !isLoading
            ) {
                Text("Já tem uma conta? Entrar")
            }

            if (isLoading) {
                Spacer(modifier = Modifier.height(16.dp))
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
fun EmailVerificationScreen(navController: NavController, email: String?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.MarkEmailRead,
            contentDescription = "Ícone de E-mail",
            modifier = Modifier.size(100.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            "Verifique o seu E-mail",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Enviámos um link de confirmação para:",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            email ?: "o seu endereço de e-mail",
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Por favor, clique no link para ativar a sua conta.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = { navController.popBackStack() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Voltar para o Login")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(viewModel: OnboardingViewModel) {
    var nomeCompleto by remember { mutableStateOf("") }
    var dataNascimento by remember { mutableStateOf<Date?>(null) }
    var sexo by remember { mutableStateOf("") }
    var altura by remember { mutableStateOf("") }
    var peso by remember { mutableStateOf("") }
    var sexoMenuAberto by remember { mutableStateOf(false) }
    var mostrarSeletorData by remember { mutableStateOf(false) }
    val isFormularioValido = nomeCompleto.isNotBlank() && dataNascimento != null &&
            sexo.isNotBlank() && altura.isNotBlank() && peso.isNotBlank()
    val state by viewModel.onboardingState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val isLoading = state is OnboardingState.Loading

    LaunchedEffect(state) {
        val currentState = state
        if (currentState is OnboardingState.Error) {
            scope.launch { snackbarHostState.showSnackbar(currentState.message) }
            viewModel.resetState()
        }
    }

    if (mostrarSeletorData) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { mostrarSeletorData = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { dataNascimento = Date(it) }
                    mostrarSeletorData = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { mostrarSeletorData = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                "Complete o seu Perfil",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Estes dados são essenciais para a análise",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            OutlinedTextField(
                value = nomeCompleto,
                onValueChange = { nomeCompleto = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nome Completo") },
                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                singleLine = true,
                enabled = !isLoading
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = dataNascimento?.let { dateFormat.format(it) } ?: "",
                onValueChange = {},
                readOnly = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Data de Nascimento") },
                leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { mostrarSeletorData = true }) {
                        Icon(Icons.Default.CalendarToday, contentDescription = "Selecionar Data")
                    }
                },
                enabled = !isLoading
            )

            Spacer(modifier = Modifier.height(8.dp))

            ExposedDropdownMenuBox(
                expanded = sexoMenuAberto,
                onExpandedChange = { sexoMenuAberto = !sexoMenuAberto }
            ) {
                OutlinedTextField(
                    value = sexo,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Sexo") },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth(),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sexoMenuAberto) },
                    enabled = !isLoading
                )
                ExposedDropdownMenu(
                    expanded = sexoMenuAberto,
                    onDismissRequest = { sexoMenuAberto = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Masculino") },
                        onClick = { sexo = "Masculino"; sexoMenuAberto = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Feminino") },
                        onClick = { sexo = "Feminino"; sexoMenuAberto = false }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = altura,
                    onValueChange = { altura = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.weight(1f),
                    label = { Text("Altura (cm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !isLoading
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                    value = peso,
                    onValueChange = { peso = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Peso (kg)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    enabled = !isLoading
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    val perfil = PerfilUtilizador(
                        nomeCompleto = nomeCompleto,
                        dataNascimento = dataNascimento?.let { Timestamp(it) },
                        sexo = sexo,
                        alturaCm = altura.toIntOrNull() ?: 0,
                        pesoKg = peso.toDoubleOrNull() ?: 0.0,
                        perfilCompleto = true
                    )
                    viewModel.guardarPerfil(perfil)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading && isFormularioValido
            ) {
                Text("Guardar e Continuar")
            }

            if (isLoading) {
                Spacer(modifier = Modifier.height(16.dp))
                CircularProgressIndicator()
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(authViewModel: AuthViewModel, homeViewModel: HomeViewModel) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showBottomSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    var menuExpandido by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Meu Resumo") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    titleContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                actions = {
                    Box {
                        IconButton(onClick = { menuExpandido = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Mais opções")
                        }
                        DropdownMenu(
                            expanded = menuExpandido,
                            onDismissRequest = { menuExpandido = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Logout") },
                                onClick = {
                                    menuExpandido = false
                                    authViewModel.signOut()
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showBottomSheet = true }) {
                Icon(Icons.Default.Add, contentDescription = "Registar Novo Evento")
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Nenhum evento hoje.", style = MaterialTheme.typography.titleMedium)
            Text(
                "Registe um novo evento no botão +",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (showBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { showBottomSheet = false },
                sheetState = sheetState
            ) {
                FormularioEvento(
                    homeViewModel = homeViewModel,
                    onSuccess = {
                        scope.launch {
                            snackbarHostState.showSnackbar("Evento registado com sucesso!")
                            sheetState.hide()
                        }.invokeOnCompletion {
                            if (!sheetState.isVisible) {
                                showBottomSheet = false
                            }
                        }
                    },
                    onError = { errorMsg ->
                        scope.launch { snackbarHostState.showSnackbar(errorMsg) }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormularioEvento(
    homeViewModel: HomeViewModel,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var aMedir by remember { mutableStateOf<String?>(null) }
    val sentimentos = listOf("Ansioso", "Stressado", "Calmo", "Feliz", "Triste")
    val messageClient = remember { Wearable.getMessageClient(context) }

    fun solicitarMedicao(sentimento: String) {
        aMedir = sentimento
        scope.launch {
            try {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                if (nodes.isEmpty()) {
                    onError("Nenhum relógio conectado.")
                    aMedir = null
                    return@launch
                }
                nodes.forEach { node ->
                    val payload = "medir:$sentimento".toByteArray()
                    messageClient.sendMessage(node.id, MESSAGE_PATH, payload).await()
                }
            } catch (e: Exception) {
                onError("Erro ao comunicar com o relógio: ${e.message}")
                aMedir = null
            }
        }
    }

    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Como estou me sentindo?",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        if (aMedir != null) {
            CircularProgressIndicator(modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("A medir...", style = MaterialTheme.typography.titleMedium)
            Text(
                "Por favor, mantenha o pulso firme.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                sentimentos.forEach { sentimento ->
                    Button(
                        onClick = { solicitarMedicao(sentimento) },
                        modifier = Modifier.size(100.dp),
                        shape = CircleShape
                    ) {
                        Text(sentimento, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
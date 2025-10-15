package com.rdm.wear.presentation

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.*
import com.rdm.wear.presentation.theme.ControleAnsiedadeAppTheme
import kotlinx.coroutines.delay

private enum class UiState { IDLE, MONITORING, RESULT }
private const val MONITORING_DURATION_SECONDS = 15

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WearApp()
        }
    }
}

@Composable
fun WearApp() {
    val context = LocalContext.current

    // ESTADOS
    var hasPermission by remember { mutableStateOf(false) }
    var lastHeartRate by remember { mutableStateOf(0f) }
    var currentHeartRate by remember { mutableStateOf(0f) }
    var uiState by remember { mutableStateOf(UiState.IDLE) }
    var countdown by remember { mutableStateOf(MONITORING_DURATION_SECONDS) }

    // LÓGICA DE PERMISSÃO
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted -> hasPermission = isGranted }
    )
    LaunchedEffect(Unit) {
        permissionLauncher.launch(Manifest.permission.BODY_SENSORS)
    }

    // EFEITO PARA O TEMPORIZADOR
    LaunchedEffect(uiState) {
        if (uiState == UiState.MONITORING) {
            currentHeartRate = 0f
            for (i in MONITORING_DURATION_SECONDS downTo 1) {
                countdown = i
                delay(1000L)
            }
            lastHeartRate = currentHeartRate
            uiState = UiState.RESULT
        }
    }

    // EFEITO PARA O SENSOR
    if (hasPermission && uiState == UiState.MONITORING) {
        DisposableEffect(Unit) {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val heartRateSensor = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)
            val sensorEventListener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    event?.let {
                        if (it.values.isNotEmpty()) currentHeartRate = it.values[0]
                    }
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            sensorManager.registerListener(sensorEventListener, heartRateSensor, SensorManager.SENSOR_DELAY_NORMAL)
            onDispose { sensorManager.unregisterListener(sensorEventListener) }
        }
    }

    // INTERFACE GRÁFICA (UI)
    ControleAnsiedadeAppTheme {
        // A CORREÇÃO ESTÁ AQUI: O lambda de conteúdo do Scaffold agora não tem parâmetros.
        Scaffold(timeText = { TimeText(modifier = Modifier.padding(top = 8.dp)) }) {
            val progress by animateFloatAsState(
                targetValue = if (uiState == UiState.MONITORING) countdown / MONITORING_DURATION_SECONDS.toFloat() else 0f,
                animationSpec = tween(durationMillis = 200)
            )

            Box(
                // E AQUI: O modificador .padding() foi removido.
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    progress = progress,
                    modifier = Modifier.fillMaxSize(),
                    startAngle = 290f,
                    endAngle = 250f,
                    strokeWidth = 4.dp,
                    indicatorColor = MaterialTheme.colors.primary,
                    trackColor = MaterialTheme.colors.surface.copy(alpha = 0.5f)
                )

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (uiState) {
                        UiState.IDLE -> IdleScreen(hasPermission)
                        UiState.MONITORING -> MonitoringScreen(bpm = currentHeartRate)
                        UiState.RESULT -> ResultScreen(bpm = lastHeartRate)
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    val buttonModifier = Modifier.size(ButtonDefaults.LargeButtonSize)
                    when (uiState) {
                        UiState.IDLE -> Button(onClick = { uiState = UiState.MONITORING }, modifier = buttonModifier, enabled = hasPermission) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Iniciar")
                        }
                        UiState.MONITORING -> Button(onClick = { uiState = UiState.IDLE }, modifier = buttonModifier, colors = ButtonDefaults.buttonColors(backgroundColor = Color.DarkGray)) {
                            Icon(Icons.Filled.Stop, contentDescription = "Parar")
                        }
                        UiState.RESULT -> Button(onClick = { uiState = UiState.IDLE }, modifier = buttonModifier) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Medir Novamente")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IdleScreen(hasPermission: Boolean) {
    Icon(Icons.Filled.Favorite, contentDescription = "Ícone de coração", tint = Color.Gray, modifier = Modifier.size(48.dp))
    Spacer(modifier = Modifier.height(8.dp))
    Text("Pronto para medir")
    if (!hasPermission) {
        Text("Permissão necessária", fontSize = 12.sp, color = Color.Gray, textAlign = TextAlign.Center, modifier = Modifier.padding(top=4.dp))
    }
}

@Composable
fun MonitoringScreen(bpm: Float) {
    Text("Medindo...", style = MaterialTheme.typography.caption1)
    Text(
        text = if (bpm > 0) "%.0f".format(bpm) else "--",
        style = MaterialTheme.typography.display2,
        fontWeight = FontWeight.Bold
    )
    Text("BPM", style = MaterialTheme.typography.body1)
}

@Composable
fun ResultScreen(bpm: Float) {
    Text("Última Leitura", style = MaterialTheme.typography.caption1)
    Text(
        text = if (bpm > 0) "%.0f".format(bpm) else "N/A",
        style = MaterialTheme.typography.display2,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colors.primary
    )
    Text("BPM", style = MaterialTheme.typography.body1)
}
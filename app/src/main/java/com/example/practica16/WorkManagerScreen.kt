
package com.example.practica16

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.flowOf
import java.util.concurrent.TimeUnit

@Composable
fun WorkManagerScreen() {

    val context = LocalContext.current
    val workManager = remember {
        WorkManager.getInstance(context)
    }

    // Identificador de la tarea que estamos monitoreando
    var workId by remember {
        mutableStateOf<java.util.UUID?>(null)
    }

    // Restricciones controladas desde la interfaz
    var requiereInternet by remember {
        mutableStateOf(false)
    }

    var requiereCarga by remember {
        mutableStateOf(false)
    }

    // Solicitud del permiso de notificaciones
    val permisoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            val permiso = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            )

            if (permiso != PackageManager.PERMISSION_GRANTED) {
                permisoLauncher.launch(
                    Manifest.permission.POST_NOTIFICATIONS
                )
            }
        }
    }

    // Observación reactiva del estado de WorkManager
    val workInfoFlow = remember(workId) {
        workId?.let { id ->
            workManager.getWorkInfoByIdFlow(id)
        } ?: flowOf<WorkInfo?>(null)
    }

    val workInfo by workInfoFlow.collectAsState(
        initial = null
    )

    // Traducimos los estados para mostrarlos en pantalla
    val estadoTexto = when (workInfo?.state) {

        WorkInfo.State.ENQUEUED -> "EN ESPERA (EN COLA)"

        WorkInfo.State.RUNNING -> "EN EJECUCIÓN..."

        WorkInfo.State.SUCCEEDED -> "COMPLETADO CON ÉXITO"

        WorkInfo.State.FAILED -> "FALLÓ LA TAREA"

        WorkInfo.State.BLOCKED -> "BLOQUEADO"

        WorkInfo.State.CANCELLED -> "CANCELADO"

        null -> "SIN TAREA ACTIVA"
    }

    val progreso = when (workInfo?.state) {
        WorkInfo.State.SUCCEEDED -> 100
        else -> workInfo?.progress?.getInt("PROGRESO", 0) ?: 0
    }

    val mensajeResultado = workInfo?.outputData
        ?.getString("RESULTADO")

    // Construimos las restricciones
    fun crearRestricciones(): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(
                if (requiereInternet)
                    NetworkType.CONNECTED
                else
                    NetworkType.NOT_REQUIRED
            )
            .setRequiresBatteryNotLow(true)
            .setRequiresCharging(requiereCarga)
            .build()
    }

    Scaffold { paddingValues ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            Text(
                text = "WorkManager - Respaldo",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            // Panel de monitoreo
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor =
                        MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                    Text(
                        text = "Estado de la tarea: $estadoTexto",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    LinearProgressIndicator(
                        progress = progreso / 100f,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Progreso: $progreso%"
                    )

                    if (mensajeResultado != null) {
                        Text(
                            text = mensajeResultado,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Restricción de Internet
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Requerir conexión a Internet")

                Switch(
                    checked = requiereInternet,
                    onCheckedChange = {
                        requiereInternet = it
                    }
                )
            }

            // Restricción de carga eléctrica
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Solo mientras está cargando")

                Switch(
                    checked = requiereCarga,
                    onCheckedChange = {
                        requiereCarga = it
                    }
                )
            }

            HorizontalDivider()

            // Respaldo único
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {

                    val datosEntrada = workDataOf(
                        "NOMBRE_ARCHIVO" to
                                "fotos_practica16.zip"
                    )

                    val solicitudUnica =
                        OneTimeWorkRequestBuilder<RespaldoWorker>()
                            .setConstraints(crearRestricciones())
                            .setInputData(datosEntrada)
                            .addTag("respaldo_unico")
                            .build()

                    workManager.enqueue(solicitudUnica)

                    workId = solicitudUnica.id
                }
            ) {
                Text("Iniciar Respaldo Único (OneTime)")
            }

            // Respaldo periódico
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {

                    val datosEntrada = workDataOf(
                        "NOMBRE_ARCHIVO" to
                                "respaldo_automatico.db"
                    )

                    val solicitudPeriodica =
                        PeriodicWorkRequestBuilder<RespaldoWorker>(
                            15,
                            TimeUnit.MINUTES
                        )
                            .setConstraints(crearRestricciones())
                            .setInputData(datosEntrada)
                            .build()

                    workManager.enqueueUniquePeriodicWork(
                        "trabajo_respaldo_periodico",
                        ExistingPeriodicWorkPolicy.UPDATE,
                        solicitudPeriodica
                    )

                    workId = solicitudPeriodica.id
                }
            ) {
                Text("Programar Respaldo Periódico (15 min)")
            }

            // Cancelación de tareas
            TextButton(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                onClick = {
                    workManager.cancelAllWork()
                    workId = null
                }
            ) {
                Text(
                    text = "Cancelar Todas las Tareas",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

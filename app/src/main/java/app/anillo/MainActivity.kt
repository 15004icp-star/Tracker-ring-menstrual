package app.anillo

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.anillo.ui.AnilloViewModel
import app.anillo.ui.BarraInferior
import app.anillo.ui.Ruta
import app.anillo.ui.screens.PantallaAcercaDe
import app.anillo.ui.screens.PantallaAvisos
import app.anillo.ui.screens.PantallaCalendario
import app.anillo.ui.screens.PantallaDiario
import app.anillo.ui.screens.PantallaFuera
import app.anillo.ui.screens.PantallaHoy
import app.anillo.ui.theme.C
import app.anillo.ui.theme.TemaAnillo

class MainActivity : ComponentActivity() {
    private val pedirNotificaciones =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            TemaAnillo {
                val vm: AnilloViewModel = viewModel()
                val nav = rememberNavController()
                val entrada by nav.currentBackStackEntryAsState()
                val actual = entrada?.destination?.route ?: Ruta.HOY.ruta
                val ir: (Ruta) -> Unit = { r ->
                    nav.navigate(r.ruta) {
                        popUpTo(Ruta.HOY.ruta) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                val abrirDiario: (java.time.LocalDate) -> Unit = { f -> nav.navigate("diario/$f") }
                Scaffold(
                    containerColor = C.fondo,
                    bottomBar = { BarraInferior(actual, ir) },
                ) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        NavHost(nav, startDestination = Ruta.HOY.ruta) {
                            composable(Ruta.HOY.ruta) { PantallaHoy(vm, ir, abrirDiario) }
                            composable(Ruta.CALENDARIO.ruta) { PantallaCalendario(vm, abrirDiario) }
                            composable("diario/{fecha}") { e ->
                                val fecha = java.time.LocalDate.parse(e.arguments?.getString("fecha"))
                                PantallaDiario(vm, fecha) { nav.popBackStack() }
                            }
                            composable(Ruta.FUERA.ruta) { PantallaFuera(vm) }
                            composable(Ruta.AVISOS.ruta) { PantallaAvisos(vm) { nav.navigate("acerca") } }
                            composable("acerca") { PantallaAcercaDe { nav.popBackStack() } }
                        }
                    }
                }
            }
        }
    }
}

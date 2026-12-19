package eus.christian.myapplication.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.domain.model.ThemeMode

class HealthConnectRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme(themeMode = ThemeMode.SYSTEM) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                ) {
                    Text(
                        text = "PumpGrid · Health Connect",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "PumpGrid solo lee de Health Connect los registros de menstruación que tú autorices para estimar tu fase del ciclo y ajustar recuperación, descanso y predicciones. Estos datos se guardan solo en tu dispositivo y no se envían a ningún servidor. Es una estimación orientativa y no sustituye consejo médico.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

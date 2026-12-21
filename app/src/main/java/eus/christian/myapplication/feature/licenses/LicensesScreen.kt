package eus.christian.myapplication.feature.licenses

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.feature.common.BackHeader

private data class LicenseEntry(val titleRes: Int, val bodyRes: Int)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val colors = LocalExtendedColors.current
    val entries = listOf(
        LicenseEntry(R.string.licenses_app_title, R.string.licenses_app_body),
        LicenseEntry(R.string.licenses_dataset_title, R.string.licenses_dataset_body),
        LicenseEntry(R.string.licenses_gymvisual_title, R.string.licenses_gymvisual_body),
        LicenseEntry(R.string.licenses_freedb_title, R.string.licenses_freedb_body),
        LicenseEntry(R.string.licenses_musclemap_title, R.string.licenses_musclemap_body),
        LicenseEntry(R.string.licenses_gymmane_title, R.string.licenses_gymmane_body),
        LicenseEntry(R.string.licenses_nunito_title, R.string.licenses_nunito_body),
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(title = stringResource(R.string.licenses_title), onBack = onBack)
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.licenses_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(16.dp))
        entries.forEach { entry ->
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SectionLabel(stringResource(R.string.licenses_entry_label))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(entry.titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(entry.bodyRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Text(
            text = stringResource(R.string.licenses_footer),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
    }
}

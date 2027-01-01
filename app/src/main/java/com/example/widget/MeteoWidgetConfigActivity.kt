package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.LocalMeteoStore
import com.example.data.remote.OpenMeteoClient
import com.example.model.City
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.MeteoSurfaceDark
import com.example.ui.theme.MeteoTheme
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite
import kotlinx.coroutines.launch

/**
 * Écran de configuration du widget écran d'accueil : permet de suivre la ville du fond d'écran
 * ou d'épingler une ville précise enregistrée.
 */
class MeteoWidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_CANCELED, resultIntent)

        val client = OpenMeteoClient()
        val store = LocalMeteoStore(applicationContext, client.moshi)
        val initialOverride = MeteoWidgetPrefs.getCityIdOverride(applicationContext, appWidgetId)
        val initialPaletteEnabled = MeteoWidgetPrefs.isPaletteEnabled(applicationContext, appWidgetId)

        setContent {
            MeteoTheme {
                val cities by store.citiesFlow.collectAsStateWithLifecycle(initialValue = listOf(City.DEFAULT_PAU))
                var selectedCityId by remember { mutableStateOf(initialOverride) }
                var paletteEnabled by remember { mutableStateOf(initialPaletteEnabled) }
                val scope = rememberCoroutineScope()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MeteoSurfaceDark)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.widget_config_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Choisissez la ville affichée sur ce widget.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWhite
                    )
                    Spacer(modifier = Modifier.height(18.dp))

                    // Option : suivre le fond d'écran
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable { selectedCityId = null }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                            .testTag("widget_city_follow_wallpaper")
                    ) {
                        RadioButton(
                            selected = selectedCityId == null,
                            onClick = { selectedCityId = null },
                            colors = RadioButtonDefaults.colors(selectedColor = RainAccent, unselectedColor = TextTertiaryWhite)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text("Suivre le fond d'écran", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                            Text("Reste synchronisé automatiquement", style = MaterialTheme.typography.labelSmall, color = TextTertiaryWhite)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    cities.forEach { city ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedCityId = city.id }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("widget_city_${city.id}")
                        ) {
                            RadioButton(
                                selected = selectedCityId == city.id,
                                onClick = { selectedCityId = city.id },
                                colors = RadioButtonDefaults.colors(selectedColor = RainAccent, unselectedColor = TextTertiaryWhite)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = city.name + if (city.isCurrentLocation) " (Position GPS)" else "",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Suivre la palette du fond d'écran",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White
                            )
                            Text(
                                text = "Material You, palette de la scène ou manuelle",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiaryWhite
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = paletteEnabled,
                            onCheckedChange = { paletteEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MeteoPrimary
                            ),
                            modifier = Modifier.testTag("widget_palette_toggle")
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                MeteoWidgetPrefs.setCityIdOverride(applicationContext, appWidgetId, selectedCityId)
                                MeteoWidgetPrefs.setPaletteEnabled(applicationContext, appWidgetId, paletteEnabled)
                                scope.launch {
                                    MeteoWidgetUpdater.updateSingle(applicationContext, appWidgetId)
                                    setResult(RESULT_OK, resultIntent)
                                    finish()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MeteoPrimary, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("widget_config_confirm")
                        ) {
                            Text("Valider le widget", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

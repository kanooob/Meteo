package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.City
import com.example.model.CityWeatherState
import com.example.model.TemperatureUnit
import com.example.model.WeatherFormatter
import com.example.model.WmoWeather
import com.example.ui.components.WeatherVectorIcon
import com.example.ui.theme.GlassWhiteBorder
import com.example.ui.theme.MeteoPrimary
import com.example.ui.theme.RainAccent
import com.example.ui.theme.TextSecondaryWhite
import com.example.ui.theme.TextTertiaryWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesSheet(
    cities: List<City>,
    weatherByCityId: Map<String, CityWeatherState>,
    activeCityId: String,
    defaultCityId: String,
    tempUnit: TemperatureUnit,
    onSelectCity: (City) -> Unit,
    onRemoveCity: (City) -> Unit,
    onOpenSearch: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF161F30),
        scrimColor = Color.Black.copy(alpha = 0.68f),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.action_favorites),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_favorites_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = TextSecondaryWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                items(cities, key = { it.id }) { city ->
                    val state = weatherByCityId[city.id]
                    val snapshot = state?.snapshot
                    val isSelected = city.id == activeCityId
                    val isDefault = city.id == defaultCityId

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) RainAccent.copy(alpha = 0.65f) else GlassWhiteBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCity(city) }
                            .testTag("favorite_city_${city.name}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (city.isCurrentLocation) {
                                        Icon(
                                            imageVector = Icons.Rounded.MyLocation,
                                            contentDescription = "Position actuelle",
                                            tint = RainAccent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = city.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (isDefault) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = "Ville par défaut",
                                            tint = Color(0xFFFFD86B),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                val sub = snapshot?.let { WmoWeather.fromCode(it.current.weatherCode).labelFr }
                                    ?: city.subtitle().ifBlank { "En attente de météo" }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondaryWhite
                                )
                                if (snapshot != null) {
                                    Text(
                                        text = "Mis à jour à ${WeatherFormatter.formatTimestamp(snapshot.fetchedAtEpochMillis, snapshot.timezone, snapshot.utcOffsetSeconds)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextTertiaryWhite
                                    )
                                }
                            }

                            if (snapshot != null) {
                                WeatherVectorIcon(
                                    weatherCode = snapshot.current.weatherCode,
                                    isDay = snapshot.current.isDay,
                                    size = 30.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = WeatherFormatter.formatTemp(snapshot.current.temperatureC, tempUnit),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Normal
                                )
                            }

                            if (cities.size > 1) {
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { onRemoveCity(city) },
                                    modifier = Modifier.testTag("delete_city_${city.name}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = TextSecondaryWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    onDismiss()
                    onOpenSearch()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeteoPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("favorites_add_city_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Ajouter une ville",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

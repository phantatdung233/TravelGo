package com.example.travelgo.ui.routesearch

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing
import java.util.Locale

@Composable
fun MapPinPickerScreen(
    title: String,
    initialCenter: LatLng,
    myLocation: LatLng?,
    onConfirm: (PlacePoint) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    mapContent: @Composable (
        center: LatLng,
        onCenterChanged: (LatLng) -> Unit,
        modifier: Modifier
    ) -> Unit = { center, onChanged, mapModifier ->
        TravelGoMap(
            myLocation = myLocation,
            mode = MapMode.Full,
            initialCenter = center,
            initialZoom = 15.0,
            onCenterChanged = onChanged,
            modifier = mapModifier
        )
    }
) {
    BackHandler(onBack = onBack)
    var centerLat by rememberSaveable { mutableDoubleStateOf(initialCenter.latitude) }
    var centerLng by rememberSaveable { mutableDoubleStateOf(initialCenter.longitude) }
    val center = LatLng(centerLat, centerLng)
    val formattedCoords = "%.5f, %.5f".format(Locale.ROOT, center.latitude, center.longitude)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            mapContent(
                center,
                { updated ->
                    centerLat = updated.latitude
                    centerLng = updated.longitude
                },
                Modifier.fillMaxSize()
            )

            val pinSize = 40.dp
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = "Ghim tâm bản đồ",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = -pinSize / 2)
                    .size(pinSize)
                    .testTag("map-pin-center")
            )

            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(Spacing.md)
                    .size(Spacing.minTouchTarget)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Quay lại"
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = Spacing.md)
            ) {
                Text(
                    text = "Kéo để đặt ghim",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = formattedCoords,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("map-pin-coords")
                )
                Button(
                    onClick = {
                        onConfirm(
                            PlacePoint(
                                name = "Điểm trên bản đồ ($formattedCoords)",
                                lat = center.latitude,
                                lng = center.longitude,
                                source = PlaceSource.MapPin
                            )
                        )
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.xs)
                        .heightIn(min = Spacing.minTouchTarget)
                        .testTag("map-pin-confirm")
                ) {
                    Text("Xác nhận")
                }
            }
        }
    }
}

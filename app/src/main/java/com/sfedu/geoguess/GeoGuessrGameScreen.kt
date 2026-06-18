package com.sfedu.geoguess

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnAttach
import androidx.core.view.doOnDetach
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yandex.mapkit.MapKitFactory
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.geometry.Polyline
import com.yandex.mapkit.map.CameraPosition
import com.yandex.mapkit.map.InputListener
import com.yandex.mapkit.map.Map
import com.yandex.mapkit.mapview.MapView
import com.yandex.mapkit.places.PlacesFactory
import com.yandex.mapkit.places.panorama.PanoramaService
import com.yandex.mapkit.places.panorama.PanoramaView
import com.yandex.runtime.Error
import kotlin.math.*
import kotlin.random.Random


val ANCHOR_POINTS = listOf(
    Point(47.514600, 42.150100), // Волгодонск
    Point(47.525547, 42.201479), // Волгодонск
    Point(47.222078, 39.720358), // Ростов-на-Дону
    Point(47.266205, 39.712613), // Ростов-на-Дону
    Point(55.751244, 37.618423), // Москва
    Point(59.938630, 30.314130),  // Санкт-Петербург
    Point(45.035470, 38.975313), // Краснодар
    Point(55.796127, 49.106414), // Казань
    Point(43.585278, 39.720278), // Сочи
    Point(56.838926, 60.605702), // Екатеринбург
    Point(43.115542, 131.885494) // Владивосток
)

fun generateRandomPoint(): Point {
    val anchor = ANCHOR_POINTS.random()
    val latOffset = Random.nextDouble(-0.015, 0.015)
    val lonOffset = Random.nextDouble(-0.015, 0.015)

    return Point(anchor.latitude + latOffset, anchor.longitude + lonOffset)
}

enum class GameMode {
    PANORAMA, MAP, RESULT
}

@Composable
fun GeoGuessrGameScreen() {
    var targetPoint by remember { mutableStateOf(generateRandomPoint()) }
    var playerGuess by remember { mutableStateOf<Point?>(null) }
    var currentMode by remember { mutableStateOf(GameMode.PANORAMA) }
    var distanceResult by remember { mutableStateOf(0.0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            when (currentMode) {
                GameMode.PANORAMA -> {
                    YandexPanoramaView(
                        targetPoint = targetPoint,
                        onPanoramaNotFound = {
                            targetPoint = generateRandomPoint()
                        }
                    )
                }
                GameMode.MAP -> {
                    YandexGuessMapView(
                        selectedPoint = playerGuess,
                        onPointSelected = { playerGuess = it }
                    )
                }
                GameMode.RESULT -> {
                    ResultScreen(
                        distance = distanceResult,
                        targetPoint = targetPoint,
                        playerGuess = playerGuess!!,
                        onNextRound = {
                            targetPoint = generateRandomPoint()
                            playerGuess = null
                            currentMode = GameMode.PANORAMA
                        }
                    )
                }
            }
        }

        if (currentMode != GameMode.RESULT) {
            ControlPanel(
                currentMode = currentMode,
                hasGuess = playerGuess != null,
                onToggleMode = {
                    currentMode = if (currentMode == GameMode.PANORAMA) GameMode.MAP else GameMode.PANORAMA
                },
                onConfirmGuess = {
                    if (playerGuess != null) {
                        distanceResult = calculateDistance(targetPoint, playerGuess!!)
                        currentMode = GameMode.RESULT
                    }
                }
            )
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
fun YandexPanoramaView(
    targetPoint: Point,
    onPanoramaNotFound: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLoading by remember { mutableStateOf(true) }

    val panoramaView = remember {
        PanoramaView(context).apply {
            setOnTouchListener { view, _ ->
                view.parent?.requestDisallowInterceptTouchEvent(true)
                false
            }
            player.enableRotation()
            player.enableMove()
            player.enableZoom()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    MapKitFactory.getInstance().onStart()
                    panoramaView.onStart()
                }
                Lifecycle.Event.ON_STOP -> {
                    panoramaView.onStop()
                    MapKitFactory.getInstance().onStop()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            MapKitFactory.getInstance().onStart()
            panoramaView.onStart()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(targetPoint) {
        isLoading = true
        val panoramaService = PlacesFactory.getInstance().createPanoramaService()
        panoramaService.findNearest(
            targetPoint,
            object : PanoramaService.SearchListener {
                override fun onPanoramaSearchResult(panoramaId: String) {
                    panoramaView.player.openPanorama(panoramaId)
                    isLoading = false
                }

                override fun onPanoramaSearchError(error: Error) {
                    onPanoramaNotFound()
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                android.widget.FrameLayout(ctx).apply {
                    addView(panoramaView)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Ищем место...", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
@Composable
fun YandexGuessMapView(selectedPoint: Point?, onPointSelected: (Point) -> Unit) {
    AndroidView(
        factory = { context ->
            val mapView = MapView(context)

            mapView.doOnAttach { mapView.onStart() }
            mapView.doOnDetach { mapView.onStop() }

            val map = mapView.mapWindow.map
            map.addInputListener(object : InputListener {
                override fun onMapTap(map: Map, point: Point) {
                    onPointSelected(point)
                }
                override fun onMapLongTap(map: Map, point: Point) {}
            })

            mapView
        },
        modifier = Modifier.fillMaxSize(),
        update = { view ->
            val map = view.mapWindow.map
            map.mapObjects.clear()
            selectedPoint?.let {
                map.mapObjects.addPlacemark(it)
            }
        }
    )
}
@Composable
fun YandexResultMapView(targetPoint: Point, playerGuess: Point) {
    AndroidView(
        factory = { context ->
            val mapView = MapView(context)

            mapView.doOnAttach { mapView.onStart() }
            mapView.doOnDetach { mapView.onStop() }

            val map = mapView.mapWindow.map

            map.mapObjects.addPlacemark(targetPoint)
            map.mapObjects.addPlacemark(playerGuess)

            val polyline = Polyline(listOf(targetPoint, playerGuess))
            map.mapObjects.addPolyline(polyline).apply {
                setStrokeColor(AndroidColor.RED)
                setStrokeWidth(5f)
            }

            val midLat = (targetPoint.latitude + playerGuess.latitude) / 2
            val midLon = (targetPoint.longitude + playerGuess.longitude) / 2
            val midPoint = Point(midLat, midLon)

            val dist = calculateDistance(targetPoint, playerGuess)
            val zoom = when {
                dist < 5 -> 13.0f
                dist < 50 -> 10.0f
                dist < 200 -> 8.0f
                dist < 1000 -> 5.0f
                else -> 3.0f
            }

            map.move(CameraPosition(midPoint, zoom, 0.0f, 0.0f))

            mapView
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
fun ResultScreen(
    distance: Double,
    targetPoint: Point,
    playerGuess: Point,
    onNextRound: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.weight(1f)) {
            YandexResultMapView(
                targetPoint = targetPoint,
                playerGuess = playerGuess
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Твоя ошибка: ${distance.toInt()} км",
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onNextRound,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Следующий раунд")
            }
        }
    }
}

@Composable
fun ControlPanel(
    currentMode: GameMode,
    hasGuess: Boolean,
    onToggleMode: () -> Unit,
    onConfirmGuess: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Button(onClick = onToggleMode) {
            Text(if (currentMode == GameMode.PANORAMA) "Открыть карту" else "Вернуться к панораме")
        }

        if (currentMode == GameMode.MAP) {
            Button(
                onClick = onConfirmGuess,
                enabled = hasGuess,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Угадать!")
            }
        }
    }
}

fun calculateDistance(p1: Point, p2: Point): Double {
    val r = 6371.0
    val dLat = Math.toRadians(p2.latitude - p1.latitude)
    val dLon = Math.toRadians(p2.longitude - p1.longitude)
    val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(p1.latitude)) * cos(Math.toRadians(p2.latitude)) *
            sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return r * c
}
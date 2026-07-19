package com.anoop.drivehub
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowCompat
import com.google.android.libraries.places.api.model.RectangularBounds
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import android.location.Location
import android.util.Log
import android.graphics.Bitmap
import android.graphics.Color
import android.content.Context
import android.view.MotionEvent
import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.*
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.fragment.app.Fragment
import com.google.android.gms.location.*
import com.google.android.gms.maps.*
import com.google.android.gms.maps.model.*
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.net.*
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import android.graphics.BitmapFactory
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.content.ComponentName

class HomeFragment : Fragment(), OnMapReadyCallback {
    var routePath: List<LatLng> = listOf()
    // Step 2: navOverlay expand/collapse properties
    lateinit var navExpanded: LinearLayout
    var isNavExpanded = false
    fun toGrayscale(src: Bitmap): Bitmap {
        val width = src.width
        val height = src.height
        val bmpGrayscale = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        val canvas = android.graphics.Canvas(bmpGrayscale)
        val paint = android.graphics.Paint()
        val cm = android.graphics.ColorMatrix()
        cm.setSaturation(0f)
        val f = android.graphics.ColorMatrixColorFilter(cm)
        paint.colorFilter = f
        canvas.drawBitmap(src, 0f, 0f, paint)

        return bmpGrayscale
    }

    private lateinit var uiHandler: Handler
    private lateinit var updateRunnable: Runnable
    fun fetchAlbumArtFromInternet(title: String, artist: String, callback: (Bitmap?) -> Unit) {
        Thread {
            try {
                val query = URLEncoder.encode("$title $artist album", "UTF-8")
                val url = "https://itunes.apple.com/search?term=$query&entity=song&limit=1"
                val json = JSONObject(URL(url).readText())
                val results = json.getJSONArray("results")

                if (results.length() > 0) {
                    val artworkUrl = results.getJSONObject(0).getString("artworkUrl100")
                        .replace("100x100", "600x600")

                    val stream = URL(artworkUrl).openStream()
                    val bitmap = BitmapFactory.decodeStream(stream)

                    activity?.runOnUiThread {
                        callback(bitmap)
                    }
                } else {
                    activity?.runOnUiThread { callback(null) }
                }
            } catch (e: Exception) {
                activity?.runOnUiThread { callback(null) }
            }
        }.start()
    }

    var hasAutoPlayed = false
    fun getDominantColor(bitmap: Bitmap): Int {
        val smallBitmap = Bitmap.createScaledBitmap(bitmap, 50, 50, true)
        var r = 0
        var g = 0
        var b = 0
        var count = 0

        for (x in 0 until smallBitmap.width) {
            for (y in 0 until smallBitmap.height) {
                val pixel = smallBitmap.getPixel(x, y)
                r += Color.red(pixel)
                g += Color.green(pixel)
                b += Color.blue(pixel)
                count++
            }
        }

        return Color.rgb(r / count, g / count, b / count)
    }

    lateinit var mapView: MapView
    lateinit var googleMap: GoogleMap
    lateinit var btnPlay: ImageView
    lateinit var etSearch: EditText
    lateinit var btnVoice: ImageView
    lateinit var btnClear: ImageView
    lateinit var searchBar: LinearLayout

    lateinit var txtDistanceMap: TextView
    lateinit var txtDurationMap: TextView
    lateinit var navOverlay: LinearLayout

    lateinit var fusedLocationClient: FusedLocationProviderClient

    var userMarker: Marker? = null

    var isSearchVisible = false
    private val handler = Handler(Looper.getMainLooper())
    private var hideRunnable: Runnable? = null

    fun enableDrag(view: View) {

        var dX = 0f
        var dY = 0f
        var startX = 0f
        var startY = 0f
        var isDragging = false

        view.setOnTouchListener { v, event ->

            when (event.action) {

                MotionEvent.ACTION_DOWN -> {
                    dX = v.x - event.rawX
                    dY = v.y - event.rawY

                    startX = event.rawX
                    startY = event.rawY
                    isDragging = false
                }

                MotionEvent.ACTION_MOVE -> {

                    val diffX = Math.abs(event.rawX - startX)
                    val diffY = Math.abs(event.rawY - startY)

                    if (diffX > 20 || diffY > 20) {
                        isDragging = true

                        v.animate()
                            .x(event.rawX + dX)
                            .y(event.rawY + dY)
                            .setDuration(0)
                            .start()
                    }
                }

                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        v.performClick() // 🔥 allow click
                    }
                }
            }
            true
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {

        mapView = view.findViewById(R.id.mapView)
        // 🔥 Force app list section to always stay LIGHT (white)
        view.setBackgroundColor(android.graphics.Color.WHITE)
        btnPlay = view.findViewById(R.id.btnPlay)
        val btnNext = view.findViewById<ImageView>(R.id.btnNext)
        val btnPrev = view.findViewById<ImageView>(R.id.btnPrev)
        // 📍 HomeFragment.kt → inside onViewCreated()

        val imgBlurBg = view.findViewById<ImageView>(R.id.imgBlurBg)
        val imgAlbum = view.findViewById<ImageView>(R.id.imgAlbum)
        val musicContainer = view.findViewById<View>(R.id.musicContainer)
        val blurOverlay = view.findViewById<View>(R.id.blurOverlay)
        val controlsContainer = view.findViewById<View>(R.id.controlsContainer)

        val mediaSessionManager =
            requireContext().getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager

        var mediaController: MediaController? = null

        try {
            val componentName =
                ComponentName(requireContext(), MusicNotificationListener::class.java)
            val sessions = mediaSessionManager.getActiveSessions(componentName)

            // 🔥 DEBUG LOGS
            Log.d("CHECK_SESSION", "Sessions: ${sessions.size}")

            if (sessions.isNotEmpty()) {
                mediaController = sessions[0]
                Log.d("CHECK_SESSION", "App package: ${sessions[0].packageName}")
            } else {
                Log.d("CHECK_SESSION", "No active media sessions found")
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        fun sendMediaKey(keyCode: Int) {
            val audioManager =
                requireContext().getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val eventDown = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
            val eventUp = KeyEvent(KeyEvent.ACTION_UP, keyCode)
            audioManager.dispatchMediaKeyEvent(eventDown)
            audioManager.dispatchMediaKeyEvent(eventUp)
        }

        // Native blur for imgBlurBg
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            imgBlurBg.setRenderEffect(
                android.graphics.RenderEffect.createBlurEffect(
                    40f, 40f, android.graphics.Shader.TileMode.CLAMP
                )
            )
        }


        etSearch = view.findViewById(R.id.etSearch)
        btnVoice = view.findViewById(R.id.btnVoice)
        btnClear = view.findViewById(R.id.btnClear)
        searchBar = view.findViewById(R.id.searchBar)
        txtDistanceMap = view.findViewById(R.id.txtDistanceMap)
        txtDurationMap = view.findViewById(R.id.txtDurationMap)
        navOverlay = view.findViewById(R.id.navOverlay)
        enableDrag(navOverlay)
        // Step 2: find navExpanded after navOverlay
        navExpanded = view.findViewById(R.id.navExpanded)

        navOverlay.setOnClickListener {

            if (isNavExpanded) {

                // 🔽 COLLAPSE
                navExpanded.animate().alpha(0f).setDuration(200).withEndAction {
                    navExpanded.visibility = View.GONE
                }.start()

                navOverlay.animate()
                    .scaleY(1f)
                    .scaleX(1f)
                    .setDuration(200)
                    .start()

            } else {

                // 🔼 EXPAND
                navExpanded.visibility = View.VISIBLE
                navExpanded.alpha = 0f
                navExpanded.animate().alpha(1f).setDuration(200).start()

                navOverlay.animate()
                    .scaleY(1.2f)
                    .scaleX(1.1f)
                    .setDuration(200)
                    .start()
            }

            isNavExpanded = !isNavExpanded
        }

        val txtSong = view.findViewById<TextView>(R.id.txtSong)
        val txtArtist = view.findViewById<TextView>(R.id.txtArtist)


        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireContext())

        navOverlay.visibility = View.GONE
        searchBar.visibility = View.GONE

        // 🔥 MAP TOUCH


        if (!Places.isInitialized()) {
            Places.initialize(requireContext(), "AIzaSyAc1oCW-tzoUZPFTMwsRx1VnSfC0XOJSD0")
        }

        val placesClient = Places.createClient(requireContext())

        ActivityCompat.requestPermissions(
            requireActivity(),
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
            1
        )

        // 🔍 SEARCH
        etSearch.setOnEditorActionListener { _, actionId, event ->

            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {

                val query = etSearch.text.toString().trim()
                if (query.isEmpty()) return@setOnEditorActionListener true

                val request = FindAutocompletePredictionsRequest.builder()
                    .setQuery(query)
                    .build()

                placesClient.findAutocompletePredictions(request)
                    .addOnSuccessListener { response ->

                        if (response.autocompletePredictions.isEmpty()) {
                            Toast.makeText(requireContext(), "Place not found", Toast.LENGTH_SHORT)
                                .show()
                            return@addOnSuccessListener
                        }

                        val placeId = response.autocompletePredictions[0].placeId

                        val placeRequest = FetchPlaceRequest.builder(
                            placeId,
                            listOf(com.google.android.libraries.places.api.model.Place.Field.LAT_LNG)
                        ).build()

                        placesClient.fetchPlace(placeRequest)
                            .addOnSuccessListener {

                                val destination = it.place.latLng ?: return@addOnSuccessListener

                                getCurrentLocation { origin ->

                                    if (::googleMap.isInitialized) {
                                        googleMap.clear()
                                    }

                                    googleMap.addMarker(
                                        MarkerOptions().position(origin).title("You")
                                    )
                                    googleMap.addMarker(
                                        MarkerOptions().position(destination).title(query)
                                    )

                                    drawRoute(origin, destination)
                                }
                            }
                    }

                true
            } else false
        }
        etSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                btnClear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        btnPlay.setOnClickListener {
            val am =
                requireContext().getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(
                KeyEvent(
                    KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                )
            )
            am.dispatchMediaKeyEvent(
                KeyEvent(
                    KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                )
            )
        }

        btnNext.setOnClickListener {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }

        btnPrev.setOnClickListener {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }

        // SeekBar functionality removed

        val txtCurrentTime = view.findViewById<TextView>(R.id.txtCurrentTime)
        val txtTotalTime = view.findViewById<TextView>(R.id.txtTotalTime)

        val progressHandler = Handler(Looper.getMainLooper())
        var duration = 0L

        fun formatTime(ms: Long): String {
            val totalSec = ms / 1000
            val min = totalSec / 60
            val sec = totalSec % 60
            return String.format("%d:%02d", min, sec)
        }

        progressHandler.post(object : Runnable {
            override fun run() {
                val state = mediaController?.playbackState

                if (state != null) {
                    val pos = state.position
                    val safePos = pos
                    txtCurrentTime.text = formatTime(safePos)
                    if (duration > 30000) txtTotalTime.text = formatTime(duration)
                }

                progressHandler.postDelayed(this, 100)
            }
        })

        // Update progress using real playback
        mediaController?.registerCallback(object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: android.media.session.PlaybackState?) {
                state?.let {

                    val pos = it.position
                    txtCurrentTime.text = formatTime(pos)

                    val isPlaying = it.state == android.media.session.PlaybackState.STATE_PLAYING

                    btnPlay.setImageResource(
                        if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                    )
                }
            }

            override fun onMetadataChanged(metadata: android.media.MediaMetadata?) {
                metadata?.let {
                    val newDuration = it.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION)
                    // 🔥 FIX: ignore wrong small durations from Apple Music
                    if (newDuration > duration) {
                        duration = newDuration
                    }
                    // 🔥 reset UI safely
                    txtCurrentTime.text = "0:00"
                    // 🔥 only show duration if valid (> 30 sec)
                    if (duration > 30000) {
                        txtTotalTime.text = formatTime(duration)
                    } else {
                        txtTotalTime.text = "--:--"
                    }
                }
            }
        })

        val controlsHandler = Handler(Looper.getMainLooper())

        val hideControlsRunnable = Runnable {
            controlsContainer.animate()
                .alpha(0f)
                .setDuration(300)
                .withEndAction {
                    controlsContainer.visibility = View.GONE
                }
                .start()
        }

        fun showControls() {
            controlsContainer.visibility = View.VISIBLE
            controlsContainer.animate().alpha(1f).setDuration(200).start()

            controlsHandler.removeCallbacks(hideControlsRunnable)
            controlsHandler.postDelayed(hideControlsRunnable, 3000)
        }

        // show on touch
        musicContainer.setOnTouchListener { _, _ ->
            showControls()
            true
        }

        // 🔥 start hidden initially
        controlsContainer.alpha = 0f
        controlsContainer.visibility = View.GONE

        // SeekBar change listener removed
        btnClear.setOnClickListener {

            etSearch.text.clear()
            if (::googleMap.isInitialized) {
                googleMap.clear()
            }
            navOverlay.visibility = View.GONE
            btnClear.visibility = View.GONE

            getCurrentLocation {
                googleMap.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(it, 17f)
                )
            }
        }

        // Handler loop to update song/artist/album art UI from MusicData
        uiHandler = Handler(Looper.getMainLooper())
        updateRunnable = object : Runnable {
            override fun run() {
                if (!isAdded || view == null) {
                    uiHandler.postDelayed(this, 1000)
                    return
                }
                try {
                    val title = com.anoop.drivehub.MusicData.title
                    // --- Dynamic play/pause icon switching ---
                    val state = mediaController?.playbackState
                    val isPlaying =
                        state?.state == android.media.session.PlaybackState.STATE_PLAYING
                    btnPlay.setImageResource(
                        if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                    )
                    // -----------------------------------------
                    val artist = com.anoop.drivehub.MusicData.artist
                    val art = com.anoop.drivehub.MusicData.albumArt
                    Log.d("MUSIC", "Title: $title Artist: $artist")

                    if (art == null && !title.isNullOrEmpty()) {
                        imgAlbum.tag = title  // 🔥 prevent repeated fetch for same song

                        fetchAlbumArtFromInternet(title, artist) { bitmap ->
                            if (bitmap != null) {

                                imgAlbum.setImageBitmap(bitmap)

                                val blurredBitmap = FastBlur.blur(bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, true), 25)

                                imgBlurBg.setImageBitmap(blurredBitmap)

                            } else {

                                imgAlbum.setImageResource(R.drawable.music_default_bg)
                                imgBlurBg.setImageResource(R.drawable.music_default_bg)

                            }
                        }
                    }

                    val pkg = com.anoop.drivehub.MusicData.packageName

                    val isBluetooth = pkg.contains("bluetooth", true)
                    val audioManager =
                        requireContext().getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val isMusicActive = audioManager.isMusicActive

                    if (isMusicActive) {
                        hasAutoPlayed = false
                    }

                    // 🔥 VIVID STYLE LOGIC
                    if (!isBluetooth && !isMusicActive && !hasAutoPlayed && !title.isNullOrEmpty()) {
                        sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
                        hasAutoPlayed = true
                    }

                    if (title.isNullOrEmpty()) {

                        txtSong.text = "No music"
                        txtArtist.text = ""

                        imgAlbum.setImageResource(R.drawable.music_default_bg)
                        imgBlurBg.setImageResource(R.drawable.music_default_bg)

                    } else {

                        txtSong.text = title
                        txtArtist.text = artist

                        // ensure album always visible
                        imgAlbum.visibility = View.VISIBLE
                    }

                    if (art != null) {
                        imgAlbum.visibility = View.VISIBLE

                        val isDark = ThemeManager.isDarkMode(requireContext())
                        val finalArt = if (isDark) art else toGrayscale(art)

                        imgAlbum.setImageBitmap(finalArt)
                        imgBlurBg.setImageBitmap(finalArt)

                    } else if (!title.isNullOrEmpty()) {

                        fetchAlbumArtFromInternet(title, artist) { bitmap ->
                            if (bitmap != null) {
                                imgAlbum.setImageBitmap(bitmap)
                                imgBlurBg.setImageBitmap(bitmap)
                            } else {
                                imgAlbum.setImageResource(R.drawable.music_default_bg)
                                imgBlurBg.setImageResource(R.drawable.music_default_bg)
                            }
                        }
                    }
                } catch (e: Exception) {
                    // ignore safely
                }

                uiHandler.postDelayed(this, 1000) // refresh every 1 sec
            }
        }

        uiHandler.post(updateRunnable)

        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync(this)
    }

    // 🔥 SEARCH BAR

    fun showSearchBar() {
        searchBar.visibility = View.VISIBLE
        searchBar.alpha = 0f
        searchBar.animate().alpha(1f).setDuration(200).start()

        isSearchVisible = true

        hideRunnable?.let { handler.removeCallbacks(it) }

        hideRunnable = Runnable { hideSearchBar() }

        handler.postDelayed(hideRunnable!!, 3000)
    }

    fun hideSearchBar() {
        searchBar.animate().alpha(0f).setDuration(200).withEndAction {
            searchBar.visibility = View.GONE
        }.start()

        isSearchVisible = false
        hideRunnable?.let { handler.removeCallbacks(it) }
    }

    fun toggleSearchBar() {
        if (isSearchVisible) hideSearchBar() else showSearchBar()
    }

    // 🔥 ROUTE FUNCTION (FIXED)

    fun drawRoute(origin: LatLng, destination: LatLng) {

        val url = "https://maps.googleapis.com/maps/api/directions/json?" +
                "origin=${origin.latitude},${origin.longitude}" +
                "&destination=${destination.latitude},${destination.longitude}" +
                "&key=AIzaSyAc1oCW-tzoUZPFTMwsRx1VnSfC0XOJSD0"

        Thread {
            try {
                val json = JSONObject(URL(url).readText())
                val route = json.getJSONArray("routes").getJSONObject(0)
                val leg = route.getJSONArray("legs").getJSONObject(0)

                val distance = leg.getJSONObject("distance").getString("text")
                val duration = leg.getJSONObject("duration").getString("text")

                val points = route.getJSONObject("overview_polyline").getString("points")
                val path = decodePolyline(points)
                routePath = path

                requireActivity().runOnUiThread {

                    // 🔥 BASE GLOW (outer soft glow)
                    googleMap.addPolyline(
                        PolylineOptions()
                            .addAll(path)
                            .width(24f)
                            .color(Color.parseColor("#3300E5FF")) // transparent glow
                            .geodesic(true)
                    )

                    // 🔥 MAIN NEON LINE (bright center)
                    googleMap.addPolyline(
                        PolylineOptions()
                            .addAll(path)
                            .width(12f)
                            .color(Color.parseColor("#00E5FF")) // neon cyan
                            .geodesic(true)
                    )

                    // 🔥 INNER HIGHLIGHT (sharp white core)
                    googleMap.addPolyline(
                        PolylineOptions()
                            .addAll(path)
                            .width(6f)
                            .color(Color.WHITE)
                            .geodesic(true)
                    )

                    txtDistanceMap.text = distance.uppercase()
                    txtDurationMap.text = "ETA $duration"

                    navOverlay.alpha = 0f
                    navOverlay.visibility = View.VISIBLE
                    navOverlay.animate().alpha(1f).setDuration(400).start()

                    navOverlay.post {
                        val parent = navOverlay.parent as View

                        val leftMargin = 16f
                        val bottomMargin = 40f

                        navOverlay.x = leftMargin
                        navOverlay.y = parent.height - navOverlay.height - bottomMargin
                        val midPoint = path[path.size / 2]
                        val destinationPoint = destination
                        fetchNearbyPlaces(
                            LatLng(
                                (midPoint.latitude + destinationPoint.latitude) / 2,
                                (midPoint.longitude + destinationPoint.longitude) / 2
                            )
                        )
                    }
                }

            } catch (e: Exception) {
                requireActivity().runOnUiThread {
                    Toast.makeText(requireContext(), "Route error", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    fun isNearRoute(point: LatLng): Boolean {
        for (routePoint in routePath) {
            val results = FloatArray(1)
            Location.distanceBetween(
                routePoint.latitude,
                routePoint.longitude,
                point.latitude,
                point.longitude,
                results
            )
            if (results[0] < 1000) return true
        }
        return false
    }

    fun decodePolyline(encoded: String): List<LatLng> {
        val poly = ArrayList<LatLng>()
        var index = 0
        var lat = 0
        var lng = 0

        while (index < encoded.length) {
            var b: Int
            var shift = 0
            var result = 0

            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)

            lat += if (result and 1 != 0) (result shr 1).inv() else result shr 1

            shift = 0
            result = 0

            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)

            lng += if (result and 1 != 0) (result shr 1).inv() else result shr 1

            poly.add(LatLng(lat / 1E5, lng / 1E5))
        }
        return poly
    }

    override fun onMapReady(map: GoogleMap) {

        googleMap = map  // ✅ FIRST assign
        applyMapStyle()
        googleMap.setOnMapClickListener {
            toggleSearchBar()
        }

        googleMap.isTrafficEnabled = true
        googleMap.mapType = GoogleMap.MAP_TYPE_NORMAL
        // 🔥 ensure shops & places (POI) are visible
        googleMap.isBuildingsEnabled = true
        googleMap.setOnPoiClickListener { poi ->
            googleMap.addMarker(
                MarkerOptions().position(poi.latLng).title(poi.name)
            )
        }
        googleMap.isIndoorEnabled = true
        googleMap.uiSettings.isMyLocationButtonEnabled = false

        if (ActivityCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            googleMap.isMyLocationEnabled = false
            startLiveTracking()
        }
    }

    fun startLiveTracking() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L).build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val latLng = LatLng(loc.latitude, loc.longitude)

                requireActivity().runOnUiThread {
                    if (userMarker == null) {
                        userMarker = googleMap.addMarker(
                            MarkerOptions()
                                .position(latLng)
                                .title("You")
                                .icon(
                                    BitmapDescriptorFactory.fromBitmap(
                                        getBitmapFromVector(requireContext(), R.drawable.ic_arrow)
                                    )
                                )
                                .anchor(0.5f, 0.5f)
                                .rotation(loc.bearing)
                        )
                    } else {
                        userMarker!!.position = latLng
                        userMarker!!.rotation = loc.bearing
                    }

                    // 🔥 BMW AHEAD CAMERA TRACKING
                    val bearing = loc.bearing

                    // move camera slightly ahead of car
                    val aheadLat = latLng.latitude + 0.0004 * Math.cos(Math.toRadians(bearing.toDouble()))
                    val aheadLng = latLng.longitude + 0.0004 * Math.sin(Math.toRadians(bearing.toDouble()))

                    val aheadPosition = LatLng(aheadLat, aheadLng)

                    // 🔥 Dynamic zoom based on speed
                    val speed = loc.speed

                    val zoomLevel = when {
                        speed < 5 -> 18f      // slow → show small roads clearly
                        speed < 15 -> 16.5f   // city
                        speed < 25 -> 15.5f   // medium
                        else -> 14.5f         // highway
                    }

                    // 🔥 Dynamic tilt (less tilt = better road visibility)
                    val tiltLevel = when {
                        speed < 5 -> 25f
                        speed < 15 -> 40f
                        else -> 55f
                    }

                    val cameraPosition = CameraPosition.Builder()
                        .target(aheadPosition)
                        .zoom(zoomLevel)
                        .tilt(tiltLevel)
                        .bearing(bearing)
                        .build()

                    if (speed < 5) {
                        googleMap.moveCamera(CameraUpdateFactory.newCameraPosition(cameraPosition))
                    } else {
                        googleMap.animateCamera(
                            CameraUpdateFactory.newCameraPosition(cameraPosition),
                            1200,
                            null
                        )
                    }
                }
            }
        }

        if (ActivityCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            )
            == PackageManager.PERMISSION_GRANTED
        ) {
            fusedLocationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        }
    }

    fun getBitmapFromVector(context: Context, drawableId: Int): Bitmap {
        val drawable = androidx.core.content.ContextCompat.getDrawable(context, drawableId)!!

        // 🔵 Force blue tint like Google Maps current location
        drawable.setTint(Color.parseColor("#2196F3"))

        val bitmap = Bitmap.createBitmap(
            drawable.intrinsicWidth,
            drawable.intrinsicHeight,
            Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    fun getCurrentLocation(callback: (LatLng) -> Unit) {
        if (ActivityCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            )
            != PackageManager.PERMISSION_GRANTED
        ) return

        fusedLocationClient.lastLocation.addOnSuccessListener {
            if (it != null) callback(LatLng(it.latitude, it.longitude))
        }
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        if (::googleMap.isInitialized) {
            applyMapStyle()
        }

        // 🔥 apply global UI theme
        applyGlobalTheme()

        // 🔥 FULL IMMERSIVE MODE (compatible all versions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {

            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(requireActivity().window, false)

            requireActivity().window.insetsController?.let { controller ->
                controller.hide(
                    WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars()
                )
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }

        } else {
            val controller = WindowCompat.getInsetsController(
                requireActivity().window,
                requireActivity().window.decorView
            )

            controller?.let {
                it.hide(
                    WindowInsetsCompat.Type.statusBars() or
                            WindowInsetsCompat.Type.navigationBars()
                )
                it.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    fun applyGlobalTheme() {

        val isDark = ThemeManager.isDarkMode(requireContext())

        val tabDots = requireActivity().findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabDots)

        for (i in 0 until tabDots.tabCount) {
            val tab = tabDots.getTabAt(i)
            val dot = tab?.customView?.findViewById<View>(R.id.dot)

            dot?.animate()?.alpha(0f)?.setDuration(150)?.withEndAction {

                dot.setBackgroundResource(
                    if (isDark) R.drawable.dot_dark else R.drawable.dot_light
                )

                dot.animate().alpha(1f).setDuration(150).start()

            }?.start()
        }

        // 🔥 MUSIC SECTION THEME

        val txtSong = view?.findViewById<TextView>(R.id.txtSong)
        val txtArtist = view?.findViewById<TextView>(R.id.txtArtist)

        val btnPlay = view?.findViewById<ImageView>(R.id.btnPlay)
        val btnNext = view?.findViewById<ImageView>(R.id.btnNext)
        val btnPrev = view?.findViewById<ImageView>(R.id.btnPrev)

        // 🎨 Text colors
        txtSong?.setTextColor(
            if (isDark) Color.WHITE else Color.parseColor("#333333")
        )

        txtArtist?.setTextColor(
            if (isDark) Color.DKGRAY else Color.LTGRAY
        )

        // 🎨 Icon colors
        val iconColor = if (isDark) Color.WHITE else Color.BLACK

        btnPlay?.setColorFilter(iconColor)
        btnNext?.setColorFilter(iconColor)
        btnPrev?.setColorFilter(iconColor)

        // 🔥 SEARCH BAR THEME

        val searchBar = view?.findViewById<LinearLayout>(R.id.searchBar)
        val etSearch = view?.findViewById<EditText>(R.id.etSearch)
        val btnVoice = view?.findViewById<ImageView>(R.id.btnVoice)
        val btnClear = view?.findViewById<ImageView>(R.id.btnClear)

        if (isDark) {

            searchBar?.background?.setTint(Color.parseColor("#CC1A1A1A"))

            etSearch?.setTextColor(Color.WHITE)
            etSearch?.setHintTextColor(Color.LTGRAY)

            btnVoice?.setColorFilter(Color.WHITE)
            btnClear?.setColorFilter(Color.WHITE)

        } else {

            searchBar?.background?.setTint(Color.parseColor("#CCFFFFFF"))

            etSearch?.setTextColor(Color.BLACK)
            etSearch?.setHintTextColor(Color.DKGRAY)

            btnVoice?.setColorFilter(Color.BLACK)
            btnClear?.setColorFilter(Color.BLACK)
        }


        // 🔥 NAV OVERLAY THEME

        val navOverlay = view?.findViewById<LinearLayout>(R.id.navOverlay)
        val txtDistance = view?.findViewById<TextView>(R.id.txtDistanceMap)
        val txtDuration = view?.findViewById<TextView>(R.id.txtDurationMap)

        if (isDark) {

            txtDistance?.setTextColor(Color.WHITE)
            txtDuration?.setTextColor(Color.LTGRAY)
            navOverlay?.background?.setTint(Color.parseColor("#CC1A1A1A"))

        } else {

            txtDistance?.setTextColor(Color.BLACK)
            txtDuration?.setTextColor(Color.DKGRAY)
            navOverlay?.background?.setTint(Color.parseColor("#CCFFFFFF"))
        }
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
        if (::uiHandler.isInitialized) {
            uiHandler.removeCallbacks(updateRunnable)
        }
    }

    override fun onDestroy() {
        super.onDestroy(); mapView.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory(); mapView.onLowMemory()
    }

    fun applyMapStyle() {

        val isDark = ThemeManager.isDarkMode(requireContext())

        try {
            if (isDark) {
                googleMap.setMapStyle(
                    MapStyleOptions.loadRawResourceStyle(requireContext(), R.raw.map_dark)
                )
            } else {
                googleMap.setMapStyle(null) // 🔥 default map → shows all shops & roads
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun fetchNearbyPlaces(location: LatLng) {

        val placesClient = Places.createClient(requireContext())

        val txtPetrol = view?.findViewById<TextView>(R.id.txtPetrol)
        val txtRestaurant = view?.findViewById<TextView>(R.id.txtRestaurant)

        fun getDistanceText(lat: Double, lng: Double): String {
            val results = FloatArray(1)
            Location.distanceBetween(
                location.latitude,
                location.longitude,
                lat,
                lng,
                results
            )
            val km = results[0] / 1000
            return if (km < 1) {
                "${(km * 1000).toInt()} m"
            } else {
                String.format("%.1f km", km)
            }
        }

        // 🔥 PETROL (nearest only, improved logic)
        val petrolRequest = FindAutocompletePredictionsRequest.builder()
            .setQuery("petrol pump")
            .setLocationBias(
                RectangularBounds.newInstance(
                    LatLng(location.latitude - 0.02, location.longitude - 0.02),
                    LatLng(location.latitude + 0.02, location.longitude + 0.02)
                )
            )
            .build()

        placesClient.findAutocompletePredictions(petrolRequest)
            .addOnSuccessListener { response ->
                if (response.autocompletePredictions.isNotEmpty()) {

                    val list = response.autocompletePredictions.take(5)

                    var bestName = ""
                    var bestDistance = Double.MAX_VALUE
                    var bestLatLng: LatLng? = null

                    for (item in list) {
                        val placeId = item.placeId

                        val placeRequest = FetchPlaceRequest.builder(
                            placeId,
                            listOf(com.google.android.libraries.places.api.model.Place.Field.LAT_LNG)
                        ).build()

                        placesClient.fetchPlace(placeRequest)
                            .addOnSuccessListener { placeResponse ->

                                val latLng = placeResponse.place.latLng ?: return@addOnSuccessListener

                                val results = FloatArray(1)
                                val currentLatLng = userMarker?.position ?: location
                                Location.distanceBetween(
                                    currentLatLng.latitude,
                                    currentLatLng.longitude,
                                    latLng.latitude,
                                    latLng.longitude,
                                    results
                                )

                                val distKm = results[0].toDouble() / 1000

                                if (distKm < bestDistance && distKm < 10 && (isNearRoute(latLng) || bestName.isEmpty())) { // 🔥 only within 10km and near route, fallback if none found
                                    bestDistance = distKm
                                    bestName = item.getPrimaryText(null).toString()
                                    bestLatLng = latLng

                                    val distText = if (distKm < 1) "${(distKm * 1000).toInt()} m" else String.format("%.1f km", distKm)

                                    txtPetrol?.text = "⛽ $bestName ($distText)"

                                    googleMap.addMarker(
                                        MarkerOptions()
                                            .position(latLng)
                                            .title(bestName)

                                            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE))
                                    )
                                }
                            }
                    }
                }
            }

        // 🔥 RESTAURANT (nearest only, improved logic)
        val foodRequest = FindAutocompletePredictionsRequest.builder()
            .setQuery("restaurant")
            .setLocationBias(
                RectangularBounds.newInstance(
                    LatLng(location.latitude - 0.02, location.longitude - 0.02),
                    LatLng(location.latitude + 0.02, location.longitude + 0.02)
                )
            )
            .build()

        placesClient.findAutocompletePredictions(foodRequest)
            .addOnSuccessListener { response ->
                if (response.autocompletePredictions.isNotEmpty()) {

                    val list = response.autocompletePredictions.take(5)

                    var bestName = ""
                    var bestDistance = Double.MAX_VALUE
                    var bestLatLng: LatLng? = null

                    for (item in list) {
                        val placeId = item.placeId

                        val placeRequest = FetchPlaceRequest.builder(
                            placeId,
                            listOf(com.google.android.libraries.places.api.model.Place.Field.LAT_LNG)
                        ).build()

                        placesClient.fetchPlace(placeRequest)
                            .addOnSuccessListener { placeResponse ->

                                val latLng = placeResponse.place.latLng ?: return@addOnSuccessListener

                                val results = FloatArray(1)
                                val currentLatLng = userMarker?.position ?: location
                                Location.distanceBetween(
                                    currentLatLng.latitude,
                                    currentLatLng.longitude,
                                    latLng.latitude,
                                    latLng.longitude,
                                    results
                                )

                                val distKm = results[0].toDouble() / 1000

                                if (distKm < bestDistance && distKm < 10 && (isNearRoute(latLng) || bestName.isEmpty())) {

                                    bestDistance = distKm
                                    bestName = item.getPrimaryText(null).toString()
                                    bestLatLng = latLng

                                    val distText = if (distKm < 1) "${(distKm * 1000).toInt()} m" else String.format("%.1f km", distKm)

                                    txtRestaurant?.text = "🍔 $bestName ($distText)"

                                    googleMap.addMarker(
                                        MarkerOptions()
                                            .position(latLng)
                                            .title(bestName)
                                            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED))
                                    )
                                }
                            }
                    }
                }
            }
    }
}
